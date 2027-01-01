package dev.djabari.growingexpensetracker.ui

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import calculation.DateRange
import calculation.Direction
import calculation.Kind
import calculation.Refusal
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.ui.form.usualLabel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Formatter
import java.util.Locale

fun LocalDate.formatted(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** As the phone writes it: 18:00 or 6:00 PM. */
@Composable
fun LocalTime.formatted(): String = formatted(LocalContext.current, LocalConfiguration.current.locales[0])

/** Outside of a screen. */
fun LocalTime.formatted(context: Context, locale: Locale): String =
    format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm"), locale))

/** Without saying anything twice: "Dec 1 – 31, 2026". */
@Composable
fun formattedRange(first: LocalDate, last: LocalDate): String {
    val context = LocalContext.current
    return remember(first, last, context) { context.formattedRange(first, last, DateUtils.FORMAT_SHOW_YEAR) }
}

/** Such as "Dec 1 – 31" or "Dec 20 – Jan 5". With years only if it could be mistaken for another time. */
fun DateRange.short(context: Context, today: LocalDate): String {
    val last = endExclusive.minusDays(1)
    val isClear = last < start.plusYears(1) && today.year in start.year..last.year
    if (!isClear) return context.formattedRange(start, last, DateUtils.FORMAT_SHOW_YEAR)
    if (start.year == last.year) return context.formattedRange(start, last, DateUtils.FORMAT_NO_YEAR)
    // Android always adds the years here, and they take the room of the name.
    val locale = context.resources.configuration.locales[0]
    val day = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    return "${start.format(day)} – ${last.format(day)}"
}

internal fun Context.formattedRange(first: LocalDate, last: LocalDate, year: Int = DateUtils.FORMAT_SHOW_YEAR): String {
    fun LocalDate.noon() = atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    return DateUtils.formatDateRange(this, Formatter(), first.noon(), last.noon(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or year, "UTC").toString()
}

fun LocalDate.shortMonth(): String = month.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())

fun LocalDate.monthAndYear(locale: Locale = Locale.getDefault()): String =
    format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMy"), locale))

/** With the day of the week, and the year only if it isn't this one: "Fri, Dec 25". */
fun LocalDate.withWeekday(today: LocalDate, locale: Locale = Locale.getDefault()): String {
    val parts = if (year == today.year) "EEEMMMd" else "EEEMMMdy"
    return format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, parts), locale))
}

@get:StringRes
internal val Direction.textId: Int get() = when (this) {
    Direction.INCOME -> R.string.income
    Direction.EXPENSE -> R.string.expense
    Direction.TRANSFER -> R.string.transfer
}

@Composable
fun Direction.text(): String = stringResource(textId)

@get:StringRes
internal val Kind.textId: Int get() = when (this) {
    Kind.DEFAULT -> R.string.kind_default
    Kind.UPCOMING -> R.string.kind_upcoming
    Kind.SUBSCRIPTION -> R.string.kind_subscription
    Kind.REPEATING -> R.string.kind_repeating
    Kind.LENT -> R.string.lent
    Kind.BORROWED -> R.string.borrowed
    Kind.REPAYMENT -> R.string.repayment
    Kind.CORRECTION -> R.string.correction
}

@Composable
fun Kind.text(): String = stringResource(textId)

@Composable
fun RepeatEvery.text(): String = stringResource(
    when (this) {
        RepeatEvery.DAY -> R.string.every_day
        RepeatEvery.WEEK -> R.string.every_week
        RepeatEvery.MONTH -> R.string.every_month
        RepeatEvery.YEAR -> R.string.every_year
    },
)

@Composable
fun Period.text(): String = stringResource(
    when (this) {
        Period.LAST_7_DAYS -> R.string.last_7_days
        Period.THIS_MONTH -> R.string.this_month
        Period.LAST_MONTH -> R.string.last_month
        Period.LAST_6_MONTHS -> R.string.last_6_months
        Period.THIS_YEAR -> R.string.this_year
        Period.ALL_TIME -> R.string.all_time
    },
)

/** Why a change was refused. The rest can't be caused from a form, so they only name the rule for a bug report. */
@Composable
fun refusalText(reason: Refusal): String = when (reason) {
    Refusal.AMOUNT_TOO_LARGE -> stringResource(R.string.amount_too_large)
    Refusal.MORE_THAN_LOAN -> stringResource(R.string.refused_more_than_loan)
    Refusal.LOAN_HAS_REPAYMENTS -> stringResource(R.string.refused_loan_has_repayments)
    Refusal.SOURCE_IN_USE -> stringResource(R.string.refused_source_in_use)
    Refusal.CATEGORY_IN_USE -> stringResource(R.string.refused_category_in_use)
    Refusal.CURRENCY_MISMATCH -> stringResource(R.string.refused_currency_mismatch)
    else -> stringResource(R.string.not_saved, reason.name)
}

/** What a component is called when it has no label of its own. */
@Composable
fun ComponentType.text(): String = when (this) {
    ComponentType.SOURCE_LIST -> stringResource(R.string.sources)
    ComponentType.NET_WORTH_CARD -> stringResource(R.string.net_worth)
    ComponentType.INCOME_EXPENSE_SUMMARY -> "${stringResource(R.string.income)} · ${stringResource(R.string.expenses)}"
    ComponentType.SPENDING_SUMMARY -> stringResource(R.string.spending)
    ComponentType.BUDGET_CARD -> stringResource(R.string.budget_post)
    ComponentType.NET_WORTH_CHART -> stringResource(R.string.net_worth_chart)
    ComponentType.CATEGORY_CHART -> stringResource(R.string.category_comparison)
    ComponentType.TRANSACTION_LIST -> stringResource(R.string.transactions)
    ComponentType.BILL_LIST -> stringResource(R.string.bills)
    ComponentType.LOAN_SUMMARY -> stringResource(R.string.loans)
    ComponentType.CATEGORY_LIST -> stringResource(R.string.categories)
    ComponentType.SECTION_HEADER -> stringResource(R.string.structure_header)
    ComponentType.FILTER_BAR -> stringResource(R.string.structure_filter)
    ComponentType.ACTION_BUTTON -> stringResource(R.string.structure_button)
    ComponentType.SETTING_SWITCH -> stringResource(R.string.structure_setting)
    ComponentType.DATA_TOOLS -> stringResource(R.string.your_data)
    ComponentType.BUDGET_PROGRESS -> stringResource(R.string.budget_progress)
    ComponentType.BUDGET_SPENDING -> stringResource(R.string.spending)
    ComponentType.BUDGET_CATEGORIES -> stringResource(R.string.by_category)
    ComponentType.BUDGET_PERIODS -> stringResource(R.string.periods)
    ComponentType.SOURCE_BALANCE -> stringResource(R.string.balance)
    ComponentType.SOURCE_ACTIONS -> "${stringResource(R.string.transfer)} · ${stringResource(R.string.correct_balance)}"
    ComponentType.SOURCE_CHART -> stringResource(R.string.balance_chart)
    ComponentType.CATEGORY_TOTAL -> stringResource(R.string.total)
    ComponentType.CATEGORY_MONTHS -> stringResource(R.string.by_month)
    else -> field().usualLabel()
}
