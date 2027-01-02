package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.data.Skip
import dev.djabari.growingexpensetracker.data.timeNow
import dev.djabari.growingexpensetracker.receipts.recorded
import dev.djabari.growingexpensetracker.spec.fits
import dev.djabari.growingexpensetracker.ui.AttachmentIntake
import dev.djabari.growingexpensetracker.ui.LocalAttachments
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.Picked
import dev.djabari.growingexpensetracker.ui.RateLine
import dev.djabari.growingexpensetracker.ui.SectionHeader
import dev.djabari.growingexpensetracker.ui.SkipDialog
import dev.djabari.growingexpensetracker.ui.Taken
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
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    /** What they already have from the quick entry. */
    filled: Filled? = null,
    /** Says something about the line, while nothing is written. */
    lineHint: String? = null,
) {
    val empty = rememberSaveable {
        if (filled != null) filled.empty else if (id != null) TransactionDraft.of(id, book, money)
        else start ?: TransactionDraft.startingWith(book, today)
            .withDirection(direction ?: Direction.EXPENSE).withKind(kind ?: startKind ?: Kind.DEFAULT, book)
    }
    // A repayment starts from its loan, and a payment from a notification is described already.
    val canWrite = id == null && kind == null && empty.kind != Kind.REPAYMENT && empty.amount.isEmpty()
    val entry = rememberEntry(book, money, today, direction) { filled ?: Filled(empty, "", emptyList(), empty) }
    // Here the amount of the draft is what was typed, which may be a calculation.
    var draft by entry::draft
    val scope = rememberCoroutineScope()
    var showsAll by rememberSaveable { mutableStateOf(false) }
    // What is fixed isn't asked. A repayment gets the rest from its loan.
    val fixed = when {
        kind == Kind.REPAYMENT -> setOf(Field.DIRECTION, Field.KIND, Field.CATEGORY)
        direction != null -> setOf(Field.DIRECTION)
        else -> emptySet()
    }
    val listed = items.filter { (it as? FormItem.Input)?.field !in fixed }
    // What the words filled in can always be seen, also in a form that leaves it out.
    val fromWords = entry.written.firstOrNull()?.let { words ->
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
        if (!entry.next()) onSaved()
    }
    val touch = rememberTouch()
    /** A file is being copied for an attachment. */
    var taking by remember { mutableStateOf(false) }
    val own = money.of(book.currencyOf(draft.sourceId))
    // With an amount already there, or a receipt that has it, the rest is what someone comes for.
    var typing by rememberSaveable { mutableStateOf(draft.amount.isEmpty() && entry.receipt?.isRead != false) }
    LaunchedEffect(Unit) {
        if (startLine.isEmpty() || entry.line.isNotEmpty() || !canWrite) return@LaunchedEffect
        entry.write(startLine)
        typing = draft.amount.isEmpty()
    }
    val attachmentTools = LocalAttachments.current
    val receiptTools = LocalReceipts.current.takeIf { direction == null || direction == Direction.EXPENSE }
    val assistant = LocalLineAssistant.current
    val currency = book.settings?.currency
    val cache = LocalContext.current.cacheDir
    var receiptTrouble by rememberSaveable { mutableStateOf<Int?>(null) }

    fun takeReceipt(picked: Picked) {
        scope.launch {
            taking = true
            typing = false
            receiptTrouble = null
            val taken = withContext(Dispatchers.IO) { AttachmentIntake(attachmentTools!!.store, cache, receiptTools!!.originals).take(picked.name, picked.open).also { picked.done() } }
            taking = false
            when (taken) {
                is Taken.Done -> entry.take(taken.attachment)
                Taken.Unreadable -> receiptTrouble = R.string.attachment_not_taken
                Taken.TooLarge -> receiptTrouble = R.string.attachment_too_large
                Taken.NoRoom -> receiptTrouble = R.string.attachment_no_room
            }
            if (taken !is Taken.Done) typing = draft.amount.isEmpty()
        }
    }
    // Not when another AI is chosen in the meantime. One receipt is read once.
    LaunchedEffect(entry.receipt?.attachment, entry.receipt?.isRead == false) {
        if (receiptTools == null || entry.receipt?.isRead != false) return@LaunchedEffect
        scope.launch {
            entry.readReceipt(receiptTools.scanner, assistant, currency, today)
            typing = draft.amount.isEmpty()
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.isScrollInProgress) { if (scroll.isScrollInProgress) typing = false }

    Column(modifier.fillMaxSize()) {
        TypedAmount(
            draft.amount, own, wrong = saver.wrong(Field.AMOUNT), { key -> draft = draft.copy(amount = money.press(draft.amount, key)) },
            onOpen = if (typing) null else ({ typing = true }),
        )
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 8.dp), Arrangement.spacedBy(Space.gap)) {
            val receipt = entry.receipt
            if (receipt != null && attachmentTools != null && receipt.attachment in draft.attachments) {
                ReceiptPanel(
                    entry, receipt, attachmentTools, own, onAmount = { draft = draft.copy(amount = it.typedIn(money)) },
                    onAsk = assistant?.takeIf { !it.isOnPhone }?.let {
                        {
                            scope.launch {
                                entry.askAboutReceipt(it, currency, today)
                                typing = draft.amount.isEmpty()
                            }
                        }
                    },
                    onPicked = ::takeReceipt,
                )
                receiptTrouble?.let { Text(stringResource(it, AttachmentIntake.MOST_PDF_MB), Modifier.padding(horizontal = Space.edge + 4.dp), palette.danger.content, style = MaterialTheme.typography.bodySmall) }
                val amount = money.parse(finished.amount)
                // Not asked again when the data changes, because that is when this one is saved.
                remember(receipt.attachment, amount, draft.sourceId, draft.direction, draft.date) {
                    book.recorded(receipt.attachment, amount, book.currencyOf(draft.sourceId), draft.direction, draft.date)
                }?.takeIf { receipt.isRead }?.let { recorded ->
                    RecordedPanel(recorded, book, money, enabled = !saver.saving) {
                        scope.launch {
                            val details = book.details[recorded.transaction.id] ?: Details()
                            val result = store.updateTransaction(recorded.transaction, details.copy(attachments = details.attachments + receipt.attachment))
                            touch(if (result is SaveResult.Saved) Touch.DONE else Touch.REFUSED)
                            if (result is SaveResult.Saved) onSaved()
                        }
                    }
                }
            } else if (canWrite && receipt == null) {
                // Once there is an amount, the keypad has nothing to add.
                fun written() {
                    typing = draft.amount.isEmpty()
                }
                WrittenLine(
                    entry.line, {
                        entry.write(it)
                        written()
                    },
                    entry.more,
                    onHeard = {
                        entry.hear(it)
                        written()
                        scope.launch {
                            entry.readHeard(assistant, currency)
                            written()
                        }
                    },
                    onAsk = assistant?.let {
                        {
                            scope.launch {
                                entry.ask(it, currency)
                                written()
                            }
                        }
                    },
                    entry.asking || (taking && receiptTools != null), receiptTrouble?.let { stringResource(it, AttachmentIntake.MOST_PDF_MB) } ?: entry.trouble(), hint = lineHint, readBy = entry.reader(),
                    receiptButton = if (receiptTools == null || attachmentTools == null) null else ({ ReceiptButton(attachmentTools, ::takeReceipt) }),
                )
            }
            // What was skipped counts in no budget, so there is nothing to choose.
            val isSkipped = book.details[draft.id]?.skipped == true
            draft.visible(shown, book).filterNot { isSkipped && (it as? FormItem.Input)?.field == Field.BUDGET }.forEach { item ->
                when (item) {
                    is FormItem.Header -> Box(Modifier.padding(horizontal = Space.edge)) { SectionHeader(item.label) }
                    // Fields come and go, and each keeps its own open menu or dialog.
                    is FormItem.Input -> key(item.field) {
                        TransactionField(
                            item.field, item.label ?: if (item.field == Field.SOURCE && draft.direction == Direction.TRANSFER) stringResource(R.string.from) else item.field.usualLabel(), draft, { draft = it }, finished, money, book, store, today, saver.wrong(item.field), direction,
                        )
                        // Not with unsaved changes: the form of a skipped bill closes, and they would be lost.
                        if (item.field == Field.DUE_DATE && id != null) Reopen(id, book, store, enabled = draft == empty)
                        if (item.field == Field.REPEAT && id != null) SkipNext(id, book, store, isBill = draft.isBill, enabled = draft == empty, onSkippedBill = onSaved)
                    }
                }
            }
            attachmentTools?.let { tools ->
                Labelled(stringResource(R.string.attachments)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Attachments(draft.attachments, tools, onBusy = { taking = it }) { change -> draft = draft.copy(attachments = change(draft.attachments)) }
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
            MainButton(stringResource(R.string.save), enabled = !saver.saving && !taking) {
                saver.submit()
            }
        }
    }
}

/** Adds a transaction without an ID, and updates one with an ID. */
internal suspend fun LedgerStore.saveDraft(built: Pair<Transaction, Details>, today: LocalDate, time: LocalTime = timeNow()): SaveResult {
    val (transaction, entered) = built
    // Only what is entered on the same day happened just now, or not long ago.
    val isNow = transaction.id == 0L && entered.time == null && transaction.date == today && transaction.paid
    val details = if (isNow) entered.copy(time = time) else entered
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
            val counting = draft.countingBudgets(book)
            if (running.isNotEmpty() || counting.isNotEmpty()) {
                Labelled(if (counting.isEmpty()) label else stringResource(R.string.counts_in)) {
                    ChipRow {
                        counting.forEach { post ->
                            val counts = post.id !in draft.outsideBudgets
                            Chip(book.budgetPostNames.getValue(post.id), counts) {
                                onChange(draft.copy(outsideBudgets = if (counts) draft.outsideBudgets + post.id else draft.outsideBudgets - post.id))
                            }
                        }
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
            if (!draft.isBill || draft.paid) Time(draft, today) { onChange(draft.copy(time = it)) }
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
    if (saved != null && !hasSchedule && (saved.paid || book.isSkipped(saved) || book.goesOnElsewhere(saved.id))) {
        Text(stringResource(R.string.not_newest), Modifier.padding(horizontal = Space.edge + 4.dp))
        return
    }
    ChipRow {
        RepeatEvery.entries.forEach { every -> Chip(every.text(), every == draft.repeatEvery) { onChange(every) } }
        if (saved != null) Chip(stringResource(if (hasSchedule) R.string.stop_repeating else R.string.does_not_repeat), draft.repeatEvery == null) { onChange(null) }
    }
}

/** Says that the bill was skipped, and takes that back. */
@Composable
private fun Reopen(id: Long, book: Book, store: LedgerStore, enabled: Boolean) {
    if (book.details[id]?.skipped != true) return
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    Text(stringResource(R.string.skipped_text), Modifier.padding(horizontal = Space.edge + 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
    TextButton({ scope.launch { touch(if (store.reopen(id) is SaveResult.Saved) Touch.DONE else Touch.REFUSED) } }, Modifier.padding(horizontal = Space.edge - 8.dp), enabled) {
        Text(stringResource(R.string.reopen))
    }
}

/** After skipping a bill, the open one is another transaction. A repeating one stays the newest, with a later next date. */
@Composable
private fun SkipNext(id: Long, book: Book, store: LedgerStore, isBill: Boolean, enabled: Boolean, onSkippedBill: () -> Unit) {
    var asked by rememberSaveable { mutableStateOf<Skip?>(null) }
    val skip = book.skip(id)
    if (skip != null) TextButton({ asked = skip }, Modifier.padding(horizontal = Space.edge - 8.dp), enabled) {
        Icon(painterResource(R.drawable.ic_skip), null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.skip_date, skip.date.formatted()))
    }
    asked?.let {
        SkipDialog(
            id, it, store,
            onSkipped = {
                asked = null
                if (isBill) onSkippedBill()
            },
            onDismiss = { asked = null },
        )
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
internal fun Categories(book: Book, direction: Direction, selected: Long?, store: LedgerStore, onSelect: (Long?) -> Unit) {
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
internal fun Sources(names: Map<Long, String>, selected: Long?, store: LedgerStore, onSelect: (Long) -> Unit) {
    val first = remember { selected }
    ChipRow {
        names.toList().sortedBy { it.first != first }.forEach { (id, name) -> Chip(name, id == selected, { LetterTile(name, id, 28.dp) }) { onSelect(id) } }
        NewChip(stringResource(R.string.new_source), { store.addSource(it) }, onSelect)
    }
}

/** The [usual] dates, and a calendar for any other. */
@Composable
internal fun Dates(date: LocalDate, usual: List<Pair<LocalDate, Int>>, onChange: (LocalDate) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    ChipRow {
        val other = usual.none { it.first == date }
        usual.forEach { (day, name) -> Chip(stringResource(name), date == day) { onChange(day) } }
        Chip(
            if (other) date.formatted() else stringResource(R.string.other_date), other,
            { Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp)) },
        ) {
            // The keyboard would cover half of the calendar.
            focus.clearFocus()
            choosing = true
        }
    }
    if (choosing) CalendarDialog(date, onChange, { choosing = false })
}

/** Says "Now" while the app will fill in the time itself. */
@Composable
internal fun Time(draft: TransactionDraft, today: LocalDate, onChange: (LocalTime?) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    ChipRow {
        val name = draft.time?.formatted() ?: stringResource(if (draft.id == 0L && draft.date == today) R.string.time_now else R.string.add_time)
        Chip(name, draft.time != null, { Icon(painterResource(R.drawable.ic_clock), stringResource(R.string.time), Modifier.size(20.dp)) }) {
            focus.clearFocus()
            choosing = true
        }
    }
    if (choosing) ClockDialog(draft.time, onChange) { choosing = false }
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
