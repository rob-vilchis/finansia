package app.finansia.ui.statements

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finansia.core.api.StatementUpload
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassCard
import app.finansia.ui.GlassInput
import app.finansia.ui.GlassSelect
import app.finansia.ui.Labeled
import app.finansia.ui.Segmented
import app.finansia.ui.StatementState
import app.finansia.ui.Tokens
import app.finansia.ui.movements.ScreenList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Finansia's server doesn't take a request over 4.5 MB, and the form needs a little of that. */
private const val MAX_BYTES = 4_400_000

@Composable
fun StatementScreen(model: BookViewModel, book: Book, onBack: () -> Unit) {
    val state by model.statement.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by rememberSaveable { mutableStateOf<Uri?>(null) }
    var fileName by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var credit by rememberSaveable { mutableStateOf(false) }
    var comments by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { model.checkStatements() }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            file = uri
            fileName = nameOf(context, uri)
            error = null
        }
    }

    fun send() {
        val uri = file
        val chosen = account
        when {
            uri == null -> error = "Elige el PDF de tu estado de cuenta."
            chosen == null -> error = "Elige la cuenta."
            else -> scope.launch {
                val pdf = withContext(Dispatchers.IO) { read(context, uri) }
                error = when {
                    pdf == null -> "No pude abrir el archivo. Elígelo otra vez."
                    pdf.size > MAX_BYTES -> 
                        "El PDF pesa más de 4.4 MB y Finansia no recibe archivos tan grandes. Mándalo por Telegram al bot."
                    !pdf.startsWith("%PDF") -> "Ese archivo no es un PDF."
                    else -> null
                }
                if (pdf != null && error == null) {
                    model.upload(StatementUpload(pdf, chosen, credit, comments.trim().ifEmpty { null }))
                    file = null
                    fileName = ""
                }
            }
        }
    }

    ScreenList(model, title = "Subir estado de cuenta", onBack = onBack) {
        item(key = "intro") {
            Text(
                "Finansia lee el PDF de tu banco y agrega sus movimientos. Los que ya llegaron por notificación no se repiten; los que capturaste a mano sí pueden repetirse.",
                color = Tokens.InkMuted,
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
        }
        if (state !is StatementState.Idle) item(key = "state") { Progress(state) }
        if (!state.isBusy) {
            item(key = "form") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Labeled("Archivo") {
                        GlassButton(
                            fileName.ifEmpty { "Elegir PDF" },
                            { pick.launch(arrayOf("application/pdf")) },
                            Modifier.fillMaxWidth(),
                            ButtonKind.SECONDARY,
                        )
                    }
                    Labeled("Cuenta") {
                        GlassSelect(
                            "Elige una cuenta",
                            book.accounts.map { it.id to it.name.trim() },
                            account,
                            { account = it },
                            Modifier.fillMaxWidth(),
                        )
                    }
                    Labeled("Tipo") {
                        Segmented(listOf(false to "Débito", true to "Crédito"), credit, { credit = it })
                    }
                    Labeled("Instrucciones (opcional)") {
                        GlassInput(
                            comments,
                            { comments = it },
                            "Ej. Ignora las comisiones",
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        )
                    }
                    error?.let { Text(it, color = Tokens.Expense, fontSize = 14.sp) }
                    GlassButton("Subir", ::send, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Progress(state: StatementState) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.isBusy) {
                CircularProgressIndicator(Modifier.padding(end = 14.dp).size(22.dp), Tokens.Accent, strokeWidth = 2.dp)
            }
            Text(
                when (state) {
                    is StatementState.Sending -> "Enviando el PDF…"
                    is StatementState.Reading -> "Leyendo tus movimientos. Tarda unos minutos y puedes salir de esta pantalla."
                    is StatementState.Failed -> state.message
                    is StatementState.Done -> when (state.added) {
                        0 -> "Terminó sin movimientos nuevos. O ya los tenías, o Finansia no pudo leer ese PDF."
                        1 -> "Listo: 1 movimiento nuevo."
                        else -> "Listo: ${state.added} movimientos nuevos."
                    }
                    is StatementState.Idle -> ""
                },
                color = if (state is StatementState.Failed) Tokens.Expense else Tokens.Ink,
                fontSize = 15.sp,
            )
        }
    }
}

private fun nameOf(context: Context, uri: Uri): String {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
    return name ?: "PDF elegido"
}

/** Stops just past the limit, so a huge file never fills the memory. */
private fun read(context: Context, uri: Uri): ByteArray? = try {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val pdf = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (pdf.size() <= MAX_BYTES) {
            val count = input.read(buffer)
            if (count < 0) break
            pdf.write(buffer, 0, count)
        }
        pdf.toByteArray()
    }
} catch (e: IOException) {
    null
} catch (e: SecurityException) {
    // The permission to a picked file ends when the app is closed.
    null
}

private fun ByteArray.startsWith(text: String) =
    size >= text.length && text.indices.all { this[it] == text[it].code.toByte() }
