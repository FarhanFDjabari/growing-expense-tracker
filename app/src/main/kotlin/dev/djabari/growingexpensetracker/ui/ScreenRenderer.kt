package dev.djabari.growingexpensetracker.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.BillStatus
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.ComponentType
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.Period
import dev.djabari.growingexpensetracker.spec.ScreenSpec
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.namesOf
import dev.djabari.growingexpensetracker.ui.design.EmptyText
import dev.djabari.growingexpensetracker.ui.design.Link
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.PanelHeader
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.form.Field
import dev.djabari.growingexpensetracker.ui.form.FormItem
import java.time.LocalDate

/** What components can make happen. */
class ScreenActions(
    /** The link of the `opens` parameter. */
    val link: (screenId: String) -> Link,
    /** The link of components that can add something, when the spec gives them no `opens`. */
    val addLink: (Entity, startKind: Kind?) -> Link,
    /** Opens the complete built-in form. Without an id it adds a new item. */
    val edit: (Entity, id: Long?) -> Unit,
    /** Shows the transactions that match, and lets the user edit the item they are about. */
    val history: (TransactionFilter, about: Subject?) -> Unit,
    val payBill: (id: Long) -> Unit,
    val setCountLoans: (Boolean) -> Unit,
    /** The answer to an `ask_user` parameter. */
    val pick: (ComponentSpec, Parameter, ItemRef) -> Unit,
    /** The screen of this interface that adds an item like this. Then the built-in form isn't used for it. */
    val formOf: (Entity) -> String?,
    /** Whether this screen adds an ordinary transaction, like the app's own add button. */
    val adds: (screenId: String) -> Boolean,
    /** Whether this screen records money that was lent or borrowed. */
    val lends: (screenId: String) -> Boolean,
    val data: DataActions,
)

/** Shows a normal screen of the interface spec. The spec is valid, so nothing it needs is missing. */
@Composable
fun ScreenContent(
    screen: ScreenSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions, modifier: Modifier = Modifier,
    /** How much of the bottom is under the tabs. */
    covered: Dp = 0.dp,
    /** Whether a button of this interface that adds a transaction is in view. */
    onOwnAddButton: (inView: Boolean) -> Unit = {},
) {
    val listFilter = screen.components.find { it.type == ComponentType.TRANSACTION_LIST }?.filter()
    // Starts as what the list on this screen shows, and is changed by a filter bar.
    var filter by rememberSaveable(listFilter) { mutableStateOf(listFilter ?: TransactionFilter()) }
    val hasFilterBar = screen.components.any { it.type == ComponentType.FILTER_BAR }

    val groups = screen.components.groupActions()
    val offered = remember(screen) { screen.components.mapNotNull { it.opens }.toSet() }
    val list = rememberLazyListState()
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

    LazyColumn(
        modifier.fillMaxSize(), list,
        // The last row can be scrolled above the add button.
        contentPadding = PaddingValues(top = 8.dp, bottom = LIST_END + covered),
    ) {
        // The rows of a list touch each other and chips scroll to the edges, so every item brings its own space.
        fun part(key: String, content: @Composable () -> Unit) =
            item(key) { Box(Modifier.animateItem().padding(start = Space.edge, end = Space.edge, bottom = Space.gap)) { content() } }

        groups.forEach { group ->
            val component = group.first()
            val asked = component.items().entries.find { it.value == ItemRef.AskUser }?.key
            when {
                asked != null -> part(component.id) { AskUser(component, asked, book, actions) }
                group.size > 1 -> part(component.id) {
                    ActionTiles(group.map { action -> actions.link(action.opens!!).let { Action(action.label!!, it.actionIcon, it.open) } })
                }
                component.type == ComponentType.TRANSACTION_LIST -> transactionList(
                    component.id, book, money, component.label, today,
                    if (hasFilterBar) filter else component.filter(),
                    component.opens?.let(actions.link), isLast = group === groups.last(),
                ) { actions.edit(Entity.TRANSACTION, it) }
                component.type == ComponentType.BUDGET_CARD ->
                    budgetCards(component, book, money, today, actions, offered, ::part)
                component.type == ComponentType.FILTER_BAR -> item(component.id) {
                    Box(Modifier.animateItem().padding(bottom = Space.gap)) {
                        FilterBar(book, filter, { filter = it }, types = component.filters.orEmpty().distinct())
                    }
                }
                else -> part(component.id) { Component(component, book, money, today, actions, offered) }
            }
        }
    }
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
    component: ComponentSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions,
    /** The screens that other components next to it open. */
    offered: Set<String>,
) {
    val link = component.opens?.let(actions.link) ?: when (component.type) {
        ComponentType.SOURCE_LIST -> actions.addItem(Entity.SOURCE, offered)
        ComponentType.CATEGORY_LIST -> actions.addItem(Entity.CATEGORY, offered)
        ComponentType.BILL_LIST -> actions.addLink(Entity.TRANSACTION, Kind.UPCOMING)
        ComponentType.LOAN_SUMMARY -> actions.addLink(Entity.TRANSACTION, Kind.LENT).takeIf { offered.none(actions.lends) }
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
        ComponentType.NET_WORTH_CARD -> NetWorthCard(book, money, label(R.string.net_worth), today, link)
        ComponentType.INCOME_EXPENSE_SUMMARY -> {
            val period = component.period ?: Period.THIS_MONTH
            IncomeExpenseSummary(book, money, component.label ?: period.text(), today, link, period, component.direction) {
                actions.history(book.counted(TransactionFilter(period, direction = it)), null)
            }
        }
        ComponentType.NET_WORTH_CHART -> NetWorthChart(
            book, money, label(R.string.net_worth_chart), today, link, component.period ?: Period.LAST_6_MONTHS,
        )
        ComponentType.CATEGORY_CHART -> {
            val period = component.period ?: Period.THIS_MONTH
            val direction = component.direction ?: Direction.EXPENSE
            val usual = stringResource(if (direction == Direction.INCOME) R.string.income else R.string.expenses)
            CategoryChart(
                book, money, component.label ?: "$usual · ${period.text()}", today, link, period, direction,
            ) { category ->
                val filter = TransactionFilter(period, direction, categoryId = category ?: TransactionFilter.UNCATEGORIZED)
                actions.history(book.counted(filter), category?.let { Subject(Entity.CATEGORY, it) })
            }
        }
        ComponentType.BILL_LIST -> BillList(
            book, money, label(R.string.bills), today, link, component.status ?: BillStatus.ALL, component.limit,
            edit(Entity.TRANSACTION), actions.payBill,
        )
        ComponentType.LOAN_SUMMARY ->
            LoanSummary(book, money, label(R.string.loans), link, edit(Entity.TRANSACTION))
        ComponentType.CATEGORY_LIST -> CategoryList(book, label(R.string.categories), link) {
            actions.history(TransactionFilter(categoryId = it), Subject(Entity.CATEGORY, it))
        }
        ComponentType.SECTION_HEADER -> SectionHeader(component.label!!)
        ComponentType.ACTION_BUTTON -> ActionButton(component.label!!, link!!.actionIcon, link.open)
        // The only setting there is.
        ComponentType.SETTING_SWITCH -> CountLoansSwitch(book, actions.setCountLoans)
        ComponentType.DATA_TOOLS -> DataPanel(label(R.string.your_data), actions.data, actions.data.settings)
        else -> error("${component.type} is shown elsewhere")
    }
}

