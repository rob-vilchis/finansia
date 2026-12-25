package app.finansia.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finansia.R
import app.finansia.core.api.Goal
import app.finansia.core.api.Movement
import app.finansia.core.api.Tip
import app.finansia.core.ledger.Ledger
import app.finansia.core.ledger.MonthTotals
import app.finansia.data.Book
import app.finansia.data.SessionState
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassCard
import app.finansia.ui.IconAction
import app.finansia.ui.SectionHeading
import app.finansia.ui.Tokens
import app.finansia.ui.longDate
import app.finansia.ui.money
import app.finansia.ui.monthLabel
import app.finansia.ui.monthTitle
import app.finansia.ui.movements.MovementRow
import app.finansia.ui.movements.ScreenList
import app.finansia.ui.roundMoney
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun HomeScreen(
    model: BookViewModel,
    book: Book,
    onReview: () -> Unit,
    onCategory: (String) -> Unit,
    onMovement: (Movement) -> Unit,
    onAdd: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val thisMonth = remember(book) { YearMonth.now(zone) }
    val totals = remember(book) { Ledger.totals(book.all, thisMonth, zone) }
    val history = remember(book) { Ledger.history(book.all, thisMonth, 6, zone) }
    val latest = remember(book) { book.all.sortedByDescending { it.date }.take(5) }

    ScreenList(model, title = "Inicio", overline = monthTitle(thisMonth), onAdd = onAdd) {
        item { Balance(book, totals) }
        if (book.toReview.isNotEmpty()) {
            item { ReviewBanner(book.toReview.size, onReview) }
        }
        item { Spending(book, thisMonth, zone, onCategory) }
        item { History(history) }
        if (latest.isNotEmpty()) {
            item {
                GlassCard {
                    SectionHeading("Lo más reciente")
                    Spacer(Modifier.height(6.dp))
                    latest.forEach { MovementRow(it, zone, showDay = true, onClick = { onMovement(it) }) }
                }
            }
        }
        if (book.goals.isNotEmpty()) item { Goals(book.goals) }
        if (book.tips.isNotEmpty()) item { Tips(book.tips.take(3)) }
        item { SessionRow(model) }
    }
}

@Composable
private fun SessionRow(model: BookViewModel) {
    val session by model.sessionState.collectAsStateWithLifecycle()
    val signedIn = session as? SessionState.SignedIn ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            signedIn.email ?: "Sesión iniciada",
            Modifier.weight(1f).padding(end = 12.dp),
            color = Tokens.InkSubtle,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        GlassButton("Cerrar sesión", model::signOut, kind = ButtonKind.GHOST)
    }
}

