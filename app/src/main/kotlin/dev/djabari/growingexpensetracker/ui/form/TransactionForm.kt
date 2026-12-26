package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyHorizontalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.spec.fits
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.RateLine
import dev.djabari.growingexpensetracker.ui.SectionHeader
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.formatted
import dev.djabari.growingexpensetracker.ui.refusalText
import dev.djabari.growingexpensetracker.ui.text
import java.time.LocalDate
import kotlinx.coroutines.launch

private fun inputs(vararg fields: Field) = fields.map { FormItem.Input(it) }

/** Everything about a transaction. What only some of them have, such as a person, appears by itself. */
val TRANSACTION_ITEMS: List<FormItem> = inputs(
    Field.AMOUNT, Field.DIRECTION, Field.CATEGORY, Field.SOURCE, Field.DATE, Field.KIND, Field.BUDGET, Field.NOTES,
)

/**
 * All of [TRANSACTION_ITEMS], with the labels this form has for some of them. With a fixed direction there is nothing to
 * choose: a form that says it is for a transfer or an expense must not save something else.
 */
fun List<FormItem>.withEverything(fixedDirection: Direction? = null): List<FormItem> {
    val own = filterIsInstance<FormItem.Input>().associateBy { it.field }
    return TRANSACTION_ITEMS.map { own[(it as FormItem.Input).field] ?: it }.filter { fixedDirection == null || it.field != Field.DIRECTION }
}

fun List<FormItem>.hidesSomething(fixedDirection: Direction? = null): Boolean =
    !containsAll(withEverything(fixedDirection).filter { (it as FormItem.Input).field != Field.BUDGET })

