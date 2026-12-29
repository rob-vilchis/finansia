package app.finansia.ui

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val Mexico: Locale = Locale.forLanguageTag("es-MX")

private val fullDay = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Mexico)
private val fullDayAndYear = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Mexico)
private val monthAndYear = DateTimeFormatter.ofPattern("MMMM yyyy", Mexico)
private val shortDay = DateTimeFormatter.ofPattern("d MMM yyyy", Mexico)
private val onlyMonth = DateTimeFormatter.ofPattern("LLLL", Mexico)
private val clock = DateTimeFormatter.ofPattern("HH:mm", Mexico)
private val dayAndClock = DateTimeFormatter.ofPattern("d MMM, HH:mm", Mexico)

/** "$1,250.50". */
fun money(amount: BigDecimal): String {
    // Not the locale's currency format: some phones write it "MXN 1,250.50".
    val digits = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(amount.abs())
    return if (amount.signum() < 0) "−$$digits" else "$$digits"
}

/** "$1,251", for charts and summaries. */
fun roundMoney(amount: BigDecimal): String {
    val digits = NumberFormat.getIntegerInstance(Locale.US).format(amount.abs())
    return if (amount.signum() < 0) "−$$digits" else "$$digits"
}

/** Below one percent still shows as something. */
fun percent(share: Float): String = if (share > 0f && share < 0.01f) "<1%" else "${(share * 100).roundToInt()}%"

fun dayTitle(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Hoy"
    today.minusDays(1) -> "Ayer"
    else -> (if (day.year == today.year) fullDay else fullDayAndYear).format(day).sentence()
}

fun longDate(day: LocalDate): String = fullDayAndYear.format(day)

/** "24 dic 2026", where half the screen has to do. */
fun shortDate(day: LocalDate): String = shortDay.format(day).replace(".", "")

fun monthTitle(month: YearMonth): String = monthAndYear.format(month).sentence()

/** "Diciembre", and the year only when it isn't this one. */
fun monthName(month: YearMonth, today: YearMonth = YearMonth.now()): String =
    if (month.year == today.year) onlyMonth.format(month).sentence() else monthTitle(month)

fun time(moment: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    clock.format(moment.atZone(zone))

fun dayAndTime(moment: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    dayAndClock.format(moment.atZone(zone))

private fun String.sentence() = replaceFirstChar { it.titlecase(Mexico) }
