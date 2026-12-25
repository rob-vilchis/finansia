package app.finansia.imports

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.finansia.MainActivity
import app.finansia.R
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** The few times the import has to interrupt: it stopped, and only the user can fix it. */
class ImportAlerts(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun createChannel() {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Importación de movimientos", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Avisa si Finansia deja de recibir tus notificaciones de banco." },
        )
    }

    fun tokenRejected() = show(
        "Finansia dejó de importar",
        "El token ya no es válido. Genera otro y pégalo en la app. Tus movimientos quedan guardados mientras tanto.",
    )

    fun accessLost() = show(
        "Finansia dejó de importar",
        "Android le quitó el acceso a notificaciones. Ábrela para volver a darlo.",
    )

    /** Goes through the same path as a bank's; it has no amount, so nothing is recorded. */
    fun postTest() {
        if (!allowed) return
        manager.notify(
            TEST_TAG,
            ID_TEST,
            builder()
                .setContentTitle("Prueba de Finansia")
                // The time keeps two tests in a row from counting as a repeat.
                .setContentText("Prueba de las ${LocalTime.now().truncatedTo(ChronoUnit.SECONDS)}, sin movimiento.")
                .setTimeoutAfter(15_000)
                .build(),
        )
    }

    fun clear() = manager.cancel(ID_ALERT)

    private fun show(title: String, text: String) {
        if (!allowed) return
        manager.notify(
            ID_ALERT,
            builder()
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .build(),
        )
    }

    private fun builder() = Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(0xFF00D4F1.toInt())
        .setAutoCancel(true)
        .setContentIntent(
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )

    val allowed: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val TEST_TAG = "finansia-import-test"
        private const val CHANNEL = "imports"
        private const val ID_ALERT = 1
        private const val ID_TEST = 2
    }
}
