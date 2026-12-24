package com.farhanfdjabari.growingexpensetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.farhanfdjabari.growingexpensetracker.R
import com.farhanfdjabari.growingexpensetracker.data.Book
import com.farhanfdjabari.growingexpensetracker.data.LedgerStore
import com.farhanfdjabari.growingexpensetracker.data.Settings
import com.farhanfdjabari.growingexpensetracker.ui.form.BudgetForm
import com.farhanfdjabari.growingexpensetracker.ui.form.CategoryForm
import com.farhanfdjabari.growingexpensetracker.ui.form.Field
import com.farhanfdjabari.growingexpensetracker.ui.form.SourceForm
import com.farhanfdjabari.growingexpensetracker.ui.form.TransactionForm
import com.farhanfdjabari.growingexpensetracker.ui.form.ALL_TRANSACTION_FIELDS
import java.io.Serializable
import java.time.LocalDate
import kotlinx.coroutines.launch

enum class Entity { TRANSACTION, SOURCE, CATEGORY, BUDGET }

private sealed interface Screen : Serializable {
    data object Home : Screen
    data object History : Screen
    data object SetUp : Screen

    /** A form. Without an [id] it adds something new. */
    data class Edit(val entity: Entity, val id: Long? = null, val short: Boolean = false) : Screen
}

/** Asks for the currency first, because no amount means anything without it. */
@Composable
fun ExpenseTracker(book: Book, store: LedgerStore, today: LocalDate) {
    val scope = rememberCoroutineScope()
    val settings = book.settings
    if (settings == null) {
        CurrencyScreen { code, decimals -> scope.launch { store.chooseCurrency(code, decimals) } }
    } else {
        ExpenseTrackerScreen(book, settings, store, today)
    }
}

