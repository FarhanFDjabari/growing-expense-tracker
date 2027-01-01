package dev.djabari.growingexpensetracker.summary

import android.content.Context
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import android.text.format.DateFormat
import androidx.annotation.StringRes
import calculation.Direction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Rates
import dev.djabari.growingexpensetracker.ui.monthAndYear
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The texts and dates of a [Summary], in the language of the app, the same for each kind of file. */
internal class SummaryWords(private val context: Context) {
    val locale: Locale = context.resources.configuration.locales[0]
    private val dayAndMonth = pattern("MMMd")
    private val month = pattern("LLL")

    operator fun get(@StringRes id: Int, vararg values: Any): String = context.resources.getString(id, *values)

    /** "#" is the number, for a text that is only finished later. */
    fun transactions(count: Int): String = context.resources.getQuantityString(R.plurals.transaction_count, count, count).replaceFirst("$count", "#")

    /** Without saying anything twice. Android's own way to write one always uses the language of the phone, also if the app has another. */
    fun period(summary: Summary): String {
        fun LocalDate.noon() = atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return DateIntervalFormat.getInstance("yMMMd", locale).apply { timeZone = TimeZone.GMT_ZONE }.format(DateInterval(summary.first.noon(), summary.last.noon()))
    }
    fun date(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

    /** Without the year, under a heading that has it. */
    fun day(date: LocalDate): String = date.format(dayAndMonth)
    fun month(date: LocalDate): String = date.monthAndYear(locale)

    fun name(part: Summary.Part, of: Summary.Parts): String = when (of) {
        Summary.Parts.DAYS -> date(part.first)
        Summary.Parts.MONTHS -> month(part.first)
        Summary.Parts.YEARS -> "${part.first.year}"
    }

    /** Under a bar. */
    fun short(part: Summary.Part, of: Summary.Parts): String = when (of) {
        Summary.Parts.DAYS -> "${part.first.dayOfMonth}"
        Summary.Parts.MONTHS -> part.first.format(month)
        Summary.Parts.YEARS -> "${part.first.year}"
    }

    fun byCategory(direction: Direction) = this[if (direction == Direction.INCOME) R.string.summary_income_by else R.string.summary_expenses_by]

    fun about(loan: Summary.Loan, amount: String): String =
        listOf(loan.about, this[if (loan.isLent) R.string.summary_lent_on else R.string.summary_borrowed_on, amount, date(loan.date)]).filter { it.isNotEmpty() }.joinToString(" · ")

    fun rate(rate: BigDecimal): String = rate.round(MathContext(7)).stripTrailingZeros().toPlainString()

    /** What someone who didn't make it has to know about the numbers. */
    fun notes(summary: Summary): List<String> = buildList {
        add(this@SummaryWords[R.string.summary_note_source])
        add(this@SummaryWords[R.string.summary_note_start])
        add(this@SummaryWords[R.string.summary_note_unpaid])
        add(this@SummaryWords[if (summary.countsLoans) R.string.summary_note_loans_counted else R.string.summary_note_loans_apart])
        if (summary.rates.values.any { it != null }) {
            val from = summary.ratesFrom?.takeIf { it != Rates.LONG_AGO }
            add(if (from == null) this@SummaryWords[R.string.summary_rates_own] else this@SummaryWords[R.string.summary_rates_from, date(from)])
        }
        summary.rates.filterValues { it == null }.keys.takeIf { it.isNotEmpty() }?.let { add(this@SummaryWords[R.string.summary_rate_missing, it.joinToString()]) }
    }

    private fun pattern(parts: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, parts), locale)
}
