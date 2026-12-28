package app.finansia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.finansia.core.ledger.Dates
import app.finansia.core.ledger.Span

val Span.label: String
    get() = when (this) {
        Span.THIS_MONTH -> "Este mes"
        Span.LAST_MONTH -> "Mes pasado"
        Span.THREE_MONTHS -> "3 meses"
        Span.THIS_YEAR -> "Este año"
        Span.CUSTOM -> "Elegir fechas"
    }

/** The two days of a range picked by hand. */
@Composable
fun DatesField(dates: Dates, onChange: (Dates) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Labeled("Desde") { DayField(dates.from, Modifier.fillMaxWidth(), shortDate(dates.from)) { onChange(dates.startingOn(it)) } }
        }
        Column(Modifier.weight(1f)) {
            Labeled("Hasta") { DayField(dates.to, Modifier.fillMaxWidth(), shortDate(dates.to)) { onChange(dates.endingOn(it)) } }
        }
    }
}