/**
 * Adds a transaction, or edits the one with [id]: the amount on a keypad that also calculates, and everything else as
 * chips that are already on screen. [items] may leave fields out: they get the defaults from SPEC_FORMAT.md, and the user
 * can still show them. With a fixed [direction] or [kind], the user can only choose what goes with it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionForm(
    book: Book,
    money: Money,
    store: LedgerStore,
    today: LocalDate,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    id: Long? = null,
    items: List<FormItem> = TRANSACTION_ITEMS,
    direction: Direction? = null,
    kind: Kind? = null,
    /** Chosen at first, but not fixed. */
    startKind: Kind? = null,
    /** What was already entered somewhere else. */
    start: TransactionDraft? = null,
    /** What the user wrote about it already. */
    startLine: String = "",
) {
    // Here the amount of the draft is what was typed, which may be a calculation.
    val empty = rememberSaveable {
        if (id != null) TransactionDraft.of(id, book, money)
        else start ?: TransactionDraft.startingWith(book, today)
            .withDirection(direction ?: Direction.EXPENSE).withKind(kind ?: startKind ?: Kind.DEFAULT, book)
    }
    // A repayment starts from its loan, and a payment from a notification is described already.
    val canWrite = id == null && kind == null && empty.kind != Kind.REPAYMENT && empty.amount.isEmpty()
    val reader = remember(book.sourceNames, book.currencies, today) { LineReader.of(book, today) }
    /** What the user wrote, as forms. A form for an expense stays one, whatever they write. */
    fun formsOf(spoken: List<SpokenTransaction>) = spoken.map { one ->
        TransactionDraft.of(one, book, money, today, empty).let { if (direction == null) it else it.withDirection(direction) }
    }
    var line by rememberSaveable { mutableStateOf(startLine) }
    // What the words say, one for each payment. The first is in the form, and the others come after it is saved.
    var written by rememberSaveable { mutableStateOf<List<TransactionDraft>>(if (canWrite) ArrayList(formsOf(reader.read(startLine))) else arrayListOf()) }
    var draft by rememberSaveable { mutableStateOf(written.firstOrNull() ?: empty) }
    var problem by rememberSaveable { mutableStateOf<AiFailure?>(null) }
    var nothingFound by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun fillIn(spoken: List<SpokenTransaction>) {
        val new = formsOf(spoken)
        draft = draft.following(written.firstOrNull() ?: empty, new.firstOrNull() ?: empty)
        written = ArrayList(new)
        problem = null
        nothingFound = false
    }
    var showsAll by rememberSaveable { mutableStateOf(false) }
    // What is fixed isn't asked. A repayment gets the rest from its loan.
    val fixed = when {
        kind == Kind.REPAYMENT -> setOf(Field.DIRECTION, Field.KIND, Field.CATEGORY)
        direction != null -> setOf(Field.DIRECTION)
        else -> emptySet()
    }
    val listed = items.filter { (it as? FormItem.Input)?.field !in fixed }
    // What the words filled in can always be seen, also in a form that leaves it out.
    val fromWords = written.firstOrNull()?.let { words ->
        setOfNotNull(
            Field.DIRECTION.takeIf { words.direction != empty.direction }, Field.CATEGORY.takeIf { words.categoryId != null }, Field.SOURCE.takeIf { words.sourceId != empty.sourceId },
            Field.DATE.takeIf { words.date != empty.date }, Field.KIND.takeIf { words.kind != empty.kind }, Field.NOTES.takeIf { words.notes.isNotEmpty() },
        )
    }.orEmpty()
    val shown = if (showsAll) items.withEverything(direction) else {
        listed + (fromWords - listed.mapNotNull { (it as? FormItem.Input)?.field }.toSet()).map { FormItem.Input(it) }
    }
    val finished = draft.copy(amount = money.calculated(draft.amount))
    val saver = rememberSaver(finished.build(book, money), { store.saveDraft(it, today) }) {
        val next = written.drop(1)
        if (next.isEmpty()) onSaved()
        else {
            line = ""
            written = ArrayList(next)
            draft = next.first()
        }
    }
    val touch = rememberTouch()
    val own = money.of(book.currencyOf(draft.sourceId))
    // With an amount already there, the rest is what someone comes for.
    var typing by rememberSaveable { mutableStateOf(draft.amount.isEmpty()) }
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.isScrollInProgress) { if (scroll.isScrollInProgress) typing = false }

    Column(modifier.fillMaxSize()) {
        TypedAmount(
            draft.amount, own, wrong = saver.wrong(Field.AMOUNT), { key -> draft = draft.copy(amount = money.press(draft.amount, key)) },
            onOpen = if (typing) null else ({ typing = true }),
        )
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 8.dp), Arrangement.spacedBy(Space.gap)) {
            if (canWrite) {
                val assistant = LocalLineAssistant.current
                WrittenLine(
                    line, { new ->
                        line = new
                        // Once there is an amount, the keypad has nothing to add.
                        fillIn(reader.read(new))
                        typing = draft.amount.isEmpty()
                    },
                    more = (written.size - 1).coerceAtLeast(0),
                    onAsk = assistant?.let {
                        {
                            scope.launch {
                                asking = true
                                when (val answer = it.describe(line, book.settings?.currency)) {
                                    is Described.Failed -> problem = answer.reason
                                    is Described.Done -> if (answer.transactions.isEmpty()) nothingFound = true else {
                                        fillIn(answer.transactions)
                                        typing = false
                                    }
                                }
                                asking = false
                            }
                        }
                    },
                    asking, problem?.text() ?: if (nothingFound) stringResource(R.string.line_nothing) else null,
                )
            }
            draft.visible(shown, book).forEach { item ->
                when (item) {
                    is FormItem.Header -> Box(Modifier.padding(horizontal = Space.edge)) { SectionHeader(item.label) }
                    // Fields come and go, and each keeps its own open menu or dialog.
                    is FormItem.Input -> key(item.field) {
                        TransactionField(
                            item.field, item.label ?: if (item.field == Field.SOURCE && draft.direction == Direction.TRANSFER) stringResource(R.string.from) else item.field.usualLabel(), draft, { draft = it }, finished, money, book, store, today, saver.wrong(item.field), direction,
                        )
                    }
                }
            }
            if (!showsAll && kind == null && listed.hidesSomething(direction)) {
                TextButton({ showsAll = true }, Modifier.padding(horizontal = Space.edge - 8.dp)) { Text(stringResource(R.string.show_all_fields)) }
            }
        }
        saver.refused?.let {
            Text(refusalText(it), Modifier.padding(horizontal = Space.edge + 4.dp, vertical = 4.dp), palette.danger.content)
        }
        FormBottom {
            // The phone's keyboard takes its place while a note is written.
            AnimatedVisibility(typing && !WindowInsets.isImeVisible) {
                Box(Modifier.padding(bottom = 12.dp)) {
                    Keypad(money) { keys ->
                        touch(Touch.KEY)
                        draft = draft.copy(amount = keys.fold(draft.amount, money::press))
                    }
                }
            }
            MainButton(stringResource(R.string.save), enabled = !saver.saving) {
                saver.submit()
            }
        }
    }
}

/** Adds a transaction without an ID, and updates one with an ID. */
internal suspend fun LedgerStore.saveDraft(built: Pair<Transaction, Details>, today: LocalDate): SaveResult {
    val (transaction, details) = built
    val result = if (transaction.id == 0L) addTransaction(transaction, details) else updateTransaction(transaction, details)
    // A series that starts in the past is due already.
    if (result is SaveResult.Saved) addDueRepeats(today)
    return result
}

