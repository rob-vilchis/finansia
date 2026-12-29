package app.finansia.core.ledger

import app.finansia.core.api.Category
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LedgerTest {
    private val mexico = ZoneId.of("America/Mexico_City")
    private var next = 0

    private fun movement(
        date: String,
        amount: String = "10",
        type: MovementType = MovementType.EXPENSE,
        category: String? = "Ocio",
        description: String = "x",
        source: String? = "Tarjeta",
        target: String? = null,
    ) = Movement(
        id = "${next++}", description = description, amount = BigDecimal(amount), date = Instant.parse(date),
        type = type, categoryName = category, sourceAccountName = source, targetAccountName = target,
    )

    @Test fun `an evening purchase stays on its own day`() {
        // 7:30 PM on Dec 24 in Mexico is already Dec 25 in UTC.
        assertEquals(LocalDate.of(2026, 12, 24), Ledger.dayOf(movement("2026-12-25T01:30:00Z"), mexico))
    }

    @Test fun `a statement row without a time keeps its printed day`() {
        assertEquals(LocalDate.of(2026, 12, 24), Ledger.dayOf(movement("2026-12-24T00:00:00Z"), mexico))
        assertEquals(LocalDate.of(2026, 12, 24), Ledger.dayOf(movement("2026-12-24T00:00:00.000Z"), mexico))
    }

    @Test fun `any time picked on screen comes back as the same day`() {
        val day = LocalDate.of(2026, 12, 24)
        for (hour in 0..23) {
            val moment = Ledger.momentOf(day, java.time.LocalTime.of(hour, 0), mexico)
            assertEquals("$hour:00", day, Ledger.dayOf(movement(moment.toString()), mexico))
        }
    }

    @Test fun `month totals count the last evening and skip transfers`() {
        val list = listOf(
            movement("2027-01-01T03:00:00Z", "100.10"), // Dec 31, 9 PM in Mexico
            movement("2026-12-05T18:00:00Z", "50.05"),
            movement("2026-12-05T18:00:00Z", "900", MovementType.INCOME, "Sueldo"),
            movement("2026-12-05T18:00:00Z", "300", MovementType.TRANSFER, null),
            movement("2026-11-30T18:00:00Z", "7"),
        )
        val december = Ledger.totals(list, YearMonth.of(2026, 12), mexico)
        assertEquals(BigDecimal("150.15"), december.expenses)
        assertEquals(BigDecimal("900"), december.income)
        val history = Ledger.history(list, YearMonth.of(2026, 12), 6, mexico)
        assertEquals(YearMonth.of(2026, 7), history.first().month)
        assertEquals(listOf("0", "0", "0", "0", "7", "150.15"), history.map { it.expenses.toPlainString() })
    }

    @Test fun `spending is grouped, largest first, with what has no category`() {
        val list = listOf(
            movement("2026-12-05T18:00:00Z", "5", category = null),
            movement("2026-12-05T18:00:00Z", "20", category = "Transporte"),
            movement("2026-12-06T18:00:00Z", "30", category = "Restaurantes"),
            movement("2026-12-07T18:00:00Z", "15", category = "Transporte"),
        )
        assertEquals(
            listOf("Transporte" to "35", "Restaurantes" to "30", "Sin categoría" to "5"),
            Ledger.spending(list, YearMonth.of(2026, 12), mexico).map { it.name to it.total.toPlainString() },
        )
    }

    @Test fun `a refund takes away from what was spent`() {
        val list = listOf(
            movement("2026-12-05T18:00:00Z", "100", category = "Ropa"),
            movement("2026-12-06T18:00:00Z", "-40", category = "Ropa"),
        )
        val december = YearMonth.of(2026, 12)
        assertEquals("60", Ledger.totals(list, december, mexico).expenses.toPlainString())
        assertEquals("60", Ledger.spending(list, december, mexico).single().total.toPlainString())
        assertEquals("60", Ledger.spent(list).toPlainString())
    }

    @Test fun `a range includes the evening of its last day`() {
        val list = listOf(
            movement("2026-12-01T05:59:00Z", "1"), // Nov 30, 11:59 PM
            movement("2026-12-01T06:00:00Z", "2"), // Dec 1, midnight
            movement("2026-12-16T05:59:00Z", "4"), // Dec 15, 11:59 PM
            movement("2026-12-16T06:00:00Z", "8"), // Dec 16, midnight
        )
        val spent = Ledger.spending(list, Dates(Span.CUSTOM, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15)), mexico)
        assertEquals("6", spent.single().total.toPlainString())
    }

    @Test fun `budgets warn from 75 percent and are over only past the limit`() {
        val month = YearMonth.of(2026, 12)
        fun state(spent: String, budget: String?) = Ledger.categoryMonths(
            listOf(Category("c", "Ocio", MovementType.EXPENSE, budget?.let(::BigDecimal))),
            listOf(movement("2026-12-05T18:00:00Z", spent)), month, mexico,
        ).single().state
        assertEquals(BudgetState.OK, state("74.99", "100"))
        assertEquals(BudgetState.NEAR, state("75", "100"))
        assertEquals(BudgetState.NEAR, state("100", "100.00"))
        assertEquals(BudgetState.OVER, state("100.01", "100"))
        assertEquals(null, state("50", null))
        assertEquals(null, state("50", "0"))
    }

    @Test fun `a category's history averages the months that have movements`() {
        val ocio = Category("c", "Ocio", MovementType.EXPENSE)
        val history = Ledger.categoryHistory(
            ocio,
            listOf(
                movement("2026-12-05T18:00:00Z", "100"),
                movement("2026-10-05T18:00:00Z", "50"),
                movement("2026-10-09T18:00:00Z", "25.01"),
                movement("2026-12-05T18:00:00Z", "999", category = "Salud"),
            ),
            mexico,
        )
        assertEquals("175.01", history.total.toPlainString())
        assertEquals("87.51", history.monthlyAverage.toPlainString())
        assertEquals(listOf(12, 10, 10), history.movements.map { Ledger.dayOf(it, mexico).monthValue })
        assertEquals("0", Ledger.categoryHistory(ocio, emptyList(), mexico).monthlyAverage.toPlainString())
    }

    @Test fun `search ignores accents and filters match either account`() {
        val list = listOf(
            movement("2026-12-05T18:00:00Z", description = "Café El Árbol", source = "BBVA"),
            movement("2026-12-05T18:00:00Z", type = MovementType.TRANSFER, category = null, description = "Ahorro", source = "BBVA", target = "Nu"),
            movement("2026-12-05T18:00:00Z", description = "Uber", source = "Nu", category = "Transporte"),
        )
        fun found(filter: MovementFilter) = Ledger.filter(list, filter, mexico).map { it.description }
        assertEquals(listOf("Café El Árbol"), found(MovementFilter(search = "arbol cafe")))
        assertEquals(listOf("Ahorro", "Uber"), found(MovementFilter(account = "Nu")))
        assertEquals(listOf("Uber"), found(MovementFilter(search = "transp", type = MovementType.EXPENSE)))
        assertEquals(3, found(MovementFilter()).size)
    }

    @Test fun `days are newest first`() {
        val days = Ledger.byDay(
            listOf(movement("2026-12-05T18:00:00Z"), movement("2026-12-07T18:00:00Z"), movement("2026-12-05T20:00:00Z")),
            mexico,
        )
        assertEquals(listOf(7, 5), days.map { it.first.dayOfMonth })
        assertEquals(Instant.parse("2026-12-05T20:00:00Z"), days[1].second.first().date)
    }

    @Test fun `movements between two days, in the order asked for`() {
        val list = listOf(
            movement("2026-12-05T18:00:00Z", "50", description = "a"),
            // 11 PM on the 7th in Mexico.
            movement("2026-12-08T05:00:00Z", "10", description = "b"),
            movement("2026-12-09T18:00:00Z", "30", description = "c"),
        )
        val dates = Dates(Span.CUSTOM, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 7))
        fun found(filter: MovementFilter) = Ledger.filter(list, filter, mexico).map { it.description }
        assertEquals(listOf("b", "a"), found(MovementFilter(dates = dates)))
        assertEquals(listOf("a", "b", "c"), found(MovementFilter(order = Order.OLDEST)))
        assertEquals(listOf("a", "c", "b"), found(MovementFilter(order = Order.LARGEST)))
        assertEquals(listOf("b", "c", "a"), found(MovementFilter(order = Order.SMALLEST)))
        assertEquals(listOf(5, 7, 9), Ledger.byDay(list, mexico, oldestFirst = true).map { it.first.dayOfMonth })
    }

    @Test fun `ready-made ranges end today or with their month`() {
        val today = LocalDate.of(2027, 1, 10)
        fun range(span: Span) = Dates.of(span, today).let { "${it.from} ${it.to}" }
        assertEquals("2027-01-01 2027-01-10", range(Span.THIS_MONTH))
        assertEquals("2026-12-01 2026-12-31", range(Span.LAST_MONTH))
        assertEquals("2026-11-01 2027-01-10", range(Span.THREE_MONTHS))
        assertEquals("2027-01-01 2027-01-10", range(Span.THIS_YEAR))
        // A start after the end would match nothing.
        val moved = Dates.of(Span.LAST_MONTH, today).startingOn(LocalDate.of(2027, 1, 5))
        assertEquals(Dates(Span.CUSTOM, LocalDate.of(2027, 1, 5), LocalDate.of(2027, 1, 5)), moved)
    }
}
