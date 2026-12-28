package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.DateRange
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.USUAL_BUDGET_PAGE
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalDate

/**
 * Everything about one budget in one period: how it is doing, how it got there, on what, how that compares to other
 * periods, and the expenses themselves. Choosing a category narrows the chart and the expenses to it.
 */
@Composable
internal fun BudgetContent(
    post: BudgetPost, book: Book, main: Money, today: LocalDate, modifier: Modifier,
    /** How much of the bottom is under the tabs. */
    covered: Dp, onOpen: (Long) -> Unit, onPay: (Long) -> Unit,
    /** What the interface wants on it, in this order. A list of the expenses always comes last, or nobody would get to what is below it. */
    parts: List<ComponentSpec> = USUAL_BUDGET_PAGE,
) {
    val money = main.of(post.currency)
    // Any day in the period, so it stays the right one when the budget is changed.
    var day by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var category by rememberSaveable { mutableStateOf<Long?>(null) }
    val period = day?.let { post.periodOn(it) } ?: remember(post, today) { post.currentPeriod(today) }
    val expenses = remember(book.ledger, post, period) { book.countedIn(post, period) }
    val totals = remember(expenses, book) {
        expenses.groupBy { it.categoryId }.map { (id, all) -> id to book.sumOf(all, post.currency) }.sortedByDescending { it.second }
    }
    val shownCategory = category?.takeIf { wanted -> totals.any { (it.first ?: TransactionFilter.UNCATEGORIZED) == wanted } }
    val filter = TransactionFilter(
        budgetPostId = post.id, categoryId = shownCategory, from = period.start, until = period.endExclusive.minusDays(1),
        onlyCounted = true, countLoans = book.settings?.countLoansInTotals == true,
    )

    val list = parts.find { it.type == ComponentType.TRANSACTION_LIST }
    val listing = remember(book, filter, today, list) { filter.copy(limit = list?.limit).listing(book, today) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = LIST_END + covered)) {
        fun part(key: String, content: @Composable () -> Unit) = item(key) {
            Column(Modifier.padding(start = Space.edge, end = Space.edge, bottom = Space.gap)) { content() }
        }
        // Each is only there if it has something to show. The interface chooses the IDs, so they mustn't meet the ones of the list below.
        parts.forEach { wanted ->
            when (wanted.type) {
                ComponentType.BUDGET_PROGRESS -> part("part-${wanted.id}") {
                    Panel(label = null) {
                        PeriodSwitch(post, period, today) { day = it.start }
                        BudgetProgress(book.budgetPace(post, period, today), money)
                    }
                }
                ComponentType.BUDGET_SPENDING -> if (expenses.isNotEmpty()) part("part-${wanted.id}") { SpendingPanel(post, period, expenses, shownCategory, book, money, today) }
                ComponentType.BUDGET_CATEGORIES -> if (totals.size > 1) part("part-${wanted.id}") {
                    Panel(stringResource(R.string.by_category)) {
                        CategoryDonut(book, money, totals, shownCategory, { if (it >= 0) category = if (it == shownCategory) null else it }, onOpen = null)
                        CategoryBars(
                            book, money, totals, { id -> (id ?: TransactionFilter.UNCATEGORIZED).let { category = if (it == shownCategory) null else it } },
                            selected = setOfNotNull(shownCategory).map { chosen -> chosen.takeIf { it != TransactionFilter.UNCATEGORIZED } }.toSet(),
                        )
                    }
                }
                ComponentType.BUDGET_PERIODS -> if (post.cycle != BudgetCycle.ONCE) {
                    // Around the shown one, so going back in time moves them along only when needed.
                    val latest = post.currentPeriod(today)
                    val recent = post.periodsUntil(latest, 6)
                    val periods = if (period in recent) recent else post.periodsUntil(period, 6)
                    if (periods.size > 1) part("part-${wanted.id}") { PeriodsPanel(post, periods, period, book, money) { day = it.start } }
                }
                ComponentType.TRANSACTION_LIST -> Unit
                else -> wanted.label?.let { part("part-${wanted.id}") { SectionHeader(it) } }
            }
        }
        if (list != null) transactionList("list", book, main, list.label, today, listing, isLast = true, onPay = onPay, onOpen = onOpen)
    }
}

