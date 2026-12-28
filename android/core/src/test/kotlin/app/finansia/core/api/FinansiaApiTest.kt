package app.finansia.core.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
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

    private val gym = Recurring(
        id = "r1", description = "Gimnasio", amount = BigDecimal("599.00"), type = MovementType.EXPENSE,
        frequency = Frequency.MONTHLY, startDate = LocalDate.of(2026, 1, 28), nextRunDate = LocalDate.of(2027, 1, 28),
        isActive = true, categoryName = "Salud", sourceAccountId = "a1",
    )
    private val gymDraft = RecurringDraft(
        description = "Gimnasio nuevo", amount = BigDecimal("650"), type = MovementType.EXPENSE,
        frequency = Frequency.MONTHLY, startDate = LocalDate.of(2026, 1, 28), endDate = null,
        categoryName = "Salud", sourceAccountId = "a1", targetAccountId = null,
    )

    @Test fun `recurring movements read and change like on the website`() {
        server.enqueue(
            MockResponse(
                body = """[{"id":"r1","description":"Gimnasio","amount":"599.00","type":"expense","frequency":"semi-annually",
                    "startDate":"2026-01-28","endDate":null,"nextRunDate":"2027-01-28","isActive":true,"categoryName":"Salud",
                    "categoryId":"c1","sourceAccountId":"a1","targetAccountId":null,"sourceAccountName":"BBVA",
                    "targetAccountName":null,"createdAt":"2026-01-28T10:00:00.000Z"}]""",
            ),
        )
        assertEquals(Frequency.SEMIANNUALLY, api.recurring().single().frequency)
        server.takeRequest()

        server.enqueue(MockResponse(body = "{}"))
        api.createRecurring(gymDraft)
        val created = sent()
        assertEquals("monthly", created["frequency"]!!.jsonPrimitive.content)
        assertEquals("2026-01-28", created["startDate"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, created["endDate"])

        // The same day and frequency stay out: sending them could repeat a payment already made today.
        server.enqueue(MockResponse(body = "{}"))
        api.updateRecurring(gym, gymDraft)
        val updated = sent()
        assertEquals("650", updated["amount"]!!.jsonPrimitive.content)
        assertFalse("frequency" in updated)
        assertFalse("startDate" in updated)
    }

    @Test fun `resuming skips the payments missed while paused`() {
        server.enqueue(MockResponse(body = "{}"))
        api.setRecurringActive(gym.copy(isActive = false), active = true, today = LocalDate.of(2027, 3, 1))
        assertEquals("monthly", sent()["frequency"]!!.jsonPrimitive.content)
        server.enqueue(MockResponse(body = "{}"))
        api.setRecurringActive(gym, active = false, today = LocalDate.of(2027, 3, 1))
        assertFalse("frequency" in sent())
    }

    private fun stream(vararg chunks: String) = MockResponse(
        headers = headersOf("Content-Type", "text/event-stream"),
        body = chunks.joinToString("") { "data: $it\n\n" },
    )

    @Test fun `the assistant uses a tool, sees its result and answers`() {
        server.enqueue(
            stream(
                """{"type":"start"}""", """{"type":"start-step"}""",
                """{"type":"text-start","id":"0"}""", """{"type":"text-delta","id":"0","delta":"Voy a "}""",
                """{"type":"text-delta","id":"0","delta":"revisar."}""", """{"type":"text-end","id":"0"}""",
                """{"type":"tool-input-start","toolCallId":"t1","toolName":"getAccounts"}""",
                """{"type":"tool-input-available","toolCallId":"t1","toolName":"getAccounts","input":{}}""",
                """{"type":"tool-output-available","toolCallId":"t1","output":[{"name":"BBVA","balance":"10"}]}""",
                """{"type":"finish-step"}""", """{"type":"finish"}""", "[DONE]",
            ),
        )
        server.enqueue(
            stream(
                """{"type":"start"}""", """{"type":"start-step"}""", """{"type":"text-start","id":"0"}""",
                """{"type":"text-delta","id":"0","delta":"Tienes **10 pesos**."}""", """{"type":"text-end","id":"0"}""",
                """{"type":"finish-step"}""", """{"type":"finish"}""", "[DONE]",
            ),
        )
        val updates = mutableListOf<ChatMessage>()
        api.ask(listOf(ChatMessage.question("¿Cuánto tengo?"))) { updates += it }

        assertEquals("Voy a revisar.\n\nTienes **10 pesos**.", updates.last().text)
        assertTrue(updates.last().usedTools)
        assertEquals(1, updates.map { it.id }.distinct().size)
        assertEquals("¿Cuánto tengo?", sent()["messages"]!!.jsonArray.single().jsonObject["parts"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content)
        val second = sent()["messages"]!!.jsonArray
        assertEquals(listOf("user", "assistant"), second.map { it.jsonObject["role"]!!.jsonPrimitive.content })
        val tool = second[1].jsonObject["parts"]!!.jsonArray.last().jsonObject
        assertEquals("tool-getAccounts", tool["type"]!!.jsonPrimitive.content)
        assertEquals("output-available", tool["state"]!!.jsonPrimitive.content)
        assertEquals(1, tool["output"]!!.jsonArray.size)
    }

    @Test fun `a broken off answer keeps what arrived and closes its tools`() {
        server.enqueue(
            stream(
                """{"type":"start-step"}""", """{"type":"text-start","id":"0"}""",
                """{"type":"text-delta","id":"0","delta":"Agrego el gasto."}""",
                """{"type":"tool-input-available","toolCallId":"t1","toolName":"createTransaction","input":{"amount":250}}""",
                """{"type":"error","errorText":"An error occurred."}""",
            ),
        )
        var last: ChatMessage? = null
        assertThrows(ApiException.AssistantFailed::class.java) {
            api.ask(listOf(ChatMessage.question("Tacos 250"))) { last = it }
        }
        assertEquals("Agrego el gasto.", last!!.text)
        assertEquals("output-error", last.parts.last()["state"]!!.jsonPrimitive.content)
    }

    @Test fun `telegram and the import log read what their routes return`() {
        server.enqueue(MockResponse(body = """{"linked":false}"""))
        assertFalse(api.telegram().linked)
        server.enqueue(MockResponse(body = """{"url":"https://t.me/bot?start=K7M2Q9XF","code":"K7M2Q9XF","displayCode":"K7M2-Q9XF","botUsername":"bot","expiresAt":"2026-12-28T07:00:00.000Z"}"""))
        assertEquals("K7M2-Q9XF", api.telegramCode().displayCode)
        server.enqueue(
            MockResponse(
                body = """{"token":{"tokenPrefix":"fin_abc","createdAt":"2026-12-25T00:00:00.000Z","lastUsedAt":null},
                    "events":[{"id":"e1","app":"BBVA","status":"ignored","reason":"Es una promoción","receivedAt":"2026-12-28T06:00:00.000Z",
                    "description":null,"amount":null,"type":null}]}""",
            ),
        )
        assertEquals("Es una promoción", api.importLog().single().reason)
        server.enqueue(MockResponse(body = """{"token":"fin_nuevo","tokenPrefix":"fin_nuevo","createdAt":"2026-12-28T06:00:00.000Z"}"""))
        assertEquals("fin_nuevo", api.newImportToken())
    }
}