@Composable
private fun TransactionField(
    field: Field,
    label: String,
    draft: TransactionDraft,
    onChange: (TransactionDraft) -> Unit,
    /** With the amount worked out. */
    finished: TransactionDraft,
    money: Money,
    book: Book,
    store: LedgerStore,
    today: LocalDate,
    wrong: Boolean,
    fixedDirection: Direction?,
) {
    @Composable
    fun error(text: Int) = stringResource(text).takeIf { wrong }
    @Composable
    fun Padded(content: @Composable () -> Unit) = Box(Modifier.padding(horizontal = Space.edge)) { content() }
    when (field) {
        Field.AMOUNT -> Unit // At the top.
        Field.DIRECTION -> Padded {
            Segments(label, Direction.entries.map { it to it.text() }, draft.direction, { onChange(draft.withDirection(it)) })
        }
        Field.KIND -> Labelled(label) {
            ChipRow {
                // A correction goes both ways, so it doesn't belong in a form for one direction.
                Kind.entries.filter { fixedDirection == null || (it.fits(fixedDirection) && it != Kind.CORRECTION) }.forEach { kind ->
                    Chip(kind.text(), kind == draft.kind) {
                        val changed = draft.withKind(kind, book)
                        onChange(changed.copy(direction = fixedDirection ?: changed.direction))
                    }
                }
            }
        }
        Field.CATEGORY -> Labelled(label) {
            Categories(book, draft.direction, draft.categoryId, store) { onChange(draft.copy(categoryId = it)) }
        }
        Field.SOURCE -> Labelled(label, error(R.string.source_error)) {
            // A loan is repaid in its own currency.
            val loan = book.ledger.transactions.find { it.id == draft.loanId && draft.kind == Kind.REPAYMENT }
            val fitting = if (loan == null) book.sourceNames else book.sourceNames.filterKeys { book.currencyOf(it) == book.currencyOf(loan) }
            Sources(fitting, draft.sourceId, store) { onChange(draft.copy(sourceId = it, arrived = "")) }
        }
        Field.DESTINATION -> Labelled(label, error(R.string.destination_error)) {
            Sources(book.sourceNames - setOfNotNull(draft.sourceId), draft.toSourceId, store) { onChange(draft.copy(toSourceId = it, arrived = "")) }
        }
        Field.ARRIVED -> Padded {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val from = book.currencyOf(draft.sourceId)
                val to = book.currencyOf(draft.toSourceId)
                AmountInput(
                    stringResource(R.string.arrives_in, book.sourceNames[draft.toSourceId].orEmpty()), money.of(to),
                    draft.arrived.ifEmpty { finished.arrival(book, money)?.let(money::toInput).orEmpty() },
                    { onChange(draft.copy(arrived = it)) }, error(R.string.arrived_error),
                )
                RateLine(from, to, book, store, Modifier.padding(start = 4.dp))
            }
        }
        Field.BUDGET -> {
            val running = book.chosenBudgets.filter { it.periodOn(draft.date) != null || it.id == draft.budgetPostId }
            if (running.isNotEmpty()) {
                Labelled(label) {
                    ChipRow {
                        running.forEach { post ->
                            val chosen = post.id == draft.budgetPostId
                            Chip(book.budgetPostNames.getValue(post.id), chosen) { onChange(draft.copy(budgetPostId = if (chosen) null else post.id)) }
                        }
                    }
                }
            }
        }
        Field.DATE -> Labelled(label) {
            // A bill has a date of its own for when it is due.
            Dates(draft.date, listOf(today to R.string.today, today.minusDays(1) to R.string.yesterday)) {
                onChange(draft.copy(date = it, dueDate = if (draft.isBill) draft.dueDate else it))
            }
        }
        Field.DUE_DATE -> Column(verticalArrangement = Arrangement.spacedBy(Space.gap)) {
            Labelled(label) {
                Dates(draft.dueDate, listOf(today to R.string.today, today.plusDays(1) to R.string.tomorrow)) { onChange(draft.copy(dueDate = it)) }
            }
            Padded {
                Panel(label = null) {
                    SwitchRow(stringResource(R.string.paid), draft.paid, { onChange(draft.copy(paid = it)) }, Modifier.padding(horizontal = Space.edge))
                }
            }
        }
        Field.REPEAT -> Labelled(label) { Repeats(draft, book) { onChange(draft.copy(repeatEvery = it)) } }
        Field.PERSON -> Padded { TextInput(label, draft.person, { onChange(draft.copy(person = it)) }, error(R.string.person_error)) }
        Field.LOAN -> Labelled(label, error(R.string.loan_error)) {
            // Loans still open, and the one already chosen even if it is paid back.
            val loans = book.ledger.transactions.filter {
                (it.kind == Kind.LENT || it.kind == Kind.BORROWED) &&
                    (fixedDirection == null || book.ledger.repaymentDirection(it.id) == fixedDirection) &&
                    (it.id == draft.loanId || book.ledger.outstanding(it.id) > 0)
            }
            if (loans.isEmpty()) Text(stringResource(R.string.no_loans), Modifier.padding(horizontal = Space.edge + 4.dp))
            ChipRow {
                loans.forEach { loan ->
                    val person = book.details[loan.id]?.person.orEmpty()
                    Chip("${loan.kind.text()}: $person", loan.id == draft.loanId, { LetterTile(person, loan.id, 28.dp) }) { onChange(draft.withLoan(loan.id, book)) }
                }
            }
        }
        Field.NOTES -> Padded { TextInput(label, draft.notes, { onChange(draft.copy(notes = it)) }, singleLine = false) }
        else -> error("$field is not a transaction field")
    }
}

