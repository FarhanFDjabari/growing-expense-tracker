package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.BudgetCycle
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Refusal
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.RuleType
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.spec.fits
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.SectionHeader
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.refusalText
import dev.djabari.growingexpensetracker.ui.text
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.launch

private fun inputs(vararg fields: Field) = fields.map { FormItem.Input(it) }

// The complete built-in forms, used for editing. A form in the user's interface may show less.
private val TRANSACTION_ITEMS = inputs(
    Field.AMOUNT, Field.DIRECTION, Field.KIND, Field.CATEGORY, Field.SOURCE, Field.BUDGET, Field.DATE, Field.NOTES,
)
private val SOURCE_ITEMS = inputs(Field.NAME, Field.STARTING_BALANCE)
private val CATEGORY_ITEMS = inputs(Field.NAME)
private val BUDGET_ITEMS =
    inputs(Field.NAME, Field.SPENDING_LIMIT, Field.BUDGET_PERIOD, Field.DATE_RANGE, Field.CATEGORY_RULES)

/**
 * Adds a transaction, or edits the one with [id]. [items] may leave fields out: they get the defaults from
 * SPEC_FORMAT.md. A field that a choice needs, such as the person for a loan, appears by itself. With a fixed
 * [direction] or [kind], the user can only choose what goes with it.
 */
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
) {
    var draft by rememberSaveable {
        mutableStateOf(
            if (id != null) TransactionDraft.of(id, book, money)
            else start ?: TransactionDraft.startingWith(book, today)
                .withDirection(direction ?: Direction.EXPENSE).withKind(kind ?: startKind ?: Kind.DEFAULT, book),
        )
    }
    val built = draft.build(book, money)
    Form(modifier, built, save = { store.saveDraft(it, today) }, onSaved) { wrong ->
        Items(draft.visible(items, book)) { field, label ->
            TransactionField(field, label, money, draft, { draft = it }, book, store, wrong(field), direction)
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
    money: Money,
    draft: TransactionDraft,
    onChange: (TransactionDraft) -> Unit,
    book: Book,
    store: LedgerStore,
    wrong: Boolean,
    fixedDirection: Direction?,
) {
    fun <T> T.ifWrong(): T? = takeIf { wrong }
    val sources = book.sourceNames.toList()
    val newSource = AddNew(stringResource(R.string.new_source)) { store.addSource(it) }
    when (field) {
        Field.AMOUNT -> AmountInput(
            label, money, draft.amount, { onChange(draft.copy(amount = it)) },
            stringResource(R.string.amount_error).ifWrong(), large = true,
        )
        Field.DIRECTION -> Segments(
            label, Direction.entries.map { it to it.text() }, draft.direction, { onChange(draft.withDirection(it)) },
        )
        Field.KIND -> Choice(
            label,
            // A correction goes both ways, so it doesn't belong in a form for one direction.
            Kind.entries.filter { fixedDirection == null || (it.fits(fixedDirection) && it != Kind.CORRECTION) }.map { it to it.text() },
            draft.kind,
            { onChange(draft.withKind(it, book).copy(direction = fixedDirection ?: draft.withKind(it, book).direction)) },
        )
        Field.CATEGORY -> Choice<Long?>(
            label,
            listOf(null to stringResource(R.string.uncategorized)) + book.categoryNames.toList(),
            draft.categoryId,
            { onChange(draft.copy(categoryId = it)) },
            addNew = AddNew(stringResource(R.string.new_category)) { store.addCategory(it) },
            onAdded = { onChange(draft.copy(categoryId = it)) },
            icon = { id, name -> if (id != null) LetterTile(name, id, 32.dp) },
        )
        Field.SOURCE -> Choice(
            label, sources, draft.sourceId, { onChange(draft.copy(sourceId = it)) },
            stringResource(R.string.source_error).ifWrong(), newSource, { onChange(draft.copy(sourceId = it)) },
        ) { id, name -> LetterTile(name, id, 32.dp) }
        Field.DESTINATION -> Choice(
            label, sources.filter { it.first != draft.sourceId }, draft.toSourceId,
            { onChange(draft.copy(toSourceId = it)) },
            stringResource(R.string.destination_error).ifWrong(), newSource, { onChange(draft.copy(toSourceId = it)) },
        ) { id, name -> LetterTile(name, id, 32.dp) }
        Field.BUDGET -> Choice<Long?>(
            label,
            listOf(null to stringResource(R.string.unassigned)) +
                book.chosenBudgets.map { it.id to book.budgetPostNames.getValue(it.id) },
            draft.budgetPostId,
            { onChange(draft.copy(budgetPostId = it)) },
        )
        Field.DATE -> DateInput(label, draft.date, { onChange(draft.copy(date = it)) })
        Field.DUE_DATE -> {
            DateInput(label, draft.dueDate, { onChange(draft.copy(dueDate = it)) })
            Panel(label = null) {
                SwitchRow(
                    stringResource(R.string.paid), draft.paid, { onChange(draft.copy(paid = it)) },
                    Modifier.padding(horizontal = Space.edge),
                )
            }
        }
        Field.REPEAT -> RepeatField(label, draft, onChange, book)
        Field.PERSON -> TextInput(
            label, draft.person, { onChange(draft.copy(person = it)) }, stringResource(R.string.person_error).ifWrong(),
        )
        Field.LOAN -> {
            // Loans still open, and the one already chosen even if it is paid back.
            val loans = book.ledger.transactions.filter {
                (it.kind == Kind.LENT || it.kind == Kind.BORROWED) &&
                    (fixedDirection == null || book.ledger.repaymentDirection(it.id) == fixedDirection) &&
                    (it.id == draft.loanId || book.ledger.outstanding(it.id) > 0)
            }
            Choice(
                label,
                loans.map { it.id to "${it.kind.text()}: ${book.details[it.id]?.person.orEmpty()}" },
                draft.loanId, { onChange(draft.withLoan(it, book)) },
                stringResource(R.string.loan_error).ifWrong(),
            )
        }
        Field.NOTES -> TextInput(label, draft.notes, { onChange(draft.copy(notes = it)) }, singleLine = false)
        else -> error("$field is not a transaction field")
    }
}

@Composable
private fun RepeatField(label: String, draft: TransactionDraft, onChange: (TransactionDraft) -> Unit, book: Book) {
    val saved = book.ledger.transactions.find { it.id == draft.id && it.kind == draft.kind }
    val hasSchedule = book.details[draft.id]?.repeat != null
    // The schedule is with a newer one. An unpaid subscription without a schedule can still get one.
    if (saved != null && !hasSchedule && saved.paid) {
        Text(stringResource(R.string.not_newest), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val options = RepeatEvery.entries.map { it to it.text() }
    val none = stringResource(if (hasSchedule) R.string.stop_repeating else R.string.does_not_repeat)
    Choice<RepeatEvery?>(
        label,
        if (saved != null) options + (null to none) else options,
        draft.repeatEvery,
        { onChange(draft.copy(repeatEvery = it)) },
    )
}

@Composable
fun SourceForm(
    book: Book, money: Money, store: LedgerStore, onSaved: () -> Unit, modifier: Modifier = Modifier,
    id: Long? = null, items: List<FormItem> = SOURCE_ITEMS,
    /** Moves everything into another source. Null where that isn't offered. */
    onMerge: ((into: Long) -> Unit)? = null,
) {
    var draft by rememberSaveable { mutableStateOf(if (id == null) SourceDraft() else SourceDraft.of(id, book, money)) }
    Form(modifier, draft.build(money), { (name, balance) ->
        if (id == null) store.addSource(name, balance) else store.updateSource(id, name, balance)
    }, onSaved) { wrong ->
        Items(items) { field, label ->
            when (field) {
                Field.NAME -> NameField(label, draft.name, { draft = draft.copy(name = it) }, wrong(field))
                Field.STARTING_BALANCE -> AmountInput(
                    label, money, draft.startingBalance, { draft = draft.copy(startingBalance = it) },
                    stringResource(R.string.balance_error).takeIf { wrong(field) },
                )
                else -> error("$field is not a source field")
            }
        }
        if (id != null && onMerge != null && book.sourceNames.size > 1) MergeSource(id, book, onMerge)
    }
}

/** First which one, then what that means. */
@Composable
private fun MergeSource(id: Long, book: Book, onMerge: (into: Long) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var into by rememberSaveable { mutableStateOf<Long?>(null) }
    TextButton({ choosing = true }) { Text(stringResource(R.string.merge_source)) }
    if (!choosing) return
    fun dismiss() {
        choosing = false
        into = null
    }
    val name = book.sourceNames[id].orEmpty()
    val target = into?.let { book.sourceNames[it] }
    AlertDialog(
        onDismissRequest = ::dismiss,
        title = { Text(stringResource(R.string.merge_source)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Space.gap)) {
                Choice(stringResource(R.string.source), (book.sourceNames - id).toList(), into, { into = it }) { other, text -> LetterTile(text, other, 32.dp) }
                if (target != null) {
                    Text(stringResource(R.string.merge_text, name, target))
                    val between = book.ledger.transactions.any { it.toSourceId != null && setOf(it.sourceId, it.toSourceId) == setOf(id, into) }
                    if (between) Text(stringResource(R.string.merge_transfers))
                }
            }
        },
        confirmButton = {
            TextButton({ into?.let { dismiss(); onMerge(it) } }, enabled = into != null) { Text(stringResource(R.string.merge), color = palette.danger.content) }
        },
        dismissButton = { TextButton(::dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks what is really in a source. */
@Composable
internal fun CorrectBalanceDialog(source: Long, book: Book, money: Money, onDismiss: () -> Unit, onSave: (actual: Long) -> Unit) {
    val now = book.ledger.balance(source)
    var typed by rememberSaveable { mutableStateOf(money.toInput(now)) }
    val actual = money.parse(typed, allowNegative = true)?.takeIf { abs(it) <= Ledger.MAX_AMOUNT }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.correct_balance)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.gap)) {
                Text(stringResource(R.string.correct_balance_text))
                AmountInput(stringResource(R.string.balance_now), money, typed, { typed = it }, stringResource(R.string.balance_error).takeIf { actual == null })
            }
        },
        confirmButton = { TextButton({ actual?.let(onSave) }, enabled = actual != null && actual != now) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun CategoryForm(
    book: Book, store: LedgerStore, onSaved: () -> Unit, modifier: Modifier = Modifier,
    id: Long? = null, items: List<FormItem> = CATEGORY_ITEMS,
) {
    var name by rememberSaveable { mutableStateOf(id?.let { book.categoryNames[it] }.orEmpty()) }
    val built = if (name.isBlank()) Built.Incomplete(setOf(Field.NAME)) else Built.Ready(name.trim())
    Form(modifier, built, { if (id == null) store.addCategory(it) else store.renameCategory(id, it) }, onSaved) { wrong ->
        Items(items) { field, label -> NameField(label, name, { name = it }, wrong(field)) }
    }
}

@Composable
fun BudgetForm(
    book: Book, money: Money, store: LedgerStore, today: LocalDate, onSaved: () -> Unit, modifier: Modifier = Modifier,
    id: Long? = null, items: List<FormItem> = BUDGET_ITEMS,
) {
    var draft by rememberSaveable { mutableStateOf(if (id == null) BudgetDraft.startingWith(today) else BudgetDraft.of(id, book, money)) }
    Form(modifier, draft.build(money), { (name, post) ->
        if (id == null) store.addBudgetPost(name, post) else store.updateBudgetPost(name, post)
    }, onSaved) { wrong ->
        Items(draft.visible(items)) { field, label ->
            when (field) {
                Field.NAME -> NameField(label, draft.name, { draft = draft.copy(name = it) }, wrong(field))
                Field.SPENDING_LIMIT -> AmountInput(
                    label, money, draft.limit, { draft = draft.copy(limit = it) },
                    stringResource(R.string.amount_error).takeIf { wrong(field) },
                )
                Field.BUDGET_PERIOD -> Segments(
                    label,
                    listOf(
                        BudgetCycle.MONTHLY to stringResource(R.string.monthly),
                        BudgetCycle.YEARLY to stringResource(R.string.yearly),
                        BudgetCycle.ONCE to stringResource(R.string.once),
                    ),
                    draft.cycle, { draft = draft.withCycle(it, today) },
                )
                Field.DATE_RANGE -> {
                    DateInput(stringResource(R.string.start_date), draft.start, { draft = draft.copy(start = it, startChosen = true) })
                    DateInput(
                        stringResource(R.string.end_date), draft.end, { draft = draft.copy(end = it) },
                        emptyText = stringResource(if (draft.cycle == BudgetCycle.ONCE) R.string.choose_end else R.string.no_end),
                        error = stringResource(if (draft.end == null) R.string.end_date_missing else R.string.end_date_error).takeIf { wrong(field) },
                        onClear = if (draft.cycle == BudgetCycle.ONCE) null else ({ draft = draft.copy(end = null) }),
                    )
                }
                Field.CATEGORY_RULES -> CategoryRules(label, draft, { draft = it }, book, wrong(field))
                else -> error("$field is not a budget post field")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryRules(label: String, draft: BudgetDraft, onChange: (BudgetDraft) -> Unit, book: Book, wrong: Boolean) {
    Choice(
        label,
        listOf(
            RuleType.EVERY to stringResource(R.string.rule_every),
            RuleType.ONLY to stringResource(R.string.rule_only),
            RuleType.EXCEPT to stringResource(R.string.rule_except),
            RuleType.CHOSEN to stringResource(R.string.rule_chosen),
        ),
        draft.rule,
        { onChange(draft.copy(rule = it)) },
        stringResource(R.string.rule_error).takeIf { wrong },
    )
    Text(
        stringResource(if (draft.rule == RuleType.CHOSEN) R.string.rule_chosen_text else R.string.rule_text), Modifier.padding(horizontal = 4.dp),
        palette.mutedInk, style = MaterialTheme.typography.bodySmall,
    )
    if (draft.rule.namesCategories) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            book.categoryNames.forEach { (id, name) ->
                val chosen = id in draft.categoryIds
                FilterChip(
                    shape = CircleShape,
                    selected = chosen,
                    onClick = { onChange(draft.copy(categoryIds = if (chosen) draft.categoryIds - id else draft.categoryIds + id)) },
                    label = { Text(name) },
                )
            }
        }
    }
}

@Composable
private fun NameField(label: String, name: String, onChange: (String) -> Unit, wrong: Boolean) {
    TextInput(label, name, onChange, stringResource(R.string.name_error).takeIf { wrong })
}

/** Shows each heading, and each field with its own label or the usual one. A field that appears later slides open. */
@Composable
private fun Items(items: List<FormItem>, field: @Composable (Field, label: String) -> Unit) {
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    items.forEach {
        when (it) {
            is FormItem.Header -> SectionHeader(it.label)
            // Fields come and go, and each has to keep its own open menu or dialog.
            is FormItem.Input -> key(it.field) {
                val appearing = remember { MutableTransitionState(!opened).apply { targetState = true } }
                AnimatedVisibility(appearing, enter = expandVertically(Motion.screen()) + fadeIn(Motion.screen())) {
                    // AnimatedVisibility stacks its content, and some fields are more than one input.
                    Column(verticalArrangement = Arrangement.spacedBy(Space.gap)) { field(it.field, it.label ?: it.field.usualLabel()) }
                }
            }
        }
    }
}

@Composable
internal fun Field.usualLabel(): String = stringResource(
    when (this) {
        Field.AMOUNT -> R.string.amount
        Field.DIRECTION -> R.string.direction
        Field.KIND -> R.string.kind
        Field.CATEGORY -> R.string.category
        Field.SOURCE -> R.string.source
        Field.DESTINATION -> R.string.destination
        Field.BUDGET -> R.string.budget_post
        Field.DATE -> R.string.date
        Field.DUE_DATE -> R.string.due_date
        Field.REPEAT -> R.string.repeats
        Field.PERSON -> R.string.person
        Field.LOAN -> R.string.loan
        Field.NOTES -> R.string.notes
        Field.NAME -> R.string.name
        Field.STARTING_BALANCE -> R.string.starting_balance
        Field.SPENDING_LIMIT -> R.string.spending_limit
        Field.BUDGET_PERIOD -> R.string.budget_period
        Field.DATE_RANGE -> R.string.start_date
        Field.CATEGORY_RULES -> R.string.accepted_categories
    },
)

/** Saving, as every form does it. Errors appear only after the first try. */
internal class Saver(val saving: Boolean, val refused: Refusal?, val wrong: (Field) -> Boolean, val submit: () -> Unit)

@Composable
internal fun <T> rememberSaver(built: Built<T>, save: suspend (T) -> SaveResult, onSaved: () -> Unit): Saver {
    val scope = rememberCoroutineScope()
    var tried by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // Belongs to what was tried, so it disappears as soon as the user changes something.
    var refused by remember(built) { mutableStateOf<Refusal?>(null) }
    return Saver(saving, refused, { tried && built is Built.Incomplete && it in built.fields }) {
        tried = true
        if (built is Built.Ready && !saving) {
            saving = true
            scope.launch {
                when (val result = save(built.item)) {
                    is SaveResult.Saved -> onSaved()
                    is SaveResult.Refused -> refused = result.reason
                }
                saving = false
            }
        }
    }
}

/** The save button and errors that every form shares. Errors appear only after the first try. */
@Composable
private fun <T> Form(
    modifier: Modifier,
    built: Built<T>,
    save: suspend (T) -> SaveResult,
    onSaved: () -> Unit,
    fields: @Composable (wrong: (Field) -> Boolean) -> Unit,
) {
    val saver = rememberSaver(built, save, onSaved)
    val haptics = LocalHapticFeedback.current
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.edge, vertical = 8.dp),
            Arrangement.spacedBy(Space.gap),
        ) { fields(saver.wrong) }
        // Always in reach, however long the form is.
        saver.refused?.let {
            Text(refusalText(it), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), palette.danger.content)
        }
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                saver.submit()
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.edge, vertical = 12.dp).heightIn(min = 56.dp),
            enabled = !saver.saving,
            shape = MaterialTheme.shapes.medium,
        ) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium) }
    }
}
