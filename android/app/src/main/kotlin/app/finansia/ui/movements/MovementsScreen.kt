package app.finansia.ui.movements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementType
import app.finansia.core.ledger.Dates
import app.finansia.core.ledger.Ledger
import app.finansia.core.ledger.MovementFilter
import app.finansia.core.ledger.Order
import app.finansia.core.ledger.Span
import app.finansia.data.Book
import app.finansia.ui.BookViewModel
import app.finansia.ui.ButtonKind
import app.finansia.ui.Chips
import app.finansia.ui.DatesField
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassCard
import app.finansia.ui.GlassInput
import app.finansia.ui.GlassSelect
import app.finansia.ui.Tokens
import app.finansia.ui.dayTitle
import app.finansia.ui.label
import app.finansia.ui.money
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
fun MovementsScreen(
    model: BookViewModel,
    book: Book,
    filter: MovementFilter,
    onFilter: (MovementFilter) -> Unit,
    onMovement: (Movement) -> Unit,
    onAdd: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(book) { LocalDate.now(zone) }
    val found = remember(book, filter) { Ledger.filter(book.movements, filter, zone) }
    val days = remember(found) {
        if (filter.order.byAmount) emptyList() else Ledger.byDay(found, zone, filter.order == Order.OLDEST)
    }

    ScreenList(model, title = "Movimientos", onAdd = onAdd) {
        item(key = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassInput(filter.search, { onFilter(filter.copy(search = it)) }, "Buscar")
                Chips(
                    listOf(
                        null to "Todos",
                        MovementType.EXPENSE to "Gastos",
                        MovementType.INCOME to "Ingresos",
                        MovementType.TRANSFER to "Transferencias",
                    ),
                    filter.type,
                    { onFilter(filter.copy(type = it)) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSelect<String?>(
                        "Categoría",
                        listOf<Pair<String?, String>>(null to "Todas las categorías") +
                            book.categories.map { it.name to it.name.trim() },
                        filter.category,
                        { onFilter(filter.copy(category = it)) },
                        Modifier.weight(1f),
                    )
                    GlassSelect<String?>(
                        "Cuenta",
                        listOf<Pair<String?, String>>(null to "Todas las cuentas") +
                            book.accounts.map { it.name to it.name.trim() },
                        filter.account,
                        { onFilter(filter.copy(account = it)) },
                        Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSelect<Span?>(
                        "Fechas",
                        listOf<Pair<Span?, String>>(null to "Todas las fechas") + Span.entries.map { it to it.label },
                        filter.dates?.span,
                        { span -> onFilter(filter.copy(dates = span?.let { Dates.of(it, today) })) },
                        Modifier.weight(1f),
                    )
                    GlassSelect(
                        "Orden",
                        listOf(
                            Order.NEWEST to "Más reciente",
                            Order.OLDEST to "Más antiguo",
                            Order.LARGEST to "Mayor monto",
                            Order.SMALLEST to "Menor monto",
                        ),
                        filter.order,
                        { onFilter(filter.copy(order = it)) },
                        Modifier.weight(1f),
                    )
                }
                filter.dates?.takeIf { it.span == Span.CUSTOM }?.let { dates ->
                    DatesField(dates) { onFilter(filter.copy(dates = it)) }
                }
                if (filter.isActive) {
                    val spent = found.filter { it.type == MovementType.EXPENSE }
                        .fold(BigDecimal.ZERO) { sum, movement -> sum + movement.amount.abs() }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            (if (found.size == 1) "1 movimiento" else "${found.size} movimientos") +
                                if (spent.signum() > 0) ", ${money(spent)} en gastos" else "",
                            Modifier.weight(1f).padding(top = 14.dp),
                            color = Tokens.InkMuted,
                            fontSize = 14.sp,
                        )
                        GlassButton("Limpiar", { onFilter(MovementFilter(order = filter.order)) }, kind = ButtonKind.GHOST)
                    }
                }
            }
        }
        if (found.isEmpty()) {
            item {
                if (filter.isActive) {
                    EmptyNote("Sin resultados", "Prueba con otra búsqueda o quita los filtros.")
                } else {
                    EmptyNote("Aún no hay movimientos", "Agrega el primero con el botón +.")
                }
            }
        }
        if (filter.order.byAmount) {
            // One item per movement: the list can be all of them.
            found.forEach { movement ->
                item(key = movement.id) {
                    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 2.dp)) {
                        MovementRow(movement, zone, onClick = { onMovement(movement) }, showDay = true)
                    }
                }
            }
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
}

/** Movements the import wasn't sure about: confirm as they are, or open to correct. */
@Composable
fun ReviewScreen(model: BookViewModel, book: Book, onMovement: (Movement) -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    ScreenList(model, title = "Revisar") {
        if (book.toReview.isEmpty()) {
            item { EmptyNote("Todo está revisado", "Aquí llegan los movimientos importados con alguna duda.") }
        } else {
            item(key = "intro") {
                Text(
                    "Se importaron con alguna duda. Confírmalos o tócalos para corregirlos.",
                    color = Tokens.InkMuted,
                    fontSize = 15.sp,
                )
                error?.let { Text(it, color = Tokens.Expense, fontSize = 14.sp) }
            }
        }
        val newestFirst = book.toReview.sortedByDescending { it.date }
        newestFirst.forEach { movement ->
            item(key = movement.id) {
                GlassCard {
                    MovementRow(movement, zone, onClick = { onMovement(movement) }, showDay = true)
                    val missing = missing(movement)
                    if (missing != null) {
                        Text(missing, color = Tokens.Warn, fontSize = 13.sp)
                    }
                    Row(
                        Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (missing == null) {
                            GlassButton(
                                if (busy == movement.id) "Guardando…" else "Confirmar",
                                {
                                    busy = movement.id
                                    scope.launch {
                                        error = model.confirm(movement)
                                        busy = null
                                    }
                                },
                                Modifier.weight(1f),
                                enabled = busy == null,
                            )
                        }
                        GlassButton(
                            if (missing == null) "Corregir" else "Completar",
                            { onMovement(movement) },
                            Modifier.weight(1f),
                            if (missing == null) ButtonKind.SECONDARY else ButtonKind.PRIMARY,
                        )
                    }
                }
            }
        }
    }
}

/** The website doesn't accept a movement without these, so neither does Confirmar. */
private fun missing(movement: Movement): String? {
    val account = when (movement.type) {
        MovementType.EXPENSE -> movement.sourceAccountId != null
        MovementType.INCOME -> movement.targetAccountId != null
        MovementType.TRANSFER -> movement.sourceAccountId != null && movement.targetAccountId != null
    }
    val category = movement.type == MovementType.TRANSFER || movement.categoryName != null
    return when {
        !account && !category -> "Faltan la cuenta y la categoría."
        !account -> "Falta la cuenta."
        !category -> "Falta la categoría."
        else -> null
    }
}