/** The transactions that a total from this [filter] is made of. */
private fun Book.counted(filter: TransactionFilter) = filter.copy(onlyCounted = true, countLoans = settings?.countLoansInTotals == true)

/** For a list without a link of its own. No link if a button on the same screen already adds the same. */
private fun ScreenActions.addItem(entity: Entity, offered: Set<String>): Link? {
    val form = formOf(entity) ?: return addLink(entity, null)
    return if (form in offered) null else link(form)
}

/** One budget post, or a heading and a card for each. */
private fun budgetCards(
    component: ComponentSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions, offered: Set<String>,
    part: (key: String, content: @Composable () -> Unit) -> Unit,
) {
    val link = component.opens?.let(actions.link)
    val open: (Long) -> Unit = { id ->
        val period = book.budgetPace(id, today)?.period
        val filter = TransactionFilter(budgetPostId = id, from = period?.start, until = period?.endExclusive?.minusDays(1))
        actions.history(book.counted(filter), Subject(Entity.BUDGET, id))
    }
    val chosen = component.budget as? ItemRef.Item
    if (chosen != null) {
        part(component.id) {
            val label = component.label ?: book.budgetPostNames[chosen.id].orEmpty()
            BudgetCard(book, money, label, today, chosen.id, link, open)
        }
        return
    }
    val linkOrAdd = link ?: actions.addItem(Entity.BUDGET, offered)
    if (book.budgetPostNames.isEmpty()) {
        part(component.id) {
            Panel(component.label ?: stringResource(R.string.budget_posts), link = linkOrAdd) {
                EmptyText(stringResource(R.string.no_budget_posts))
            }
        }
        return
    }
    part(component.id) {
        PanelHeader(component.label ?: stringResource(R.string.budget_posts), linkOrAdd, Modifier.padding(horizontal = 4.dp))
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
