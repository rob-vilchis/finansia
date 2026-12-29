package app.finansia.core.imports

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class IngestClientTest {
    private val server = MockWebServer()
    private lateinit var client: IngestClient
    private val token = "fin_abcdefghijklmnopqrstuvwxyz012345"
    private val purchase = BankNotification(
        app = "BBVA México",
        title = "Compra \"aprobada\"",
        text = "Pagaste $1,250.50 en CAFÉ EL ÁRBOL\nterminación 1234",
        postedAt = 1_798_224_000_000,
    )

    @Before fun start() {
        server.start()
        // OkHttp repeats a 408 by itself, which would eat the next queued answer.
        val http = OkHttpClient.Builder().retryOnConnectionFailure(false).build()
        client = IngestClient(server.url("/"), http)
    }

    @After fun stop() = server.close()

    private fun answer(code: Int) = server.enqueue(MockResponse(code = code, body = "{}"))

    @Test fun `sends what the server reads, with quotes, accents and line breaks intact`() {
        answer(202)
        assertEquals(SendResult.Sent, client.send(token, purchase))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/notifications/ingest", request.url.encodedPath)
        assertEquals("Bearer $token", request.headers["Authorization"])
        assertTrue(request.headers["Content-Type"]!!.startsWith("application/json"))
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(purchase.app, body["app"]!!.jsonPrimitive.content)
        assertEquals(purchase.title, body["title"]!!.jsonPrimitive.content)
        assertEquals(purchase.text, body["text"]!!.jsonPrimitive.content)
        assertEquals("2026-12-25T18:40:00Z", body["postedAt"]!!.jsonPrimitive.content)
    }

    @Test fun `a revoked token stops everything instead of losing notifications`() {
        answer(401)
        assertEquals(SendResult.BadToken, client.send(token, purchase))
    }

    @Test fun `server trouble and rate limits are retried`() {
        for (code in listOf(408, 429, 500, 502, 503, 404)) {
            answer(code)
            assertTrue("$code", client.send(token, purchase) is SendResult.TryLater)
        }
    }

    @Test fun `a notification the server refuses is not retried forever`() {
        answer(400)
        assertEquals(SendResult.Refused(400), client.send(token, purchase))
    }

    @Test fun `no connection is retried`() {
        server.close()
        assertTrue(client.send(token, purchase) is SendResult.TryLater)
    }

    @Test fun `checking a token never sends notification text`() {
        answer(400)
        assertEquals(TokenCheck.VALID, client.check(token))
        assertEquals("{}", server.takeRequest().body!!.utf8())
        answer(401)
        assertEquals(TokenCheck.INVALID, client.check(token))
        answer(503)
        assertEquals(TokenCheck.UNREACHABLE, client.check(token))
    }
}
