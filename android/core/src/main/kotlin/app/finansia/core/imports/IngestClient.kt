package app.finansia.core.imports

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Instant

sealed interface SendResult {
    /** Finansia has it. */
    data object Sent : SendResult

    /** Finansia will never take this one, so keeping it is pointless. */
    data class Refused(val code: Int) : SendResult

    /** The token was revoked or replaced. Everything has to wait for a new one. */
    data object BadToken : SendResult

    /** No connection, or Finansia is having trouble. Try again later. */
    data class TryLater(val reason: String) : SendResult
}

enum class TokenCheck { VALID, INVALID, UNREACHABLE }

/**
 * Talks to `POST /api/notifications/ingest`, the same endpoint MacroDroid used.
 *
 * [baseUrl] must be the www address: the bare domain redirects there, and
 * OkHttp rightly drops the Authorization header when the host changes.
 */
class IngestClient(
    private val baseUrl: HttpUrl,
    private val http: OkHttpClient,
) {
    fun send(token: String, notification: BankNotification): SendResult {
        val body = buildJsonObject {
            put("app", notification.app)
            put("title", notification.title)
            put("text", notification.text)
            // Lets the server date a movement by when the phone got it, not by
            // when the queue was finally able to send it.
            put("postedAt", Instant.ofEpochMilli(notification.postedAt).toString())
        }.toString()

        val code = try {
            post(token, body)
        } catch (e: IOException) {
            return SendResult.TryLater("Sin conexión")
        }
        return when (code) {
            in 200..299 -> SendResult.Sent
            401, 403 -> SendResult.BadToken
            400, 413, 415, 422 -> SendResult.Refused(code)
            else -> SendResult.TryLater("Finansia respondió $code")
        }
    }

    /**
     * Checks a token without importing anything. The server looks at the token
     * before the body, so an empty body answers 401 for a bad token and 400
     * ("missing text") for a good one.
     */
    fun check(token: String): TokenCheck {
        val code = try {
            post(token, "{}")
        } catch (e: IOException) {
            return TokenCheck.UNREACHABLE
        }
        return when (code) {
            400, in 200..299 -> TokenCheck.VALID
            401, 403 -> TokenCheck.INVALID
            else -> TokenCheck.UNREACHABLE
        }
    }

    private fun post(token: String, json: String): Int {
        val request = Request.Builder()
            .url(baseUrl.newBuilder().encodedPath("/api/notifications/ingest").build())
            .header("Authorization", "Bearer $token")
            .post(json.toRequestBody(JSON))
            .build()
        return http.newCall(request).execute().use { it.code }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
