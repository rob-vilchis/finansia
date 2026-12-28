package app.finansia.core.ledger

import app.finansia.core.api.Category
import app.finansia.core.api.Movement
import app.finansia.core.api.MovementType
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

data class MonthTotals(val month: YearMonth, val income: BigDecimal, val expenses: BigDecimal)

data class CategoryTotal(val name: String, val total: BigDecimal)

enum class BudgetState { OK, NEAR, OVER }

/** What a category spent in a month next to its budget, when it has one. */
data class CategoryMonth(val category: Category, val spent: BigDecimal) {
    val budget: BigDecimal? = category.budget?.takeIf { it.signum() > 0 && category.type == MovementType.EXPENSE }

    /** 1.0 is the whole budget. */
    val share: Float? = budget?.let { spent.toFloat() / it.toFloat() }

    val state: BudgetState? = budget?.let {
        when {
            spent > it -> BudgetState.OVER
            spent >= it * NEAR_SHARE -> BudgetState.NEAR
            else -> BudgetState.OK
        }
    }

    private companion object {
        val NEAR_SHARE = BigDecimal("0.75")
    }
}

data class CategoryHistory(
    val movements: List<Movement>,
    val total: BigDecimal,
    /** Over the months that have any movement, like the website. */
    val monthlyAverage: BigDecimal,
)

data class MovementFilter(
    val search: String = "",
    val type: MovementType? = null,
    val category: String? = null,
    val account: String? = null,
) {
    val isActive get() = search.isNotBlank() || type != null || category != null || account != null
}

/** Everything the screens work out from the list of movements, so it also works offline. */
object Ledger {
    /**
     * The day a movement belongs to. Statement rows and dates without a time
     * are stored as midnight UTC, which is still the day before in Mexico;
     * everything else is a real moment and goes by the phone's clock.
     */
    fun dayOf(movement: Movement, zone: ZoneId): LocalDate {
        val utc = movement.date.atOffset(ZoneOffset.UTC)
        return if (utc.toLocalTime() == LocalTime.MIDNIGHT) {
            utc.toLocalDate()
        } else {
            movement.date.atZone(zone).toLocalDate()
        }
    }

    /** The moment for a day and time picked on screen, so that [dayOf] gives that day back. */
    fun momentOf(day: LocalDate, time: LocalTime, zone: ZoneId): Instant {
        val moment = day.atTime(time).atZone(zone).toInstant()
        // Exactly 6:00 PM in Mexico is midnight UTC, which would read as a date without a time.
        val looksDateOnly = moment.atOffset(ZoneOffset.UTC).toLocalTime() == LocalTime.MIDNIGHT
        return if (looksDateOnly) moment.plusSeconds(1) else moment
    }

    fun byDay(movements: List<Movement>, zone: ZoneId): List<Pair<LocalDate, List<Movement>>> =
        movements.groupBy { dayOf(it, zone) }
            .toSortedMap(reverseOrder())
            .map { (day, list) -> day to list.sortedByDescending { it.date } }

    fun totals(movements: List<Movement>, month: YearMonth, zone: ZoneId): MonthTotals {
        val inMonth = movements.filter { YearMonth.from(dayOf(it, zone)) == month }
        return MonthTotals(
            month,
            income = inMonth.sum(MovementType.INCOME),
            expenses = inMonth.sum(MovementType.EXPENSE),
        )
    }

    /** [count] months ending in [last], oldest first. */
    fun history(movements: List<Movement>, last: YearMonth, count: Int, zone: ZoneId): List<MonthTotals> {
        val byMonth = movements.groupBy { YearMonth.from(dayOf(it, zone)) }
        return (count - 1L downTo 0L).map { back ->
            val month = last.minusMonths(back)
            val list = byMonth[month].orEmpty()
            MonthTotals(month, list.sum(MovementType.INCOME), list.sum(MovementType.EXPENSE))
        }
    }

    /** Spending by category in a month, largest first. */
    fun spending(movements: List<Movement>, month: YearMonth, zone: ZoneId): List<CategoryTotal> =
        spending(movements, month.atDay(1), month.atEndOfMonth(), zone)

    /** Spending by category between two days, both included. */
    fun spending(movements: List<Movement>, from: LocalDate, to: LocalDate, zone: ZoneId): List<CategoryTotal> =
        movements
            .filter { it.type == MovementType.EXPENSE && dayOf(it, zone) in from..to }
            .groupBy { it.categoryName ?: NO_CATEGORY }
            .map { (name, list) -> CategoryTotal(name, list.sum(MovementType.EXPENSE)) }
            .sortedByDescending { it.total }

    /** Every category with its month, the one that spent most first. */
    fun categoryMonths(
        categories: List<Category>,
        movements: List<Movement>,
        month: YearMonth,
        zone: ZoneId,
    ): List<CategoryMonth> {
        val spent = spending(movements, month, zone).associate { it.name to it.total }
        return categories
            .map { CategoryMonth(it, if (it.type == MovementType.EXPENSE) spent[it.name] ?: BigDecimal.ZERO else BigDecimal.ZERO) }
            .sortedWith(compareByDescending<CategoryMonth> { it.spent }.thenBy { normalize(it.category.name) })
    }

    fun categoryHistory(category: Category, movements: List<Movement>, zone: ZoneId): CategoryHistory {
        val own = movements.filter { it.categoryName == category.name }.sortedByDescending { it.date }
        val total = own.fold(BigDecimal.ZERO) { sum, movement -> sum + movement.amount.abs() }
        val months = own.map { YearMonth.from(dayOf(it, zone)) }.distinct().size
        val average = if (months == 0) BigDecimal.ZERO else total.divide(months.toBigDecimal(), 2, RoundingMode.HALF_UP)
        return CategoryHistory(own, total, average)
    }

    /** How a name is compared, so "cafe" and "Café " count as the same. */
    fun sameName(one: String, other: String) = normalize(one) == normalize(other)

    fun matches(name: String, search: String) = normalize(search) in normalize(name)

    fun filter(movements: List<Movement>, filter: MovementFilter): List<Movement> {
        val words = normalize(filter.search).split(' ').filter { it.isNotEmpty() }
        return movements.filter { movement ->
            (filter.type == null || movement.type == filter.type) &&
                (filter.category == null || movement.categoryName == filter.category) &&
                // Either side, so transfers show under both accounts.
                (
                    filter.account == null ||
                        movement.sourceAccountName == filter.account ||
                        movement.targetAccountName == filter.account
                    ) &&
                words.all { it in movement.searchable() }
        }
    }

    const val NO_CATEGORY = "Sin categoría"

    private fun List<Movement>.sum(type: MovementType): BigDecimal =
        filter { it.type == type }.fold(BigDecimal.ZERO) { total, movement -> total + movement.amount.abs() }

    private fun Movement.searchable() = normalize(
        listOfNotNull(description, categoryName, sourceAccountName, targetAccountName, amount.toPlainString())
            .joinToString(" "),
    )

    private fun normalize(value: String) =
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .trim()
}
