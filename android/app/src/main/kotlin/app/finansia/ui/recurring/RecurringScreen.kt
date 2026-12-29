package app.finansia.ui.recurring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.api.Frequency
import app.finansia.core.api.MovementType
import app.finansia.core.api.Recurring
import app.finansia.core.api.RecurringDraft
import app.finansia.data.Answer
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.DayField
import app.finansia.ui.FormDialog
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassInput
import app.finansia.ui.GlassSelect
import app.finansia.ui.Labeled
import app.finansia.ui.MoneyInput
import app.finansia.ui.RowLine
import app.finansia.ui.Segmented
import app.finansia.ui.StatusText
import app.finansia.ui.Tokens
import app.finansia.ui.longDate
import app.finansia.ui.money
import app.finansia.ui.movements.EmptyNote
import app.finansia.ui.movements.ScreenList
import app.finansia.ui.typedMoney
import java.time.LocalDate
import kotlinx.coroutines.launch

private sealed interface Open {
    data object New : Open
    data class Edit(val recurring: Recurring) : Open
    data class Delete(val recurring: Recurring) : Open
}

private val Frequency.label: String
    get() = when (this) {
        Frequency.DAILY -> "Diario"
        Frequency.WEEKLY -> "Semanal"
        Frequency.BIWEEKLY -> "Quincenal"
        Frequency.MONTHLY -> "Mensual"
        Frequency.QUARTERLY -> "Trimestral"
        Frequency.SEMIANNUALLY -> "Semestral"
        Frequency.YEARLY -> "Anual"
    }

/** Movements Finansia adds by itself: rent, subscriptions, the paycheck. */
@Composable
fun RecurringScreen(model: BookViewModel, book: Book, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var answer by remember { mutableStateOf<Answer<List<Recurring>>?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Open?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(version) { answer = model.get { recurring() } }
    fun reloadIfDone(problem: String?): String? {
        if (problem == null) version++
        return problem
    }

    val list = (answer as? Answer.Ready)?.value
    ScreenList(
        model,
        title = "Recurrentes",
        onAdd = if (list == null) null else ({ open = Open.New }),
        addLabel = "Agregar recurrente",
        onBack = onBack,
        onRefresh = {
            model.refresh()
            version++
        },
    ) {
        when (val now = answer) {
            null -> item { CircularProgressIndicator(Modifier.padding(top = 24.dp), Tokens.Accent) }
            is Answer.Failed -> item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(now.message, color = Tokens.InkMuted, fontSize = 15.sp)
                    GlassButton("Reintentar", { version++ })
                }
            }
            is Answer.Ready -> if (now.value.isEmpty()) {
                item {
                    EmptyNote(
                        "Aún no hay movimientos recurrentes",
                        "Agrega tu renta, una suscripción o tu sueldo y Finansia los registra en su fecha.",
                    )
                }
            }
        }
        error?.let { item(key = "error") { Text(it, color = Tokens.Expense, fontSize = 14.sp) } }
        list?.forEach { recurring ->
            item(key = recurring.id) {
                RecurringCard(
                    recurring,
                    busy = busy == recurring.id,
                    onEdit = { open = Open.Edit(recurring) },
                    onDelete = { open = Open.Delete(recurring) },
                    onToggle = {
                        busy = recurring.id
                        scope.launch {
                            error = reloadIfDone(
                                model.change { setRecurringActive(recurring, !recurring.isActive, LocalDate.now()) },
                            )
                            busy = null
                        }
                    },
                )
            }
        }
    }

    when (val now = open) {
        null -> Unit
        is Open.New -> RecurringForm(book, null, { open = null }) { draft ->
            reloadIfDone(model.change { createRecurring(draft) })
        }
        is Open.Edit -> RecurringForm(book, now.recurring, { open = null }) { draft ->
            reloadIfDone(model.change { updateRecurring(now.recurring, draft) })
        }
        is Open.Delete -> FormDialog(
            title = "¿Eliminar este recurrente?",
            confirm = "Eliminar",
            onClose = { open = null },
            submit = { reloadIfDone(model.change { deleteRecurring(now.recurring.id) }) },
            destructive = true,
        ) {
            Text(
                "«${now.recurring.description.trim()}» deja de registrarse. Los movimientos que ya creó se quedan.",
                color = Tokens.InkMuted,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun RecurringCard(
    recurring: Recurring,
    busy: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: () -> Unit,
) {
    Column(Modifier.padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                recurring.description.trim(),
                Modifier.weight(1f).padding(end = 12.dp),
                color = Tokens.Ink,
                fontWeight = FontWeight.Medium,
            )
            Text(
                when (recurring.type) {
                    MovementType.INCOME -> "+"
                    MovementType.EXPENSE -> "−"
                    MovementType.TRANSFER -> ""
                } + money(recurring.amount.abs()),
                color = when (recurring.type) {
                    MovementType.INCOME -> Tokens.Income
                    MovementType.EXPENSE -> Tokens.Ink
                    MovementType.TRANSFER -> Tokens.InkMuted
                },
                fontWeight = FontWeight.Medium,
            )
        }
        Text(
            listOfNotNull(
                recurring.frequency.label,
                recurring.categoryName?.trim(),
                listOfNotNull(recurring.sourceAccountName, recurring.targetAccountName)
                    .joinToString(" → ") { it.trim() }
                    .ifEmpty { null },
            ).joinToString(" · "),
            Modifier.padding(top = 4.dp),
            color = Tokens.InkSubtle,
            fontSize = 14.sp,
        )
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (recurring.isActive) {
                Text("Próximo: ${longDate(recurring.nextRunDate)}", color = Tokens.InkMuted, fontSize = 14.sp)
            } else {
                StatusText("Pausado", Tokens.Warn)
            }
        }
        recurring.endDate?.let { Text("Hasta el ${longDate(it)}", color = Tokens.InkSubtle, fontSize = 14.sp) }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton("Editar", onEdit, Modifier.weight(1f), ButtonKind.SECONDARY)
            GlassButton(
                when {
                    busy -> "…"
                    recurring.isActive -> "Pausar"
                    else -> "Reanudar"
                },
                onToggle,
                Modifier.weight(1f),
                ButtonKind.SECONDARY,
                enabled = !busy,
            )
            GlassButton("Eliminar", onDelete, Modifier.weight(1f), ButtonKind.DANGER)
        }
        Spacer(Modifier.height(16.dp))
        RowLine()
    }
}

