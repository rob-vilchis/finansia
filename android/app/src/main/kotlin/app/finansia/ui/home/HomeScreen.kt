package app.finansia.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.R
import app.finansia.core.api.Goal
import app.finansia.core.api.Movement
import app.finansia.core.api.Tip
import app.finansia.core.ledger.CategoryTotal
import app.finansia.core.ledger.Ledger
import app.finansia.core.ledger.MonthTotals
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.EntryRow
import app.finansia.ui.IconAction
import app.finansia.ui.MonthRows
import app.finansia.ui.MonthStrip
import app.finansia.ui.RowLine
import app.finansia.ui.SectionHeading
import app.finansia.ui.SpendingList
import app.finansia.ui.TextAction
import app.finansia.ui.Tokens
import app.finansia.ui.goals.GoalProgress
import app.finansia.ui.money
import app.finansia.ui.monthName
import app.finansia.ui.movements.EmptyNote
import app.finansia.ui.movements.MovementRows
import app.finansia.ui.movements.ScreenList
import app.finansia.ui.movements.ScreenTitle
import app.finansia.ui.roundMoney
import java.math.BigDecimal
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun HomeScreen(
    model: BookViewModel,
    book: Book,
    onAssistant: () -> Unit,
    onReview: () -> Unit,
    onAccounts: () -> Unit,
    onGoals: () -> Unit,
    onCategory: (String) -> Unit,
    onMovement: (Movement) -> Unit,
    onAdd: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val thisMonth = remember(book) { YearMonth.now(zone) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = thisMonth.minusMonths(back.toLong())
    val totals = remember(book, month) { Ledger.totals(book.all, month, zone) }
    val spending = remember(book, month) { Ledger.spending(book.all, month, zone) }
    val history = remember(book) { Ledger.history(book.all, thisMonth, 6, zone) }
    val latest = remember(book) { book.all.sortedByDescending { it.date }.take(5) }

    ScreenList(
        model,
        title = monthName(month, thisMonth),
        onAdd = onAdd,
        header = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(monthName(month, thisMonth), Modifier.weight(1f))
                IconAction(R.drawable.lucide_chevron_left, "Mes anterior", { back++ })
                IconAction(R.drawable.lucide_chevron_right, "Mes siguiente", { back-- }, enabled = back > 0)
            }
        },
    ) {
        item(key = "month") { Month(totals, spending, isCurrent = back == 0) }
        item(key = "entries") {
            Column {
                if (book.toReview.isNotEmpty()) {
                    val count = book.toReview.size
                    EntryRow(
                        R.drawable.lucide_circle_alert,
                        if (count == 1) "1 movimiento por revisar" else "$count movimientos por revisar",
                        onReview,
                    )
                    RowLine()
                }
                EntryRow(R.drawable.lucide_message_circle, "Pregúntale a tu asistente", onAssistant)
                RowLine()
            }
        }
        item(key = "spending") { Spending(spending, onCategory) }
        item(key = "accounts") { Accounts(book, onAccounts) }
        item(key = "history") {
            Section("Últimos seis meses") { MonthRows(history) }
        }
        if (latest.isNotEmpty()) {
            item(key = "latest") {
                Section("Lo más reciente") { MovementRows(latest, zone, onMovement, showDay = true) }
            }
        }
        if (book.goals.isNotEmpty()) item(key = "goals") { Goals(book.goals, onGoals) }
        if (book.tips.isNotEmpty()) item(key = "tips") { Tips(book.tips) }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(top = 20.dp)) {
        SectionHeading(title, Modifier.padding(bottom = 4.dp))
        content()
    }
}

/** The month in one sentence, what is left or how far over it went, and the strip that shows it. */
@Composable
private fun Month(totals: MonthTotals, spending: List<CategoryTotal>, isCurrent: Boolean) {
    val left = totals.income - totals.expenses
    if (totals.income.signum() == 0 && totals.expenses.signum() == 0) {
        EmptyNote("Sin movimientos este mes", "Agrega uno con el botón +.")
        return
    }
    val (before, figure, after) = when {
        totals.income.signum() <= 0 -> Triple("Gastaste", totals.expenses, null)
        left.signum() < 0 ->
            Triple("Gastaste", left.negate(), "más de los ${roundMoney(totals.income)} que entraron")
        else -> Triple(
            if (isCurrent) "Te quedan" else "Te quedaron",
            left,
            "de los ${roundMoney(totals.income)} que entraron",
        )
    }
    val color = when {
        totals.income.signum() <= 0 -> Tokens.Ink
        left.signum() < 0 -> Tokens.Expense
        else -> Tokens.Accent
    }
    Column {
        // One sentence for whoever listens to the screen instead of looking at it.
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(before, color = Tokens.InkMuted, fontSize = 17.sp)
            Text(roundMoney(figure), color = color, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold)
            after?.let { Text(it, color = Tokens.InkMuted, fontSize = 17.sp) }
        }
        MonthStrip(spending, totals.income, Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun Spending(spending: List<CategoryTotal>, onCategory: (String) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    Section("En qué se fue") {
        if (spending.isEmpty()) {
            Text("Sin gastos este mes.", Modifier.padding(vertical = 12.dp), color = Tokens.InkSubtle)
        }
        val total = spending.fold(BigDecimal.ZERO) { sum, row -> sum + row.total }
        SpendingList(if (showAll) spending else spending.take(6), onCategory, of = total)
        if (spending.size > 6) {
            TextAction(if (showAll) "Ver menos" else "Ver las ${spending.size} categorías", { showAll = !showAll })
        }
        Balance("Total gastado", roundMoney(total), bold = true)
    }
}

@Composable
private fun Accounts(book: Book, onClick: () -> Unit) {
    val total = book.accounts.fold(BigDecimal.ZERO) { sum, account -> sum + account.balance }
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Section("Saldos") {
            book.accounts.forEach { account ->
                Balance(account.name.trim(), money(account.balance))
                RowLine()
            }
            Balance("Saldo total", money(total), bold = true)
        }
    }
}

@Composable
private fun Balance(name: String, amount: String, bold: Boolean = false) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            name,
            Modifier.weight(1f).padding(end = 12.dp),
            color = Tokens.Ink,
            fontWeight = weight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(amount, color = Tokens.Ink, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun Goals(goals: List<Goal>, onClick: () -> Unit) {
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Section("Metas") { goals.forEach { GoalProgress(it, Modifier.padding(vertical = 10.dp)) } }
    }
}

@Composable
private fun Tips(tips: List<Tip>) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    Section("Tips") {
        (if (showAll) tips else tips.take(3)).forEachIndexed { index, tip ->
            if (index > 0) RowLine()
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { open = if (open == tip.id) null else tip.id }
                    .padding(vertical = 13.dp),
            ) {
                Text(tip.title, color = Tokens.Ink)
                if (open == tip.id) {
                    Text(tip.fullText, Modifier.padding(top = 6.dp), color = Tokens.InkMuted, fontSize = 15.sp)
                }
            }
        }
        if (tips.size > 3) {
            TextAction(if (showAll) "Ver menos" else "Ver los ${tips.size}", { showAll = !showAll })
        }
    }
}
