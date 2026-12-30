package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.DateRange
import calculation.Direction
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.RollingAmount
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.opens
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a period cost, and what stands out in it. */
class Spending(
    val total: Long, val count: Int,
    /** Of the days that have passed. */
    val perDay: Long,
    val largest: Transaction?,
    /** The category that cost the most, or null for what has none, and how much. */
    val most: Pair<Long?, Long>?,
    /** How much more than in the same days of the period before. Null if there is nothing to compare with. */
    val more: Long?,
    /** Whether the period is over, so all of it was compared. */
    val isOver: Boolean,
)

fun Book.spending(span: Span, today: LocalDate): Spending {
    val expenses = ledger.transactions.filter { it.direction == Direction.EXPENSE && ledger.counts(it, countLoans) }
    fun during(range: DateRange?) = if (range == null) expenses else expenses.filter { it.date in range }
    val all = during(span.range(today))
    // Something dated later than today has no part in what a day costs until now.
    val until = sumOf(all.filter { it.date <= today })
    val start = span.passed(today)?.start ?: until.takeIf { it > 0 }?.let { all.minOf { it.date } }
    val end = span.passed(today)?.endExclusive ?: today.plusDays(1)
    val days = if (start == null) 1 else ChronoUnit.DAYS.between(start, end).coerceAtLeast(1)
    val before = span.before(today)?.let(::during).orEmpty()
    return Spending(
        sumOf(all), all.size, until / days, all.maxByOrNull { rates.convert(it.amount, currencyOf(it), main) ?: 0 },
        all.groupBy { it.categoryId }.mapValues { (_, some) -> sumOf(some) }.maxByOrNull { it.value }?.toPair(),
        if (before.isEmpty()) null else until - sumOf(before),
        isOver = span.range(today)?.let { it.endExclusive <= today.plusDays(1) } == true,
    )
}

/** What a category is of everything, in whole percent. One function, so a category has the same share wherever it is shown. */
internal fun percent(part: Long, whole: Long): Int = (part.toDouble() / whole * 100).roundToInt()

/** The total of a period in words: more or less than before, what a day costs, and what it mostly went to. */
@Composable
fun SpendingSummary(
    book: Book, money: Money, label: String, today: LocalDate, span: Span, corner: @Composable () -> Unit,
    onOpen: () -> Unit, onTransaction: (Long) -> Unit, onCategory: (Long?) -> Unit,
) {
    val spending = remember(book, span, today) { book.spending(span, today) }
    Panel(label, corner = corner) {
        Column(Modifier.fillMaxWidth().opens(RectangleShape, onClick = onOpen).padding(horizontal = Space.edge).padding(bottom = 8.dp)) {
            RollingAmount(spending.total, money::format, MaterialTheme.typography.displaySmall, Modifier.fillMaxWidth())
            val more = spending.more
            val before = stringResource(
                when (span) {
                    Span(Period.THIS_MONTH) -> R.string.before_this_month
                    Span(Period.LAST_MONTH) -> R.string.before_last_month
                    Span(Period.THIS_YEAR) -> R.string.before_this_year
                    else -> R.string.before_others
                },
            )
            val compared = when {
                more == null -> null
                more == 0L -> stringResource(R.string.same_as_before, before)
                else -> stringResource(
                    if (spending.isOver) (if (more > 0) R.string.more_than_before else R.string.less_than_before)
                    else if (more > 0) R.string.more_than_by_now else R.string.less_than_by_now,
                    money.short(abs(more)), before,
                )
            }
            Text(
                listOfNotNull(pluralStringResource(R.plurals.expense_count, spending.count, spending.count), compared).joinToString(" · "),
                color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (spending.count == 0) return@Panel
        ItemRow(stringResource(R.string.per_day), value = money.short(spending.perDay)) { IconTile(R.drawable.ic_calendar) }
        spending.most?.let { (category, amount) ->
            val name = category?.let { book.categoryNames[it] } ?: stringResource(R.string.uncategorized)
            ItemRow(
                stringResource(R.string.most_on, name), value = money.format(amount),
                details = stringResource(R.string.share_of_spending, percent(amount, spending.total)), onClick = { onCategory(category) },
            ) { if (category != null) LetterTile(name, category) else IconTile(R.drawable.ic_budget) }
        }
        spending.largest?.let { largest ->
            val name = largest.categoryId?.let { book.categoryNames[it] } ?: stringResource(R.string.uncategorized)
            ItemRow(
                stringResource(R.string.largest_expense), value = money.of(book.currencyOf(largest)).format(largest.amount),
                details = listOfNotNull(book.details[largest.id]?.notes?.takeIf { it.isNotBlank() } ?: name, largest.date.formatted()).joinToString(" · "),
                onClick = { onTransaction(largest.id) },
            ) { IconTile(R.drawable.ic_money_out) }
        }
    }
}
