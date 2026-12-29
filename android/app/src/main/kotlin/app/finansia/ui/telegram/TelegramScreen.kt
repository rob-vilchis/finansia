package app.finansia.ui.telegram

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.api.TelegramCode
import app.finansia.core.api.TelegramStatus
import app.finansia.data.Answer
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.FormDialog
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassCard
import app.finansia.ui.RowLine
import app.finansia.ui.SectionHeading
import app.finansia.ui.StatusText
import app.finansia.ui.Tokens
import app.finansia.ui.longDate
import app.finansia.ui.movements.ScreenList
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EXAMPLES = listOf(
    "«Gasté 180 en el súper con la tarjeta»",
    "«Uber 95 y café 60»",
    "Foto del ticket o captura de tu app del banco",
    "El PDF de tu estado de cuenta",
    "«¿Cuánto llevo en restaurantes este mes?»",
)

@Composable
fun TelegramScreen(model: BookViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<Answer<TelegramStatus>?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var code by remember { mutableStateOf<TelegramCode?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var unlinking by remember { mutableStateOf(false) }

    LaunchedEffect(version) { status = model.get { telegram() } }

    // The bot links the chat on its side, so ask until it has.
    LaunchedEffect(code) {
        val pending = code ?: return@LaunchedEffect
        while (Instant.now() < pending.expiresAt) {
            delay(3_000)
            val now = model.get { telegram() }
            if (now is Answer.Ready && now.value.linked) {
                status = now
                code = null
                return@LaunchedEffect
            }
        }
        code = null
        error = "El código venció. Genera otro."
    }

    fun connect() {
        busy = true
        error = null
        scope.launch {
            when (val answer = model.get { telegramCode() }) {
                is Answer.Ready -> code = answer.value
                is Answer.Failed -> error = answer.message
            }
            busy = false
        }
    }

    ScreenList(model, title = "Telegram", onBack = onBack, onRefresh = {
        model.refresh()
        version++
    }) {
        item(key = "status") {
            val pending = code
            when (val now = status) {
                null -> CircularProgressIndicator(Modifier.padding(top = 24.dp), Tokens.Accent)
                is Answer.Failed -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(now.message, color = Tokens.InkMuted, fontSize = 15.sp)
                    GlassButton("Reintentar", { version++ })
                }
                is Answer.Ready -> GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when {
                            now.value.linked -> {
                                StatusText("Conectado", Tokens.Income)
                                Text(
                                    listOfNotNull(
                                        now.value.telegramUsername?.let { "@$it" },
                                        now.value.linkedAt?.let {
                                            "desde el ${longDate(it.atZone(ZoneId.systemDefault()).toLocalDate())}"
                                        },
                                    ).joinToString(" "),
                                    color = Tokens.InkMuted,
                                    fontSize = 15.sp,
                                )
                                GlassButton(
                                    "Desconectar",
                                    { unlinking = true },
                                    Modifier.fillMaxWidth(),
                                    ButtonKind.DANGER,
                                )
                            }
                            pending != null -> Pending(pending, onCancel = { code = null })
                            else -> {
                                Text(
                                    "Registra gastos mandándole un mensaje al bot, sin abrir la app.",
                                    color = Tokens.InkMuted,
                                    fontSize = 15.sp,
                                )
                                GlassButton(
                                    if (busy) "Generando…" else "Conectar Telegram",
                                    ::connect,
                                    Modifier.fillMaxWidth(),
                                    enabled = !busy,
                                )
                            }
                        }
                        error?.let { Text(it, color = Tokens.Expense, fontSize = 14.sp) }
                    }
                }
            }
        }
        item(key = "examples-title") { SectionHeading("Qué le puedes mandar", Modifier.padding(top = 10.dp)) }
        item(key = "examples") {
            Column {
                EXAMPLES.forEachIndexed { index, example ->
                    if (index > 0) RowLine()
                    Text(example, Modifier.padding(vertical = 12.dp), color = Tokens.InkMuted)
                }
            }
        }
    }

    if (unlinking) {
        FormDialog(
            title = "¿Desconectar Telegram?",
            confirm = "Desconectar",
            onClose = { unlinking = false },
            submit = {
                when (val answer = model.get { unlinkTelegram() }) {
                    is Answer.Ready -> {
                        version++
                        null
                    }
                    is Answer.Failed -> answer.message
                }
            },
            destructive = true,
        ) {
            Text(
                "El bot deja de registrar lo que le mandes y olvida la conversación. Tus movimientos se quedan, y puedes conectarlo otra vez.",
                color = Tokens.InkMuted,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun Pending(code: TelegramCode, onCancel: () -> Unit) {
    val context = LocalContext.current
    StatusText("Esperando la conexión", Tokens.Warn)
    Text(
        "1. Abre el chat con @${code.botUsername} y toca «Iniciar».",
        color = Tokens.Ink,
        fontSize = 15.sp,
    )
    GlassButton("Abrir Telegram", { openLink(context, code.url) }, Modifier.fillMaxWidth())
    Text("2. Si el bot no te confirma, mándale este código:", color = Tokens.Ink, fontSize = 15.sp)
    Text(
        code.displayCode,
        color = Tokens.Ink,
        fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 2.sp,
    )
    GlassButton("Copiar código", { copy(context, code.code) }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
    Text("El código dura 15 minutos.", color = Tokens.InkSubtle, fontSize = 14.sp)
    GlassButton("Cancelar", onCancel, Modifier.fillMaxWidth(), ButtonKind.GHOST)
}

private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        // No browser and no Telegram: the code still works by hand.
    }
}

/** Android itself shows that it was copied. */
private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Código", text))
}
