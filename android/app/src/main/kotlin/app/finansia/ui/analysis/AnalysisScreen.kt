package app.finansia.ui.analysis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.ledger.Ledger
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.Chips
import app.finansia.ui.DayField
import app.finansia.ui.GlassCard
import app.finansia.ui.Labeled
import app.finansia.ui.SectionHeading
import app.finansia.ui.SpendingBars
import app.finansia.ui.Tokens
import app.finansia.ui.longDate
import app.finansia.ui.money
import app.finansia.ui.movements.ScreenList
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

private enum class Span(val label: String) {
    THIS_MONTH("Este mes"),
    LAST_MONTH("Mes pasado"),
    THREE_MONTHS("3 meses"),
    THIS_YEAR("Este año"),
    CUSTOM("Elegir fechas"),
}

private fun Span.days(today: LocalDate): Pair<LocalDate, LocalDate> {
    val first = today.withDayOfMonth(1)
    return when (this) {
        Span.THIS_MONTH, Span.CUSTOM -> first to today
        Span.LAST_MONTH -> first.minusMonths(1) to first.minusDays(1)
        Span.THREE_MONTHS -> first.minusMonths(2) to today
        Span.THIS_YEAR -> today.withDayOfYear(1) to today
    }
}

@Composable
fun AnalysisScreen(model: BookViewModel, book: Book, onCategory: (String) -> Unit, onBack: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(book) { LocalDate.now(zone) }
    var span by rememberSaveable { mutableStateOf(Span.THIS_MONTH) }
    var from by rememberSaveable { mutableStateOf(span.days(today).first) }
    var to by rememberSaveable { mutableStateOf(span.days(today).second) }
    val spending = remember(book, from, to) { Ledger.spending(book.all, from, to, zone) }
    val total = spending.fold(BigDecimal.ZERO) { sum, row -> sum + row.total }

    ScreenList(model, title = "Análisis", onBack = onBack) {
        item(key = "span") {
            Chips(Span.entries.map { it to it.label }, span, { chosen ->
                span = chosen
                // Choosing dates starts from the ones on screen.
                if (chosen != Span.CUSTOM) chosen.days(today).let { (first, last) -> from = first; to = last }
            })
        }
        if (span == Span.CUSTOM) {
            item(key = "days") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Labeled("Desde") {
                            DayField(from, Modifier.fillMaxWidth()) { day ->
                                from = day
                                if (to < day) to = day
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Labeled("Hasta") {
                            DayField(to, Modifier.fillMaxWidth()) { day ->
                                to = day
                                if (from > day) from = day
                            }
                        }
                    }
                }
            }
        }
        item(key = "spending") {
            GlassCard {
                SectionHeading("Gastos por categoría")
                Text(money(total), color = Tokens.Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (from == to) longDate(from) else "Del ${longDate(from)} al ${longDate(to)}",
                    color = Tokens.InkSubtle,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(10.dp))
                if (spending.isEmpty()) {
                    Text("Sin gastos en estas fechas.", color = Tokens.InkMuted, fontSize = 15.sp)
                }
                SpendingBars(spending, onCategory, of = total)
            }
        }
    }
}
