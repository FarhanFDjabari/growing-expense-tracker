package dev.djabari.growingexpensetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.data.Skip
import dev.djabari.growingexpensetracker.spec.ComponentSpec
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.ItemRef
import dev.djabari.growingexpensetracker.spec.Parameter
import dev.djabari.growingexpensetracker.spec.ScreenSpec
import dev.djabari.growingexpensetracker.spec.TabIcon
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.spec.pageOf
import dev.djabari.growingexpensetracker.spec.whereIs
import dev.djabari.growingexpensetracker.ui.design.Growth
import dev.djabari.growingexpensetracker.ui.design.Hold
import dev.djabari.growingexpensetracker.ui.design.Link
import dev.djabari.growingexpensetracker.ui.design.LocalGrowth
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Tint
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.blurredUnder
import dev.djabari.growingexpensetracker.ui.design.grownFrom
import dev.djabari.growingexpensetracker.ui.design.ignoreTouches
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.form.BudgetForm
import dev.djabari.growingexpensetracker.ui.form.CategoryForm
import dev.djabari.growingexpensetracker.ui.form.CorrectBalanceSheet
import dev.djabari.growingexpensetracker.ui.form.SourceForm
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.TransactionForm
import dev.djabari.growingexpensetracker.ui.navigation.Place
import dev.djabari.growingexpensetracker.ui.navigation.Screens
import dev.djabari.growingexpensetracker.ui.navigation.Stacks
import dev.djabari.growingexpensetracker.ui.navigation.Stop
import dev.djabari.growingexpensetracker.ui.navigation.Where
import dev.djabari.growingexpensetracker.ui.navigation.has
import dev.djabari.growingexpensetracker.ui.navigation.rememberScreens
import java.time.LocalDate
import kotlinx.coroutines.launch

/** The add button is always there, so it needs no saved ID. */
private const val ADD_BUTTON = "add button"