/** Fixed screens to try the components. The renderer will replace them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseTrackerScreen(book: Book, settings: Settings, store: LedgerStore, today: LocalDate) {
    val money = remember(settings) { Money(settings) }
    val scope = rememberCoroutineScope()
    var stack by rememberSaveable { mutableStateOf<List<Screen>>(arrayListOf(Screen.Home)) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    // Keeps the scroll position and filters of the screens below the current one.
    val saved = rememberSaveableStateHolder()
    val screen = stack.last()

    fun open(next: Screen) {
        stack = ArrayList(stack + next)
    }
    fun back() {
        deleting = false
        saved.removeState(stack.size)
        stack = ArrayList(stack.dropLast(1))
    }
    fun edit(entity: Entity): (Long) -> Unit = { open(Screen.Edit(entity, it)) }
    BackHandler(stack.size > 1) { back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title(screen)) },
                navigationIcon = {
                    if (stack.size > 1) TextButton(::back) { Text(stringResource(R.string.back)) }
                },
                actions = {
                    if (screen is Screen.Edit && screen.id != null) {
                        TextButton({ deleting = true }) { Text(stringResource(R.string.delete)) }
                    }
                },
            )
        },
    ) { insets ->
        saved.SaveableStateProvider(stack.size) {
            when (screen) {
                Screen.Home -> Home(book, money, today, insets, ::open, ::edit) { scope.launch { store.payBill(it, today) } }
                Screen.History -> History(book, money, today, insets, edit(Entity.TRANSACTION))
                Screen.SetUp -> SetUp(book, money, today, insets, ::open, ::edit) {
                    scope.launch { store.setCountLoansInTotals(it) }
                }
                is Screen.Edit -> Form(
                    screen, book, money, store, today, ::back,
                    Modifier.padding(insets).consumeWindowInsets(insets).imePadding()
                        .verticalScroll(rememberScrollState()).padding(16.dp),
                )
            }
        }
    }
    if (deleting && screen is Screen.Edit && screen.id != null) {
        DeleteDialog(screen.entity, screen.id, book, store, onDeleted = ::back, onDismiss = { deleting = false })
    }
}

@Composable
private fun title(screen: Screen) = stringResource(
    when (screen) {
        Screen.Home -> R.string.app_name
        Screen.History -> R.string.transactions
        Screen.SetUp -> R.string.set_up
        is Screen.Edit -> when (screen.entity) {
            Entity.TRANSACTION -> when {
                screen.id != null -> R.string.edit_transaction
                screen.short -> R.string.add_expense
                else -> R.string.add_transaction
            }
            Entity.SOURCE -> if (screen.id == null) R.string.new_source else R.string.edit_source
            Entity.CATEGORY -> if (screen.id == null) R.string.new_category else R.string.edit_category
            Entity.BUDGET -> if (screen.id == null) R.string.new_budget_post else R.string.edit_budget_post
        }
    },
)

@Composable
private fun Form(
    screen: Screen.Edit, book: Book, money: Money, store: LedgerStore, today: LocalDate, onDone: () -> Unit, modifier: Modifier,
) {
    when (screen.entity) {
        Entity.TRANSACTION -> TransactionForm(
            book, money, store, today, onDone, modifier, screen.id,
            if (screen.short) listOf(Field.AMOUNT, Field.CATEGORY, Field.SOURCE) else ALL_TRANSACTION_FIELDS,
        )
        Entity.SOURCE -> SourceForm(book, money, store, onDone, modifier, screen.id)
        Entity.CATEGORY -> CategoryForm(book, store, onDone, modifier, screen.id)
        Entity.BUDGET -> BudgetForm(book, money, store, today, onDone, modifier, screen.id)
    }
}

@Composable
private fun Home(
    book: Book, money: Money, today: LocalDate, insets: PaddingValues,
    open: (Screen) -> Unit, edit: (Entity) -> (Long) -> Unit, onPay: (Long) -> Unit,
) {
    val recent = stringResource(R.string.recent_transactions)
    Components(insets) {
        item { NetWorthCard(book, money, stringResource(R.string.net_worth)) }
        item { IncomeExpenseSummary(book, money, stringResource(R.string.this_month), today) }
        item { ActionButton(stringResource(R.string.add_expense)) { open(Screen.Edit(Entity.TRANSACTION, short = true)) } }
        item { ActionButton(stringResource(R.string.add_transaction)) { open(Screen.Edit(Entity.TRANSACTION)) } }
        item { SourceList(book, money, stringResource(R.string.sources), onOpen = edit(Entity.SOURCE)) }
        book.budgetPostNames.forEach { (id, name) ->
            item(key = "budget-$id") { BudgetCard(book, money, name, today, id, edit(Entity.BUDGET)) }
        }
        item { BillList(book, money, stringResource(R.string.bills), today, onOpen = edit(Entity.TRANSACTION), onPay = onPay) }
        item { LoanSummary(book, money, stringResource(R.string.loans), edit(Entity.TRANSACTION)) }
        item { NetWorthChart(book, money, stringResource(R.string.net_worth_chart), today) }
        item { CategoryChart(book, money, stringResource(R.string.category_chart), today) }
        transactionList("recent", book, money, recent, today, TransactionFilter(limit = 5), edit(Entity.TRANSACTION))
        item { ActionButton(stringResource(R.string.all_transactions)) { open(Screen.History) } }
        item { ActionButton(stringResource(R.string.set_up)) { open(Screen.SetUp) } }
    }
}

@Composable
private fun History(book: Book, money: Money, today: LocalDate, insets: PaddingValues, onOpen: (Long) -> Unit) {
    var filter by rememberSaveable { mutableStateOf(TransactionFilter()) }
    val label = stringResource(R.string.transactions)
    Components(insets) {
        item { FilterBar(book, filter, { filter = it }) }
        transactionList("history", book, money, label, today, filter, onOpen)
    }
}

@Composable
private fun SetUp(
    book: Book, money: Money, today: LocalDate, insets: PaddingValues,
    open: (Screen) -> Unit, edit: (Entity) -> (Long) -> Unit, onCountLoans: (Boolean) -> Unit,
) {
    Components(insets) {
        item { SourceList(book, money, stringResource(R.string.sources), onOpen = edit(Entity.SOURCE)) }
        item { ActionButton(stringResource(R.string.new_source)) { open(Screen.Edit(Entity.SOURCE)) } }
        item { CategoryList(book, stringResource(R.string.categories), edit(Entity.CATEGORY)) }
        item { ActionButton(stringResource(R.string.new_category)) { open(Screen.Edit(Entity.CATEGORY)) } }
        item { SectionHeader(stringResource(R.string.budget_posts)) }
        book.budgetPostNames.forEach { (id, name) ->
            item(key = "budget-$id") { BudgetCard(book, money, name, today, id, edit(Entity.BUDGET)) }
        }
        item { ActionButton(stringResource(R.string.new_budget_post)) { open(Screen.Edit(Entity.BUDGET)) } }
        item { SectionHeader(stringResource(R.string.settings)) }
        item { CountLoansSwitch(book, onCountLoans) }
    }
}

@Composable
private fun Components(insets: PaddingValues, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().padding(insets),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}
