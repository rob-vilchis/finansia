package app.finansia.ui.more

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finansia.R
import app.finansia.data.SessionState
import app.finansia.ui.BookViewModel
import app.finansia.ui.EntryRow
import app.finansia.ui.RowLine
import app.finansia.ui.SectionHeading
import app.finansia.ui.movements.ScreenTitle

/** Everything that isn't a tab. The import is here even signed out: it has its own token. */
@Composable
fun MoreScreen(
    model: BookViewModel,
    hasBook: Boolean,
    onSignOut: () -> Unit,
    onAssistant: () -> Unit,
    onAnalysis: () -> Unit,
    onAccounts: () -> Unit,
    onGoals: () -> Unit,
    onRecurring: () -> Unit,
    onStatement: () -> Unit,
    onTelegram: () -> Unit,
    onImport: () -> Unit,
) {
    val session by model.sessionState.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        ScreenTitle("Más", Modifier.padding(bottom = 8.dp))
        if (hasBook) {
            EntryRow(
                R.drawable.lucide_message_circle,
                "Asistente",
                onAssistant,
                detail = "Pregunta o pide registrar algo",
            )
            RowLine()
            EntryRow(
                R.drawable.lucide_chart_column,
                "Análisis",
                onAnalysis,
                detail = "Gastos por categoría entre dos fechas",
            )
            RowLine()
            EntryRow(R.drawable.lucide_wallet, "Cuentas", onAccounts, detail = "Saldos y nombres")
            RowLine()
            EntryRow(R.drawable.lucide_target, "Metas", onGoals, detail = "Lo que estás juntando")
            RowLine()
            EntryRow(
                R.drawable.lucide_repeat,
                "Recurrentes",
                onRecurring,
                detail = "Pagos e ingresos que se registran solos",
            )
            RowLine()
            EntryRow(
                R.drawable.lucide_file_up,
                "Subir estado de cuenta",
                onStatement,
                detail = "Agrega movimientos desde un PDF",
            )
        }
        SectionHeading("Conexiones", Modifier.padding(top = 24.dp, bottom = 4.dp))
        EntryRow(
            R.drawable.lucide_bell_ring,
            "Notificaciones",
            onImport,
            detail = "Importación desde tus apps de banco",
        )
        if (hasBook) {
            RowLine()
            EntryRow(R.drawable.lucide_send, "Telegram", onTelegram, detail = "Registra gastos con un mensaje")
        }
        val signedIn = session as? SessionState.SignedIn
        if (signedIn != null) {
            SectionHeading("Tu cuenta", Modifier.padding(top = 24.dp, bottom = 4.dp))
            EntryRow(R.drawable.lucide_log_out, "Cerrar sesión", onSignOut, detail = signedIn.email, opens = false)
        }
    }
}
