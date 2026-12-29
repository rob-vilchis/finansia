package app.finansia.ui.analysis

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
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
import app.finansia.core.ledger.Dates
import app.finansia.core.ledger.Ledger
import app.finansia.core.ledger.Span
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.Chips
import app.finansia.ui.DatesField
import app.finansia.ui.MonthStrip
import app.finansia.ui.SpendingList
import app.finansia.ui.Tokens
import app.finansia.ui.label
import app.finansia.ui.longDate
import app.finansia.ui.money
import app.finansia.ui.movements.ScreenList
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun AnalysisScreen(model: BookViewModel, book: Book, onCategory: (String) -> Unit, onBack: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(book) { LocalDate.now(zone) }
    var dates by rememberSaveable { mutableStateOf(Dates.of(Span.THIS_MONTH, today)) }
    val spending = remember(book, dates) { Ledger.spending(book.all, dates, zone) }
    val total = spending.fold(BigDecimal.ZERO) { sum, row -> sum + row.total }

    ScreenList(model, title = "Análisis", onBack = onBack) {
        item(key = "span") {
            Chips(Span.entries.map { it to it.label }, dates.span, { span ->
                // Choosing dates starts from the ones on screen.
                dates = if (span == Span.CUSTOM) dates.copy(span = span) else Dates.of(span, today)
            })
        }
        if (dates.span == Span.CUSTOM) item(key = "days") { DatesField(dates) { dates = it } }
        item(key = "spending") {
            Column(Modifier.padding(top = 8.dp)) {
                Text("Gastaste", color = Tokens.InkMuted, fontSize = 17.sp)
                Text(
                    money(total),
                    color = Tokens.Ink,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (dates.from == dates.to) {
                        longDate(dates.from)
                    } else {
                        "Del ${longDate(dates.from)} al ${longDate(dates.to)}"
                    },
                    color = Tokens.InkMuted,
                )
                MonthStrip(spending, BigDecimal.ZERO, Modifier.padding(top = 16.dp, bottom = 12.dp))
                if (spending.isEmpty()) {
                    Text("Sin gastos en estas fechas.", color = Tokens.InkMuted, fontSize = 15.sp)
                }
                SpendingList(spending, onCategory, of = total)
            }
        }
    }
}
