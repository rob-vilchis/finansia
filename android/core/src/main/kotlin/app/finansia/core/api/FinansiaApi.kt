package app.finansia.core.api

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Offline(cause: Throwable) : ApiException("Sin conexión", cause)
    class SignedOut : ApiException("La sesión terminó")
    class Server(val code: Int) : ApiException("Finansia respondió $code")
    class Unreadable(cause: Throwable) : ApiException("Respuesta inesperada de Finansia", cause)
}

/**
 * The same JSON API the website uses. [sessionToken] is asked before every
 * request because session tokens only last a minute; it answers null
 * when the session is over and throws IOException without a connection.
 *
 * Calls block; run them off the main thread.
 */
class FinansiaApi(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
    private val sessionToken: () -> String?,
) {
    /** Raw answers, so the app can keep them on disk and open offline. */
    enum class Feed(val path: String) {
        MOVEMENTS("/api/transactions"),
        TO_REVIEW("/api/unverified-transactions"),
        ACCOUNTS("/api/accounts"),
        CATEGORIES("/api/categories"),
        GOALS("/api/goals"),
        TIPS("/api/tips"),
    }

    fun fetch(feed: Feed): String = call("GET", feed.path, null)

    fun create(draft: MovementDraft) {
        call("POST", "/api/transactions", draft.toJson(id = null))
    }

    /** Also marks it as reviewed, like saving it on the website does. */
    fun update(id: String, draft: MovementDraft) {
        call("PATCH", "/api/transactions", draft.toJson(id))
    }

    fun delete(id: String) {
        call("DELETE", "/api/transactions", buildJsonObject { put("id", id) })
    }

    fun createCategory(draft: CategoryDraft) {
        call("POST", "/api/categories", draft.toJson())
    }

    /** Replaces everything: a missing budget would erase it. */
    fun updateCategory(id: String, draft: CategoryDraft) {
        call("PATCH", "/api/categories/$id", draft.toJson())
    }

    /** The server refuses while any movement uses it. */
    fun deleteCategory(id: String) {
        call("DELETE", "/api/categories/$id", null)
    }

    /** Moves everything in [id] to [into] and deletes [id]. */
    fun mergeCategory(id: String, into: String) {
        call("POST", "/api/categories/$id/merge", buildJsonObject { put("targetCategoryId", into) })
    }

    fun createAccount(name: String) {
        call("POST", "/api/accounts", buildJsonObject { put("name", name) })
    }

    /** Leaves the type out, which keeps the one it has. */
    fun renameAccount(id: String, name: String) {
        call("PATCH", "/api/accounts", buildJsonObject { put("id", id); put("name", name) })
    }

    fun deleteAccount(id: String) {
        call("DELETE", "/api/accounts", buildJsonObject { put("id", id) })
    }

    /** Also opens an account with the same name. */
    fun createGoal(draft: GoalDraft) {
        call("POST", "/api/goals", draft.toJson())
    }

    fun updateGoal(goal: Goal, draft: GoalDraft) {
        call(
            "PATCH",
            "/api/goals",
            JsonObject(
                draft.toJson() + buildJsonObject {
                    put("id", goal.id)
                    put("accountId", goal.accountId)
                },
            ),
        )
    }

    fun deleteGoal(id: String) {
        call("DELETE", "/api/goals", buildJsonObject { put("id", id) })
    }

    /** Answers as soon as the server has the file; [statementsInProgress] says when it is done. */
    fun upload(statement: StatementUpload) {
        val form = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("accountId", statement.accountId)
            .addFormDataPart("accountType", if (statement.isCredit) "credit" else "checking")
        statement.comments?.let { form.addFormDataPart("comments", it) }
        form.addFormDataPart("file", "estado-de-cuenta.pdf", statement.pdf.toRequestBody(PDF_TYPE))
        send("POST", "/api/upload-statement", form.build())
    }

    fun statementsInProgress(): Int = parse(JsonArray.serializer(), call("GET", "/api/pending-statements", null)).size

    private fun CategoryDraft.toJson() = buildJsonObject {
        put("name", name)
        put("type", TYPE_NAMES.getValue(type))
        put("budget", if (type == MovementType.EXPENSE) budget else null)
    }

    private fun GoalDraft.toJson() = buildJsonObject {
        put("name", name)
        put("targetAmount", targetAmount.toPlainString())
        targetDate?.let { put("targetDate", it.toString()) }
    }

    private fun MovementDraft.toJson(id: String?) = buildJsonObject {
        if (id != null) {
            put("id", id)
            put("isUnverified", false)
        }
        put("description", description)
        put("amount", amount.toPlainString())
        put("date", date.toString())
        put("type", TYPE_NAMES.getValue(type))
        if (type != MovementType.TRANSFER) put("category", categoryName)
        // The API calls the source account just "accountId".
        if (type != MovementType.INCOME) put("accountId", sourceAccountId)
        if (type != MovementType.EXPENSE) put("targetAccountId", targetAccountId)
    }

    private fun call(method: String, path: String, body: JsonObject?): String =
        send(method, path, body?.toString()?.toRequestBody(JSON_TYPE))

    private fun send(method: String, path: String, body: RequestBody?): String {
        val token = try {
            sessionToken() ?: throw ApiException.SignedOut()
        } catch (e: IOException) {
            throw ApiException.Offline(e)
        }
        val request = Request.Builder()
            .url(baseUrl.newBuilder().encodedPath(path).build())
            .header("Authorization", "Bearer $token")
            .method(method, body)
            .build()
        try {
            http.newCall(request).execute().use { response ->
                // Clerk's middleware answers 404, not 401, to a session it doesn't accept.
                val signedOut = response.header("x-clerk-auth-status") == "signed-out"
                if (response.code == 401 || (signedOut && !response.isSuccessful)) throw ApiException.SignedOut()
                if (!response.isSuccessful) throw ApiException.Server(response.code)
                return response.body.string()
            }
        } catch (e: IOException) {
            throw ApiException.Offline(e)
        }
    }

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        private val PDF_TYPE = "application/pdf".toMediaType()
        private val TYPE_NAMES = mapOf(
            MovementType.EXPENSE to "expense",
            MovementType.INCOME to "income",
            MovementType.TRANSFER to "transfer",
        )
        private val json = Json { ignoreUnknownKeys = true }

        fun movements(raw: String): List<Movement> = parse(ListSerializer(Movement.serializer()), raw)
        fun accounts(raw: String): List<Account> = parse(ListSerializer(Account.serializer()), raw)
        fun categories(raw: String): List<Category> = parse(ListSerializer(Category.serializer()), raw)
        fun goals(raw: String): List<Goal> = parse(ListSerializer(Goal.serializer()), raw)
        fun tips(raw: String): List<Tip> = parse(ListSerializer(Tip.serializer()), raw)

        private fun <T> parse(serializer: DeserializationStrategy<T>, raw: String): T = try {
            json.decodeFromString(serializer, raw)
        } catch (e: SerializationException) {
            throw ApiException.Unreadable(e)
        } catch (e: RuntimeException) {
            // A date or amount in a shape we don't know.
            throw ApiException.Unreadable(e)
        }
    }
}
