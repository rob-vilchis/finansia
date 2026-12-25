package app.finansia

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import app.finansia.data.Session
import app.finansia.data.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** Signs in without a real Finansia account. */
class FakeSession(initial: SessionState) : Session {
    override val state = MutableStateFlow(initial)

    override suspend fun signIn(): String? {
        state.value = SessionState.SignedIn("rob@example.com")
        return null
    }

    override suspend fun signOut() {
        state.value = SessionState.SignedOut
    }

    override suspend fun token(): String? = if (state.value is SessionState.SignedIn) "sesion-de-prueba" else null
}

/** Gradle copies these off the emulator when the run ends. */
fun saveScreenshot(name: String) {
    val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    Thread.sleep(500)
    val picture = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
    File(dir).mkdirs()
    File(dir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
