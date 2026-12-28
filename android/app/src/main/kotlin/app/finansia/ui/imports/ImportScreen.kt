package app.finansia.ui.imports

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finansia.R
import app.finansia.core.api.ImportEvent
import app.finansia.imports.OutboxEntry
import app.finansia.imports.OutboxState
import app.finansia.ui.ButtonKind
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassCard
import app.finansia.ui.GlassInput
import app.finansia.ui.IconAction
import app.finansia.ui.Pill
import app.finansia.ui.SectionHeading
import app.finansia.ui.Tokens
import app.finansia.ui.money
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ImportScreen(onBack: () -> Unit, model: ImportViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        model.onResume()
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize().background(Tokens.App)) {
        if (picking) {
            BackHandler { picking = false }
            AppPicker(model, state.watched, onDone = { picking = false })
        } else if (state.loaded) {
            Setup(model, state, onPickApps = { picking = true }, onBack)
        }
    }
}

@Composable
private fun Setup(model: ImportViewModel, state: ImportState, onPickApps: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 20.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            IconAction(R.drawable.lucide_arrow_left, "Volver", onBack, Modifier.offset(x = (-13).dp))
            Text(
                "Importar notificaciones",
                color = Tokens.Ink,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Finansia registra tus compras con los avisos de tus apps de banco.",
                color = Tokens.InkMuted,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(8.dp))
        }
        item { StatusCard(model, state) }
        item { TokenStep(model, state) }
        item {
            Step(
                number = 2,
                done = state.hasAccess,
                hasActions = !state.hasAccess,
                title = "Acceso a notificaciones",
                detail = when {
                    !state.hasAccess -> "Android te pide activarlo a mano para Finansia."
                    state.listening -> "Finansia está escuchando."
                    else -> "Dado. Android está conectando a Finansia."
                },
            ) {
                GlassButton("Dar acceso", { openListenerSettings(context, model) }, Modifier.fillMaxWidth())
                Text(
                    "Si sale «Ajuste restringido», abre la info de la app, toca ⋮ arriba a la derecha y elige «Permitir ajustes restringidos». Luego vuelve aquí.",
                    color = Tokens.InkSubtle,
                    fontSize = 13.sp,
                )
                GlassButton(
                    "Abrir info de la app",
                    { openAppInfo(context) },
                    Modifier.fillMaxWidth(),
                    ButtonKind.SECONDARY,
                )
            }
        }
        item {
            Step(
                number = 3,
                done = state.watched.isNotEmpty(),
                title = "Apps de banco",
                detail = when (state.watched.size) {
                    0 -> "Elige cuáles lee Finansia. Las demás se ignoran."
                    1 -> "1 app elegida. Las demás se ignoran."
                    else -> "${state.watched.size} apps elegidas. Las demás se ignoran."
                },
            ) {
                GlassButton(
                    if (state.watched.isEmpty()) "Elegir apps" else "Cambiar apps",
                    onPickApps,
                    Modifier.fillMaxWidth(),
                    if (state.watched.isEmpty()) ButtonKind.PRIMARY else ButtonKind.SECONDARY,
                )
            }
        }
        item {
            Step(
                number = 4,
                done = state.batteryFree,
                hasActions = !state.batteryFree,
                title = "Batería sin restricciones",
                detail = if (state.batteryFree) {
                    "Android no va a detener la importación."
                } else {
                    "Evita que Android cierre Finansia en segundo plano."
                },
            ) {
                GlassButton("Quitar restricción", { askBattery(context) }, Modifier.fillMaxWidth())
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            SectionHeading("Actividad")
        }
        if (state.activity.isEmpty()) {
            item {
                Text(
                    "Todavía no llega ninguna notificación.",
                    color = Tokens.InkSubtle,
                    fontSize = 14.sp,
                )
            }
        } else {
            items(state.activity, key = { it.id }) { ActivityRow(it) }
        }
        val log = state.log
        if (!log.isNullOrEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                SectionHeading("Qué hizo Finansia con ellas")
            }
            items(log, key = { "log-${it.id}" }) { LogRow(it) }
        }
    }
}

@Composable
private fun StatusCard(model: ImportViewModel, state: ImportState) {
    val context = LocalContext.current
    var testNote by remember { mutableStateOf<String?>(null) }
    fun sendTest() {
        testNote = "Prueba enviada. En unos segundos aparece abajo, en Actividad."
        model.sendTest()
    }
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            sendTest()
        } else {
            testNote = "Para probar, permite que Finansia muestre notificaciones en la info de la app."
        }
    }
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                state.tokenRejected -> {
                    Pill("Detenida", Tokens.Expense)
                    Text(
                        "Finansia rechazó el token. Pega uno nuevo y se envía lo que está en espera.",
                        color = Tokens.InkMuted,
                        fontSize = 14.sp,
                    )
                }
                !state.ready -> {
                    Pill("Sin configurar", Tokens.Warn)
                    Text(
                        if (state.stepsLeft == 1) "Falta 1 paso." else "Faltan ${state.stepsLeft} pasos.",
                        color = Tokens.InkMuted,
                        fontSize = 14.sp,
                    )
                }
                else -> {
                    Pill("Activa", Tokens.Income)
                    Text(
                        if (state.batteryFree) {
                            "Haz una prueba. No registra ningún movimiento."
                        } else {
                            "Ya funciona, pero quita la restricción de batería para que no se detenga."
                        },
                        color = Tokens.InkMuted,
                        fontSize = 14.sp,
                    )
                    GlassButton(
                        "Enviar prueba",
                        {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                sendTest()
                            }
                        },
                        Modifier.fillMaxWidth(),
                        ButtonKind.SECONDARY,
                    )
                    testNote?.let { Text(it, color = Tokens.InkMuted, fontSize = 13.sp) }
                }
            }
            if (state.pending > 0) {
                Text(
                    if (state.pending == 1) "1 notificación en espera." else "${state.pending} notificaciones en espera.",
                    color = Tokens.Warn,
                    fontSize = 14.sp,
                )
                if (state.tokenOk) {
                    GlassButton("Enviar ahora", model::sendNow, Modifier.fillMaxWidth(), ButtonKind.GHOST)
                }
            }
        }
    }
}

