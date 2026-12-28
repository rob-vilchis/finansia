package app.finansia.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.api.Goal
import app.finansia.core.api.GoalDraft
import app.finansia.core.ledger.Ledger
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.DayField
import app.finansia.ui.FormDialog
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassInput
import app.finansia.ui.Labeled
import app.finansia.ui.Meter
import app.finansia.ui.MoneyInput
import app.finansia.ui.RowLine
import app.finansia.ui.Tokens
import app.finansia.ui.longDate
import app.finansia.ui.money
import app.finansia.ui.movements.EmptyNote
import app.finansia.ui.movements.ScreenList
import app.finansia.ui.percent
import app.finansia.ui.typedMoney
import java.time.LocalDate

private sealed interface Open {
    data object New : Open
    data class Edit(val goal: Goal) : Open
    data class Delete(val goal: Goal) : Open
}

@Composable
fun GoalsScreen(model: BookViewModel, book: Book, onBack: () -> Unit) {
    var open by remember { mutableStateOf<Open?>(null) }

    ScreenList(model, title = "Metas", onAdd = { open = Open.New }, addLabel = "Agregar meta", onBack = onBack) {
        if (book.goals.isEmpty()) {
            item { EmptyNote("Aún no tienes metas", "Agrega una con el botón +.") }
        }
        book.goals.forEach { goal ->
            item(key = goal.id) {
                Column(Modifier.padding(top = 8.dp)) {
                    GoalProgress(goal)
                    Row(
                        Modifier.padding(top = 14.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassButton("Editar", { open = Open.Edit(goal) }, Modifier.weight(1f), ButtonKind.SECONDARY)
                        GlassButton("Eliminar", { open = Open.Delete(goal) }, Modifier.weight(1f), ButtonKind.DANGER)
                    }
                    RowLine()
                }
            }
        }
    }

    when (val now = open) {
        null -> Unit
        is Open.New -> GoalForm(model, book, null) { open = null }
        is Open.Edit -> GoalForm(model, book, now.goal) { open = null }
        is Open.Delete -> FormDialog(
            title = "¿Eliminar esta meta?",
            confirm = "Eliminar",
            onClose = { open = null },
            submit = { model.change { deleteGoal(now.goal.id) } },
            destructive = true,
        ) {
            Text(
                "Se elimina «${now.goal.name.trim()}» y no se puede deshacer. Su cuenta y sus movimientos se quedan.",
                color = Tokens.InkMuted,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun GoalForm(model: BookViewModel, book: Book, goal: Goal?, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(goal?.name.orEmpty()) }
    var target by rememberSaveable { mutableStateOf(goal?.targetAmount?.toPlainString().orEmpty()) }
    var due by rememberSaveable { mutableStateOf(goal?.due) }

    FormDialog(
        title = if (goal == null) "Nueva meta" else "Editar meta",
        confirm = "Guardar",
        onClose = onClose,
        submit = {
            val amount = typedMoney(target)
            when {
                name.isBlank() -> "Escribe un nombre."
                amount == null -> "Escribe un monto mayor que cero."
                // A new goal opens an account with its name, and the server refuses a repeated one.
                goal == null && book.accounts.any { Ledger.sameName(it.name, name) } ->
                    "Ya tienes una cuenta con ese nombre. Usa otro para la meta."
                else -> {
                    val draft = GoalDraft(name.trim(), amount, due)
                    model.change { if (goal == null) createGoal(draft) else updateGoal(goal, draft) }
                }
            }
        },
    ) {
        Labeled("Nombre") {
            GlassInput(
                name,
                { name = it },
                "Ej. Viaje a Oaxaca",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        Labeled("¿Cuánto quieres juntar?") { MoneyInput(target, { target = it }) }
        Labeled("Fecha (opcional)") {
            val day = due
            if (day == null) {
                GlassButton(
                    "Poner fecha",
                    { due = LocalDate.now().plusMonths(6) },
                    Modifier.fillMaxWidth(),
                    ButtonKind.SECONDARY,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayField(day, Modifier.weight(1f)) { due = it }
                    GlassButton("Quitar", { due = null }, kind = ButtonKind.GHOST)
                }
            }
        }
        if (goal == null) {
            Text(
                "Finansia abre una cuenta con este nombre. Lo que transfieras a ella cuenta para la meta.",
                color = Tokens.InkSubtle,
                fontSize = 14.sp,
            )
        }
    }
}

@Composable
fun GoalProgress(goal: Goal, modifier: Modifier = Modifier) {
    val share = if (goal.targetAmount.signum() > 0) {
        (goal.currentAmount.toFloat() / goal.targetAmount.toFloat()).coerceAtLeast(0f)
    } else {
        0f
    }
    Column(modifier) {
        Row {
            Text(
                goal.name.trim(),
                Modifier.weight(1f).padding(end = 12.dp),
                color = Tokens.Ink,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(percent(share), color = Tokens.InkMuted, fontSize = 15.sp)
        }
        Spacer(Modifier.height(6.dp))
        Meter(share, Tokens.Accent)
        Spacer(Modifier.height(4.dp))
        Text(
            "${money(goal.currentAmount)} de ${money(goal.targetAmount)}" +
                (goal.due?.let { ", para el ${longDate(it)}" } ?: ""),
            color = Tokens.InkSubtle,
            fontSize = 14.sp,
        )
    }
}

/** The API sends a plain day, but an old row could hold anything. */
private val Goal.due: LocalDate?
    get() = targetDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
