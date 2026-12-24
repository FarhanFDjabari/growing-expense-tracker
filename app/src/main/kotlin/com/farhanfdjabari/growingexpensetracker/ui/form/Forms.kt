package com.farhanfdjabari.growingexpensetracker.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import calculation.BudgetCycle
import calculation.Direction
import calculation.Kind
import calculation.Refusal
import com.farhanfdjabari.growingexpensetracker.R
import com.farhanfdjabari.growingexpensetracker.data.Book
import com.farhanfdjabari.growingexpensetracker.data.LedgerStore
import com.farhanfdjabari.growingexpensetracker.data.RepeatEvery
import com.farhanfdjabari.growingexpensetracker.data.RuleType
import com.farhanfdjabari.growingexpensetracker.data.SaveResult
import com.farhanfdjabari.growingexpensetracker.ui.Money
import com.farhanfdjabari.growingexpensetracker.ui.refusalText
import com.farhanfdjabari.growingexpensetracker.ui.text
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Every transaction field, in the order the built-in form shows them. */
val ALL_TRANSACTION_FIELDS = listOf(
    Field.AMOUNT, Field.DIRECTION, Field.KIND, Field.DESTINATION, Field.DUE_DATE, Field.REPEAT, Field.PERSON,
    Field.LOAN, Field.CATEGORY, Field.SOURCE, Field.BUDGET, Field.DATE, Field.NOTES,
)

