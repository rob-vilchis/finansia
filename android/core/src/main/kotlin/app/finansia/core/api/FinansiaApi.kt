package app.finansia.core.api

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Offline(cause: Throwable) : ApiException("Sin conexión", cause)
    class SignedOut : ApiException("La sesión terminó")
    class Server(val code: Int) : ApiException("Finansia respondió $code")
    class AssistantFailed : ApiException("El asistente no pudo responder. Intenta otra vez")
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
    /** For the assistant, which can think for a while, and for uploads on a slow connection. */
    private val patientHttp by lazy {
        http.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(3, TimeUnit.MINUTES).build()
    }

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
        exchange("POST", "/api/upload-statement", form.build(), patientHttp) {}
    }

    fun statementsInProgress(): Int = parse(JsonArray.serializer(), call("GET", "/api/pending-statements", null)).size

    fun recurring(): List<Recurring> =
        parse(ListSerializer(Recurring.serializer()), call("GET", RECURRING, null))

    fun createRecurring(draft: RecurringDraft) {
        call("POST", RECURRING, draft.toJson(from = null))
    }

    fun updateRecurring(from: Recurring, draft: RecurringDraft) {
        call("PATCH", RECURRING, JsonObject(draft.toJson(from) + buildJsonObject { put("id", from.id) }))
    }

    fun setRecurringActive(recurring: Recurring, active: Boolean, today: LocalDate) {
        val body = buildJsonObject {
            put("id", recurring.id)
            put("isActive", active)
            // Otherwise the server would add every payment it missed while paused.
            if (active && recurring.nextRunDate < today) put("frequency", nameOf(recurring.frequency))
        }
        call("PATCH", RECURRING, body)
    }

    fun deleteRecurring(id: String) {
        call("DELETE", RECURRING, buildJsonObject { put("id", id) })
    }

    fun telegram(): TelegramStatus = parse(TelegramStatus.serializer(), call("GET", TELEGRAM, null))

    fun telegramCode(): TelegramCode = parse(TelegramCode.serializer(), call("POST", TELEGRAM, EMPTY))

    fun unlinkTelegram() {
        call("DELETE", TELEGRAM, null)
    }

    /** The latest first. */
    fun importLog(): List<ImportEvent> = parse(ImportLog.serializer(), call("GET", IMPORT, null)).events

    /** A new token for the notification import. The one before it stops working. */
    fun newImportToken(): String = parse(NewToken.serializer(), call("POST", IMPORT, EMPTY)).token

    /**
     * Asks the assistant and reports the answer to [onUpdate] as it is written.
     *
     * The server runs one step per request: when that step used a tool, this
     * sends the result back for the next one, like the website does. If it
     * breaks off, [onUpdate] still gets the part that arrived.
     */
    fun ask(conversation: List<ChatMessage>, onUpdate: (ChatMessage) -> Unit) {
        var answer = ChatMessage.answer()
        try {
            repeat(MAX_STEPS) {
                val sent = if (answer.parts.isEmpty()) conversation else conversation + answer
                val body = buildJsonObject { put("messages", JsonArray(sent.map { it.toJson() })) }
                val reader = AnswerReader(answer)
                exchange("POST", "/api/chat", body.toRequestBody(), patientHttp) { response ->
                    val lines = response.body.source()
                    while (true) {
                        val line = lines.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        if (!reader.read(parse(JsonObject.serializer(), data))) throw ApiException.AssistantFailed()
                        answer = reader.answer
                        onUpdate(answer)
                    }
                }
                if (!answer.awaitsNextStep) return
            }
        } catch (e: ApiException) {
            answer = answer.interrupted()
            if (answer.parts.isNotEmpty()) onUpdate(answer)
            throw e
        }
    }

    private fun RecurringDraft.toJson(from: Recurring?) = buildJsonObject {
        put("description", description)
        put("amount", amount.toPlainString())
        put("type", nameOf(type))
        // Sending these moves the next payment, which could repeat today's.
        if (frequency != from?.frequency) put("frequency", nameOf(frequency))
        if (startDate != from?.startDate) put("startDate", startDate.toString())
        put("endDate", endDate?.toString())
        put("categoryName", categoryName.takeIf { type != MovementType.TRANSFER })
        put("sourceAccountId", sourceAccountId.takeIf { type != MovementType.INCOME })
        put("targetAccountId", targetAccountId.takeIf { type != MovementType.EXPENSE })
    }

    private fun CategoryDraft.toJson() = buildJsonObject {
        put("name", name)
        put("type", nameOf(type))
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
        put("type", nameOf(type))
        if (type != MovementType.TRANSFER) put("category", categoryName)
        // The API calls the source account just "accountId".
        if (type != MovementType.INCOME) put("accountId", sourceAccountId)
        if (type != MovementType.EXPENSE) put("targetAccountId", targetAccountId)
    }

    private fun call(method: String, path: String, body: JsonObject?): String =
        exchange(method, path, body?.toRequestBody(), http) { it.body.string() }

    private fun <T> exchange(
        method: String,
        path: String,
        body: RequestBody?,
        client: OkHttpClient,
        read: (Response) -> T,
    ): T {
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
            client.newCall(request).execute().use { response ->
                // Clerk's middleware answers 404, not 401, to a session it doesn't accept.
                val signedOut = response.header("x-clerk-auth-status") == "signed-out"
                if (response.code == 401 || (signedOut && !response.isSuccessful)) throw ApiException.SignedOut()
                if (!response.isSuccessful) throw ApiException.Server(response.code)
                return read(response)
            }
        } catch (e: IOException) {
            throw ApiException.Offline(e)
        }
    }

    @Serializable
    private class ImportLog(val events: List<ImportEvent>)

    @Serializable
    private class NewToken(val token: String)

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        private val PDF_TYPE = "application/pdf".toMediaType()
        private val EMPTY = JsonObject(emptyMap())
        private const val RECURRING = "/api/recurring"
        private const val TELEGRAM = "/api/telegram/link"
        private const val IMPORT = "/api/notifications"

        /** Far more tools than a question needs; it only stops an endless loop. */
        private const val MAX_STEPS = 15
        private val json = Json { ignoreUnknownKeys = true }

        private fun nameOf(type: MovementType) = nameOf(MovementType.serializer(), type)
        private fun nameOf(frequency: Frequency) = nameOf(Frequency.serializer(), frequency)
        private fun <T> nameOf(serializer: KSerializer<T>, value: T): String =
            json.encodeToJsonElement(serializer, value).jsonPrimitive.content

        private fun JsonObject.toRequestBody() = toString().toRequestBody(JSON_TYPE)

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
