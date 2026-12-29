package app.finansia.imports

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.finansia.FinansiaApp
import app.finansia.core.imports.BankNotification
import app.finansia.core.imports.MoneyText
import app.finansia.core.imports.NotificationText

/**
 * Android hands every notification to this service once the user grants
 * notification access. Anything not from a chosen app is dropped here, before
 * its text is even read.
 */
class BankNotificationListener : NotificationListenerService() {
    private val engine get() = (application as FinansiaApp).imports

    override fun onListenerConnected() {
        engine.onListenerConnection(true)
        val showing = try {
            activeNotifications.orEmpty().toList()
        } catch (e: RuntimeException) {
            // Android can drop the binding between the callback and this call.
            emptyList()
        }
        engine.captureMissed(showing.mapNotNull(::read))
    }

    override fun onListenerDisconnected() {
        engine.onListenerConnection(false)
        if (engine.hasNotificationAccess) requestRebind(engine.listenerComponent)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        engine.capture(read(sbn) ?: return)
    }

    private fun read(sbn: StatusBarNotification): Caught? {
        val isTest = sbn.packageName == packageName && sbn.tag == ImportAlerts.TEST_TAG
        if (!isTest && !engine.isWatched(sbn.packageName)) return null

        val flags = sbn.notification.flags
        // Ongoing ones are status bars ("Transferencia en proceso"), and a group
        // summary repeats the notifications it groups.
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return null

        val extras = sbn.notification.extras
        val text = NotificationText.pick(
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                .orEmpty().map { it.toString() },
        ) ?: return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        if (!isTest && !MoneyText.mentions(title, text)) return null

        return Caught(
            packageName = sbn.packageName,
            systemKey = sbn.key,
            notification = BankNotification(
                app = appName(sbn.packageName),
                title = title,
                text = text,
                postedAt = sbn.postTime,
            ),
        )
    }

    private fun appName(name: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        name
    }
}
