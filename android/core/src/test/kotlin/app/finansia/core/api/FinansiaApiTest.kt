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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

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

    @Test fun `a category keeps its budget as a number, and income never has one`() {
        repeat(2) { server.enqueue(MockResponse(code = 200, body = "{}")) }
        api.updateCategory("c1", CategoryDraft("Ocio", MovementType.EXPENSE, BigDecimal("1500.50")))
        val request = server.takeRequest()
        assertEquals("PATCH /api/categories/c1", "${request.method} ${request.url.encodedPath}")
        // The create route only accepts a JSON number.
        assertEquals("""{"name":"Ocio","type":"expense","budget":1500.50}""", request.body!!.utf8())
        api.createCategory(CategoryDraft("Sueldo", MovementType.INCOME, BigDecimal.TEN))
        assertEquals(JsonNull, sent()["budget"])
    }

    @Test fun `merging and deleting go to the category's own address`() {
        repeat(2) { server.enqueue(MockResponse(code = 200, body = "{}")) }
        api.mergeCategory("c1", into = "c2")
        val merge = server.takeRequest()
        assertEquals("POST /api/categories/c1/merge", "${merge.method} ${merge.url.encodedPath}")
        assertEquals("""{"targetCategoryId":"c2"}""", merge.body!!.utf8())
        api.deleteCategory("c1")
        val delete = server.takeRequest()
        assertEquals("DELETE /api/categories/c1", "${delete.method} ${delete.url.encodedPath}")
    }

    @Test fun `editing a goal keeps its account, and renaming an account keeps its type`() {
        repeat(3) { server.enqueue(MockResponse(code = 200, body = "{}")) }
        val goal = Goal("g", "Viaje", BigDecimal("5000"), BigDecimal.ZERO, "2027-06-01", accountId = "a9")
        api.updateGoal(goal, GoalDraft("Oaxaca", BigDecimal("6000"), LocalDate.of(2027, 7, 1)))
        val body = sent()
        assertEquals(listOf("g", "a9", "Oaxaca", "6000", "2027-07-01"),
            listOf("id", "accountId", "name", "targetAmount", "targetDate").map { body[it]!!.jsonPrimitive.content })
        api.createGoal(GoalDraft("Fondo", BigDecimal("100"), null))
        assertEquals(setOf("name", "targetAmount"), sent().keys)
        api.renameAccount("a1", "Nómina")
        assertEquals(setOf("id", "name"), sent().keys)
    }

    @Test fun `a statement goes up as the website's form`() {
        server.enqueue(MockResponse(code = 202, body = "{}"))
        api.upload(StatementUpload("%PDF-1.7".toByteArray(), "a1", isCredit = true, comments = null))
        val request = server.takeRequest()
        val form = request.body!!.utf8()
        assertTrue(request.headers["Content-Type"]!!.startsWith("multipart/form-data; boundary="))
        assertTrue(Regex("name=\"accountType\"[\\s\\S]*?\r\n\r\ncredit\r\n").containsMatchIn(form))
        assertTrue(Regex("name=\"file\"; filename=\"[^\"]+\\.pdf\"[\\s\\S]*?application/pdf[\\s\\S]*?%PDF-1.7").containsMatchIn(form))
        assertFalse("comments" in form)
        server.enqueue(MockResponse(code = 200, body = """[{"id":"s1","status":"processing"}]"""))
        assertEquals(1, api.statementsInProgress())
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
