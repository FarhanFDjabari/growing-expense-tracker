package djabari.dev.growingexpensetracker.ui

import android.content.res.AssetManager
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.LedgerStore
import djabari.dev.growingexpensetracker.spec.Entity
import djabari.dev.growingexpensetracker.spec.InterfaceSpec
import djabari.dev.growingexpensetracker.spec.InterfaceStore
import djabari.dev.growingexpensetracker.spec.ReadyLayout
import djabari.dev.growingexpensetracker.spec.SavedInterface
import djabari.dev.growingexpensetracker.spec.ScreenSpec
import djabari.dev.growingexpensetracker.spec.TabIcon
import djabari.dev.growingexpensetracker.spec.validate
import djabari.dev.growingexpensetracker.ui.design.Link
import djabari.dev.growingexpensetracker.ui.design.palette
import djabari.dev.growingexpensetracker.ui.form.BudgetForm
import djabari.dev.growingexpensetracker.ui.form.CategoryForm
import djabari.dev.growingexpensetracker.ui.form.SourceForm
import djabari.dev.growingexpensetracker.ui.form.TransactionForm
import java.io.Serializable
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * The whole app. First the currency, because no amount means anything without it, then a layout, then the
 * interface that layout describes.
 */
@Composable
fun ExpenseTracker(book: Book, store: LedgerStore, saved: SavedInterface, interfaces: InterfaceStore, today: LocalDate) {
    val scope = rememberCoroutineScope()
    val assets = LocalContext.current.assets
    var changingLayout by rememberSaveable { mutableStateOf(false) }
    val spec = remember(saved, book.sourceNames, book.budgetPostNames, book.categoryNames) {
        saved.spec?.withoutDeletedItems(book)?.takeIf { it.validate(book).isEmpty() }
    }

    fun choose(layout: ReadyLayout) {
        scope.launch {
            val chosen = layout.read(assets)
            val errors = interfaces.save(chosen, book)
            check(errors.isEmpty()) { "${layout.file} is invalid: $errors" }
            changingLayout = false
        }
    }

    when {
        book.settings == null -> CurrencyScreen { code, decimals -> scope.launch { store.chooseCurrency(code, decimals) } }
        spec == null -> LayoutPicker(assets, ::choose, onCancel = null)
        changingLayout -> {
            BackHandler { changingLayout = false }
            LayoutPicker(assets, ::choose, onCancel = { changingLayout = false })
        }
        else -> PersonalInterface(
            spec, book, remember(book.settings) { Money(book.settings) }, store, today,
            onChange = { scope.launch { interfaces.save(it, book) } },
            onChangeLayout = { changingLayout = true },
        )
    }
}

private sealed interface Place : Serializable {
    /** A screen of the interface spec. */
    data class Screen(val id: String) : Place

    /** A complete built-in form. Without an [id] it adds a new item. */
    data class Edit(val entity: Entity, val id: Long?) : Place
}

