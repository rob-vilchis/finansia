package app.finansia.ui.imports

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.finansia.FinansiaApp
import app.finansia.core.imports.BankApps
import app.finansia.core.imports.ImportToken
import app.finansia.core.imports.TokenCheck
import app.finansia.imports.OutboxEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
    val isBank: Boolean,
)

data class ImportState(
    val loaded: Boolean = false,
    val tokenPrefix: String? = null,
    val tokenRejected: Boolean = false,
    val hasAccess: Boolean = false,
    val listening: Boolean = false,
    val batteryFree: Boolean = false,
    val watched: Set<String> = emptySet(),
    val pending: Int = 0,
    val activity: List<OutboxEntry> = emptyList(),
    val checkingToken: Boolean = false,
    val tokenError: String? = null,
) {
    val tokenOk get() = tokenPrefix != null && !tokenRejected
    val stepsLeft get() = listOf(tokenOk, hasAccess, watched.isNotEmpty(), batteryFree).count { !it }
    val ready get() = tokenOk && hasAccess && watched.isNotEmpty()
}

class ImportViewModel(application: Application) : AndroidViewModel(application) {
    private val engine = (application as FinansiaApp).imports

    private val _state = MutableStateFlow(ImportState())
    val state: StateFlow<ImportState> = _state

    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)

    /** Null until the phone's apps have been read. */
    val apps: StateFlow<List<InstalledApp>?> = _apps

    init {
        viewModelScope.launch { engine.changes.collectLatest { refresh() } }
    }

    /** Access and battery change in Android's own screens, so ask again on the way back. */
    fun onResume() {
        viewModelScope.launch { refresh() }
    }

    private suspend fun refresh() {
        val fresh = withContext(Dispatchers.IO) {
            val settings = engine.settings
            ImportState(
                loaded = true,
                tokenPrefix = settings.tokenPrefix,
                tokenRejected = settings.tokenRejected,
                hasAccess = engine.hasNotificationAccess,
                listening = engine.listenerConnected,
                batteryFree = engine.isBatteryUnrestricted,
                watched = settings.watchedPackages,
                pending = engine.outbox.pendingCount(),
                activity = engine.outbox.recent(),
            )
        }
        _state.update { fresh.copy(checkingToken = it.checkingToken, tokenError = it.tokenError) }
    }

    fun saveToken(pasted: String) {
        val token = ImportToken.parse(pasted)
        if (token == null) {
            _state.update { it.copy(tokenError = "Eso no parece un token de Finansia. Empieza con fin_.") }
            return
        }
        _state.update { it.copy(checkingToken = true, tokenError = null) }
        viewModelScope.launch {
            val error = when (engine.connect(token)) {
                TokenCheck.VALID -> null
                TokenCheck.INVALID -> "Finansia no reconoce este token. Genera otro en la web."
                TokenCheck.UNREACHABLE -> "No pude conectar con Finansia. Revisa tu internet e intenta otra vez."
            }
            _state.update { it.copy(checkingToken = false, tokenError = error) }
        }
    }

    fun forgetToken() = engine.disconnect()

    fun setWatched(packageName: String, watched: Boolean) = engine.setWatched(packageName, watched)

    fun sendNow() = engine.sendNow()

    fun sendTest() = engine.alerts.postTest()

    val listenerComponent get() = engine.listenerComponent

    fun loadApps() {
        if (_apps.value != null) return
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.IO) { readApps() }
        }
    }

    private fun readApps(): List<InstalledApp> {
        val packages = getApplication<Application>().packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val own = getApplication<Application>().packageName
        @Suppress("DEPRECATION") // The replacement needs Android 13.
        val launchable = packages.queryIntentActivities(launcher, 0)
        return launchable
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != own }
            .map { info ->
                val label = packages.getApplicationLabel(info).toString()
                val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
                packages.getApplicationIcon(info).apply {
                    setBounds(0, 0, ICON_PX, ICON_PX)
                    draw(Canvas(icon))
                }
                InstalledApp(info.packageName, label, icon.asImageBitmap(), BankApps.looksLikeBank(label))
            }
            .sortedWith(compareByDescending<InstalledApp> { it.isBank }.thenBy { it.label.lowercase() })
    }

    private companion object {
        const val ICON_PX = 96
    }
}
