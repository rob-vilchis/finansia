package app.finansia

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList

/** Inicio, Movimientos, Revisar and the editor against a fake Finansia with made-up data. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as FinansiaApp
    private val session = FakeSession(SessionState.SignedOut)
    private val changes = CopyOnWriteArrayList<Pair<String, JsonObject>>()
    private val server = MockWebServer()
    @Volatile private var reviewed = false

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.headers["Authorization"] != "Bearer sesion-de-prueba") return MockResponse(code = 401)
                if (request.method != "GET") {
                    changes += request.method to Json.parseToJsonElement(request.body!!.utf8()).jsonObject
                    if (request.method == "PATCH") reviewed = true
                    return MockResponse(body = "{}")
                }
                return MockResponse(
                    body = when (request.url.encodedPath) {
                        "/api/transactions" -> MOVEMENTS
                        "/api/unverified-transactions" -> if (reviewed) "[]" else TO_REVIEW
                        "/api/accounts" -> ACCOUNTS
                        "/api/categories" -> CATEGORIES
                        "/api/goals" -> GOALS
                        "/api/tips" -> TIPS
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
            waitForText("Saldo total")
            compose.onNodeWithText("$12,430.25").assertIsDisplayed()
            shot("5-inicio")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("INGRESOS Y GASTOS"))
            shot("6-inicio-graficas")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("METAS"))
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
            val (method, sent) = changes.single()
            assertEquals("POST", method)
            assertEquals("85.50", sent["amount"]!!.jsonPrimitive.content)
            assertEquals("Restaurantes", sent["category"]!!.jsonPrimitive.content)
            assertEquals("a1", sent["accountId"]!!.jsonPrimitive.content)

            // Confirm what the bank import left for review.
            compose.onNodeWithText("Revisar").performClick()
            compose.onNodeWithText("Falta la categoría.").assertIsDisplayed()
            shot("10-revisar")
            compose.onNodeWithText("Confirmar").performClick()
            waitForText("Todo está revisado")
            assertEquals("PATCH", changes.last().first)
            assertEquals("false", changes.last().second["isUnverified"]!!.jsonPrimitive.content)
        }
    }

    @Test fun opensWithoutAConnection() {
        session.state.value = SessionState.SignedIn("rob@example.com")
        ActivityScenario.launch(MainActivity::class.java).use { waitForText("Saldo total") }
        server.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("Sin conexión", substring = true)
            compose.onNodeWithText("$12,430.25").assertIsDisplayed()
            shot("11-sin-conexion")
        }
    }

    private fun waitForText(text: String, substring: Boolean = false) = compose.waitUntil(15_000) {
        compose.onAllNodesWithText(text, substring, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    }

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
        val CATEGORIES = listOf("Alimentación", "Ocio", "Restaurantes", "Salud", "Servicios", "Transporte", "Vivienda")
            .mapIndexed { i, name -> """{"id":"c$i","name":"$name","type":"expense","budget":null,"spent":"0"}""" }
            .plus("""{"id":"c9","name":"Sueldo","type":"income","budget":null,"spent":0}""")
            .joinToString(",", "[", "]")
        const val GOALS =
            """[{"id":"g1","name":"Viaje a Oaxaca","targetAmount":"15000.00","currentAmount":"6200","targetDate":"2027-06-01","accountId":"a2"}]"""
        const val TIPS =
            """[{"id":"t1","title":"Tus gastos en Ocio bajaron este mes","fullText":"Gastaste menos en salidas que el mes pasado. Puedes mover esa diferencia a tu meta de viaje.","category":"spending"}]"""
    }
}