@Composable
private fun Repeats(draft: TransactionDraft, book: Book, onChange: (RepeatEvery?) -> Unit) {
    val saved = book.ledger.transactions.find { it.id == draft.id && it.kind == draft.kind }
    val hasSchedule = book.details[draft.id]?.repeat != null
    // The schedule is with a newer one. An unpaid subscription without a schedule can still get one.
    if (saved != null && !hasSchedule && saved.paid) {
        Text(stringResource(R.string.not_newest), Modifier.padding(horizontal = Space.edge + 4.dp))
        return
    }
    ChipRow {
        RepeatEvery.entries.forEach { every -> Chip(every.text(), every == draft.repeatEvery) { onChange(every) } }
        if (saved != null) Chip(stringResource(if (hasSchedule) R.string.stop_repeating else R.string.does_not_repeat), draft.repeatEvery == null) { onChange(null) }
    }
}

@Composable
private fun Labelled(label: String, error: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            error ?: label, Modifier.padding(horizontal = Space.edge + 4.dp),
            color = if (error != null) palette.danger.content else palette.mutedInk, style = MaterialTheme.typography.labelLarge,
        )
        content()
    }
}

/** Categories used most often first, in two rows, so most are visible at once. */
@Composable
private fun Categories(book: Book, direction: Direction, selected: Long?, store: LedgerStore, onSelect: (Long?) -> Unit) {
    // Not sorted again while the form is open: a chip must not move under the finger. What was chosen before is in view.
    val order = remember(direction) { (listOfNotNull(selected) + book.categoriesByUse(direction)).distinct() }
    val categories = (order + (book.categoryNames.keys - order.toSet())).filter { it in book.categoryNames }
    val rows = if (categories.size > 3) 2 else 1
    LazyHorizontalStaggeredGrid(
        StaggeredGridCells.Fixed(rows), Modifier.fillMaxWidth().height(if (rows == 2) 96.dp else 44.dp),
        contentPadding = PaddingValues(horizontal = Space.edge),
        horizontalItemSpacing = 8.dp, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(categories, key = { it }) { id ->
            val name = book.categoryNames.getValue(id)
            Chip(name, id == selected, { LetterTile(name, id, 28.dp) }) { onSelect(if (id == selected) null else id) }
        }
        item(key = "new") {
            NewChip(stringResource(R.string.new_category), { store.addCategory(it) }, onSelect)
        }
    }
}

@Composable
private fun Sources(names: Map<Long, String>, selected: Long?, store: LedgerStore, onSelect: (Long) -> Unit) {
    val first = remember { selected }
    ChipRow {
        names.toList().sortedBy { it.first != first }.forEach { (id, name) -> Chip(name, id == selected, { LetterTile(name, id, 28.dp) }) { onSelect(id) } }
        NewChip(stringResource(R.string.new_source), { store.addSource(it) }, onSelect)
    }
}

/** The [usual] dates, and a calendar for any other. */
@Composable
private fun Dates(date: LocalDate, usual: List<Pair<LocalDate, Int>>, onChange: (LocalDate) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    ChipRow {
        val other = usual.none { it.first == date }
        usual.forEach { (day, name) -> Chip(stringResource(name), date == day) { onChange(day) } }
        Chip(
            if (other) date.formatted() else stringResource(R.string.other_date), other,
            { Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp)) },
        ) { choosing = true }
    }
    if (choosing) CalendarDialog(date, onChange, { choosing = false })
}

/** Creates an item by name, which is then chosen. */
@Composable
private fun NewChip(label: String, add: suspend (name: String) -> SaveResult, onAdded: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf(false) }
    Chip(label, false, { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp), palette.primary) }) { adding = true }
    if (adding) {
        NameDialog(label, { adding = false }) { name ->
            adding = false
            scope.launch { (add(name) as? SaveResult.Saved)?.let { onAdded(it.id) } }
        }
    }
}
