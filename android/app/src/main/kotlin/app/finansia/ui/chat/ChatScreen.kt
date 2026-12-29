package app.finansia.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finansia.R
import app.finansia.core.api.ChatMessage
import app.finansia.ui.BaseText
import app.finansia.ui.ButtonKind
import app.finansia.ui.GlassButton
import app.finansia.ui.IconAction
import app.finansia.ui.Tokens

private val SUGGESTIONS = listOf(
    "¿Cuánto gasté este mes?",
    "Agrega un gasto de $250 en comida",
    "Muéstrame mis últimas transferencias",
    "Resumen de mis finanzas",
)

/** The same assistant as the website's chat: it can also add, change and delete. */
@Composable
fun ChatScreen(onBack: () -> Unit, model: ChatViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    var draft by rememberSaveable { mutableStateOf("") }

    // Reversed, the list stays at the end while the answer grows; a new question goes back there.
    LaunchedEffect(state.messages.size) { list.scrollToItem(0) }

    fun send(text: String) {
        model.ask(text)
        draft = ""
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.padding(start = 7.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(R.drawable.lucide_arrow_left, "Volver", onBack)
            Text(
                "Asistente",
                Modifier.weight(1f),
                color = Tokens.Ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            if (state.messages.isNotEmpty()) GlassButton("Empezar de nuevo", model::clear, kind = ButtonKind.GHOST)
        }
        if (state.messages.isEmpty()) {
            Column(
                Modifier.weight(1f).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                Text("Pregúntame sobre tus finanzas, o pídeme registrar algo.", color = Tokens.InkMuted, fontSize = 17.sp)
                SUGGESTIONS.forEach {
                    GlassButton(it, { send(it) }, Modifier.fillMaxWidth(), ButtonKind.SECONDARY)
                }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = list,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.error?.let { item(key = "error") { Text(it, color = Tokens.Expense, fontSize = 14.sp) } }
                if (state.answering) {
                    item(key = "answering") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), Tokens.Accent, strokeWidth = 2.dp)
                            Text("Pensando…", Modifier.padding(start = 10.dp), color = Tokens.InkSubtle, fontSize = 14.sp)
                        }
                    }
                }
                items(state.messages.asReversed().filter { it.text.isNotEmpty() }, key = { it.id }) { Bubble(it) }
            }
        }
        InputBar(draft, { draft = it }, canSend = draft.isNotBlank() && !state.answering) { send(draft) }
    }
}

@Composable
private fun Bubble(message: ChatMessage) {
    // Only the question sits in a bubble; the answer is text on the page.
    if (!message.isFromUser) {
        MarkdownText(message.text, Modifier.fillMaxWidth().padding(vertical = 6.dp))
        return
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            message.text,
            Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Tokens.SurfaceStrong)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            color = Tokens.Ink,
        )
    }
}

@Composable
private fun InputBar(text: String, onChange: (String) -> Unit, canSend: Boolean, onSend: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Tokens.Surface)
            .border(1.dp, Tokens.Edge, shape),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            text,
            onChange,
            Modifier.weight(1f).padding(start = 16.dp, top = 14.dp, bottom = 14.dp),
            textStyle = BaseText.copy(color = Tokens.Ink),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 5,
            cursorBrush = SolidColor(Tokens.Accent),
            decorationBox = { field ->
                if (text.isEmpty()) Text("Escribe tu pregunta", color = Tokens.InkFaint)
                field()
            },
        )
        IconAction(R.drawable.lucide_arrow_up, "Enviar", onSend, enabled = canSend, tint = Tokens.Accent)
    }
}