/** The dates, and the periods before and after them. A budget with dates of its own has no others. */
@Composable
private fun PeriodSwitch(post: BudgetPost, period: DateRange, today: LocalDate, onChange: (DateRange) -> Unit) {
    val dates = formattedRange(period.start, period.endExclusive.minusDays(1))
    if (post.cycle == BudgetCycle.ONCE) {
        Text(dates, Modifier.padding(horizontal = Space.edge).padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
        return
    }
    val before = post.periodBefore(period)
    val after = post.periodAfter(period, today)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ before?.let(onChange) }, enabled = before != null) {
            Icon(painterResource(R.drawable.ic_before), stringResource(R.string.period_before))
        }
        Text(dates, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        IconButton({ after?.let(onChange) }, enabled = after != null) {
            Icon(painterResource(R.drawable.ic_open), stringResource(R.string.period_after))
        }
    }
}

/** What was spent up to each day, against the limit and the period before. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpendingPanel(
    post: BudgetPost, period: DateRange, expenses: List<Transaction>, category: Long?, book: Book, money: Money, today: LocalDate,
) {
    fun List<Transaction>.shown() = if (category == null) this else filter { (it.categoryId ?: TransactionFilter.UNCATEGORIZED) == category }
    val spent = remember(expenses, category, today, book) { book.runningTotal(expenses.shown(), period, maxOf(period.start, today), post.currency) }
    val earlier = remember(book, post, period, category) {
        post.periodBefore(period)?.let { book.runningTotal(book.countedIn(post, it).shown(), it, it.endExclusive, post.currency) }.orEmpty().takeIf { it.lastOrNull() != 0L }.orEmpty()
    }
    var chosen by remember(spent) { mutableStateOf<Int?>(null) }
    val at = chosen ?: spent.lastIndex
    val name = if (category == null) null else book.categoryNames[category] ?: stringResource(R.string.uncategorized)
    Panel(listOfNotNull(stringResource(R.string.spending), name).joinToString(" · ")) {
        Column(Modifier.padding(horizontal = Space.edge)) {
            BigAmount(money.format(spent[at]), MaterialTheme.typography.headlineSmall, Modifier.fillMaxWidth())
            Text(
                stringResource(R.string.until, period.start.plusDays(at.toLong()).formatted()),
                color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
            )
            if (earlier.isNotEmpty()) {
                // A shorter month before this one was over by then.
                Text(
                    stringResource(R.string.before_by_then, money.format(earlier[at.coerceAtMost(earlier.lastIndex)])),
                    color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
                )
            }
            val summary = stringResource(R.string.spending_summary, money.format(spent.last()), money.format(post.limit))
            LineChart(
                spent, chosen, { chosen = it }, Modifier.fillMaxWidth().padding(top = 12.dp).height(150.dp).semantics { contentDescription = summary },
                before = earlier, level = post.limit.takeIf { category == null }, slots = maxOf(period.days, earlier.size), fromZero = true,
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                AxisText(period.start.formatted())
                AxisText(period.endExclusive.minusDays(1).formatted())
            }
            FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(4.dp)) {
                LineKey(stringResource(R.string.this_period), palette.primary)
                if (earlier.isNotEmpty()) LineKey(stringResource(R.string.period_before), palette.mutedInk.copy(alpha = 0.55f))
                if (category == null) LineKey(stringResource(R.string.limit_of, money.short(post.limit)), palette.mutedInk, dashed = true)
            }
        }
    }
}

/** The last periods next to each other, to compare them and to go to one. */
@Composable
private fun PeriodsPanel(post: BudgetPost, periods: List<DateRange>, shown: DateRange, book: Book, money: Money, onChange: (DateRange) -> Unit) {
    val spent = remember(book, post, periods) { periods.map { period -> book.sum(post.currency) { it.budgetSpent(post.id, period, book.countLoans) } } }
    Panel(stringResource(R.string.periods)) {
        Column(Modifier.padding(horizontal = Space.edge)) {
            Text(
                stringResource(R.string.average, money.format(spent.sum() / spent.size)), Modifier.padding(bottom = 12.dp),
                color = palette.mutedInk, style = MaterialTheme.typography.bodySmall,
            )
            ColumnChart(
                periods.mapIndexed { index, period ->
                    val dates = formattedRange(period.start, period.endExclusive.minusDays(1))
                    val label = if (post.cycle == BudgetCycle.YEARLY) "${period.start.year}" else period.start.shortMonth()
                    ChartColumn(label, spent[index], "$dates: ${money.format(spent[index])}")
                },
                periods.indexOf(shown).takeIf { it >= 0 }, { onChange(periods[it]) }, level = post.limit,
            )
        }
    }
}
