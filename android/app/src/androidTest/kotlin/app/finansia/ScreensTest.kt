package app.finansia

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finansia.data.SessionState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList

/** Every screen against a fake Finansia with made-up data. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as FinansiaApp
    private val session = FakeSession(SessionState.SignedOut)
    private val changes = CopyOnWriteArrayList<Change>()
    private val server = MockWebServer()
    @Volatile private var reviewed = false
    @Volatile private var telegramLinked = false

    private data class Change(val request: String, val body: JsonObject)

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.headers["Authorization"] != "Bearer sesion-de-prueba") return MockResponse(code = 401)
                val path = request.url.encodedPath
                if (request.method != "GET") {
                    val body = Json.parseToJsonElement(request.body!!.utf8().ifEmpty { "{}" }).jsonObject
                    if (path == "/api/chat") return if (body.toString().contains("tool-getAccounts")) CHAT_ANSWER else CHAT_TOOL
                    changes += Change("${request.method} $path", body)
                    if (changes.last().request == "PATCH /api/transactions") reviewed = true
                    if (path == "/api/telegram/link") {
                        // Whoever gets the code sends it to the bot right away.
                        telegramLinked = true
                        return MockResponse(body = TELEGRAM_CODE)
                    }
                    return MockResponse(body = "{}")
                }
                return MockResponse(
                    body = when (path) {
                        "/api/transactions" -> MOVEMENTS
                        "/api/unverified-transactions" -> if (reviewed) "[]" else TO_REVIEW
                        "/api/accounts" -> ACCOUNTS
                        "/api/categories" -> CATEGORIES
                        "/api/goals" -> GOALS
                        "/api/tips" -> TIPS
                        "/api/recurring" -> RECURRING
                        "/api/pending-statements" -> "[]"
                        "/api/notifications" -> IMPORT_LOG
                        "/api/telegram/link" ->
                            if (telegramLinked) """{"linked":true,"telegramUsername":"rob","linkedAt":"${ago(0)}"}""" else """{"linked":false}"""
                        else -> return MockResponse(code = 404)
                    },
                )
            }
        }
        server.start()
        app.session = session
        app.books.clear()
        app.books.useServer(server.url("/"))
    }

    @After fun tearDown() {
        app.books.clear()
        server.close()
    }

    @Test fun showsAndChangesTheUsersMovements() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("Entrar").performClick()
            waitForHome()
            shot("5-inicio")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Saldo total"))
            compose.onNodeWithText("$12,430.25").assertIsDisplayed()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Últimos seis meses"))
            shot("6-inicio-graficas")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Metas"))
            shot("7-inicio-metas")

            // Search without accents, and by account.
            compose.onNodeWithText("Movimientos").performClick()
            compose.onNodeWithText("Uber al centro").assertIsDisplayed()
            shot("8-movimientos")
            compose.onNode(hasSetTextAction()).performTextInput("cafe")
            compose.onNodeWithText("Café El Árbol").assertIsDisplayed()
            compose.onNodeWithText("Uber al centro").assertDoesNotExist()
            compose.onNodeWithText("Limpiar").performClick()

            // Add an expense.
            compose.onNodeWithContentDescription("Agregar movimiento").performClick()
            compose.onNodeWithText("Guardar").performClick()
            compose.onNodeWithText("Escribe un monto mayor que cero.").assertIsDisplayed()
            compose.onNodeWithText("0.00").performTextInput("85.50")
            compose.onNodeWithText("¿Qué fue?").performTextInput("Tacos")
            compose.onNodeWithText("Elige una cuenta").performClick()
            compose.onNodeWithText("Tarjeta BBVA", substring = true).performClick()
            compose.onNodeWithText("Elige una categoría").performClick()
            compose.onNodeWithText("Restaurantes").performClick()
            shot("9-editor")
            compose.onNodeWithText("Guardar").performClick()
            waitForText("Uber al centro")
            val (request, sent) = changes.single()
            assertEquals("POST /api/transactions", request)
            assertEquals("85.50", sent["amount"]!!.jsonPrimitive.content)
            assertEquals("Restaurantes", sent["category"]!!.jsonPrimitive.content)
            assertEquals("a1", sent["accountId"]!!.jsonPrimitive.content)

            // Confirm what the bank import left for review.
            compose.onNodeWithText("Revisar").performClick()
            compose.onNodeWithText("Falta la categoría.").assertIsDisplayed()
            shot("10-revisar")
            compose.onNodeWithText("Confirmar").performClick()
            waitForText("Todo está revisado")
            assertEquals("PATCH /api/transactions", changes.last().request)
            assertEquals("false", changes.last().body["isUnverified"]!!.jsonPrimitive.content)
        }
    }

    @Test fun sortsMovementsByAmount() {
        session.state.value = SessionState.SignedIn("rob@example.com")
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForHome()
            compose.onNodeWithText("Movimientos").performClick()
            compose.onNodeWithText("Más reciente").performClick()
            compose.onNodeWithText("Menor monto").performClick()
            compose.onNodeWithText("Uber al centro").assertIsDisplayed()
            compose.onNodeWithText("Fechas").performClick()
            compose.onNodeWithText("Elegir fechas").performClick()
            compose.onNodeWithText("Desde").assertIsDisplayed()
            shot("12-movimientos-orden")
        }
    }

    @Test fun showsAndChangesCategoriesAccountsAndGoals() {
        session.state.value = SessionState.SignedIn("rob@example.com")
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForHome()
            compose.onNodeWithText("Categorías").performClick()
            compose.onNodeWithText("que presupuestaste", substring = true).assertIsDisplayed()
            shot("13-categorias")
            compose.onNode(hasSetTextAction()).performTextInput("ocio")
            compose.onNodeWithText("Ocio").performClick()
            compose.onNodeWithText("Promedio al mes").assertIsDisplayed()
            shot("14-categoria")
            compose.onNodeWithText("Editar").performClick()
            compose.onNodeWithText("0.00").performTextInput("500")
            shot("15-categoria-editar")
            compose.onNodeWithText("Guardar").performClick()
            waitForTextGone("Editar categoría")
            assertEquals("PATCH /api/categories/c1", changes.last().request)
            assertEquals("500", changes.last().body["budget"]!!.jsonPrimitive.content)
            compose.onNodeWithText("Fusionar").performClick()
            shot("16-categoria-fusionar")
            compose.onNodeWithText("Elige una categoría").performClick()
            compose.onNodeWithText("Restaurantes").performClick()
            compose.onNode(hasText("Fusionar") and hasAnyAncestor(isDialog())).performClick()
            waitForTextGone("Fusionar categoría")
            assertEquals("POST /api/categories/c1/merge", changes.last().request)
            assertEquals("c2", changes.last().body["targetCategoryId"]!!.jsonPrimitive.content)
            back()

            openFromMore("Análisis")
            compose.onNodeWithText("3 meses").performClick()
            compose.onNodeWithText("Vivienda").assertIsDisplayed()
            shot("17-analisis")
            back()

            openFromMore("Cuentas")
            shot("18-cuentas")
            compose.onNodeWithContentDescription("Agregar cuenta").performClick()
            compose.onNodeWithText("Ej. Tarjeta BBVA").performTextInput("nu")
            compose.onNodeWithText("Guardar").performClick()
            compose.onNodeWithText("Ya tienes una cuenta con ese nombre.").assertIsDisplayed()
            compose.onNodeWithText("Cancelar").performClick()
            // Nothing uses this one, so it can go.
            compose.onNodeWithContentDescription("Eliminar Efectivo").performClick()
            compose.onNodeWithText("Eliminar").performClick()
            waitForTextGone("¿Eliminar esta cuenta?")
            assertEquals("DELETE /api/accounts", changes.last().request)
            assertEquals("a3", changes.last().body["id"]!!.jsonPrimitive.content)
            compose.onNodeWithText("Nu").performClick()
            waitForText("Limpiar")

            openFromMore("Metas")
            shot("19-metas")
            compose.onNodeWithContentDescription("Agregar meta").performClick()
            compose.onNodeWithText("Ej. Viaje a Oaxaca").performTextInput("Bicicleta")
            compose.onNodeWithText("0.00").performTextInput("9,000")
            compose.onNodeWithText("Poner fecha").performClick()
            shot("20-meta-nueva")
            compose.onNodeWithText("Guardar").performClick()
            waitForTextGone("Nueva meta")
            assertEquals("POST /api/goals", changes.last().request)
            assertEquals("9000", changes.last().body["targetAmount"]!!.jsonPrimitive.content)
        }
    }

    @Test fun showsRecurringTelegramStatementsAndTheAssistant() {
        session.state.value = SessionState.SignedIn("rob@example.com")
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForHome()
            compose.onNodeWithText("Más").performClick()
            shot("22-mas")
            compose.onNodeWithText("Recurrentes").performClick()
            waitForText("Renta")
            shot("23-recurrentes")
            compose.onNodeWithText("Pausar").performClick()
            waitUntil { changes.isNotEmpty() }
            assertEquals("PATCH /api/recurring", changes.last().request)
            assertEquals("false", changes.last().body["isActive"]!!.jsonPrimitive.content)
            compose.onNodeWithContentDescription("Agregar recurrente").performClick()
            compose.onNodeWithText("Ej. Renta").performTextInput("Internet")
            compose.onNodeWithText("0.00").performTextInput("599")
            compose.onNodeWithText("Elige una categoría").performClick()
            compose.onNodeWithText("Servicios").performClick()
            compose.onNodeWithText("Elige una cuenta").performClick()
            compose.onAllNodesWithText("Nu").onLast().performClick()
            shot("24-recurrente-nuevo")
            compose.onNodeWithText("Guardar").performClick()
            waitForTextGone("Nuevo recurrente")
            assertEquals("POST /api/recurring", changes.last().request)
            assertEquals("monthly", changes.last().body["frequency"]!!.jsonPrimitive.content)
            assertEquals("a2", changes.last().body["sourceAccountId"]!!.jsonPrimitive.content)
            back()

            openFromMore("Subir estado de cuenta")
            compose.onNodeWithText("Subir").performClick()
            compose.onNodeWithText("Elige el PDF de tu estado de cuenta.").assertIsDisplayed()
            shot("25-estado-de-cuenta")
            back()

            openFromMore("Telegram")
            waitForText("Conectar Telegram")
            compose.onNodeWithText("Conectar Telegram").performClick()
            waitForText("K7M2-Q9XF")
            shot("26-telegram")
            waitForText("Conectado")
            compose.onNodeWithText("@rob", substring = true).assertIsDisplayed()
            back()

            openFromMore("Notificaciones")
            waitForText("Conectar con mi cuenta")
            shot("27-notificaciones")
            back()

            compose.onNodeWithText("Inicio").performClick()
            compose.onNodeWithText("Pregúntale a tu asistente").performClick()
            shot("28-asistente")
            compose.onNodeWithText("Resumen de mis finanzas").performClick()
            waitForText("Tienes", substring = true)
            shot("29-asistente-respuesta")
            back()
            compose.onNodeWithText("Pregúntale a tu asistente").assertIsDisplayed()
        }
    }

    @Test fun opensWithoutAConnection() {
        session.state.value = SessionState.SignedIn("rob@example.com")
        ActivityScenario.launch(MainActivity::class.java).use { waitForHome() }
        server.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("Sin conexión", substring = true)
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Saldo total"))
            compose.onNodeWithText("$12,430.25").assertIsDisplayed()
            shot("11-sin-conexion")
        }
    }

    private fun openFromMore(entry: String) {
        // Already there, only its title says "Más" a second time.
        compose.onAllNodesWithText("Más").onLast().performClick()
        compose.onNodeWithText(entry).performScrollTo().performClick()
    }

    /** The month at the top of Inicio, whatever the test data left in it. */
    private fun waitForHome() =
        waitUntil { compose.onAllNodesWithContentDescription("Mes anterior").fetchSemanticsNodes().isNotEmpty() }

    private fun back() = compose.onNodeWithContentDescription("Volver").performClick()

    // The emulator on GitHub can take a while to draw the first screen.
    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(30_000, condition)

    private fun waitForText(text: String, substring: Boolean = false) =
        waitUntil { compose.onAllNodesWithText(text, substring, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForTextGone(text: String) =
        waitUntil { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun shot(name: String) {
        compose.waitForIdle()
        saveScreenshot(name)
    }

    private companion object {
        fun ago(days: Long, hours: Long = 1): String =
            Instant.now().minus(days, ChronoUnit.DAYS).minus(hours, ChronoUnit.HOURS).toString()

        fun row(
            id: String, name: String, amount: String, date: String, type: String = "expense",
            category: String? = null, source: Pair<String, String>? = null, target: Pair<String, String>? = null,
        ): String {
            fun q(value: String?) = value?.let { "\"$it\"" } ?: "null"
            return """{"id":"$id","description":"$name","amount":"$amount","date":"$date","type":"$type",
                "categoryName":${q(category)},"sourceAccountId":${q(source?.first)},"targetAccountId":${q(target?.first)},
                "sourceAccountName":${q(source?.second)},"targetAccountName":${q(target?.second)}}"""
        }

        val BBVA = "a1" to "Tarjeta BBVA"
        val NU = "a2" to "Nu"
        val MOVEMENTS = listOf(
            row("1", "Uber al centro", "96.40", ago(0), category = "Transporte", source = BBVA),
            row("2", "Café El Árbol", "125.00", ago(0, 2), category = "Restaurantes", source = NU),
            row("3", "Súper de la semana", "1840.75", ago(1), category = "Alimentación", source = BBVA),
            row("4", "Quincena", "14500.00", ago(2), "income", "Sueldo", target = BBVA),
            row("5", "Ahorro", "2000.00", ago(2), "transfer", source = BBVA, target = NU),
            row("6", "Luz", "612.00", ago(3), category = "Servicios", source = BBVA),
            row("7", "Cine", "240.00", ago(4), category = "Ocio", source = NU),
            row("8", "Farmacia", "318.90", ago(5), category = "Salud", source = BBVA),
            row("9", "Renta", "7800.00", ago(34), category = "Vivienda", source = BBVA),
            row("10", "Quincena", "14500.00", ago(33), "income", "Sueldo", target = BBVA),
            row("11", "Quincena", "13800.00", ago(63), "income", "Sueldo", target = BBVA),
            row("12", "Renta", "7800.00", ago(64), category = "Vivienda", source = BBVA),
            row("13", "Viaje", "9200.00", ago(94), category = "Ocio", source = BBVA),
        ).joinToString(",", "[", "]")
        val TO_REVIEW = listOf(
            row("20", "Oxxo", "87.50", ago(0, 3), category = "Alimentación", source = BBVA),
            row("21", "Pago en línea", "349.00", ago(1, 3), source = NU),
        ).joinToString(",", "[", "]")
        const val ACCOUNTS =
            """[{"id":"a1","name":"Tarjeta BBVA","balance":"8210.25"},{"id":"a2","name":"Nu","balance":"4520.00"},{"id":"a3","name":"Efectivo","balance":"-300"}]"""
        val BUDGETS = mapOf("Alimentación" to "\"1800\"", "Restaurantes" to "\"160\"", "Servicios" to "\"900\"")
        val CATEGORIES = listOf("Alimentación", "Ocio", "Restaurantes", "Salud", "Servicios", "Transporte", "Vivienda")
            .mapIndexed { i, name -> """{"id":"c$i","name":"$name","type":"expense","budget":${BUDGETS[name]},"spent":"0"}""" }
            .plus("""{"id":"c9","name":"Sueldo","type":"income","budget":null,"spent":0}""")
            .joinToString(",", "[", "]")
        const val GOALS =
            """[{"id":"g1","name":"Viaje a Oaxaca","targetAmount":"15000.00","currentAmount":"6200","targetDate":"2027-06-01","accountId":"a2"}]"""
        const val TIPS =
            """[{"id":"t1","title":"Tus gastos en Ocio bajaron este mes","fullText":"Gastaste menos en salidas que el mes pasado. Puedes mover esa diferencia a tu meta de viaje.","category":"spending"}]"""
        val RECURRING = """[
            {"id":"r1","description":"Renta","amount":"7800.00","type":"expense","frequency":"monthly","startDate":"2026-01-01",
             "endDate":null,"nextRunDate":"2027-01-01","isActive":true,"categoryName":"Vivienda","categoryId":"c6",
             "sourceAccountId":"a1","targetAccountId":null,"sourceAccountName":"Tarjeta BBVA","targetAccountName":null},
            {"id":"r2","description":"Quincena","amount":"14500.00","type":"income","frequency":"biweekly","startDate":"2026-01-15",
             "endDate":"2027-06-30","nextRunDate":"2026-06-15","isActive":false,"categoryName":"Sueldo","categoryId":"c9",
             "sourceAccountId":null,"targetAccountId":"a1","sourceAccountName":null,"targetAccountName":"Tarjeta BBVA"}]"""
        val TELEGRAM_CODE =
            """{"url":"https://t.me/ejemplo?start=K7M2Q9XF","code":"K7M2Q9XF","displayCode":"K7M2-Q9XF","botUsername":"ejemplo","expiresAt":"${ago(0, -1)}"}"""
        val IMPORT_LOG =
            """{"token":null,"events":[
            {"id":"e1","app":"BBVA","status":"created","reason":null,"receivedAt":"${ago(0)}","description":"Oxxo","amount":"87.50","type":"expense"},
            {"id":"e2","app":"Nu","status":"ignored","reason":"Es una promoción","receivedAt":"${ago(0, 2)}","description":null,"amount":null,"type":null}]}"""

        fun stream(vararg chunks: String) = MockResponse(
            headers = headersOf("Content-Type", "text/event-stream"),
            body = chunks.joinToString("") { "data: $it\n\n" } + "data: [DONE]\n\n",
        )
        val CHAT_TOOL = stream(
            """{"type":"start-step"}""",
            """{"type":"tool-input-available","toolCallId":"t1","toolName":"getAccounts","input":{}}""",
            """{"type":"tool-output-available","toolCallId":"t1","output":[]}""",
            """{"type":"finish-step"}""",
        )
        val CHAT_ANSWER = stream(
            """{"type":"start-step"}""",
            """{"type":"text-start","id":"0"}""",
            """{"type":"text-delta","id":"0","delta":"Tienes **12,430.25** en tres cuentas.\n\n| Cuenta | Saldo |\n|---|---|\n| BBVA | 8,210.25 |\n| Nu | 4,520.00 |\n\n"}""",
            """{"type":"text-delta","id":"0","delta":"- **Ocio** bajó este mes.\n- Vas a la mitad de tu meta."}""",
            """{"type":"text-end","id":"0"}""",
            """{"type":"finish-step"}""",
        )
    }
}