@Composable
private fun RecurringForm(
    book: Book,
    from: Recurring?,
    onClose: () -> Unit,
    save: suspend (RecurringDraft) -> String?,
) {
    var type by rememberSaveable { mutableStateOf(from?.type ?: MovementType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(from?.amount?.abs()?.toPlainString().orEmpty()) }
    var description by rememberSaveable { mutableStateOf(from?.description.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(from?.categoryName) }
    var source by rememberSaveable { mutableStateOf(from?.sourceAccountId) }
    var target by rememberSaveable { mutableStateOf(from?.targetAccountId) }
    var frequency by rememberSaveable { mutableStateOf(from?.frequency ?: Frequency.MONTHLY) }
    var start by rememberSaveable { mutableStateOf(from?.startDate ?: LocalDate.now()) }
    var end by rememberSaveable { mutableStateOf(from?.endDate) }
    val accounts = book.accounts.map { it.id to it.name.trim() }

    FormDialog(
        title = if (from == null) "Nuevo recurrente" else "Editar recurrente",
        confirm = "Guardar",
        onClose = onClose,
        submit = {
            val value = typedMoney(amount)
            val lastDay = end
            when {
                value == null -> "Escribe un monto mayor que cero."
                description.isBlank() -> "Escribe una descripción."
                type != MovementType.INCOME && source == null -> "Elige la cuenta de origen."
                type != MovementType.EXPENSE && target == null -> "Elige la cuenta de destino."
                type == MovementType.TRANSFER && source == target -> "Elige dos cuentas distintas."
                type != MovementType.TRANSFER && category == null -> "Elige una categoría."
                lastDay != null && lastDay < start -> "La fecha final es anterior a la primera."
                else -> save(
                    RecurringDraft(
                        description = description.trim(),
                        amount = value,
                        type = type,
                        frequency = frequency,
                        startDate = start,
                        endDate = lastDay,
                        categoryName = category,
                        sourceAccountId = source,
                        targetAccountId = target,
                    ),
                )
            }
        },
    ) {
        Segmented(
            listOf(
                MovementType.EXPENSE to "Gasto",
                MovementType.INCOME to "Ingreso",
                MovementType.TRANSFER to "Transf.",
            ),
            type,
            {
                // Categories belong to one type.
                if (it != type) category = null
                type = it
            },
        )
        Labeled("Monto") { MoneyInput(amount, { amount = it }) }
        Labeled("Descripción") {
            GlassInput(
                description,
                { description = it },
                "Ej. Renta",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        if (type != MovementType.TRANSFER) {
            Labeled("Categoría") {
                GlassSelect(
                    "Elige una categoría",
                    book.categories.filter { it.type == type }.map { it.name to it.name.trim() },
                    category,
                    { category = it },
                    Modifier.fillMaxWidth(),
                )
            }
        }
        if (type != MovementType.INCOME) {
            Labeled(if (type == MovementType.TRANSFER) "De la cuenta" else "Cuenta") {
                GlassSelect("Elige una cuenta", accounts, source, { source = it }, Modifier.fillMaxWidth())
            }
        }
        if (type != MovementType.EXPENSE) {
            Labeled(if (type == MovementType.TRANSFER) "A la cuenta" else "Cuenta") {
                GlassSelect("Elige una cuenta", accounts, target, { target = it }, Modifier.fillMaxWidth())
            }
        }
        Labeled("Se repite") {
            GlassSelect(
                "Frecuencia",
                Frequency.entries.map { it to it.label },
                frequency,
                { frequency = it },
                Modifier.fillMaxWidth(),
            )
        }
        if (frequency == Frequency.BIWEEKLY) {
            Text("Cae el día 15 y el último de cada mes.", color = Tokens.InkSubtle, fontSize = 14.sp)
        }
        Labeled("Empieza") { DayField(start, Modifier.fillMaxWidth()) { start = it } }
        Labeled("Termina (opcional)") {
            val day = end
            if (day == null) {
                GlassButton(
                    "Poner fecha final",
                    { end = start.plusYears(1) },
                    Modifier.fillMaxWidth(),
                    ButtonKind.SECONDARY,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayField(day, Modifier.weight(1f)) { end = it }
                    GlassButton("Quitar", { end = null }, kind = ButtonKind.GHOST)
                }
            }
        }
        if (from == null && start < LocalDate.now()) {
            Text(
                "La fecha ya pasó: Finansia también va a registrar los pagos desde ese día.",
                color = Tokens.Warn,
                fontSize = 14.sp,
            )
        }
    }
}
