package app.finansia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.ledger.CategoryTotal
import app.finansia.core.ledger.Ledger
import app.finansia.core.ledger.MonthTotals
import java.math.BigDecimal

/**
 * The month as one strip, like the website's `MonthStrip.tsx`: its full width is
 * the money that came in, each piece is a category, and the hollow end is what is
 * left. When more went out than came in, the line underneath shows how much.
 */
@Composable
fun MonthStrip(spending: List<CategoryTotal>, income: BigDecimal, modifier: Modifier = Modifier) {
    val spent = spending.fold(BigDecimal.ZERO) { sum, row -> sum + row.total }
    val left = income - spent
    val whole = maxOf(income, spent).toFloat()
    if (whole <= 0f) return
    val summary = spending.map { "${it.name.trim()} ${roundMoney(it.total)}" } + when {
        income.signum() <= 0 -> emptyList()
        left.signum() < 0 -> listOf("gastaste ${roundMoney(left.negate())} de más")
        else -> listOf("te quedan ${roundMoney(left)}")
    }

    Column(modifier.clearAndSetSemantics { contentDescription = summary.joinToString(", ") }) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(8.dp)),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            spending.filter { it.total.signum() > 0 }.forEach { row ->
                Piece(row.name.trim(), Tokens.OnAccent, share(row.total, whole)) {
                    clip(RoundedCornerShape(2.dp)).background(categoryColor(row.name))
                }
            }
            if (left.signum() > 0) {
                Piece("Te quedan", Tokens.Accent, share(left, whole)) {
                    border(2.dp, Tokens.Accent, RoundedCornerShape(2.dp, 8.dp, 8.dp, 2.dp))
                }
            }
        }
        if (income.signum() > 0 && left.signum() < 0) {
            Row(
                Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val line = RoundedCornerShape(2.dp)
                Box(Modifier.weight(share(income, whole)).fillMaxHeight().clip(line).background(Tokens.Edge))
                Box(Modifier.weight(share(left.negate(), whole)).fillMaxHeight().clip(line).background(Tokens.Expense))
            }
        }
    }
}

/** Even a tiny amount keeps a visible piece. */
private fun share(amount: BigDecimal, whole: Float) = (amount.toFloat() / whole).coerceAtLeast(0.008f)

