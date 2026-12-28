package app.finansia.ui.more

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finansia.R
import app.finansia.data.SessionState
import app.finansia.ui.BookViewModel
import app.finansia.ui.GlassCard
import app.finansia.ui.Tokens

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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Más", color = Tokens.Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        if (hasBook) {
            GlassCard(padding = PaddingValues(vertical = 6.dp)) {
                Entry(R.drawable.lucide_sparkles, "Asistente", "Pregunta o pide registrar algo", onAssistant)
                Entry(R.drawable.lucide_chart_pie, "Análisis", "Gastos por categoría entre dos fechas", onAnalysis)
                Entry(R.drawable.lucide_wallet, "Cuentas", "Saldos y nombres", onAccounts)
                Entry(R.drawable.lucide_target, "Metas", "Lo que estás juntando", onGoals)
                Entry(R.drawable.lucide_repeat, "Recurrentes", "Pagos e ingresos que se registran solos", onRecurring)
                Entry(R.drawable.lucide_file_up, "Subir estado de cuenta", "Agrega movimientos desde un PDF", onStatement)
            }
        }
        GlassCard(padding = PaddingValues(vertical = 6.dp)) {
            Entry(R.drawable.lucide_bell_ring, "Notificaciones", "Importación desde tus apps de banco", onImport)
            if (hasBook) Entry(R.drawable.lucide_send, "Telegram", "Registra gastos con un mensaje", onTelegram)
        }
        val signedIn = session as? SessionState.SignedIn
        if (signedIn != null) {
            GlassCard(padding = PaddingValues(vertical = 6.dp)) {
                Entry(R.drawable.lucide_log_out, "Cerrar sesión", signedIn.email, onSignOut)
            }
        }
    }
}

@Composable
private fun Entry(@DrawableRes icon: Int, title: String, detail: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Tokens.AccentText)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, color = Tokens.Ink, fontSize = 16.sp)
            detail?.let { Text(it, color = Tokens.InkSubtle, fontSize = 13.sp) }
        }
        Icon(painterResource(R.drawable.lucide_chevron_right), null, Modifier.size(18.dp), tint = Tokens.InkFaint)
    }
}
