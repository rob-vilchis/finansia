package app.finansia.ui.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.api.Category
import app.finansia.core.api.CategoryDraft
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementType
import app.finansia.core.ledger.Ledger
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.Figure
import app.finansia.ui.FormDialog
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassCard
import app.finansia.ui.GlassInput
import app.finansia.ui.GlassSelect
import app.finansia.ui.Labeled
import app.finansia.ui.MoneyInput
import app.finansia.ui.Segmented
import app.finansia.ui.Tokens
import app.finansia.ui.dayTitle
import app.finansia.ui.money
import app.finansia.ui.movements.EmptyNote
import app.finansia.ui.movements.MovementRow
import app.finansia.ui.movements.ScreenList
import app.finansia.ui.shortDate
import app.finansia.ui.typedMoney
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private enum class Asking { EDIT, MERGE, DELETE }

@Composable
fun CategoryScreen(
    model: BookViewModel,
    book: Book,
    category: Category,
    onMovement: (Movement) -> Unit,
    onBack: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(book) { LocalDate.now(zone) }
    val history = remember(book, category) { Ledger.categoryHistory(category, book.all, zone) }
    val month = remember(book, category) {
        Ledger.categoryMonths(listOf(category), book.all, YearMonth.from(today), zone).single()
    }
    val days = remember(history) { Ledger.byDay(history.movements, zone) }
    val others = book.categories.filter { it.id != category.id && it.type == category.type }
    var asking by remember { mutableStateOf<Asking?>(null) }

    ScreenList(
        model,
        title = category.name.trim(),
        overline = if (category.type == MovementType.INCOME) "Ingresos" else "Gastos",
        onBack = onBack,
    ) {
        if (category.type == MovementType.EXPENSE) {
            item(key = "month") {
                GlassCard {
                    Figure("Este mes", money(month.spent))
                    BudgetMeter(month, Modifier.padding(top = 10.dp))
                }
            }
        }
        item(key = "figures") {
            GlassCard {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Figure("Total", money(history.total), Modifier.weight(1f))
                    Figure("Promedio al mes", money(history.monthlyAverage), Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Figure("Movimientos", "${history.movements.size}", Modifier.weight(1f))
                    Figure(
                        "El último",
                        days.firstOrNull()?.let { (day, _) -> shortDate(day) } ?: "Ninguno",
                        Modifier.weight(1f),
                    )
                }
            }
        }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton("Editar", { asking = Asking.EDIT }, Modifier.weight(1f), ButtonKind.SECONDARY)
                if (others.isNotEmpty()) {
                    GlassButton("Fusionar", { asking = Asking.MERGE }, Modifier.weight(1f), ButtonKind.SECONDARY)
                }
                // The server only deletes a category nothing uses; merging empties it.
                if (history.movements.isEmpty()) {
                    GlassButton("Eliminar", { asking = Asking.DELETE }, Modifier.weight(1f), ButtonKind.GHOST)
                }
            }
        }
        if (days.isEmpty()) {
            item { EmptyNote("Sin movimientos", "Lo que registres en esta categoría sale aquí.") }
        }
        days.forEach { (day, movements) ->
            item(key = "day-$day") {
                Text(
                    dayTitle(day, today),
                    Modifier.padding(top = 8.dp),
                    color = Tokens.InkSubtle,
                    fontSize = 14.sp,
                )
            }
            item(key = "list-$day") {
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    movements.forEach { MovementRow(it, zone, onClick = { onMovement(it) }) }
                }
            }
        }
    }

    when (asking) {
        null -> Unit
        Asking.EDIT -> CategoryForm(model, book, category) { asking = null }
        Asking.MERGE -> MergeForm(model, category, others, history.movements.size) { asking = null }
        Asking.DELETE -> FormDialog(
            title = "¿Eliminar esta categoría?",
            confirm = "Eliminar",
            onClose = { asking = null },
            submit = { model.change { deleteCategory(category.id) } },
            destructive = true,
        ) {
            Text(
                "Se elimina «${category.name.trim()}» y no se puede deshacer. Si un recurrente la usa, cámbialo primero.",
                color = Tokens.InkMuted,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun MergeForm(
    model: BookViewModel,
    category: Category,
    others: List<Category>,
    movements: Int,
    onClose: () -> Unit,
) {
    var into by rememberSaveable { mutableStateOf<String?>(null) }
    FormDialog(
        title = "Fusionar categoría",
        confirm = "Fusionar",
        onClose = onClose,
        submit = {
            val target = into
            if (target == null) "Elige una categoría." else model.change { mergeCategory(category.id, target) }
        },
        destructive = true,
    ) {
        Text(
            (if (movements == 1) "Su movimiento pasa" else "Sus $movements movimientos pasan") +
                " a la categoría que elijas y «${category.name.trim()}» se elimina. No se puede deshacer.",
            color = Tokens.InkMuted,
            fontSize = 15.sp,
        )
        GlassSelect(
            "Elige una categoría",
            others.map { it.id to it.name.trim() },
            into,
            { into = it },
            Modifier.fillMaxWidth(),
        )
    }
}

/** Adds a category, or edits [category]. The type can't change later: its movements depend on it. */
@Composable
fun CategoryForm(model: BookViewModel, book: Book, category: Category?, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(category?.name?.trim().orEmpty()) }
    var type by rememberSaveable { mutableStateOf(category?.type ?: MovementType.EXPENSE) }
    var budget by rememberSaveable {
        mutableStateOf(category?.budget?.takeIf { it.signum() > 0 }?.toPlainString().orEmpty())
    }
    FormDialog(
        title = if (category == null) "Nueva categoría" else "Editar categoría",
        confirm = "Guardar",
        onClose = onClose,
        submit = {
            val amount = typedMoney(budget)
            when {
                name.isBlank() -> "Escribe un nombre."
                type == MovementType.EXPENSE && budget.isNotBlank() && amount == null ->
                    "El presupuesto debe ser mayor que cero. Déjalo vacío si no quieres uno."
                // Movements find their category by name, so two alike would mix.
                book.categories.any { it.id != category?.id && Ledger.sameName(it.name, name) } ->
                    "Ya tienes una categoría con ese nombre."
                else -> {
                    // Untouched, the name stays exactly as it is stored.
                    val same = category != null && category.name.trim() == name.trim()
                    val draft = CategoryDraft(if (same) category.name else name.trim(), type, amount)
                    model.change { if (category == null) createCategory(draft) else updateCategory(category.id, draft) }
                }
            }
        },
    ) {
        if (category == null) {
            Segmented(
                listOf(MovementType.EXPENSE to "Gasto", MovementType.INCOME to "Ingreso"),
                type,
                { type = it },
            )
        }
        Labeled("Nombre") {
            GlassInput(
                name,
                { name = it },
                "Ej. Restaurantes",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        if (type == MovementType.EXPENSE) {
            Labeled("Presupuesto al mes (opcional)") { MoneyInput(budget, { budget = it }) }
        }
    }
}
