package app.finansia

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finansia.data.SessionState
import app.finansia.imports.OutboxState
import kotlinx.coroutines.runBlocking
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The whole path on a real Android: another app posts a notification, Android
 * hands it to the listener, and a fake Finansia receives it. The shell plays
 * the bank, because its notifications are the ones `adb` can post.
 */
@RunWith(AndroidJUnit4::class)
class ImportFlowTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as FinansiaApp
    private val engine = app.imports
    private val listener = engine.listenerComponent.flattenToString()

    private val received = CopyOnWriteArrayList<JsonObject>()
    @Volatile private var answer = 202
    private val server = MockWebServer()

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.headers["Authorization"] != "Bearer $TOKEN") return MockResponse(code = 401)
                val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
                if ("text" !in body) return MockResponse(code = 400)
                if (answer == 202) received += body
                return MockResponse(code = answer)
            }
        }
        server.start()
        engine.useServer(server.url("/"))
        app.session = FakeSession(SessionState.SignedOut)
        shell("cmd notification allow_listener $listener")
        shell("pm grant app.finansia android.permission.POST_NOTIFICATIONS")
        waitFor("Android binds the listener") { engine.listenerConnected }
    }

    @After fun tearDown() {
        engine.settings.watchedPackages.forEach { engine.setWatched(it, false) }
        engine.disconnect()
        server.close()
    }

    @Test fun setsUpFromTheScreenAndImports() {
        engine.disconnect()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("Entra con la misma cuenta que usas en la web.").assertIsDisplayed()
            screenshot("0-entrar")
            // The import works without signing in.
            compose.onNodeWithText("Solo importar notificaciones").performClick()
            compose.onNodeWithText("Importar notificaciones").assertIsDisplayed()
            screenshot("1-sin-configurar")

            // A wrong token is explained and not kept.
            compose.onNodeWithText("fin_…").performTextInput("Bearer fin_equivocado_1234567890abcdef")
            compose.onNodeWithText("Guardar token").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("Finansia no reconoce este token", substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(null, engine.settings.token)
        }

        runBlocking { engine.connect(TOKEN) }
        engine.setWatched(SHELL, true)

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("Más").performClick()
            compose.onNodeWithText("Notificaciones").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Activa").fetchSemanticsNodes().isNotEmpty() }
            val before = System.currentTimeMillis()
            post("Compra aprobada", "Pagaste \$1,250.50 en CAFE EL ARBOL con tu tarjeta 1234")
            waitFor("the purchase arrives") { received.isNotEmpty() }

            val sent = received.single()
            assertEquals("Compra aprobada", sent["title"]!!.jsonPrimitive.content)
            assertEquals(
                "Pagaste \$1,250.50 en CAFE EL ARBOL con tu tarjeta 1234",
                sent["text"]!!.jsonPrimitive.content,
            )
            val postedAt = Instant.parse(sent["postedAt"]!!.jsonPrimitive.content).toEpochMilli()
            assertTrue("dated when it was shown", postedAt in before - 5_000..System.currentTimeMillis())

            waitFor("it is marked as sent") { engine.outbox.recent().first().state == OutboxState.SENT }
            screenshot("2-activa")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Enviada"))
            compose.onAllNodesWithText("Enviada").onFirst().assertIsDisplayed()
            screenshot("3-actividad")

            // The test button goes through Android and back like a bank's notification.
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Enviar prueba"))
            compose.onNodeWithText("Enviar prueba").performClick()
            waitFor("the test arrives") { received.size == 2 }
            assertEquals("Prueba de Finansia", received[1]["title"]!!.jsonPrimitive.content)

            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Cambiar apps"))
            compose.onNodeWithText("Cambiar apps").performClick()
            compose.waitUntil(20_000) { compose.onAllNodesWithText("Apps").fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithText("APPS").fetchSemanticsNodes().isNotEmpty() }
            screenshot("4-elegir-apps")
        }
    }

    @Test fun keepsPurchasesWhileOfflineAndSendsThemInOrder() {
        runBlocking { engine.connect(TOKEN) }
        engine.setWatched(SHELL, true)
        answer = 503

        post("Compra", "Cargo de \$80.00 en METRO ${System.nanoTime()}")
        waitFor("the first is stored") { engine.outbox.pendingCount() == 1 }
        val firstShown = System.currentTimeMillis()
        post("Compra", "Cargo de \$95.00 en FARMACIA ${System.nanoTime()}")
        waitFor("both are stored") { engine.outbox.pendingCount() == 2 }
        Thread.sleep(3_000)
        assertTrue("nothing is lost or sent", received.isEmpty())

        answer = 202
        engine.sendNow()
        waitFor("both arrive") { received.size == 2 }
        assertTrue(received[0]["text"]!!.jsonPrimitive.content.contains("METRO"))
        assertTrue(received[1]["text"]!!.jsonPrimitive.content.contains("FARMACIA"))
        val posted = Instant.parse(received[0]["postedAt"]!!.jsonPrimitive.content).toEpochMilli()
        assertTrue("keeps the real time of the purchase", posted <= firstShown)
        waitFor("the queue empties") { engine.outbox.pendingCount() == 0 }
    }

    @Test fun ignoresOtherAppsCodesAndRepeats() {
        runBlocking { engine.connect(TOKEN) }

        // Not a chosen app.
        post("Compra", "Pagaste \$10.00 en OXXO ${System.nanoTime()}")
        Thread.sleep(2_000)
        assertTrue(received.isEmpty())

        engine.setWatched(SHELL, true)
        post("Seguridad", "Tu codigo es 482913 ${System.nanoTime()}")
        val purchase = "Pagaste \$33.00 en CINE ${System.nanoTime()}"
        post("Compra", purchase)
        waitFor("the purchase arrives") { received.isNotEmpty() }
        // Banks re-post the same notification to update it.
        post("Compra", purchase)
        Thread.sleep(3_000)
        assertEquals(listOf(purchase), received.map { it["text"]!!.jsonPrimitive.content })
    }

    @Test fun aRevokedTokenKeepsPurchasesForTheNextOne() {
        runBlocking { engine.connect(TOKEN) }
        engine.setWatched(SHELL, true)
        engine.settings.saveToken("fin_revocado_1234567890abcdefghij")

        post("Compra", "Pagaste \$44.00 en TACOS ${System.nanoTime()}")
        waitFor("the rejection is noticed") { engine.settings.tokenRejected }
        assertEquals(1, engine.outbox.pendingCount())

        runBlocking { engine.connect(TOKEN) }
        waitFor("it goes out with the new token") { received.size == 1 }
    }

    private fun post(title: String, text: String) {
        // Through a script so the shell keeps the quotes together.
        shellScript("cmd notification post -S bigtext -t '$title' 'tag${System.nanoTime()}' '$text'")
    }

    private fun shell(command: String): String =
        instrumentation.uiAutomation.executeShellCommand(command).use { pipe ->
            java.io.FileInputStream(pipe.fileDescriptor).bufferedReader().readText()
        }

    private fun shellScript(script: String) {
        val (output, input) = instrumentation.uiAutomation.executeShellCommandRw("sh")
        android.os.ParcelFileDescriptor.AutoCloseOutputStream(input).use { it.write("$script\n".toByteArray()) }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private fun waitFor(what: String, timeoutMs: Long = 20_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "Timed out waiting until $what" }
            Thread.sleep(100)
        }
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        saveScreenshot(name)
    }

    private companion object {
        const val TOKEN = "fin_prueba_1234567890abcdefghijklm"
        const val SHELL = "com.android.shell"
    }
}
