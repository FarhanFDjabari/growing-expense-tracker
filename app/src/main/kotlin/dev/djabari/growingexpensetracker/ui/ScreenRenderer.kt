package dev.djabari.growingexpensetracker.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.BillStatus
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.FilterType
import dev.djabari.growingexpensetracker.spec.FormSpec
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.Listing
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.ScreenSpec
import dev.djabari.growingexpensetracker.spec.Span
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.namesOf
import dev.djabari.growingexpensetracker.spec.showsEverything
import dev.djabari.growingexpensetracker.spec.within
import dev.djabari.growingexpensetracker.ui.design.EmptyText
import dev.djabari.growingexpensetracker.ui.design.Link
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.PanelHeader
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.form.Field
import dev.djabari.growingexpensetracker.ui.form.FormItem
import dev.djabari.growingexpensetracker.ui.form.SearchInput
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What components can make happen. */
class ScreenActions(
    /** What a button of the interface opens. */
    val link: (screenId: String) -> Link,
    /** Leads to all of a feature, for what the screen [from] shows only in part. Null if it is on that screen. */
    val whole: (Feature, from: String, TransactionFilter?) -> Link?,
    /** The link of components that can add something. */
    val addLink: (Entity, startKind: Kind?) -> Link,
    /** Opens the complete built-in form. Without an id it adds a new item. */
    val edit: (Entity, id: Long?) -> Unit,
    /** Shows the transactions that match, and lets the user edit the item they are about. */
    val history: (TransactionFilter, about: Subject?) -> Unit,
    val payBill: (id: Long) -> Unit,
    /** Asks whether to leave out this bill of a subscription. */
    val skipBill: (id: Long) -> Unit,
    /** Records that [loan] was paid back, with what is left of it filled in. */
    val repay: (loan: Transaction, left: Long) -> Unit,
    /** To the reminders of bills. Null if there are some already. */
    val remind: (() -> Unit)?,
    val setCountLoans: (Boolean) -> Unit,
    /** Adds everything up in another currency. */
    val showIn: (currency: String) -> Unit,
    /** The answer to an `ask_user` parameter. */
    val pick: (ComponentSpec, Parameter, ItemRef) -> Unit,
    /** The form on a screen of this interface, if it is one. */
    val form: (screenId: String) -> FormSpec?,
    val data: DataActions,
)

/** Why the user comes to a screen, if it isn't just to look at it. */
class Arrival(
    /** The feature that was asked for. The screen scrolls to it. */
    val feature: Feature,
    /** What its list should show. Null leaves it as it is. */
    val filter: TransactionFilter? = null,
    /** Starts typing in the search. */
    val searches: Boolean = false,
)