/** Names itself only when the whole name fits, at any text size. */
@Composable
private fun RowScope.Piece(name: String, ink: Color, share: Float, look: Modifier.() -> Modifier) {
    val measurer = rememberTextMeasurer()
    val style = BaseText.copy(color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val needed = measurer.measure(name, style, maxLines = 1).size.width + with(LocalDensity.current) { 24.dp.roundToPx() }
    BoxWithConstraints(
        Modifier.weight(share).fillMaxHeight().look(),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (needed <= constraints.maxWidth) {
            Text(name, Modifier.padding(horizontal = 12.dp), style = style, maxLines = 1, softWrap = false)
        }
    }
}

/** What each category took. Colors match the strip above. */
@Composable
fun SpendingList(rows: List<CategoryTotal>, onCategory: (String) -> Unit, of: BigDecimal? = null) {
    rows.forEach { row ->
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = row.name != Ledger.NO_CATEGORY) { onCategory(row.name) }
                .defaultMinSize(minHeight = 48.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategorySwatch(row.name)
            Text(
                row.name.trim(),
                Modifier.weight(1f).padding(horizontal = 12.dp),
                color = Tokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (of != null && of.signum() > 0) {
                Text(
                    percent(row.total.toFloat() / of.toFloat()),
                    Modifier.padding(end = 10.dp),
                    color = Tokens.InkSubtle,
                    fontSize = 14.sp,
                )
            }
            // One width for most amounts, so the percentages line up too.
            Text(
                roundMoney(row.total),
                Modifier.widthIn(min = 68.dp),
                color = Tokens.Ink,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
            )
        }
        RowLine()
    }
}

/**
 * One line per month, newest first, drawn like the strip: the outline is what
 * came in, the fill is what went out, and rose is what went out on top.
 */
@Composable
fun MonthRows(history: List<MonthTotals>) {
    val top = history.maxOf { maxOf(it.income, it.expenses) }.toFloat()
    if (top <= 0f) {
        Text(
            "Tus ingresos y gastos aparecerán aquí.",
            Modifier.padding(vertical = 12.dp),
            color = Tokens.InkSubtle,
            fontSize = 15.sp,
        )
        return
    }
    history.asReversed().forEachIndexed { index, month ->
        val left = month.income - month.expenses
        val empty = month.income.signum() == 0 && month.expenses.signum() == 0
        val now = index == 0
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    monthName(month.month),
                    Modifier.weight(1f).padding(end = 12.dp),
                    color = Tokens.Ink,
                    fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(
                    when {
                        empty -> "Sin movimientos"
                        left.signum() < 0 -> "Faltaron ${roundMoney(left.negate())}"
                        now -> "Quedan ${roundMoney(left)}"
                        else -> "Sobraron ${roundMoney(left)}"
                    },
                    color = when {
                        empty -> Tokens.InkSubtle
                        left.signum() < 0 -> Tokens.Expense
                        else -> Tokens.Ink
                    },
                    fontWeight = if (empty) FontWeight.Normal else FontWeight.Medium,
                )
            }
            if (!empty) {
                MonthBar(month, top, if (now) Tokens.Accent else PastMonth)
                Row {
                    Text(
                        "Entró ${roundMoney(month.income)}",
                        Modifier.weight(1f),
                        color = Tokens.InkMuted,
                        fontSize = 14.sp,
                    )
                    Text("Salió ${roundMoney(month.expenses)}", color = Tokens.InkMuted, fontSize = 14.sp)
                }
            }
        }
        if (index < history.lastIndex) RowLine()
    }
}

/** The accent, quiet enough that this month stands out. */
private val PastMonth = Color(0xFF065D6C)

@Composable
private fun MonthBar(month: MonthTotals, top: Float, fill: Color) {
    val shape = RoundedCornerShape(3.dp)
    val income = month.income.toFloat() / top
    val spent = month.expenses.toFloat() / top
    Row(
        Modifier.padding(vertical = 8.dp).fillMaxWidth().height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val box = maxOf(income, if (income > 0f) 0f else spent)
        if (box > 0f) {
            Box(
                Modifier
                    .weight(box)
                    .fillMaxHeight()
                    .clip(shape)
                    .then(if (income > 0f) Modifier.border(1.dp, Tokens.EdgeStrong, shape) else Modifier),
            ) {
                Box(Modifier.fillMaxWidth((spent / box).coerceIn(0f, 1f)).fillMaxHeight().background(fill))
            }
        }
        val over = if (income > 0f) spent - income else 0f
        if (over > 0f) {
            Box(Modifier.weight(over.coerceAtLeast(0.01f)).fillMaxHeight().clip(shape).background(Tokens.Expense))
        }
        val rest = 1f - box - over.coerceAtLeast(0f)
        if (rest > 0.001f) Spacer(Modifier.weight(rest))
    }
}

/** How much of a limit or a target is reached: the outline is all of it, like in the strip. */
@Composable
fun Meter(share: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(10.dp).border(1.dp, Tokens.Edge, RoundedCornerShape(3.dp)).padding(2.dp)) {
        Box(
            Modifier
                .fillMaxWidth(share.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(1.dp))
                .background(color),
        )
    }
}

@Composable
fun Figure(label: String, value: String, modifier: Modifier = Modifier, color: Color = Tokens.Ink) {
    Column(modifier) {
        Text(label, color = Tokens.InkMuted, fontSize = 14.sp, maxLines = 1)
        Text(
            value,
            color = color,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