@Composable
private fun TokenStep(model: ImportViewModel, state: ImportState) {
    var draft by remember { mutableStateOf("") }
    var changing by rememberSaveable { mutableStateOf(false) }

    // Back to the summary once a new token is in; an error keeps the field open.
    LaunchedEffect(state.checkingToken) {
        if (!state.checkingToken && state.tokenError == null) {
            changing = false
            draft = ""
        }
    }

    Step(
        number = 1,
        done = state.tokenOk,
        title = "Token de Finansia",
        detail = when {
            state.tokenRejected -> "${state.tokenPrefix}… ya no funciona."
            state.tokenOk -> "${state.tokenPrefix}… conectado."
            state.signedIn -> "Conecta la importación con tu cuenta."
            else -> "Copia el que usa MacroDroid en su encabezado Authorization, o genera otro en la web, en Notificaciones."
        },
    ) {
        if (state.tokenOk && !changing) {
            GlassButton("Cambiar token", { changing = true }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
        } else {
            if (state.signedIn) {
                GlassButton(
                    if (state.checkingToken) "Conectando…" else "Conectar con mi cuenta",
                    model::createToken,
                    Modifier.fillMaxWidth(),
                    enabled = !state.checkingToken,
                )
                Text(
                    "Crea un token nuevo, y el anterior deja de funcionar. Si prefieres, pega aquí el que ya tienes:",
                    color = Tokens.InkSubtle,
                    fontSize = 13.sp,
                )
            }
            GlassInput(
                value = draft,
                onValueChange = { draft = it },
                placeholder = "fin_…",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            )
            state.tokenError?.let { Text(it, color = Tokens.Expense, fontSize = 13.sp) }
            GlassButton(
                if (state.checkingToken) "Revisando…" else "Guardar token",
                { model.saveToken(draft) },
                Modifier.fillMaxWidth(),
                kind = if (state.signedIn) ButtonKind.SECONDARY else ButtonKind.PRIMARY,
                enabled = draft.isNotBlank() && !state.checkingToken,
            )
        }
    }
}

@Composable
private fun Step(
    number: Int,
    done: Boolean,
    title: String,
    detail: String,
    hasActions: Boolean = true,
    actions: @Composable () -> Unit,
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val color = if (done) Tokens.Income else Tokens.AccentText
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (done) "✓" else "$number", color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, color = Tokens.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(detail, color = Tokens.InkMuted, fontSize = 14.sp)
            }
        }
        if (hasActions) {
            Column(
                Modifier.padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { actions() }
        }
    }
}

@Composable
private fun ActivityRow(entry: OutboxEntry) {
    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.app,
                    color = Tokens.Ink,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        formatTime(entry.postedAt),
                        entry.lastError.takeIf { entry.state != OutboxState.SENT },
                    ).joinToString(" · "),
                    color = Tokens.InkSubtle,
                    fontSize = 13.sp,
                )
            }
            when (entry.state) {
                OutboxState.SENT -> Pill("Enviada", Tokens.Income)
                OutboxState.PENDING -> Pill("En espera", Tokens.Warn)
                OutboxState.REFUSED -> Pill("Rechazada", Tokens.Expense)
            }
        }
    }
}

@Composable
private fun LogRow(event: ImportEvent) {
    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                val amount = event.amount?.let { money(it.abs()) }
                Text(
                    listOfNotNull(event.description ?: event.app ?: "Notificación", amount).joinToString(" · "),
                    color = Tokens.Ink,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(formatTime(event.receivedAt.toEpochMilli()), event.reason).joinToString(" · "),
                    color = Tokens.InkSubtle,
                    fontSize = 13.sp,
                )
            }
            when (event.status) {
                "created" -> Pill("Registrada", Tokens.Income)
                "duplicate" -> Pill("Repetida", Tokens.InkMuted)
                "processing" -> Pill("Leyendo", Tokens.AccentText)
                "error" -> Pill("Error", Tokens.Expense)
                else -> Pill("Ignorada", Tokens.InkMuted)
            }
        }
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("es-MX"))

private fun formatTime(epochMs: Long): String =
    timeFormat.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

private fun openListenerSettings(context: Context, model: ImportViewModel) {
    val direct = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
        model.listenerComponent.flattenToString(),
    )
    try {
        context.startActivity(direct)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
}

private fun openAppInfo(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )
}

@SuppressLint("BatteryLife") // Installed by hand, and listening in the background is its whole job.
private fun askBattery(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )
}
