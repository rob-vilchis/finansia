package app.finansia.core.api

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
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
 * request because Clerk's session tokens only last a minute; it answers null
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

    private fun call(method: String, path: String, body: JsonObject?): String {
        val token = try {
            sessionToken() ?: throw ApiException.SignedOut()
        } catch (e: IOException) {
            throw ApiException.Offline(e)
        }
        val request = Request.Builder()
            .url(baseUrl.newBuilder().encodedPath(path).build())
            .header("Authorization", "Bearer $token")
            .method(method, body?.toString()?.toRequestBody(JSON_TYPE))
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
