package djabari.dev.growingexpensetracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import calculation.Direction
import calculation.Kind
import calculation.Refusal
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.RepeatEvery
import djabari.dev.growingexpensetracker.spec.Period
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun LocalDate.formatted(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
fun Direction.text(): String = stringResource(
    when (this) {
        Direction.INCOME -> R.string.income
        Direction.EXPENSE -> R.string.expense
        Direction.TRANSFER -> R.string.transfer
    },
)

@Composable
fun Kind.text(): String = stringResource(
    when (this) {
        Kind.DEFAULT -> R.string.kind_default
        Kind.UPCOMING -> R.string.kind_upcoming
        Kind.SUBSCRIPTION -> R.string.kind_subscription
        Kind.REPEATING -> R.string.kind_repeating
        Kind.LENT -> R.string.lent
        Kind.BORROWED -> R.string.borrowed
        Kind.REPAYMENT -> R.string.repayment
    },
)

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
    Refusal.CATEGORY_NOT_ACCEPTED -> stringResource(R.string.refused_category_not_accepted)
    Refusal.MORE_THAN_LOAN -> stringResource(R.string.refused_more_than_loan)
    Refusal.LOAN_HAS_REPAYMENTS -> stringResource(R.string.refused_loan_has_repayments)
    Refusal.SOURCE_IN_USE -> stringResource(R.string.refused_source_in_use)
    Refusal.CATEGORY_IN_USE -> stringResource(R.string.refused_category_in_use)
    else -> stringResource(R.string.not_saved, reason.name)
}
