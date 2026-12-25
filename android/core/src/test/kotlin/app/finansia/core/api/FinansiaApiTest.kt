package app.finansia.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class FinansiaApiTest {
    private val server = MockWebServer()
    private var token: String? = "sesion"
    private lateinit var api: FinansiaApi

    @Before fun start() {
        server.start()
        api = FinansiaApi(server.url("/"), OkHttpClient()) { token }
    }

    @After fun stop() = server.close()

    private val draft = MovementDraft(
        description = "Uber", amount = BigDecimal("85.50"), date = Instant.parse("2026-12-24T01:30:00Z"),
        type = MovementType.EXPENSE, categoryName = "Transporte", sourceAccountId = "a1", targetAccountId = "a2",
    )

    private fun sent() = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject

    @Test fun `reads what the routes really return`() {
        // Shapes from the routes: numeric columns as strings, sums as either, extra fields.
        val movements = FinansiaApi.movements(
            """[{"id":"t1","description":null,"amount":"1250.50","date":"2026-12-24T01:30:00.000Z","type":"expense",
               "categoryName":null,"sourceAccountId":"a1","targetAccountId":null,"sourceAccountName":"BBVA",
               "targetAccountName":null,"isUnverified":true}]""",
        )
        assertEquals(BigDecimal("1250.50"), movements.single().amount)
        val accounts = FinansiaApi.accounts("""[{"id":"a1","name":"BBVA","balance":"-20.10"},{"id":"a2","name":"Efectivo","balance":0}]""")
        assertEquals(listOf("-20.10", "0"), accounts.map { it.balance.toPlainString() })
        val categories = FinansiaApi.categories("""[{"id":"c","name":"Ocio","type":"expense","budget":null,"spent":"12"}]""")
        assertEquals(MovementType.EXPENSE, categories.single().type)
        val goals = FinansiaApi.goals("""[{"id":"g","name":"Viaje","targetAmount":"5000.00","targetDate":"2027-06-01","accountId":"a","currentAmount":"1200"}]""")
        assertEquals("2027-06-01", goals.single().targetDate)
        FinansiaApi.tips("""[{"id":"x","userId":"u","month":"2026-12","category":null,"title":"t","fullText":"f","generatedAt":null,"source":"openai"}]""")
        assertThrows(ApiException.Unreadable::class.java) { FinansiaApi.movements("<html>") }
        assertThrows(ApiException.Unreadable::class.java) { FinansiaApi.accounts("""[{"id":"a","name":"n","balance":"NaN"}]""") }
    }

    @Test fun `an expense goes out the way the website sends it`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        api.create(draft)
        val body = sent()
        assertEquals("a1", body["accountId"]!!.jsonPrimitive.content)
        assertEquals("Transporte", body["category"]!!.jsonPrimitive.content)
        assertEquals("85.50", body["amount"]!!.jsonPrimitive.content)
        assertEquals("expense", body["type"]!!.jsonPrimitive.content)
        assertFalse("targetAccountId" in body)
        assertFalse("id" in body)
    }

    @Test fun `editing marks it reviewed, and a transfer has no category`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        api.update("t1", draft.copy(type = MovementType.TRANSFER))
        val body = sent()
        assertEquals("t1", body["id"]!!.jsonPrimitive.content)
        assertEquals("false", body["isUnverified"]!!.jsonPrimitive.content)
        assertEquals("a2", body["targetAccountId"]!!.jsonPrimitive.content)
        assertFalse("category" in body)
        server.enqueue(MockResponse(code = 200, body = "{}"))
        api.update("t1", draft.copy(type = MovementType.INCOME, categoryName = null))
        val income = sent()
        assertFalse("accountId" in income)
        assertEquals(JsonNull, income["category"])
    }

    @Test fun `tells a lost session from a missing movement`() {
        server.enqueue(MockResponse(code = 404, headers = headersOf("x-clerk-auth-status", "signed-out")))
        assertThrows(ApiException.SignedOut::class.java) { api.fetch(FinansiaApi.Feed.ACCOUNTS) }
        server.enqueue(MockResponse(code = 404, headers = headersOf("x-clerk-auth-status", "signed-in")))
        assertThrows(ApiException.Server::class.java) { api.delete("nope") }
        server.enqueue(MockResponse(code = 401))
        assertThrows(ApiException.SignedOut::class.java) { api.fetch(FinansiaApi.Feed.ACCOUNTS) }
        token = null
        assertThrows(ApiException.SignedOut::class.java) { api.fetch(FinansiaApi.Feed.ACCOUNTS) }
        token = "sesion"
        val noSignal = FinansiaApi(server.url("/"), OkHttpClient()) { throw java.io.IOException() }
        assertThrows(ApiException.Offline::class.java) { noSignal.fetch(FinansiaApi.Feed.ACCOUNTS) }
        server.close()
        assertThrows(ApiException.Offline::class.java) { api.fetch(FinansiaApi.Feed.ACCOUNTS) }
    }
}
