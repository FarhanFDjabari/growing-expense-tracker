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
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.FilterType
import dev.djabari.growingexpensetracker.spec.Page
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.spec.TransactionFilter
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
    /** What the interface wants on the page of an item. */
    pageOf: (Page, id: Long?) -> List<ComponentSpec> = { page, _ -> page.usual },
) {
    val budget = about?.takeIf { it.entity == Entity.BUDGET }
    if (budget != null) {
        // It is gone right after it was deleted, while this is still on its way out.
        book.ledger.budgets.find { it.id == budget.id }?.let { BudgetContent(it, book, money, today, modifier, covered, onOpen, onPay, pageOf(Page.BUDGET, it.id)) }
        return
    }
    var filter by rememberSaveable { mutableStateOf(start) }
    val listing = remember(book, filter, today) { filter.listing(book, today) }
    // Bills aren't part of the sum, so they aren't counted next to it either.
    val found = remember(listing) { listing.days.flatMap { it.transactions } }
    val balance = about?.takeIf { it.entity == Entity.SOURCE }?.let { source -> remember(book.ledger, source) { book.balanceOrNull(source.id) } }
    val page = about?.let { Page.of(it.entity) }
    // A total has no page of its own in an interface, only what the app shows for it.
    val parts = if (page != null) pageOf(page, about.id) else TOTAL_PAGE.filter { it.type != ComponentType.CATEGORY_MONTHS || start.direction != null }
    val list = parts.find { it.type == ComponentType.TRANSACTION_LIST }
    // It shows less than what the amount at the top is made of.
    val shown = remember(book, filter, today, list?.limit) { if (list?.limit == null) listing else filter.copy(limit = list.limit).listing(book, today) }
    val bar = parts.find { it.type == ComponentType.FILTER_BAR }
    // A page about one source would make no sense with another one chosen.
    val filters = bar?.filters?.filter { it in (page?.filters ?: Feature.FILTERS) }?.ifEmpty { null } ?: page?.filters ?: Feature.FILTERS
    // Without the bar, nothing would say that this isn't everything, such as only one month.
    val isNarrow = filter.copy(sourceId = null, categoryId = null, onlyCounted = false, countLoans = false) != TransactionFilter()
    val sum = remember(found, book, filter) { book.sumOrNull(found, filter.currency(book)) ?: 0 }
    // A source is looked at in its own currency.
    val own = money.of(filter.currency(book))
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = LIST_END + covered)) {
        fun part(key: String, content: @Composable () -> Unit) = item(key) {
            Column(Modifier.padding(start = Space.edge, end = Space.edge, bottom = Space.gap)) { content() }
        }
        parts.forEach { wanted ->
            // The interface chooses the IDs, so they mustn't meet the ones of the list below.
            val key = "part-${wanted.id}"
            when (wanted.type) {
                ComponentType.SOURCE_BALANCE, ComponentType.CATEGORY_TOTAL -> item(key) { Total(filter, sum, balance, found.size, own, book, money) }
                ComponentType.SOURCE_ACTIONS -> if (about != null && balance != null) part(key) {
                    ActionTiles(
                        listOf(
                            Action(stringResource(R.string.transfer), R.drawable.ic_repeat) { onTransfer(about.id) },
                            Action(stringResource(R.string.correct_balance), R.drawable.ic_edit) { onCorrect(about.id) },
                        ),
                    )
                }
                ComponentType.SOURCE_CHART -> if (about != null && balance != null) part(key) { BalancePanel(about.id, book, own, today) }
                ComponentType.CATEGORY_MONTHS -> part(key) { MonthsPanel(filter, start, book, own, today) { filter = it } }
                ComponentType.FILTER_BAR -> item(key) { FilterBar(book, filter, { filter = it }, Modifier.padding(bottom = Space.gap), filters) }
                ComponentType.TRANSACTION_LIST -> Unit
                else -> wanted.label?.let { part(key) { SectionHeader(it) } }
            }
        }
        if (bar == null && isNarrow) item("filters") { FilterBar(book, filter, { filter = it }, Modifier.padding(bottom = Space.gap), filters) }
        if (list != null) {
            transactionList("list", book, money, list.label ?: NO_LABEL, today, shown, isLast = true, isNarrowed = filter != start, onPay = onPay, onOpen = onOpen)
        }
    }
}

/** What the app shows for a total that was tapped, such as the income of a month. */
private val TOTAL_PAGE = Page.CATEGORY.usual.map { if (it.type == ComponentType.FILTER_BAR) it.copy(filters = Feature.FILTERS) else it }

/** The same amount as where it was tapped. */
@Composable
private fun Total(filter: TransactionFilter, sum: Long, balance: Long?, count: Int, own: Money, book: Book, money: Money) {
    Column(Modifier.padding(horizontal = Space.edge + 4.dp).padding(bottom = Space.gap)) {
        // Everything goes one way, so a sign would say nothing new.
        val oneWay = filter.direction != null || filter.budgetPostId != null
        BigAmount(own.format(balance ?: if (oneWay) abs(sum) else sum), MaterialTheme.typography.headlineMedium, Modifier.fillMaxWidth())
        Text(
            listOfNotNull(
                if (balance != null) stringResource(R.string.balance) else null,
                balance?.let { inMain(it, own.currency, book, money) }, pluralStringResource(R.plurals.transaction_count, count, count),
            ).joinToString(" · "),
            color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium,
        )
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
