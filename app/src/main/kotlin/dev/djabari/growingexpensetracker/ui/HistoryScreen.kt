package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import calculation.DateRange
import calculation.Direction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.FilterType
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.USUAL_BUDGET_PAGE
import dev.djabari.growingexpensetracker.spec.span
import dev.djabari.growingexpensetracker.spec.sumOrNull
import dev.djabari.growingexpensetracker.spec.within
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import java.io.Serializable
import java.time.LocalDate
import kotlin.math.abs

/** One of the user's items that transactions are about. */
data class Subject(val entity: Entity, val id: Long) : Serializable

/** What [HistoryContent] is called. */
@Composable
internal fun historyTitle(filter: TransactionFilter, about: Subject?, book: Book): String = when {
    about != null -> when (about.entity) {
        Entity.SOURCE -> book.sourceNames[about.id]
        Entity.CATEGORY -> book.categoryNames[about.id]
        else -> book.budgetPostNames[about.id]
    }.orEmpty()
    filter.categoryId == TransactionFilter.UNCATEGORIZED -> stringResource(R.string.uncategorized)
    filter.direction == Direction.INCOME -> stringResource(R.string.income)
    filter.direction == Direction.EXPENSE -> stringResource(R.string.expenses)
    else -> stringResource(R.string.transactions)
}

/**
 * The transactions behind something that was tapped, such as a category in a chart: first the same amount as there, then
 * what it is made of. The app has this for every interface, even one without a history of its own. The filters start
 * with what was tapped and can be changed.
 */