/** Shows [spec]: its tabs, its screens and the way between them. [current] is false while something else replaces it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
internal fun PersonalInterface(
    spec: InterfaceSpec, book: Book, money: Money, store: LedgerStore, today: LocalDate, current: Boolean,
    onPick: (ComponentSpec, Parameter, ItemRef) -> Unit, onChat: () -> Unit,
    /** How many payments wait to be checked. */
    foundPayments: Int, onPayments: () -> Unit,
    /** Set while the automatic backup fails. */
    onBackupSettings: (() -> Unit)?,
    onCurrencies: () -> Unit,
    /** Set while there are no reminders of bills. */
    onRemind: (() -> Unit)?,
    data: DataActions,
    /** Saves some transactions as a file. [done] is called once it is there. */
    onExport: (ids: Set<Long>, asExcel: Boolean, done: () -> Unit) -> Unit,
    /** A form to open now. */
    asked: Place?, onAskedShown: () -> Unit,
    /** A filled-in transaction was saved in its form. */
    onEntered: (FoundOrigin, source: Long) -> Unit,
    /** Two sources became one. */
    onMerged: suspend (from: Long, into: Long) -> Unit,
    /** Opens the quick entry, with what the screen is about. */
    onQuick: (TransactionDraft) -> Unit,
    /** Whether the user found out that the add button can be held. */
    knowsHold: Boolean,
    /** Whether a form is open, which the quick entry must not cover. */
    onForm: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    val add = stringResource(R.string.add)
    val tabs = spec.tabs.map { it.screen }
    var saved by rememberSaveable { mutableStateOf(Stacks(tabs.first())) }
    /** The interface and the data may have changed since the stops were remembered. */
    fun now() = saved.there(tabs, spec::has, book::has)
    val stacks = now()
    val stops = stacks.here
    val place = stacks.place
    val screen = (place as? Place.Screen)?.let { spec.screen(it.id) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    // The source whose balance is being corrected.
    var correcting by rememberSaveable { mutableStateOf<Long?>(null) }
    var formsSaved by rememberSaveable { mutableIntStateOf(0) }
    // Whether the interface has a button of its own in view that does the same as the app's add button.
    var ownAddButton by remember { mutableStateOf(true) }
    fun where(tab: String, index: Int, stop: Stop): Where {
        val it = stop.place
        // Only a form that is a tab starts again. Everything else stays as it was left.
        val turn = if (it is Place.Screen && spec.screen(it.id)?.form != null) formsSaved else 0
        return Where("$tab $index ${(it as? Place.Edit)?.copy(draft = null) ?: it} $turn", index, tab, grew = stop.origin != null)
    }

    // What was tapped, until it opens something in the same moment.
    val tapped = remember { arrayOfNulls<String>(1) }
    fun open(next: Place) {
        saved = now().open(next, tapped[0])
        tapped[0] = null
    }
    fun back() {
        deleting = false
        saved = now().back(tabs.first())
    }
    fun leaveDeleted(item: Subject) {
        deleting = false
        saved = now().without(item)
    }
    fun merge(from: Long, into: Long) {
        scope.launch {
            if (store.mergeSource(from, into) is SaveResult.Saved) {
                touch(Touch.DONE)
                onMerged(from, into)
                leaveDeleted(Subject(Entity.SOURCE, from))
            }
        }
    }
    fun formDone() {
        // The form only closes after saving, so the newest transaction is the one from this form.
        (place as? Place.Edit)?.origin?.let { onEntered(it, store.book.value!!.ledger.transactions.maxBy { saved -> saved.id }.sourceId) }
        // A form that is a tab has nowhere to go back to, so it starts empty again.
        if (stops.size > 1) back() else formsSaved++
    }
    // The current tab was tapped, and has nothing open that could be closed.
    var toTop by remember { mutableStateOf(false) }
    /** A tab as the user left it, or from its start. The current one always starts again. */
    fun showTab(index: Int, asLeft: Boolean = true) {
        deleting = false
        tapped[0] = null
        toTop = false
        saved = now().show(tabs[index], asLeft)
    }
    // Why the current screen was opened, until it has dealt with it.
    var arrival by remember { mutableStateOf<Arrival?>(null) }
    /** To all of a feature: the tab that shows it, or else a screen of its own. The one way there, from everywhere. */
    fun go(wanted: Arrival) {
        val home = spec.whereIs(wanted.feature)
        val tab = tabs.indexOf(home.screen?.id)
        val target = if (home.screen != null) Place.Screen(home.screen.id) else Place.Whole(home.feature)
        arrival = Arrival(home.feature, home.filter ?: wanted.filter, wanted.searches)
        when {
            place == target -> Unit
            // Everything of that feature, whatever was open there.
            tab >= 0 -> showTab(tab, asLeft = false)
            else -> open(target)
        }
    }
    // Picked in a list, and only as long as that screen is there.
    val selection = rememberSelection()
    var deletingSelected by rememberSaveable { mutableStateOf(false) }
    var pickedOn by rememberSaveable { mutableStateOf<Place?>(null) }
    LaunchedEffect(place) {
        if (pickedOn != place) selection.leave()
        pickedOn = place
    }
    LaunchedEffect(book.ledger) { selection.keepOnly(book.ledger.transactions.map { it.id }.toSet()) }
    val shown = where(stacks.tab, stops.lastIndex, stops.last())
    LaunchedEffect(asked, current) {
        if (asked != null && current) {
            // A feature is wherever the layout has it.
            if (asked is Place.Whole) go(Arrival(asked.feature, TransactionFilter()))
            else if (place != asked) open(asked)
            onAskedShown()
        }
    }

    val titles = Feature.entries.associateWith { it.title() }
    val seeAll = stringResource(R.string.see_all)
    val quickName = stringResource(R.string.quick_entry)
    var skipping by rememberSaveable { mutableStateOf<Pair<Long, Skip>?>(null) }
    val actions = ScreenActions(
        link = { id ->
            val target = spec.screen(id)!!
            val icon = if (target.form == null) R.drawable.ic_open else R.drawable.ic_add
            // The add button of the app hides while this one is in view, so it can be held as well.
            val hold = target.form?.takeIf { it.entity == Entity.TRANSACTION && it.kind == null }
                ?.let { form -> Hold(quickName) { onQuick(TransactionDraft.startingWith(book, today).let { if (form.direction == null) it else it.withDirection(form.direction) }) } }
            Link(target.title, icon, target.icon(), hold) { open(Place.Screen(id)) }
        },
        addLink = { entity, startKind -> Link(add, R.drawable.ic_add, R.drawable.ic_add) { open(Place.Edit(entity, null, startKind)) } },
        whole = { feature, from, filter ->
            val home = spec.whereIs(feature)
            if (from == (home.screen?.id ?: home.feature.name)) null
            // Only a part of what is there, so its name would promise something else.
            else Link(if (home.filter != null) seeAll else home.screen?.title ?: titles.getValue(home.feature), R.drawable.ic_open, R.drawable.ic_open) { go(Arrival(feature, filter)) }
        },
        edit = { entity, id -> open(Place.Edit(entity, id)) },
        form = { spec.screen(it)?.form },
        history = { filter, about -> open(Place.History(filter, about)) },
        payBill = { scope.launch { touch(if (store.payBill(it, today) is SaveResult.Saved) Touch.DONE else Touch.REFUSED) } },
        skipBill = { id -> skipping = store.book.value?.skip(id)?.let { id to it } },
        repay = { loan, left ->
            val draft = TransactionDraft.startingWith(book, today).withLoan(loan.id, book).copy(sourceId = loan.sourceId, amount = money.toInput(left))
            open(Place.Edit(Entity.TRANSACTION, null, draft = draft, kind = Kind.REPAYMENT))
        },
        remind = onRemind,
        showIn = { code -> scope.launch { store.showIn(code) } },
        setCountLoans = { scope.launch { store.setCountLoansInTotals(it) } },
        pick = onPick,
        data = data,
    )
    val isForm = if (place is Place.Screen) screen?.form != null else place is Place.Edit
    LaunchedEffect(isForm) { onForm(isForm) }
    // Only where transactions are looked at, and filled in with what they are about.
    val newHere = when (place) {
        // On the first tab, unless the layout is about something else, such as only bills.
        is Place.Screen -> if ((place == Place.Screen(tabs.first()) && spec.screens.any { it.addsAnything() }) || (screen != null && Feature.HISTORY.homeIn(screen) != null)) TransactionDraft.startingWith(book, today) else null
        is Place.Whole -> if (place.feature == Feature.HISTORY) TransactionDraft.startingWith(book, today) else null
        is Place.History -> TransactionDraft.startingWith(book, today).about(place.filter, book)
        is Place.Edit -> null
    }
    // Only the screens of the interface can have one.
    LaunchedEffect(place) { if (place is Place.History || place is Place.Whole) ownAddButton = false }

    val hasTabs = spec.tabs.size > 1
    // A list scrolls under the tabs. A form ends above them, because its buttons are at the bottom.
    val softEdge by animateFloatAsState(if (hasTabs && !isForm) 1f else 0f, Motion.screen(), label = "edge")

    SharedTransitionLayout {
        val transitions = this
        Scaffold(
            topBar = {
                Column {
                    val title = screen?.title ?: when (place) {
                        is Place.History -> historyTitle(place.filter, place.about, book)
                        is Place.Whole -> titles.getValue(place.feature)
                        else -> title(place)
                    }
                    if (selection.isActive) SelectionBar(
                        selection, book, money, onExport = { onExport(selection.ids, it, selection::clear) }, onDelete = { deletingSelected = true },
                    ) else AppBar(
                        title, if (stops.size > 1) ::back else null,
                        content = {
                            AnimatedContent(title to (stops.size > 1), transitionSpec = { Motion.fade() }, label = "title") { (text, isOpened) ->
                                ScreenTitle(text, isOpened)
                            }
                        },
                        actions = {
                            if (place is Place.Edit && place.id != null) {
                                IconAction(R.drawable.ic_delete, R.string.delete) { deleting = true }
                            }
                            (place as? Place.History)?.about?.let { item ->
                                IconAction(R.drawable.ic_edit, item.entity.editText()) { open(Place.Edit(item.entity, item.id)) }
                            }
                            if (!isForm) {
                                IconAction(R.drawable.ic_search, R.string.search) {
                                    // A new search looks at everything, whatever was filtered before.
                                    val home = spec.whereIs(Feature.HISTORY).screen
                                    val isThere = place == (home?.let { Place.Screen(it.id) } ?: Place.Whole(Feature.HISTORY))
                                    go(Arrival(Feature.HISTORY, if (isThere) null else TransactionFilter(), searches = true))
                                }
                            }
                            IconAction(R.drawable.ic_chat, R.string.chat, onChat)
                        },
                    )
                    if (!isForm) {
                        if (onBackupSettings != null) {
                            Notice(stringResource(R.string.auto_backup_failed_short), palette.danger, onBackupSettings)
                        }
                        if (book.withoutRate.isNotEmpty()) {
                            Notice(stringResource(R.string.rate_missing_short, book.withoutRate.joinToString()), palette.warning, onCurrencies)
                        }
                        if (foundPayments > 0) {
                            Notice(pluralStringResource(R.plurals.payments_waiting, foundPayments, foundPayments), palette.selected, onPayments)
                        }
                    }
                }
            },
            bottomBar = {
                // A form that was opened gets the whole height. One that is a tab keeps the way out.
                AnimatedVisibility(
                    hasTabs && !(isForm && stops.size > 1),
                    // Not clipped, because the soft edge is drawn above the tabs.
                    enter = expandVertically(Motion.screen(), clip = false) + fadeIn(Motion.screen()),
                    exit = shrinkVertically(Motion.screen(), clip = false) + fadeOut(Motion.screen()),
                ) {
                    TabBar(
                        spec.tabs.map { Tab(spec.screen(it.screen)!!.title, it.icon.drawable()) },
                        selected = tabs.indexOf(stacks.tab),
                        softEdge = { softEdge },
                        onSelect = { if (tabs[it] == stacks.tab && stops.size == 1 && !isForm) toTop = true else showTab(it) },
                    )
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    newHere != null && !ownAddButton && !selection.isActive, enter = scaleIn(Motion.screen()) + fadeIn(Motion.screen()),
                    exit = scaleOut(Motion.screen()) + fadeOut(Motion.screen()),
                ) {
                    CompositionLocalProvider(LocalGrowth provides Growth(transitions, this) {}) {
                        AddButton(
                            Modifier.grownFrom(ADD_BUTTON),
                            onClick = {
                                tapped[0] = ADD_BUTTON
                                open(Place.Edit(Entity.TRANSACTION, null, draft = newHere))
                            },
                            onHold = { newHere?.let(onQuick) },
                        )
                    }
                }
            },
        ) { insets ->
            val bottom = PaddingValues(bottom = insets.calculateBottomPadding())
            val direction = LocalLayoutDirection.current
            val others = PaddingValues(insets.calculateStartPadding(direction), insets.calculateTopPadding(), insets.calculateEndPadding(direction))
            // Every tab keeps its screens, and Back leads from the last one through all that are listed.
            val open = tabs.associateWith { tab ->
                key(tab) {
                    rememberScreens(stacks[tab], { index, stop -> where(tab, index, stop) }) { stop, where ->
                        CompositionLocalProvider(LocalGrowth provides Growth(transitions, LocalNavAnimatedContentScope.current) { tapped[0] = it }, LocalSkip provides actions.skipBill, LocalSelection provides selection) {
                            Box(
                                Modifier.fillMaxSize().grownFrom(stop.origin).background(palette.background)
                                    .ignoreTouches(where.key != shown.key),
                            ) {
                                val aboveTabs = Modifier.padding(bottom).consumeWindowInsets(bottom)
                                // With no tabs below it, a form goes to the edge of the screen, and its keypad keeps clear of the system's buttons.
                                val form = if (hasTabs && where.depth == 0) aboveTabs else Modifier
                                when (val there = stop.place) {
                                    is Place.Edit -> BuiltInForm(there, book, money, store, today, ::formDone, form, ::merge, knowsHold)
                                    is Place.History -> HistoryContent(
                                        there.filter, there.about, book, money, today, if (hasTabs) Modifier else aboveTabs,
                                        covered = if (hasTabs) bottom.calculateBottomPadding() else 0.dp,
                                        onOpen = { open(Place.Edit(Entity.TRANSACTION, it)) }, onPay = actions.payBill, onTransfer = { open(Place.Edit(Entity.TRANSACTION, null, draft = TransactionDraft(today, direction = Direction.TRANSFER, sourceId = it), direction = Direction.TRANSFER)) }, onCorrect = { correcting = it },
                                        pageOf = spec::pageOf,
                                    )
                                    is Place.Whole -> ScreenContent(
                                        ScreenSpec(there.feature.name, "", null, there.feature.components.map { if (it.label == null) it else it.copy(label = there.feature.title()) }), book, money, today, actions,
                                        if (hasTabs) Modifier else aboveTabs, if (hasTabs) bottom.calculateBottomPadding() else 0.dp,
                                        arrival.takeIf { where.key == shown.key }, { arrival = null },
                                    )
                                    is Place.Screen -> {
                                        // On its way out it may already be gone from the interface.
                                        val content = spec.screen(there.id)
                                        when {
                                            content == null -> Unit
                                            content.form == null -> ScreenContent(
                                                content, book, money, today, actions, if (hasTabs) Modifier else aboveTabs,
                                                covered = if (hasTabs) bottom.calculateBottomPadding() else 0.dp,
                                                arrival = arrival.takeIf { where.key == shown.key }, onArrived = { arrival = null },
                                                toTop = toTop && where.key == shown.key, onTop = { toTop = false },
                                            ) {
                                                if (where.key == shown.key) ownAddButton = it
                                            }
                                            else -> PersonalForm(content, book, money, store, today, ::formDone, form)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // While something covers all of this, Back is about that, so there is nothing to go back to here.
            val all = stacks.trail(tabs.first()).flatMap(open::getValue).let { if (current) it else it.takeLast(1) }
            Screens(
                remember(all) { all },
                // What grows stays below the title, which changes by itself.
                Modifier.blurredUnder(bottom.calculateBottomPadding()) { softEdge }.padding(others).consumeWindowInsets(others),
                ::movePlace, ::back,
            )
            // After the screens, so Back first ends the selection.
            BackHandler(current && selection.isActive) { selection.clear() }
        }
    }
    correcting?.takeIf { it in book.sourceNames }?.let { source ->
        CorrectBalanceSheet(source, book, money.of(book.currencyOf(source)), { correcting = null }) { actual ->
            correcting = null
            scope.launch { touch(if (store.correctBalance(source, actual, today) is SaveResult.Saved) Touch.DONE else Touch.REFUSED) }
        }
    }
    if (deletingSelected && selection.isActive) {
        DeleteSelectedDialog(
            selection.ids, book, store,
            onDeleted = {
                deletingSelected = false
                selection.clear()
            },
            onDismiss = { deletingSelected = false },
        )
    }
    skipping?.let { (id, skip) -> SkipDialog(id, skip, store, onSkipped = { skipping = null }, onDismiss = { skipping = null }) }
    if (deleting && place is Place.Edit && place.id != null) {
        DeleteDialog(place.entity, place.id, book, store, onDeleted = { leaveDeleted(Subject(place.entity, place.id)) }, onDismiss = { deleting = false })
    }
}

/** Tabs are next to each other. What grows covers what is below it. */
private fun movePlace(from: Where, to: Where): ContentTransform {
    val forward = to.depth > from.depth
    val grows = (if (forward) to else from).grew
    return if (to.tab != from.tab || to.depth == from.depth || grows) Motion.fade() else Motion.between(forward)
}

/** In place of the title while transactions are picked. */
@Composable
private fun SelectionBar(selection: Selection, book: Book, money: Money, onExport: (asExcel: Boolean) -> Unit, onDelete: () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    AppBar(
        "", null, navigation = { IconAction(R.drawable.ic_close, R.string.cancel_selection, selection::clear) },
        content = { SelectionTitle(selection.ids, book, money) },
        actions = {
            IconAction(R.drawable.ic_select_all, R.string.select_all, selection::selectAll)
            Box {
                IconAction(R.drawable.ic_download, R.string.export_selected) { choosing = true }
                DropdownMenu(choosing, { choosing = false }) {
                    listOf(R.string.as_excel to true, R.string.as_csv to false).forEach { (text, asExcel) ->
                        DropdownMenuItem(
                            { Text(stringResource(text)) },
                            {
                                choosing = false
                                onExport(asExcel)
                            },
                        )
                    }
                }
            }
            IconAction(R.drawable.ic_delete, R.string.delete, onDelete)
        },
    )
}

/** Something that waits for the user, above every screen that isn't a form. */
@Composable
private fun Notice(text: String, tint: Tint, onOpen: () -> Unit) {
    Row(
        Modifier.padding(horizontal = Space.edge, vertical = 4.dp).clip(RoundedCornerShape(Radius.control))
            .background(tint.container).padding(start = Space.edge, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text, Modifier.weight(1f), color = tint.content, style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onOpen) { Text(stringResource(R.string.check), color = tint.content) }
    }
}

/** Whether this is a form for ordinary transactions, like the one the app's own add button opens. */
private fun ScreenSpec.addsAnything(): Boolean =
    form?.entity == Entity.TRANSACTION && (form.kind == null || form.kind == Kind.DEFAULT)

@Composable
private fun title(place: Place) = stringResource(
    when {
        place is Place.Edit && place.direction == Direction.TRANSFER -> R.string.transfer
        place is Place.Edit && place.kind == Kind.REPAYMENT -> R.string.record_repayment
        place !is Place.Edit -> R.string.add_transaction
        place.id == null -> newItemTitle(place.entity)
        else -> place.entity.editText()
    },
)

private fun Entity.editText(): Int = when (this) {
    Entity.TRANSACTION -> R.string.edit_transaction
    Entity.SOURCE -> R.string.edit_source
    Entity.CATEGORY -> R.string.edit_category
    Entity.BUDGET -> R.string.edit_budget_post
}

@Composable
private fun BuiltInForm(
    place: Place.Edit, book: Book, money: Money, store: LedgerStore, today: LocalDate, onDone: () -> Unit, modifier: Modifier,
    onMerge: (from: Long, into: Long) -> Unit, knowsHold: Boolean,
) {
    when (place.entity) {
        Entity.TRANSACTION -> TransactionForm(book, money, store, today, onDone, modifier, place.id, direction = place.direction, kind = place.kind, startKind = place.startKind, start = place.draft, startLine = place.line, filled = place.filled, lineHint = if (knowsHold) null else stringResource(R.string.hold_hint))
        Entity.SOURCE -> SourceForm(book, money, store, onDone, modifier, place.id, onMerge = place.id?.let { id -> { into -> onMerge(id, into) } })
        Entity.CATEGORY -> CategoryForm(book, store, onDone, modifier, place.id)
        Entity.BUDGET -> BudgetForm(book, money, store, today, onDone, modifier, place.id)
    }
}

/**
 * A form screen of the interface spec. It only adds. A transaction is added often, so its form can be as short as the
 * interface wants. Everything else has the same complete form for adding and editing.
 */
@Composable
private fun PersonalForm(
    screen: ScreenSpec, book: Book, money: Money, store: LedgerStore, today: LocalDate, onDone: () -> Unit,
    modifier: Modifier,
) {
    val form = screen.form!!
    val items = screen.formItems()
    when (form.entity) {
        Entity.TRANSACTION ->
            TransactionForm(book, money, store, today, onDone, modifier, items = items, direction = form.direction, kind = form.kind)
        Entity.SOURCE -> SourceForm(book, money, store, onDone, modifier)
        Entity.CATEGORY -> CategoryForm(book, store, onDone, modifier)
        Entity.BUDGET -> BudgetForm(book, money, store, today, onDone, modifier)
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

/** Tapped, it opens the complete form. Held, the quick entry. */
@Composable
private fun AddButton(modifier: Modifier, onClick: () -> Unit, onHold: () -> Unit) {
    Surface(modifier, MaterialTheme.shapes.medium, palette.primary, palette.onPrimary, shadowElevation = 6.dp) {
        Box(
            Modifier.combinedClickable(role = Role.Button, onLongClickLabel = stringResource(R.string.quick_entry), onLongClick = onHold, onClick = onClick).size(56.dp),
            Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_transaction)) }
    }
}