/** Shows [spec]: its tabs, its screens and the way between them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonalInterface(
    spec: InterfaceSpec, book: Book, money: Money, store: LedgerStore, today: LocalDate,
    onChange: (InterfaceSpec) -> Unit, onChangeLayout: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val start = Place.Screen(spec.tabs.first().screen)
    // The first place is a tab. The interface may have changed since the places were remembered.
    var remembered by rememberSaveable { mutableStateOf<List<Place>>(arrayListOf(start)) }
    val places = remembered.takeIf { all -> all.all { it !is Place.Screen || spec.screen(it.id) != null } } ?: listOf(start)
    val place = places.last()
    val screen = (place as? Place.Screen)?.let { spec.screen(it.id) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var formsSaved by rememberSaveable { mutableIntStateOf(0) }
    // Keeps the scroll position and filters of the places below the current one.
    val state = rememberSaveableStateHolder()
    fun key(index: Int) = "$index ${places[index]} $formsSaved"

    fun open(next: Place) {
        remembered = ArrayList(places + next)
    }
    fun back() {
        deleting = false
        state.removeState(key(places.lastIndex))
        remembered = ArrayList(places.dropLast(1))
    }
    fun formDone() {
        // A form that is a tab has nowhere to go back to, so it starts empty again.
        if (places.size > 1) back() else formsSaved++
    }
    BackHandler(places.size > 1) { back() }

    val actions = ScreenActions(
        link = { id ->
            val target = spec.screen(id)!!
            val icon = if (target.form == null) R.drawable.ic_open else R.drawable.ic_add
            Link(target.title, icon, target.icon()) { open(Place.Screen(id)) }
        },
        edit = { entity, id -> open(Place.Edit(entity, id)) },
        payBill = { scope.launch { store.payBill(it, today) } },
        setCountLoans = { scope.launch { store.setCountLoansInTotals(it) } },
        pick = { component, parameter, item -> onChange(spec.withItem(component.id, parameter, item)) },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        screen?.title ?: title(place as Place.Edit), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = if (places.size == 1) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = { if (places.size > 1) IconAction(R.drawable.ic_back, R.string.back, ::back) },
                actions = {
                    if (place is Place.Edit && place.id != null) {
                        IconAction(R.drawable.ic_delete, R.string.delete) { deleting = true }
                    }
                    // The chat will take this place.
                    if (places.size == 1) IconAction(R.drawable.ic_layout, R.string.layout_button, onChangeLayout)
                },
            )
        },
        bottomBar = {
            if (spec.tabs.size > 1) {
                NavigationBar(containerColor = palette.panel) {
                    spec.tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = places.first() == Place.Screen(tab.screen),
                            onClick = {
                                deleting = false
                                (1..places.lastIndex).forEach { state.removeState(key(it)) }
                                remembered = arrayListOf(Place.Screen(tab.screen))
                            },
                            icon = { Icon(painterResource(tab.icon.drawable()), contentDescription = null) },
                            label = {
                                Text(spec.screen(tab.screen)!!.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                        )
                    }
                }
            }
        },
    ) { insets ->
        val form = Modifier.padding(insets).consumeWindowInsets(insets).imePadding()
        state.SaveableStateProvider(key(places.lastIndex)) {
            when {
                place is Place.Edit -> BuiltInForm(place, book, money, store, today, ::formDone, form)
                screen!!.form == null -> ScreenContent(screen, book, money, today, actions, Modifier.padding(insets))
                else -> PersonalForm(screen, book, money, store, today, ::formDone, form)
            }
        }
    }
    if (deleting && place is Place.Edit && place.id != null) {
        DeleteDialog(place.entity, place.id, book, store, onDeleted = ::back, onDismiss = { deleting = false })
    }
}

@Composable
private fun title(place: Place.Edit) = stringResource(
    when {
        place.id == null -> newItemTitle(place.entity)
        else -> when (place.entity) {
            Entity.TRANSACTION -> R.string.edit_transaction
            Entity.SOURCE -> R.string.edit_source
            Entity.CATEGORY -> R.string.edit_category
            Entity.BUDGET -> R.string.edit_budget_post
        }
    },
)

@Composable
private fun BuiltInForm(
    place: Place.Edit, book: Book, money: Money, store: LedgerStore, today: LocalDate, onDone: () -> Unit, modifier: Modifier,
) {
    when (place.entity) {
        Entity.TRANSACTION -> TransactionForm(book, money, store, today, onDone, modifier, place.id)
        Entity.SOURCE -> SourceForm(book, money, store, onDone, modifier, place.id)
        Entity.CATEGORY -> CategoryForm(book, store, onDone, modifier, place.id)
        Entity.BUDGET -> BudgetForm(book, money, store, today, onDone, modifier, place.id)
    }
}

/** A form screen of the interface spec. It only adds; editing uses the built-in forms. */
@Composable
private fun PersonalForm(
    screen: ScreenSpec, book: Book, money: Money, store: LedgerStore, today: LocalDate, onDone: () -> Unit, modifier: Modifier,
) {
    val form = screen.form!!
    val items = screen.formItems()
    when (form.entity) {
        Entity.TRANSACTION -> TransactionForm(
            book, money, store, today, onDone, modifier, items = items, direction = form.direction, kind = form.kind,
        )
        Entity.SOURCE -> SourceForm(book, money, store, onDone, modifier, items = items)
        Entity.CATEGORY -> CategoryForm(book, store, onDone, modifier, items = items)
        Entity.BUDGET -> BudgetForm(book, money, store, today, onDone, modifier, items = items)
    }
}

private fun TabIcon.drawable(): Int = when (this) {
    TabIcon.HOME -> R.drawable.ic_home
    TabIcon.HISTORY -> R.drawable.ic_history
    TabIcon.BUDGET -> R.drawable.ic_budget
    TabIcon.CHART -> R.drawable.ic_chart
    TabIcon.WALLET -> R.drawable.ic_wallet
    TabIcon.BILL -> R.drawable.ic_bill
    TabIcon.LOAN -> R.drawable.ic_loan
    TabIcon.SETTINGS -> R.drawable.ic_settings
}

/** The layouts are part of the app, so they can always be read. */
internal fun ReadyLayout.read(assets: AssetManager): InterfaceSpec =
    InterfaceSpec.parse(assets.open(file).bufferedReader().use { it.readText() })

@Composable
internal fun IconAction(@DrawableRes icon: Int, @StringRes text: Int, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), stringResource(text)) }
}