/** Shows a normal screen of the interface spec. The spec is valid, so nothing it needs is missing. */
@Composable
fun ScreenContent(
    screen: ScreenSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions, modifier: Modifier = Modifier,
    /** How much of the bottom is under the tabs. */
    covered: Dp = 0.dp,
    arrival: Arrival? = null,
    onArrived: () -> Unit = {},
    /** The user tapped the tab they are on. */
    toTop: Boolean = false,
    onTop: () -> Unit = {},
    /** Whether a button of this interface that adds a transaction is in view. */
    onOwnAddButton: (inView: Boolean) -> Unit = {},
) {
    val listFilter = screen.components.find { it.type == ComponentType.TRANSACTION_LIST }?.filter()
    // Starts as what the list on this screen shows, and is changed by a filter bar.
    var filter by rememberSaveable(listFilter) { mutableStateOf(listFilter ?: TransactionFilter()) }
    val ownFilterBar = screen.components.any { it.type == ComponentType.FILTER_BAR }
    // Everything ever recorded is of no use without a way to find something in it, whatever the layout says.
    val addsFilterBar = !ownFilterBar && screen.components.any { it.showsEverything }
    val canSearch = remember(screen) { Feature.HISTORY.homeIn(screen) != null }
    val search = remember { FocusRequester() }
    // Worked out in the background when something changes, because a long history takes a moment.
    fun listedDays(filter: TransactionFilter) =
        screen.components.filter { it.type == ComponentType.TRANSACTION_LIST }
            .associate { list ->
                val all = (if (ownFilterBar || (addsFilterBar && list.showsEverything)) filter else list.filter()).listing(book, today)
                // Next to the bills themselves, a short list doesn't need them again.
                list.id to if (list.limit != null && screen.components.any { it.type == ComponentType.BILL_LIST }) Listing(emptyList(), all.days, all.currency) else all
            }
    var days by remember(screen) { mutableStateOf(listedDays(filter)) }
    var isFirst by remember(screen) { mutableStateOf(true) }
    LaunchedEffect(screen, book, filter, today) {
        if (!isFirst) days = withContext(Dispatchers.Default) { listedDays(filter) }
        isFirst = false
    }

    val groups = screen.components.groupActions()
    val offered = remember(screen) { screen.components.mapNotNull { it.opens }.toSet() }
    val list = rememberLazyListState()
    // At the top, the list stays there when the layout changes. It would otherwise hold on to its first item, and what
    // came above that would be out of sight.
    val order = screen.components.map { it.id }
    val shownOrder = remember { arrayOf(order) }
    SideEffect {
        if (shownOrder[0] != order && list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
        shownOrder[0] = order
    }
    val density = LocalDensity.current
    val hidden by rememberUpdatedState(covered)
    LaunchedEffect(screen) {
        val adding = groups.filter { group -> group.any { it.type == ComponentType.ACTION_BUTTON && actions.adds(it.opens!!) } }
            .map { it.first().id }
        snapshotFlow {
            val end = list.layoutInfo.viewportEndOffset - with(density) { hidden.roundToPx() }
            list.layoutInfo.visibleItemsInfo.any { it.key in adding && it.offset < end }
        }.collect { onOwnAddButton(it) }
    }

    LaunchedEffect(arrival) {
        if (arrival == null) return@LaunchedEffect
        if (arrival.filter != null) filter = arrival.filter
        val wanted = arrival.feature.homeIn(screen)
        // The search is above the list.
        val bar = screen.components.find { it.type == ComponentType.FILTER_BAR }
        val target = if (arrival.feature == Feature.HISTORY && bar != null) bar else wanted
        val before = groups.takeWhile { group -> group.none { it.id == target?.id } }
        list.scrollToItem(before.sumOf { it.first().itemCount(book, days) })
        if (arrival.searches) {
            // It has to be there before it can be typed in.
            withFrameNanos {}
            search.requestFocus()
        }
        onArrived()
    }

    LaunchedEffect(toTop) {
        if (!toTop) return@LaunchedEffect
        try {
            list.animateScrollToItem(0)
        } finally {
            // Also if the user stops it with a finger.
            onTop()
        }
    }

    LazyColumn(
        modifier.fillMaxSize(), list,
        // The last row can be scrolled above the add button.
        contentPadding = PaddingValues(top = 8.dp, bottom = LIST_END + covered),
    ) {
        // The rows of a list touch each other and chips scroll to the edges, so every item brings its own space.
        fun part(key: String, content: @Composable () -> Unit) =
            item(key) { Box(Modifier.animateItem().padding(start = Space.edge, end = Space.edge, bottom = Space.gap)) { content() } }

        fun filterBar(key: String, types: List<FilterType>) = item(key) {
            Column(Modifier.animateItem().padding(bottom = Space.gap), Arrangement.spacedBy(Space.gap)) {
                if (canSearch) {
                    SearchInput(filter.search, { filter = filter.copy(search = it) }, Modifier.padding(horizontal = Space.edge).focusRequester(search))
                }
                FilterBar(book, filter, { filter = it }, types = types)
            }
        }

        groups.forEach { group ->
            val component = group.first()
            val asked = component.items().entries.find { it.value == ItemRef.AskUser }?.key
            when {
                asked != null -> part(component.id) { AskUser(component, asked, book, actions) }
                group.size > 1 -> part(component.id) {
                    ActionTiles(group.map { action -> actions.link(action.opens!!).let { Action(action.label!!, it.actionIcon, it.onHold, it.open) } })
                }
                component.type == ComponentType.TRANSACTION_LIST -> {
                    if (addsFilterBar && component.showsEverything) filterBar("${component.id}-filters", Feature.FILTERS)
                    val partly = Feature.behind(component)
                    // On a history screen, the title already says what this is.
                    val isAlone = screen.components.all { it == component || it.type == ComponentType.FILTER_BAR }
                    transactionList(
                        component.id, book, money, component.label ?: if (isAlone) NO_LABEL else null, today, days.getValue(component.id),
                        partly?.let { actions.whole(it, screen.id, component.filter().copy(limit = null)) }, isLast = group === groups.last(),
                        isNarrowed = filter != listFilter && (ownFilterBar || addsFilterBar),
                        onPay = actions.payBill,
                    ) { actions.edit(Entity.TRANSACTION, it) }
                }
                component.type == ComponentType.BUDGET_CARD ->
                    budgetCards(component, book, money, today, actions, offered, ::part)
                component.type == ComponentType.FILTER_BAR -> filterBar(component.id, component.filters.orEmpty().distinct())
                else -> part(component.id) { Component(component, screen.id, book, money, today, actions, offered) }
            }
        }
    }
}

/** How many items of the lazy list this component takes up. */
private fun ComponentSpec.itemCount(book: Book, days: Map<String, Listing>): Int = when {
    type == ComponentType.TRANSACTION_LIST -> 1 + days.getValue(id).days.sumOf { 1 + it.transactions.size }
    type == ComponentType.BUDGET_CARD && budget !is ItemRef.Item && budget != ItemRef.AskUser -> 1 + book.budgetPostNames.size
    else -> 1
}

/** So the last row can be scrolled above the add button. */
internal val LIST_END = 88.dp

/** Action buttons directly below each other are shown together. Every other component is on its own. */
private fun List<ComponentSpec>.groupActions(): List<List<ComponentSpec>> {
    val groups = mutableListOf<MutableList<ComponentSpec>>()
    forEach {
        val action = it.type == ComponentType.ACTION_BUTTON
        if (action && groups.lastOrNull()?.last()?.type == ComponentType.ACTION_BUTTON) groups.last() += it
        else groups += mutableListOf(it)
    }
    return groups
}

@Composable
private fun Component(
    component: ComponentSpec, screenId: String, book: Book, money: Money, today: LocalDate, actions: ScreenActions,
    /** The screens that other components next to it open. */
    offered: Set<String>,
) {
    val partly = Feature.behind(component)
    // What is shown in part leads to all of it, and what is complete can be added to.
    val link = if (partly != null) actions.whole(partly, screenId, null) else when (component.type) {
        ComponentType.SOURCE_LIST -> actions.add(Entity.SOURCE, offered)
        ComponentType.CATEGORY_LIST -> actions.add(Entity.CATEGORY, offered)
        ComponentType.BILL_LIST -> actions.add(Entity.TRANSACTION, offered, Kind.UPCOMING, Kind.SUBSCRIPTION)
        ComponentType.LOAN_SUMMARY -> actions.add(Entity.TRANSACTION, offered, Kind.LENT, Kind.BORROWED)
        ComponentType.ACTION_BUTTON -> actions.link(component.opens!!)
        else -> null
    }
    @Composable
    fun label(usual: Int) = component.label ?: stringResource(usual)
    fun edit(entity: Entity): (Long) -> Unit = { actions.edit(entity, it) }

    when (component.type) {
        ComponentType.SOURCE_LIST ->
            SourceList(book, money, label(R.string.sources), link, component.limit) {
                actions.history(TransactionFilter(sourceId = it), Subject(Entity.SOURCE, it))
            }
        ComponentType.NET_WORTH_CARD -> NetWorthCard(book, money, label(R.string.net_worth), today, link, actions.showIn)
        ComponentType.INCOME_EXPENSE_SUMMARY -> {
            val usual = when (component.direction) {
                Direction.INCOME -> R.string.income
                Direction.EXPENSE -> R.string.expenses
                else -> R.string.income_and_expenses
            }
            InPeriod(component, Period.THIS_MONTH, usual) { label, span, corner ->
                IncomeExpenseSummary(book, money, label, today, span, corner, component.direction) {
                    actions.history(book.counted(TransactionFilter(direction = it).within(span)), null)
                }
            }
        }
        ComponentType.SPENDING_SUMMARY -> InPeriod(component, Period.THIS_MONTH, R.string.spending) { label, span, corner ->
            val spent = book.counted(TransactionFilter(direction = Direction.EXPENSE).within(span))
            SpendingSummary(book, money, label, today, span, corner, { actions.history(spent, null) }, edit(Entity.TRANSACTION)) { actions.category(spent, it) }
        }
        ComponentType.NET_WORTH_CHART -> InPeriod(component, Period.LAST_6_MONTHS, R.string.net_worth_chart) { label, span, corner ->
            NetWorthChart(book, money, label, today, span, corner)
        }
        ComponentType.CATEGORY_CHART -> {
            val direction = component.direction ?: Direction.EXPENSE
            InPeriod(component, Period.THIS_MONTH, if (direction == Direction.INCOME) R.string.income else R.string.expenses) { label, span, corner ->
                CategoryChart(book, money, label, today, span, corner, direction) { actions.category(book.counted(TransactionFilter(direction = direction).within(span)), it) }
            }
        }
        ComponentType.BILL_LIST -> BillList(
            book, money, label(R.string.bills), today, link, component.status ?: BillStatus.ALL, component.limit,
            edit(Entity.TRANSACTION), actions.payBill, actions.skipBill, actions.remind,
        )
        ComponentType.LOAN_SUMMARY ->
            LoanSummary(book, money, label(R.string.loans), link, edit(Entity.TRANSACTION), actions.repay)
        ComponentType.CATEGORY_LIST -> CategoryList(book, label(R.string.categories), link) {
            actions.history(TransactionFilter(categoryId = it), Subject(Entity.CATEGORY, it))
        }
        ComponentType.SECTION_HEADER -> SectionHeader(component.label!!)
        ComponentType.ACTION_BUTTON -> ActionButton(component.label!!, link!!.actionIcon, link.onHold, link.open)
        // The only setting there is.
        ComponentType.SETTING_SWITCH -> CountLoansSwitch(book, actions.setCountLoans)
        ComponentType.DATA_TOOLS -> DataPanel(label(R.string.your_data), actions.data, actions.data.settings)
        else -> error("${component.type} is shown elsewhere")
    }
}

/** The part of [filter] that is about one category, or about what has none. */
private fun ScreenActions.category(filter: TransactionFilter, id: Long?) =
    history(filter.copy(categoryId = id ?: TransactionFilter.UNCATEGORIZED), id?.let { Subject(Entity.CATEGORY, it) })

/**
 * A component about a period, with the way to look at another one. It starts with the one of the layout and stays with
 * what the user chose until the app starts again. A label such as "Spent this month" is only right for that period.
 */
@Composable
private fun InPeriod(
    component: ComponentSpec, usualPeriod: Period, @StringRes usualLabel: Int, content: @Composable (label: String, Span, corner: @Composable () -> Unit) -> Unit,
) {
    val start = Span(component.period ?: usualPeriod)
    var span by rememberSaveable(start) { mutableStateOf(start) }
    val isNamed = component.label?.contains(start.period.text(), ignoreCase = true) == true
    val label = component.label?.takeIf { !isNamed || span == start } ?: stringResource(usualLabel)
    content(label, span) { PeriodPicker(span, isNamed && span == start) { span = it } }
}

/** The transactions that a total from this [filter] is made of. */
private fun Book.counted(filter: TransactionFilter) = filter.copy(onlyCounted = true, countLoans = settings?.countLoansInTotals == true)

/** What counts in a budget post, in the period of [today]. */
internal fun Book.transactionsOf(budgetPostId: Long, today: LocalDate): TransactionFilter {
    val period = budgetPace(budgetPostId, today)?.period
    return counted(TransactionFilter(budgetPostId = budgetPostId, from = period?.start, until = period?.endExclusive?.minusDays(1)))
}

/** Adds an item, or a transaction of the first of [kinds]. Null if a button on the same screen already does. */
private fun ScreenActions.add(entity: Entity, offered: Set<String>, vararg kinds: Kind): Link? =
    addLink(entity, kinds.firstOrNull()).takeIf { offered.none { id -> form(id)?.let { it.entity == entity && (kinds.isEmpty() || it.kind in kinds) } == true } }

/** Whether this screen adds an ordinary transaction, like the app's own add button. */
private fun ScreenActions.adds(screenId: String): Boolean =
    form(screenId)?.let { it.entity == Entity.TRANSACTION && (it.kind == null || it.kind == Kind.DEFAULT) } == true

/** One budget post, or a heading and a card for each. */
private fun budgetCards(
    component: ComponentSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions, offered: Set<String>,
    part: (key: String, content: @Composable () -> Unit) -> Unit,
) {
    val open: (Long) -> Unit = { id -> actions.history(book.transactionsOf(id, today), Subject(Entity.BUDGET, id)) }
    val chosen = component.budget as? ItemRef.Item
    if (chosen != null) {
        part(component.id) {
            val label = component.label ?: book.budgetPostNames[chosen.id].orEmpty()
            BudgetCard(book, money, label, today, chosen.id, onOpen = open)
        }
        return
    }
    val add = actions.add(Entity.BUDGET, offered)
    if (book.budgetPostNames.isEmpty()) {
        part(component.id) {
            Panel(component.label ?: stringResource(R.string.budget_posts), link = add) {
                EmptyText(stringResource(R.string.no_budget_posts))
            }
        }
        return
    }
    part(component.id) {
        PanelHeader(component.label ?: stringResource(R.string.budget_posts), add, Modifier.padding(horizontal = 4.dp))
    }
    book.budgetPostNames.forEach { (id, name) ->
        part("${component.id}-$id") { BudgetCard(book, money, name, today, id, onOpen = open) }
    }
}

/** Stands in for a component until the user has picked what it is about. */
@Composable
private fun AskUser(component: ComponentSpec, parameter: Parameter, book: Book, actions: ScreenActions) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val entity = parameter.entity!!
    Panel(component.label ?: component.type.text()) {
        FilledTonalButton({ picking = true }, Modifier.padding(horizontal = Space.edge)) { Text(entity.question()) }
    }
    if (picking) {
        ItemPicker(
            entity, book,
            onPick = { actions.pick(component, parameter, it) },
            onDismiss = { picking = false },
            onNew = { actions.edit(entity, null) },
        )
    }
}

