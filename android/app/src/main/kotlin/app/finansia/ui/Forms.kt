package app.finansia.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch

@Composable
fun Labeled(label: String, field: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Tokens.InkMuted, fontSize = 14.sp)
        field()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayField(
    day: LocalDate,
    modifier: Modifier = Modifier,
    label: String = longDate(day),
    onChange: (LocalDate) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    GlassButton(label, { open = true }, modifier, ButtonKind.SECONDARY)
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

@Composable
fun MoneyInput(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    GlassInput(
        value,
        { typed -> if (typed.all { it.isDigit() || it == '.' || it == ',' }) onValueChange(typed) },
        "0.00",
        modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** Null when it isn't an amount above zero. */
fun typedMoney(text: String): BigDecimal? =
    text.replace(",", "").trim().toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

val DialogShape = RoundedCornerShape(12.dp)

/**
 * A small form, or a question before something that can't be undone. [submit]
 * answers null when it worked, or what to tell the user; it closes only when it worked.
 */
@Composable
fun FormDialog(
    title: String,
    confirm: String,
    onClose: () -> Unit,
    submit: suspend () -> String?,
    destructive: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        // While it saves, closing would hide whether it worked.
        onDismissRequest = { if (!busy) onClose() },
        modifier = Modifier.border(1.dp, Tokens.Edge, DialogShape),
        shape = DialogShape,
        containerColor = Tokens.AppElevated,
        title = { Text(title, color = Tokens.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                content()
                error?.let { Text(it, color = Tokens.Expense, fontSize = 14.sp) }
            }
        },
        confirmButton = {
            GlassButton(
                if (busy) "Un momento…" else confirm,
                {
                    busy = true
                    error = null
                    scope.launch {
                        val problem = submit()
                        busy = false
                        if (problem == null) onClose() else error = problem
                    }
                },
                kind = if (destructive) ButtonKind.DANGER else ButtonKind.PRIMARY,
                enabled = !busy,
            )
        },
        dismissButton = {
            GlassButton("Cancelar", onClose, kind = ButtonKind.SECONDARY, enabled = !busy)
        },
    )
}