@Composable
private fun Balance(book: Book, totals: MonthTotals) {
    val total = book.accounts.fold(BigDecimal.ZERO) { sum, account -> sum + account.balance }
    GlassCard {
        SectionHeading("Saldo total")
        Text(money(total), color = Tokens.Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MonthFigure("Ingresos del mes", totals.income, Tokens.Income, Modifier.weight(1f))
            MonthFigure("Gastos del mes", totals.expenses, Tokens.Expense, Modifier.weight(1f))
        }
        if (book.accounts.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Tokens.EdgeSoft)
            Spacer(Modifier.height(8.dp))
            book.accounts.forEach { account ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        account.name,
                        Modifier.weight(1f).padding(end = 12.dp),
                        color = Tokens.InkMuted,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(money(account.balance), color = Tokens.Ink, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun MonthFigure(label: String, amount: BigDecimal, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Tokens.InkSubtle, fontSize = 13.sp)
        Text(money(amount), color = color, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ReviewBanner(count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Text(
        if (count == 1) "1 movimiento por revisar" else "$count movimientos por revisar",
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Tokens.AccentSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        color = Tokens.AccentText,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
    )
}

/** Bars, not a pie: with ten categories only lengths can be compared. */
@Composable
private fun Spending(book: Book, thisMonth: YearMonth, zone: ZoneId, onCategory: (String) -> Unit) {
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = thisMonth.minusMonths(back.toLong())
    val spending = remember(book, month) { Ledger.spending(book.all, month, zone) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val shown = if (showAll) spending else spending.take(6)

    GlassCard {
        SectionHeading("Gastos por categoría")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                monthTitle(month),
                Modifier.weight(1f),
                color = Tokens.Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
            )
            IconAction(R.drawable.lucide_chevron_left, "Mes anterior", { back++ })
            IconAction(R.drawable.lucide_chevron_right, "Mes siguiente", { back-- }, enabled = back > 0)
        }
        if (spending.isEmpty()) {
            Text("Sin gastos este mes.", color = Tokens.InkSubtle, fontSize = 14.sp)
        }
        val largest = spending.firstOrNull()?.total ?: BigDecimal.ONE
        shown.forEach { row ->
            val known = row.name != Ledger.NO_CATEGORY
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = known) { onCategory(row.name) }
                    .padding(vertical = 7.dp),
            ) {
                Row {
                    Text(
                        row.name.trim(),
                        Modifier.weight(1f).padding(end = 12.dp),
                        color = Tokens.InkMuted,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(money(row.total), color = Tokens.Ink, fontSize = 14.sp)
                }
                Spacer(Modifier.height(5.dp))
                val share = (row.total.toFloat() / largest.toFloat()).coerceIn(0.01f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth(share)
                        .height(8.dp)
                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                        .background(ChartSpending),
                )
            }
        }
        if (spending.size > 6) {
            Text(
                if (showAll) "Ver menos" else "Ver las ${spending.size}",
                Modifier.clickable { showAll = !showAll }.padding(vertical = 10.dp),
                color = Tokens.AccentText,
                fontSize = 14.sp,
            )
        }
    }
}

/** Six months side by side. Touching a month shows its exact figures above. */
@Composable
private fun History(history: List<MonthTotals>) {
    var selected by rememberSaveable { mutableIntStateOf(history.lastIndex) }
    val month = history[selected]
    val top = history.maxOf { maxOf(it.income, it.expenses) }.max(BigDecimal.ONE)

    GlassCard {
        SectionHeading("Ingresos y gastos")
        Text(monthTitle(month.month), color = Tokens.Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LegendFigure("Ingresos", month.income, ChartIncome)
            LegendFigure("Gastos", month.expenses, ChartExpense)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(150.dp)) {
            history.forEachIndexed { index, item ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (index == selected) Tokens.Surface else Color.Transparent)
                        .selectable(index == selected) { selected = index }
                        .semantics {
                            contentDescription =
                                "${monthTitle(item.month)}: ingresos ${roundMoney(item.income)}, gastos ${roundMoney(item.expenses)}"
                        }
                        .padding(top = 8.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Bar(item.income, top, ChartIncome, 12.dp)
                        Bar(item.expenses, top, ChartExpense, 12.dp)
                    }
                    HorizontalDivider(color = Tokens.EdgeStrong)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        monthLabel(item.month),
                        color = if (index == selected) Tokens.Ink else Tokens.InkSubtle,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun Bar(value: BigDecimal, top: BigDecimal, color: Color, width: Dp) {
    val share = (value.toFloat() / top.toFloat()).coerceIn(0f, 1f)
    if (share == 0f) {
        Spacer(Modifier.width(width))
        return
    }
    Box(
        Modifier
            .width(width)
            .fillMaxHeight(share.coerceAtLeast(0.015f))
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(color),
    )
}

@Composable
private fun LegendFigure(label: String, amount: BigDecimal, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(
            "$label ${roundMoney(amount)}",
            Modifier.padding(start = 7.dp),
            color = Tokens.InkMuted,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun Goals(goals: List<Goal>) {
    GlassCard {
        SectionHeading("Metas")
        goals.forEach { goal ->
            val share = if (goal.targetAmount.signum() > 0) {
                (goal.currentAmount.toFloat() / goal.targetAmount.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            Column(Modifier.padding(top = 12.dp)) {
                Row {
                    Text(
                        goal.name,
                        Modifier.weight(1f).padding(end = 12.dp),
                        color = Tokens.Ink,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("${(share * 100).toInt()}%", color = Tokens.InkMuted, fontSize = 14.sp)
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Tokens.SurfaceStrong),
                ) {
                    Box(Modifier.fillMaxWidth(share).height(8.dp).clip(CircleShape).background(ChartSpending))
                }
                Spacer(Modifier.height(4.dp))
                val due = goal.targetDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                Text(
                    "${money(goal.currentAmount)} de ${money(goal.targetAmount)}" +
                        (due?.let { ", para el ${longDate(it)}" } ?: ""),
                    color = Tokens.InkSubtle,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun Tips(tips: List<Tip>) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    GlassCard {
        SectionHeading("Tips")
        tips.forEach { tip ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { open = if (open == tip.id) null else tip.id }
                    .padding(vertical = 10.dp),
            ) {
                Text(tip.title, color = Tokens.Ink, fontSize = 15.sp, modifier = Modifier.widthIn(max = 600.dp))
                if (open == tip.id) {
                    Spacer(Modifier.height(6.dp))
                    Text(tip.fullText, color = Tokens.InkMuted, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}

// Darker steps of the income and expense colors, checked against this surface for
// color-blind readers. The accent does the rest: one series needs one color.
private val ChartIncome = Color(0xFF2DB870)
private val ChartExpense = Color(0xFFC93352)
private val ChartSpending = Color(0xFF12A5BC)
