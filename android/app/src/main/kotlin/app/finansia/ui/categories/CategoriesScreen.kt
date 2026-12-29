package app.finansia.ui.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.api.MovementType
import app.finansia.core.ledger.BudgetState
import app.finansia.core.ledger.CategoryMonth
import app.finansia.core.ledger.Ledger
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.CategorySwatch
import app.finansia.ui.Figure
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

/** The month's budgets at a glance: how much is spent, and which ones need a look. */
@Composable
private fun Summary(all: List<CategoryMonth>) {
    fun List<CategoryMonth>.total(value: (CategoryMonth) -> BigDecimal) =
        fold(BigDecimal.ZERO) { sum, row -> sum + value(row) }

    val over = all.filter { it.state == BudgetState.OVER }
    val near = all.count { it.state == BudgetState.NEAR }
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Figure("Gastado este mes", roundMoney(all.total { it.spent }), Modifier.weight(1f))
            Figure("Presupuesto total", roundMoney(all.total { it.budget ?: BigDecimal.ZERO }), Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Figure(
                if (over.isEmpty()) "Excedido" else "Excedido (${over.size})",
                if (over.isEmpty()) "Nada" else roundMoney(over.total { it.spent - it.budget!! }),
                Modifier.weight(1f),
                if (over.isEmpty()) Tokens.Ink else Tokens.Expense,
            )
            Figure(
                "Cerca del límite",
                when (near) {
                    0 -> "Ninguna"
                    1 -> "1 categoría"
                    else -> "$near categorías"
                },
                Modifier.weight(1f),
                if (near == 0) Tokens.Ink else Tokens.Warn,
            )
        }
    }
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
            if (row.category.type == MovementType.EXPENSE && row.spent.signum() > 0) {
                Text(roundMoney(row.spent), color = Tokens.Ink)
            }
        }
        BudgetMeter(row, Modifier.padding(top = 10.dp))
    }
}

/** Nothing for a category without a budget. The words say the same as the color. */
@Composable
fun BudgetMeter(row: CategoryMonth, modifier: Modifier = Modifier) {
    val budget = row.budget ?: return
    val share = row.share ?: return
    val color: Color = when (row.state) {
        BudgetState.OVER -> Tokens.Expense
        BudgetState.NEAR -> Tokens.Warn
        else -> Tokens.Accent
    }
    Column(modifier) {
        Meter(share, color)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                if (row.state == BudgetState.OVER) {
                    "${roundMoney(row.spent - budget)} de más"
                } else {
                    "Quedan ${roundMoney(budget - row.spent)}"
                },
                Modifier.weight(1f),
                color = if (row.state == BudgetState.OK) Tokens.InkMuted else color,
                fontSize = 14.sp,
            )
            Text("${percent(share)} de ${roundMoney(budget)}", color = Tokens.InkSubtle, fontSize = 14.sp)
        }
    }
}
