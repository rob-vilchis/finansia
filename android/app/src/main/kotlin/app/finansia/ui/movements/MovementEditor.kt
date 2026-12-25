package app.finansia.ui.movements

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.R
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementDraft
import app.finansia.core.api.MovementType
import app.finansia.core.ledger.Ledger
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassInput
import app.finansia.ui.GlassSelect
import app.finansia.ui.IconAction
import app.finansia.ui.Segmented
import app.finansia.ui.Tokens
import app.finansia.ui.longDate
import app.finansia.ui.money
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Adds a movement, or edits [movement] when there is one. */
@Composable
fun MovementEditor(
    model: BookViewModel,
    book: Book,
    movement: Movement?,
    onClose: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()

    var type by rememberSaveable { mutableStateOf(movement?.type ?: MovementType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(movement?.amount?.abs()?.toPlainString().orEmpty()) }
    var description by rememberSaveable { mutableStateOf(movement?.description.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(movement?.categoryName) }
    var source by rememberSaveable { mutableStateOf(movement?.sourceAccountId) }
    var target by rememberSaveable { mutableStateOf(movement?.targetAccountId) }
    var day by rememberSaveable {
        mutableStateOf(movement?.let { Ledger.dayOf(it, zone) } ?: LocalDate.now(zone))
    }
    var clock by rememberSaveable {
        mutableStateOf((movement?.date ?: Instant.now()).atZone(zone).toLocalTime())
    }
    var whenTouched by rememberSaveable { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var askDelete by remember { mutableStateOf(false) }

    // A complaint about a field goes away once the user changes something.
    LaunchedEffect(type, amount, description, category, source, target) { error = null }

    fun draft(): MovementDraft? {
        val value = amount.replace(",", "").trim().toBigDecimalOrNull()
        error = when {
            value == null || value <= BigDecimal.ZERO -> "Escribe un monto mayor que cero."
            description.isBlank() -> "Escribe una descripción."
            type != MovementType.INCOME && source == null -> "Elige la cuenta de origen."
            type != MovementType.EXPENSE && target == null -> "Elige la cuenta de destino."
            type == MovementType.TRANSFER && source == target -> "Elige dos cuentas distintas."
            type != MovementType.TRANSFER && category == null -> "Elige una categoría."
            else -> null
        }
        if (error != null || value == null) return null
        return MovementDraft(
            description = description.trim(),
            amount = value,
            // Untouched, a statement row keeps its exact stored date.
            date = if (movement != null && !whenTouched) movement.date else Ledger.momentOf(day, clock, zone),
            type = type,
            categoryName = category,
            sourceAccountId = source,
            targetAccountId = target,
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Tokens.App)
            .safeDrawingPadding()
            .imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(R.drawable.lucide_x, "Cerrar", onClose)
            Text(
                if (movement == null) "Nuevo movimiento" else "Editar movimiento",
                Modifier.weight(1f).padding(start = 4.dp),
                color = Tokens.Ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (movement != null) {
                IconAction(R.drawable.lucide_trash_2, "Eliminar", { askDelete = true }, tint = Tokens.Expense)
            }
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Segmented(
                listOf(
                    MovementType.EXPENSE to "Gasto",
                    MovementType.INCOME to "Ingreso",
                    MovementType.TRANSFER to "Transferencia",
                ),
                type,
                {
                    type = it
                    // Categories belong to one type.
                    if (book.categories.none { c -> c.name == category && c.type == it }) category = null
                },
            )
            Labeled("Monto") {
                GlassInput(
                    amount,
                    { typed -> if (typed.all { it.isDigit() || it == '.' || it == ',' }) amount = typed },
                    "0.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            Labeled("Descripción") {
                GlassInput(
                    description,
                    { description = it },
                    "¿Qué fue?",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            val accounts = book.accounts.map { it.id to "${it.name.trim()} (${money(it.balance)})" }
            if (type != MovementType.INCOME) {
                Labeled(if (type == MovementType.TRANSFER) "De la cuenta" else "Cuenta") {
                    GlassSelect("Elige una cuenta", accounts, source, { source = it })
                }
            }
            if (type != MovementType.EXPENSE) {
                Labeled(if (type == MovementType.TRANSFER) "A la cuenta" else "Cuenta") {
                    GlassSelect("Elige una cuenta", accounts, target, { target = it })
                }
            }
            if (type != MovementType.TRANSFER) {
                Labeled("Categoría") {
                    GlassSelect(
                        "Elige una categoría",
                        book.categories.filter { it.type == type }.map { it.name to it.name.trim() },
                        category,
                        { category = it },
                    )
                }
            }
            Labeled("Fecha y hora") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DayField(day, Modifier.weight(1.6f)) {
                        day = it
                        whenTouched = true
                    }
                    ClockField(clock, Modifier.weight(1f)) {
                        clock = it
                        whenTouched = true
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            error?.let { Text(it, color = Tokens.Expense, fontSize = 14.sp) }
            GlassButton(
                if (busy) "Guardando…" else "Guardar",
                {
                    draft()?.let { ready ->
                        busy = true
                        scope.launch {
                            val problem = model.save(movement?.id, ready)
                            busy = false
                            if (problem == null) onClose() else error = problem
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = !busy,
            )
        }
    }

    if (askDelete && movement != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            containerColor = Tokens.AppElevated,
            title = { Text("¿Eliminar este movimiento?") },
            text = { Text("${movement.description.orEmpty()}, ${money(movement.amount.abs())}. No se puede deshacer.") },
            confirmButton = {
                TextButton({
                    askDelete = false
                    busy = true
                    scope.launch {
                        val problem = model.delete(movement.id)
                        busy = false
                        if (problem == null) onClose() else error = problem
                    }
                }) { Text("Eliminar", color = Tokens.Expense) }
            },
            dismissButton = { TextButton({ askDelete = false }) { Text("Cancelar", color = Tokens.InkMuted) } },
        )
    }
}

@Composable
private fun Labeled(label: String, field: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Tokens.InkMuted, fontSize = 14.sp)
        field()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayField(day: LocalDate, modifier: Modifier, onChange: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    GlassButton(longDate(day), { open = true }, modifier, ButtonKind.SECONDARY)
    if (open) {
        // The picker works in UTC days.
        val state = rememberDatePickerState(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        onChange(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text("Listo") }
            },
            dismissButton = { TextButton({ open = false }) { Text("Cancelar") } },
        ) { DatePicker(state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClockField(time: LocalTime, modifier: Modifier, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    GlassButton(HOUR.format(time), { open = true }, modifier, ButtonKind.SECONDARY)
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute)
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = Tokens.AppElevated,
            text = { TimePicker(state) },
            confirmButton = {
                TextButton({
                    onChange(LocalTime.of(state.hour, state.minute))
                    open = false
                }) { Text("Listo") }
            },
            dismissButton = { TextButton({ open = false }) { Text("Cancelar") } },
        )
    }
}

private val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