/**
 * Adds a transaction, or edits the one with [id]. [fields] may leave fields out: they keep their value
 * when editing, and otherwise get the defaults from SPEC_FORMAT.md. A field that a choice needs, such as
 * the person for a loan, appears by itself.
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
    fields: List<Field> = ALL_TRANSACTION_FIELDS,
) {
    var draft by rememberSaveable {
        mutableStateOf(
            if (id != null) TransactionDraft.of(id, book, money)
            // With a single source there is nothing to choose.
            else TransactionDraft(today, sourceId = book.ledger.sources.singleOrNull()?.id),
        )
    }
    val built = draft.build(book, money)
    Form(modifier, built, save = { (transaction, details) ->
        val result = if (id == null) store.addTransaction(transaction, details) else store.updateTransaction(transaction, details)
        // A series that starts in the past is due already.
        if (result is SaveResult.Saved) store.addDueRepeats(today)
        result
    }, onSaved) { wrong ->
        draft.visible(fields).forEach { field ->
            TransactionField(field, draft, { draft = it }, book, store, wrong(field))
        }
    }
}

@Composable
private fun TransactionField(
    field: Field,
    draft: TransactionDraft,
    onChange: (TransactionDraft) -> Unit,
    book: Book,
    store: LedgerStore,
    wrong: Boolean,
) {
    fun <T> T.ifWrong(): T? = takeIf { wrong }
    val sources = book.sourceNames.toList()
    val newSource = AddNew(stringResource(R.string.new_source)) { store.addSource(it) }
    when (field) {
        Field.AMOUNT -> TextInput(
            stringResource(R.string.amount), draft.amount, { onChange(draft.copy(amount = it)) },
            stringResource(R.string.amount_error).ifWrong(), KeyboardType.Decimal,
        )
        Field.DIRECTION -> Choice(
            stringResource(R.string.direction), Direction.entries.map { it to it.text() }, draft.direction,
            { onChange(draft.withDirection(it)) },
        )
        Field.KIND -> Choice(
            stringResource(R.string.kind), Kind.entries.map { it to it.text() }, draft.kind,
            { onChange(draft.withKind(it, book)) },
        )
        Field.CATEGORY -> Choice<Long?>(
            stringResource(R.string.category),
            listOf(null to stringResource(R.string.uncategorized)) + book.categoryNames.toList(),
            draft.categoryId,
            { onChange(draft.withCategory(it, book)) },
            addNew = AddNew(stringResource(R.string.new_category)) { store.addCategory(it) },
            onAdded = { onChange(draft.withCategory(it, book)) },
        )
        Field.SOURCE -> Choice(
            stringResource(R.string.source), sources, draft.sourceId, { onChange(draft.copy(sourceId = it)) },
            stringResource(R.string.source_error).ifWrong(), newSource, { onChange(draft.copy(sourceId = it)) },
        )
        Field.DESTINATION -> Choice(
            stringResource(R.string.destination), sources.filter { it.first != draft.sourceId }, draft.toSourceId,
            { onChange(draft.copy(toSourceId = it)) },
            stringResource(R.string.destination_error).ifWrong(), newSource, { onChange(draft.copy(toSourceId = it)) },
        )
        Field.BUDGET -> Choice<Long?>(
            stringResource(R.string.budget_post),
            listOf(null to stringResource(R.string.unassigned)) +
                book.ledger.budgets.filter { it.rule.accepts(draft.categoryId) }
                    .map { it.id to book.budgetPostNames.getValue(it.id) },
            draft.budgetPostId,
            { onChange(draft.copy(budgetPostId = it)) },
        )
        Field.DATE -> DateInput(stringResource(R.string.date), draft.date, { onChange(draft.copy(date = it)) })
        Field.DUE_DATE -> {
            DateInput(stringResource(R.string.due_date), draft.dueDate, { onChange(draft.copy(dueDate = it)) })
            SwitchRow(stringResource(R.string.paid), draft.paid, { onChange(draft.copy(paid = it)) })
        }
        Field.REPEAT -> RepeatField(draft, onChange, book)
        Field.PERSON -> TextInput(
            stringResource(R.string.person), draft.person, { onChange(draft.copy(person = it)) },
            stringResource(R.string.person_error).ifWrong(),
        )
        Field.LOAN -> {
            // Loans still open, and the one already chosen even if it is paid back.
            val loans = book.ledger.transactions.filter {
                (it.kind == Kind.LENT || it.kind == Kind.BORROWED) &&
                    (it.id == draft.loanId || book.ledger.outstanding(it.id) > 0)
            }
            Choice(
                stringResource(R.string.loan),
                loans.map { it.id to "${it.kind.text()}: ${book.details[it.id]?.person.orEmpty()}" },
                draft.loanId, { onChange(draft.withLoan(it, book)) },
                stringResource(R.string.loan_error).ifWrong(),
            )
        }
        Field.NOTES -> TextInput(
            stringResource(R.string.notes), draft.notes, { onChange(draft.copy(notes = it)) }, singleLine = false,
        )
        else -> error("$field is not a transaction field")
    }
}

@Composable
private fun RepeatField(draft: TransactionDraft, onChange: (TransactionDraft) -> Unit, book: Book) {
    val alreadyRepeating = book.ledger.transactions.any { it.id == draft.id && it.kind == Kind.REPEATING }
    if (alreadyRepeating && book.details[draft.id]?.repeat == null) {
        Text(stringResource(R.string.not_newest), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val options = RepeatEvery.entries.map { it to it.text() }
    Choice<RepeatEvery?>(
        stringResource(R.string.repeats),
        if (alreadyRepeating) options + (null to stringResource(R.string.stop_repeating)) else options,
        draft.repeatEvery,
        { onChange(draft.copy(repeatEvery = it)) },
    )
}

@Composable
fun SourceForm(book: Book, money: Money, store: LedgerStore, onSaved: () -> Unit, modifier: Modifier = Modifier, id: Long? = null) {
    var draft by rememberSaveable { mutableStateOf(if (id == null) SourceDraft() else SourceDraft.of(id, book, money)) }
    Form(modifier, draft.build(money), { (name, balance) ->
        if (id == null) store.addSource(name, balance) else store.updateSource(id, name, balance)
    }, onSaved) { wrong ->
        NameField(draft.name, { draft = draft.copy(name = it) }, wrong(Field.NAME))
        TextInput(
            stringResource(R.string.starting_balance), draft.startingBalance, { draft = draft.copy(startingBalance = it) },
            stringResource(R.string.balance_error).takeIf { wrong(Field.STARTING_BALANCE) }, KeyboardType.Decimal,
        )
    }
}

@Composable
fun CategoryForm(book: Book, store: LedgerStore, onSaved: () -> Unit, modifier: Modifier = Modifier, id: Long? = null) {
    var name by rememberSaveable { mutableStateOf(id?.let { book.categoryNames[it] }.orEmpty()) }
    val built = if (name.isBlank()) Built.Incomplete(setOf(Field.NAME)) else Built.Ready(name.trim())
    Form(modifier, built, { if (id == null) store.addCategory(it) else store.renameCategory(id, it) }, onSaved) { wrong ->
        NameField(name, { name = it }, wrong(Field.NAME))
    }
}

@Composable
fun BudgetForm(
    book: Book,
    money: Money,
    store: LedgerStore,
    today: LocalDate,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    id: Long? = null,
) {
    var draft by rememberSaveable { mutableStateOf(if (id == null) BudgetDraft(today) else BudgetDraft.of(id, book, money)) }
    Form(modifier, draft.build(money), { (name, post) ->
        if (id == null) store.addBudgetPost(name, post) else store.updateBudgetPost(name, post)
    }, onSaved) { wrong ->
        NameField(draft.name, { draft = draft.copy(name = it) }, wrong(Field.NAME))
        TextInput(
            stringResource(R.string.spending_limit), draft.limit, { draft = draft.copy(limit = it) },
            stringResource(R.string.amount_error).takeIf { wrong(Field.SPENDING_LIMIT) }, KeyboardType.Decimal,
        )
        Choice(
            stringResource(R.string.budget_period),
            listOf(
                BudgetCycle.MONTHLY to stringResource(R.string.monthly),
                BudgetCycle.YEARLY to stringResource(R.string.yearly),
            ),
            draft.cycle, { draft = draft.copy(cycle = it) },
        )
        DateInput(stringResource(R.string.start_date), draft.start, { draft = draft.copy(start = it) })
        DateInput(
            stringResource(R.string.end_date), draft.end, { draft = draft.copy(end = it) },
            emptyText = stringResource(R.string.no_end),
            error = stringResource(R.string.end_date_error).takeIf { wrong(Field.DATE_RANGE) },
            onClear = { draft = draft.copy(end = null) },
        )
        CategoryRules(draft, { draft = it }, book, wrong(Field.CATEGORY_RULES))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryRules(draft: BudgetDraft, onChange: (BudgetDraft) -> Unit, book: Book, wrong: Boolean) {
    Choice(
        stringResource(R.string.accepted_categories),
        listOf(
            RuleType.EVERY to stringResource(R.string.rule_every),
            RuleType.ONLY to stringResource(R.string.rule_only),
            RuleType.EXCEPT to stringResource(R.string.rule_except),
        ),
        draft.rule,
        { onChange(draft.copy(rule = it)) },
        stringResource(R.string.rule_error).takeIf { wrong },
    )
    if (draft.rule != RuleType.EVERY) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            book.categoryNames.forEach { (id, name) ->
                val chosen = id in draft.categoryIds
                FilterChip(
                    chosen,
                    { onChange(draft.copy(categoryIds = if (chosen) draft.categoryIds - id else draft.categoryIds + id)) },
                    { Text(name) },
                )
            }
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit, wrong: Boolean) {
    TextInput(
        stringResource(R.string.name), name, onChange, stringResource(R.string.name_error).takeIf { wrong },
    )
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
    val scope = rememberCoroutineScope()
    var tried by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // Belongs to what was tried, so it disappears as soon as the user changes something.
    var refused by remember(built) { mutableStateOf<Refusal?>(null) }

    Column(modifier, Arrangement.spacedBy(12.dp)) {
        fields { tried && built is Built.Incomplete && it in built.fields }
        refused?.let { Text(refusalText(it), color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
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
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !saving,
        ) { Text(stringResource(R.string.save)) }
    }
}
