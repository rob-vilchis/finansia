package app.finansia.ui.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.api.MovementType
import app.finansia.core.ledger.BudgetState
import app.finansia.core.ledger.CategoryMonth
import app.finansia.core.ledger.Ledger
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.CategorySwatch
import app.finansia.ui.GlassInput
import app.finansia.ui.Meter
import app.finansia.ui.RowLine
import app.finansia.ui.SectionHeading
import app.finansia.ui.Tokens
import app.finansia.ui.monthTitle
import app.finansia.ui.movements.EmptyNote
import app.finansia.ui.movements.ScreenList
import app.finansia.ui.percent
import app.finansia.ui.roundMoney
import java.math.BigDecimal
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun CategoriesScreen(model: BookViewModel, book: Book, onCategory: (String) -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val month = remember(book) { YearMonth.now(zone) }
    val all = remember(book) { Ledger.categoryMonths(book.categories, book.all, month, zone) }
    var search by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val found = all.filter { Ledger.matches(it.category.name, search) }

    ScreenList(
        model,
        title = "Categorías",
        subtitle = monthTitle(month),
        onAdd = { adding = true },
        addLabel = "Agregar categoría",
    ) {
        if (all.any { it.budget != null }) item(key = "summary") { Summary(all) }
        if (all.isNotEmpty()) item(key = "search") { GlassInput(search, { search = it }, "Buscar categoría") }
        if (all.isEmpty()) {
            item { EmptyNote("Aún no tienes categorías", "Agrega la primera con el botón +.") }
        } else if (found.isEmpty()) {
            item { EmptyNote("Sin resultados", "Ninguna categoría se llama así.") }
        }
        listOf(MovementType.EXPENSE to "Gastos", MovementType.INCOME to "Ingresos").forEach { (type, title) ->
            val rows = found.filter { it.category.type == type }
            if (rows.isNotEmpty()) {
                item(key = "rows-$type") {
                    Column(Modifier.padding(top = 14.dp)) {
                        SectionHeading(title, Modifier.padding(bottom = 4.dp))
                        rows.forEachIndexed { index, row ->
                            if (index > 0) RowLine()
                            CategoryRow(row) { onCategory(row.category.id) }
                        }
                    }
                }
            }
        }
    }
    if (adding) CategoryForm(model, book, null) { adding = false }
}

/** The month's budgets in one sentence, the bar that shows it, and which ones need a look. */
@Composable
private fun Summary(all: List<CategoryMonth>) {
    fun List<CategoryMonth>.total(value: (CategoryMonth) -> BigDecimal) =
        fold(BigDecimal.ZERO) { sum, row -> sum + value(row) }

    val budgeted = all.filter { it.budget != null }
    val spent = budgeted.total { it.spent }
    val budget = budgeted.total { it.budget!! }
    val over = budgeted.filter { it.state == BudgetState.OVER }
    val near = budgeted.count { it.state == BudgetState.NEAR }
    Column(Modifier.padding(vertical = 8.dp)) {
        Sentence("Llevas ", roundMoney(spent), " de los ${roundMoney(budget)} que presupuestaste")
        Meter(
            spent.toFloat() / budget.toFloat(),
            if (spent > budget) Tokens.Expense else Tokens.Accent,
            Modifier.padding(top = 10.dp, bottom = 12.dp),
        )
        Text(
            "Gastado este mes, con y sin presupuesto: ${roundMoney(all.total { it.spent })}",
            color = Tokens.InkMuted,
            fontSize = 15.sp,
        )
        if (over.isNotEmpty()) {
            Text(
                (if (over.size == 1) "1 categoría excedida" else "${over.size} categorías excedidas") +
                    " por ${roundMoney(over.total { it.spent - it.budget!! })}",
                Modifier.padding(top = 4.dp),
                color = Tokens.Expense,
                fontSize = 15.sp,
            )
        }
        if (near > 0) {
            Text("$near cerca del límite", Modifier.padding(top = 4.dp), color = Tokens.Warn, fontSize = 15.sp)
        }
    }
}

/** A sentence whose figure stands out. */
@Composable
private fun Sentence(before: String, figure: String, after: String, color: Color = Tokens.Ink) {
    Text(
        buildAnnotatedString {
            append(before)
            withStyle(SpanStyle(color, fontSize = 26.sp, fontWeight = FontWeight.Bold)) { append(figure) }
            append(after)
        },
        color = Tokens.InkMuted,
        fontSize = 17.sp,
        lineHeight = 32.sp,
    )
}

@Composable
private fun CategoryRow(row: CategoryMonth, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategorySwatch(row.category.name)
            Text(
                row.category.name.trim(),
                Modifier.weight(1f).padding(horizontal = 12.dp),
                color = Tokens.Ink,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.category.type == MovementType.EXPENSE) {
                Text(roundMoney(row.spent), color = Tokens.Ink)
                row.budget?.let { Text(" de ${roundMoney(it)}", color = Tokens.InkSubtle) }
            }
        }
        row.share?.let { share ->
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Meter(share, row.color, Modifier.weight(1f))
                Text(
                    percent(share),
                    Modifier.widthIn(min = 52.dp),
                    color = if (row.state == BudgetState.OK) Tokens.InkSubtle else row.color,
                    fontSize = 14.sp,
                    fontWeight = if (row.state == BudgetState.OVER) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** What is left of one category's budget. Nothing for a category without one. */
@Composable
fun BudgetLeft(row: CategoryMonth, modifier: Modifier = Modifier) {
    val budget = row.budget ?: return
    val share = row.share ?: return
    val left = budget - row.spent
    Column(modifier) {
        if (left.signum() < 0) {
            Sentence("Te pasaste por ", roundMoney(left.negate()), " de los ${roundMoney(budget)} este mes", row.color)
        } else {
            Sentence("Te quedan ", roundMoney(left), " de ${roundMoney(budget)} este mes", row.color)
        }
        Meter(share, row.color, Modifier.padding(vertical = 8.dp))
        Text(
            "Gastado este mes: ${roundMoney(row.spent)}, ${percent(share)}",
            color = Tokens.InkSubtle,
            fontSize = 15.sp,
        )
    }
}

private val CategoryMonth.color: Color
    get() = when (state) {
        BudgetState.OVER -> Tokens.Expense
        BudgetState.NEAR -> Tokens.Warn
        else -> Tokens.Accent
    }
