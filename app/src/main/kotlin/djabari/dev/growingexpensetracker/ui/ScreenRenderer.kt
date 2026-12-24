package djabari.dev.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.Direction
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.spec.BillStatus
import djabari.dev.growingexpensetracker.spec.ComponentSpec
import djabari.dev.growingexpensetracker.spec.ComponentType
import djabari.dev.growingexpensetracker.spec.Entity
import djabari.dev.growingexpensetracker.spec.ItemRef
import djabari.dev.growingexpensetracker.spec.Parameter
import djabari.dev.growingexpensetracker.spec.Period
import djabari.dev.growingexpensetracker.spec.ScreenSpec
import djabari.dev.growingexpensetracker.spec.TransactionFilter
import djabari.dev.growingexpensetracker.spec.namesOf
import djabari.dev.growingexpensetracker.ui.form.Field
import djabari.dev.growingexpensetracker.ui.form.FormItem
import java.time.LocalDate

/** What components can make happen. */
class ScreenActions(
    /** The link of the `opens` parameter. */
    val link: (screenId: String) -> Link,
    /** Opens the complete built-in form. Without an id it adds a new item. */
    val edit: (Entity, id: Long?) -> Unit,
    val payBill: (id: Long) -> Unit,
    val setCountLoans: (Boolean) -> Unit,
    /** The answer to an `ask_user` parameter. */
    val pick: (ComponentSpec, Parameter, ItemRef) -> Unit,
)

/** Shows a normal screen of the interface spec. The spec is valid, so nothing it needs is missing. */
@Composable
fun ScreenContent(
    screen: ScreenSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions, modifier: Modifier = Modifier,
) {
    val listFilter = screen.components.find { it.type == ComponentType.TRANSACTION_LIST }?.filter()
    // Starts as what the list on this screen shows, and is changed by a filter bar.
    var filter by rememberSaveable(listFilter) { mutableStateOf(listFilter ?: TransactionFilter()) }
    val hasFilterBar = screen.components.any { it.type == ComponentType.FILTER_BAR }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        screen.components.forEach { component ->
            val asked = component.items().entries.find { it.value == ItemRef.AskUser }?.key
            when {
                asked != null -> item(component.id) { AskUser(component, asked, book, actions) }
                component.type == ComponentType.TRANSACTION_LIST -> transactionList(
                    component.id, book, money, component.label, today,
                    if (hasFilterBar) filter else component.filter(),
                    component.opens?.let(actions.link),
                ) { actions.edit(Entity.TRANSACTION, it) }
                component.type == ComponentType.BUDGET_CARD -> budgetCards(component, book, money, today, actions)
                component.type == ComponentType.FILTER_BAR -> item(component.id) {
                    FilterBar(book, filter, { filter = it }, component.filters.orEmpty().distinct())
                }
                else -> item(component.id) { Component(component, book, money, today, actions) }
            }
        }
    }
}

@Composable
private fun Component(component: ComponentSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions) {
    val link = component.opens?.let(actions.link)
    @Composable
    fun label(usual: Int) = component.label ?: stringResource(usual)
    fun edit(entity: Entity): (Long) -> Unit = { actions.edit(entity, it) }

    when (component.type) {
        ComponentType.SOURCE_LIST ->
            SourceList(book, money, label(R.string.sources), link, component.limit, edit(Entity.SOURCE))
        ComponentType.NET_WORTH_CARD -> NetWorthCard(book, money, label(R.string.net_worth), link)
        ComponentType.INCOME_EXPENSE_SUMMARY -> {
            val period = component.period ?: Period.THIS_MONTH
            IncomeExpenseSummary(book, money, component.label ?: period.text(), today, link, period, component.direction)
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
            )
        }
        ComponentType.BILL_LIST -> BillList(
            book, money, label(R.string.bills), today, link, component.status ?: BillStatus.ALL, component.limit,
            edit(Entity.TRANSACTION), actions.payBill,
        )
        ComponentType.LOAN_SUMMARY ->
            LoanSummary(book, money, label(R.string.loans), link, edit(Entity.TRANSACTION))
        ComponentType.CATEGORY_LIST -> CategoryList(book, label(R.string.categories), link, edit(Entity.CATEGORY))
        ComponentType.SECTION_HEADER -> SectionHeader(component.label!!)
        ComponentType.ACTION_BUTTON -> ActionButton(component.label!!, link!!.open)
        // The only setting there is.
        ComponentType.SETTING_SWITCH -> CountLoansSwitch(book, actions.setCountLoans)
        else -> error("${component.type} is shown elsewhere")
    }
}

/** One budget post, or a heading and a card for each. */
private fun LazyListScope.budgetCards(
    component: ComponentSpec, book: Book, money: Money, today: LocalDate, actions: ScreenActions,
) {
    val link = component.opens?.let(actions.link)
    val open: (Long) -> Unit = { actions.edit(Entity.BUDGET, it) }
    val chosen = component.budget as? ItemRef.Item
    if (chosen != null) {
        item(component.id) {
            val label = component.label ?: book.budgetPostNames[chosen.id].orEmpty()
            BudgetCard(book, money, label, today, chosen.id, link, open)
        }
        return
    }
    item(component.id) {
        SectionHeader(component.label ?: stringResource(R.string.budget_posts), link)
        if (book.budgetPostNames.isEmpty()) EmptyText(stringResource(R.string.no_budget_posts))
    }
    book.budgetPostNames.forEach { (id, name) ->
        item("${component.id}-$id") { BudgetCard(book, money, name, today, id, onOpen = open) }
    }
}

/** Stands in for a component until the user has picked what it is about. */
@Composable
private fun AskUser(component: ComponentSpec, parameter: Parameter, book: Book, actions: ScreenActions) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val entity = parameter.entity!!
    val question = stringResource(
        when (entity) {
            Entity.SOURCE -> R.string.choose_which_source
            Entity.CATEGORY -> R.string.choose_which_category
            else -> R.string.choose_which_budget
        },
    )
    Section(component.label ?: stringResource(if (component.type == ComponentType.BUDGET_CARD) R.string.budget_post else R.string.transactions)) {
        TextButton({ picking = true }) { Text(question) }
    }
    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(question) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    book.namesOf(entity).forEach { (id, name) ->
                        DropdownMenuItem({ Text(name) }, { actions.pick(component, parameter, ItemRef.Item(entity, id)) })
                    }
                }
            },
            confirmButton = {
                TextButton({
                    picking = false
                    actions.edit(entity, null)
                }) { Text(stringResource(newItemTitle(entity))) }
            },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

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
    budgetPostId = (budget as? ItemRef.Item)?.id,
    categoryId = (category as? ItemRef.Item)?.id,
    limit = limit,
)

/** The lines of a form screen. */
internal fun ScreenSpec.formItems(): List<FormItem> = components.map {
    if (it.type == ComponentType.SECTION_HEADER) FormItem.Header(it.label!!) else FormItem.Input(it.type.field(), it.label)
}

/** amount_field in the catalog is [Field.AMOUNT] in the form. */
internal fun ComponentType.field(): Field = Field.valueOf(name.removeSuffix("_FIELD"))