/** Picks one of the user's items, so an interface can point to it without the AI ever knowing its name. */
@Composable
internal fun ItemPicker(
    entity: Entity, book: Book, onPick: (ItemRef) -> Unit, onDismiss: () -> Unit, onNew: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entity.question()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (book.namesOf(entity).isEmpty()) EmptyText(stringResource(R.string.nothing_to_pick))
                book.namesOf(entity).forEach { (id, name) ->
                    DropdownMenuItem({ Text(name) }, {
                        onDismiss()
                        onPick(ItemRef.Item(entity, id))
                    })
                }
            }
        },
        confirmButton = {
            if (onNew != null) {
                TextButton({
                    onDismiss()
                    onNew()
                }) { Text(stringResource(newItemTitle(entity))) }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun Entity.question(): String = stringResource(
    when (this) {
        Entity.SOURCE -> R.string.choose_which_source
        Entity.CATEGORY -> R.string.choose_which_category
        else -> R.string.choose_which_budget
    },
)

internal fun newItemTitle(entity: Entity): Int = when (entity) {
    Entity.TRANSACTION -> R.string.add_transaction
    Entity.SOURCE -> R.string.new_source
    Entity.CATEGORY -> R.string.new_category
    Entity.BUDGET -> R.string.new_budget_post
}

private fun ComponentSpec.filter() = TransactionFilter(
    period = period ?: Period.ALL_TIME,
    direction = direction,
    kind = kind,
    sourceId = (source as? ItemRef.Item)?.id,
    categoryId = (category as? ItemRef.Item)?.id,
    limit = limit,
)

/** The lines of a form screen. */
internal fun ScreenSpec.formItems(): List<FormItem> = components.map {
    if (it.type == ComponentType.SECTION_HEADER) FormItem.Header(it.label!!) else FormItem.Input(it.type.field(), it.label)
}

/** amount_field in the catalog is [Field.AMOUNT] in the form. */
internal fun ComponentType.field(): Field = Field.valueOf(name.removeSuffix("_FIELD"))

/** What a screen is for, as an icon for the button that opens it. */
internal fun ScreenSpec.icon(): Int = when {
    form == null -> R.drawable.ic_open
    form.kind == Kind.REPAYMENT -> R.drawable.ic_repeat
    form.kind == Kind.UPCOMING || form.kind == Kind.SUBSCRIPTION -> R.drawable.ic_calendar
    form.kind == Kind.LENT || (form.kind == null && form.direction == Direction.EXPENSE) -> R.drawable.ic_money_out
    form.kind == Kind.BORROWED || (form.kind == null && form.direction == Direction.INCOME) -> R.drawable.ic_money_in
    form.direction == Direction.TRANSFER -> R.drawable.ic_loan
    else -> R.drawable.ic_add
}
