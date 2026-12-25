package app.finansia.imports

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import app.finansia.BuildConfig
import app.finansia.core.imports.BankNotification
import app.finansia.core.imports.IngestClient
import app.finansia.core.imports.NotificationIdentity
import app.finansia.core.imports.SendResult
import app.finansia.core.imports.TokenCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

enum class FlushResult { DONE, RETRY, NEEDS_TOKEN }

/** A notification and where it came from. */
data class Caught(
    val packageName: String,
    val systemKey: String,
    val notification: BankNotification,
)

/**
 * The whole import: catches a bank notification, stores it, and sends it to
 * Finansia. The listener sends right away; [SendWorker] picks up what could
 * not go out then.
 */
class ImportEngine(private val context: Context) {
    val settings = ImportSettings(context)
    val outbox = Outbox(context)
    val alerts = ImportAlerts(context)
    private val sending = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    private var client = IngestClient(BuildConfig.SERVER_URL.toHttpUrl(), http)

    private val _changes = MutableStateFlow(0)

    /** Goes up whenever something a screen shows may have changed. */
    val changes: StateFlow<Int> = _changes

    /** Set by the listener; false in a fresh process until Android binds it again. */
    @Volatile
    var listenerConnected = false
        private set

    fun start() {
        alerts.createChannel()
        ImportJobs.schedulePeriodicCheck(context)
    }

    // --- Catching -----------------------------------------------------------

    fun isWatched(packageName: String) = packageName in settings.watchedPackages

    fun capture(caught: Caught) {
        scope.launch { if (store(caught)) flushOrSchedule() }
    }

    /** What is still on screen after the listener was away, e.g. after a restart. */
    fun captureMissed(found: List<Caught>) {
        scope.launch {
            val oldest = maxOf(settings.importSince, System.currentTimeMillis() - MISSED_WINDOW_MS)
            found.filter { it.notification.postedAt >= oldest }
                .sortedBy { it.notification.postedAt }
                .forEach { store(it) }
            outbox.prune(System.currentTimeMillis() - KEEP_HISTORY_MS)
            if (outbox.pendingCount() > 0) flushOrSchedule()
        }
    }

    /** False when it was already here. */
    private fun store(caught: Caught): Boolean {
        val notification = caught.notification
        val fingerprint =
            NotificationIdentity.fingerprint(caught.packageName, notification.title, notification.text)
        val postingKey =
            NotificationIdentity.postingKey(caught.systemKey, notification.postedAt, fingerprint)
        return outbox.add(postingKey, fingerprint, notification).also { if (it) changed() }
    }

    fun onListenerConnection(connected: Boolean) {
        listenerConnected = connected
        changed()
    }

    // --- Sending ------------------------------------------------------------

    private suspend fun flushOrSchedule() {
        // Scheduled first: if Android kills the process mid-request, the job
        // still knows there is something to send.
        ImportJobs.scheduleSend(context)
        flush()
    }

    suspend fun flush(): FlushResult = withContext(Dispatchers.IO) {
        sending.withLock { sendAllPending() }
    }

    private fun sendAllPending(): FlushResult {
        while (true) {
            val next = outbox.nextPending() ?: return FlushResult.DONE
            val token = settings.token
            if (token == null || settings.tokenRejected) return FlushResult.NEEDS_TOKEN

            when (val result = client.send(token, next.notification)) {
                SendResult.Sent -> outbox.finish(next.id, OutboxState.SENT)
                is SendResult.Refused ->
                    outbox.finish(next.id, OutboxState.REFUSED, "Finansia respondió ${result.code}")
                SendResult.BadToken -> {
                    outbox.noteError(next.id, "Token inválido")
                    settings.tokenRejected = true
                    alerts.tokenRejected()
                    changed()
                    return FlushResult.NEEDS_TOKEN
                }
                is SendResult.TryLater -> {
                    outbox.noteError(next.id, result.reason)
                    changed()
                    return FlushResult.RETRY
                }
            }
            changed()
        }
    }

    fun sendNow() {
        scope.launch { if (outbox.pendingCount() > 0) flushOrSchedule() }
    }

    // --- Setup --------------------------------------------------------------

    /** Saves the token only if Finansia accepts it. */
    suspend fun connect(token: String): TokenCheck {
        val check = withContext(Dispatchers.IO) { client.check(token) }
        if (check == TokenCheck.VALID) {
            settings.saveToken(token)
            alerts.clear()
            changed()
            sendNow()
        }
        return check
    }

    fun disconnect() {
        settings.forgetToken()
        changed()
    }

    fun setWatched(packageName: String, watched: Boolean) {
        settings.setWatched(packageName, watched)
        changed()
    }

    val hasNotificationAccess: Boolean
        get() = context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(listenerComponent)

    val isBatteryUnrestricted: Boolean
        get() = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)

    val listenerComponent = ComponentName(context, BankNotificationListener::class.java)

    /** Runs after a restart, an update and every hour, in case Android let go of the listener. */
    suspend fun checkHealth() {
        val setUp = settings.tokenPrefix != null && settings.watchedPackages.isNotEmpty()
        if (setUp && !hasNotificationAccess) alerts.accessLost()
        if (hasNotificationAccess && !listenerConnected) {
            NotificationListenerService.requestRebind(listenerComponent)
        }
        if (outbox.pendingCount() > 0) flushOrSchedule()
    }

    fun changed() = _changes.update { it + 1 }

    /** Tests point this at a fake Finansia. */
    internal fun useServer(url: HttpUrl) {
        client = IngestClient(url, http)
    }

    private companion object {
        const val MISSED_WINDOW_MS = 48 * 60 * 60 * 1000L
        const val KEEP_HISTORY_MS = 30L * 24 * 60 * 60 * 1000
    }
}