@Composable
internal fun HistoryContent(
    start: TransactionFilter, about: Subject?, book: Book, money: Money, today: LocalDate, modifier: Modifier,
    /** How much of the bottom is under the tabs. */
    covered: Dp, onOpen: (Long) -> Unit, onPay: (Long) -> Unit, onTransfer: (source: Long) -> Unit, onCorrect: (source: Long) -> Unit,
    /** What is on the page of a budget. */
    budgetPage: (budget: Long) -> List<ComponentSpec> = { USUAL_BUDGET_PAGE },
) {
    val budget = about?.takeIf { it.entity == Entity.BUDGET }
    if (budget != null) {
        // It is gone right after it was deleted, while this is still on its way out.
        book.ledger.budgets.find { it.id == budget.id }?.let { BudgetContent(it, book, money, today, modifier, covered, onOpen, onPay, budgetPage(it.id)) }
        return
    }
    var filter by rememberSaveable { mutableStateOf(start) }
    val listing = remember(book, filter, today) { filter.listing(book, today) }
    // Bills aren't part of the sum, so they aren't counted next to it either.
    val found = remember(listing) { listing.days.flatMap { it.transactions } }
    val balance = about?.takeIf { it.entity == Entity.SOURCE }?.let { source -> remember(book.ledger, source) { book.balanceOrNull(source.id) } }
    // A screen about one source would make no sense with another one chosen, and budgets have a screen of their own.
    val filters = Feature.FILTERS - when (about?.entity) {
        Entity.SOURCE -> setOf(FilterType.SOURCE)
        Entity.CATEGORY -> setOf(FilterType.CATEGORY)
        else -> emptySet()
    }
    val sum = remember(found, book, filter) { book.sumOrNull(found, filter.currency(book)) ?: 0 }
    // A source is looked at in its own currency.
    val own = money.of(filter.currency(book))
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = LIST_END + covered)) {
        fun part(key: String, content: @Composable () -> Unit) = item(key) {
            Column(Modifier.padding(start = Space.edge, end = Space.edge, bottom = Space.gap)) { content() }
        }
        item("total") {
            Column(Modifier.padding(horizontal = Space.edge + 4.dp).padding(bottom = Space.gap)) {
                // Everything goes one way, so a sign would say nothing new.
                val oneWay = filter.direction != null || filter.budgetPostId != null
                BigAmount(
                    own.format(balance ?: if (oneWay) abs(sum) else sum), MaterialTheme.typography.headlineMedium, Modifier.fillMaxWidth(),
                )
                val count = pluralStringResource(R.plurals.transaction_count, found.size, found.size)
                Text(
                    listOfNotNull(
                        if (balance != null) stringResource(R.string.balance) else null,
                        balance?.let { inMain(it, own.currency, book, money) }, count,
                    ).joinToString(" · "),
                    color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (about != null && balance != null) {
            part("actions") {
                ActionTiles(
                    listOf(
                        Action(stringResource(R.string.transfer), R.drawable.ic_repeat) { onTransfer(about.id) },
                        Action(stringResource(R.string.correct_balance), R.drawable.ic_edit) { onCorrect(about.id) },
                    ),
                )
            }
            part("chart") { BalancePanel(about.id, book, own, today) }
        } else if (start.direction != null || about != null) {
            part("chart") { MonthsPanel(filter, start, book, own, today) { filter = it } }
        }
        item("filters") { FilterBar(book, filter, { filter = it }, Modifier.padding(bottom = Space.gap), filters) }
        transactionList("list", book, money, NO_LABEL, today, listing, isLast = true, isNarrowed = filter != start, onPay = onPay, onOpen = onOpen)
    }
}

/** Where the balance came from. */
@Composable
private fun BalancePanel(source: Long, book: Book, money: Money, today: LocalDate) {
    val points = remember(book.ledger, source, today) { book.balancePoints(source, today) }
    var chosen by remember(points) { mutableStateOf<Int?>(null) }
    Panel(stringResource(R.string.balance_chart)) {
        Column(Modifier.padding(horizontal = Space.edge)) {
            // Today's balance is already at the top.
            val shown = chosen?.let { points[it] }
            Text(
                if (shown == null) stringResource(R.string.chart_hint) else "${shown.date.formatted()}: ${money.format(shown.amount)}",
                color = if (shown == null) palette.mutedInk else palette.ink, style = MaterialTheme.typography.bodyMedium,
            )
            val summary = stringResource(
                R.string.balance_chart_summary, money.format(points.first().amount), points.first().date.formatted(),
                money.format(points.last().amount), points.last().date.formatted(),
            )
            LineChart(
                points.map { it.amount }, chosen, { chosen = it },
                Modifier.fillMaxWidth().padding(top = 12.dp).height(120.dp).semantics { contentDescription = summary },
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                AxisText(points.first().date.formatted())
                AxisText(points.last().date.formatted())
            }
        }
    }
}

/** The same total in each of the last months. Tapping one shows its transactions, and tapping it again goes back. */
@Composable
private fun MonthsPanel(
    filter: TransactionFilter, start: TransactionFilter, book: Book, money: Money, today: LocalDate, onChange: (TransactionFilter) -> Unit,
) {
    val months = remember(book, filter, today) { book.monthTotals(filter, today) }
    // A period such as "this month" is one of the columns, too.
    val range = filter.span.range(today)
    val chosen = months.indexOfFirst { (month, _) -> range == DateRange(month.atDay(1), month.plusMonths(1).atDay(1)) }.takeIf { it >= 0 }
    Panel(stringResource(R.string.by_month)) {
        ColumnChart(
            months.map { (month, amount) -> ChartColumn(month.atDay(1).shortMonth(), amount, "${month.atDay(1).monthAndYear()}: ${money.format(amount)}") },
            chosen,
            { index ->
                val month = months[index].first
                onChange(
                    if (index == chosen) filter.within(if (start.span.range(today) == range) Span() else start.span)
                    else filter.within(Span(from = month.atDay(1), until = month.atEndOfMonth())),
                )
            },
            Modifier.padding(horizontal = Space.edge),
        )
    }
}

/** Null right after the source was deleted, while this is still on its way out. */
private fun Book.balanceOrNull(id: Long): Long? = if (id in sourceNames) ledger.balance(id) else null
