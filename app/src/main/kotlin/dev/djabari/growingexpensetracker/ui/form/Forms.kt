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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import calculation.BudgetCycle
import calculation.Ledger
import calculation.Refusal
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.RuleType
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.ui.CurrencyField
import dev.djabari.growingexpensetracker.ui.LocalCurrencyMode
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.SectionHeader
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.refusalText
import dev.djabari.growingexpensetracker.ui.text
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.launch

private fun inputs(vararg fields: Field) = fields.map { FormItem.Input(it) }

private val SOURCE_ITEMS = inputs(Field.NAME, Field.CURRENCY, Field.STARTING_BALANCE)
private val CATEGORY_ITEMS = inputs(Field.NAME)
private val BUDGET_ITEMS =
    inputs(Field.NAME, Field.SPENDING_LIMIT, Field.CURRENCY, Field.BUDGET_PERIOD, Field.DATE_RANGE, Field.CATEGORY_RULES)

/** With a single currency there is nothing to choose, but what is already in another one says so and can be corrected. */
@Composable
private fun List<FormItem>.forCurrency(selected: String, book: Book): List<FormItem> =
    if (LocalCurrencyMode.current == CurrencyMode.SEVERAL || selected != book.main) this else filter { (it as? FormItem.Input)?.field != Field.CURRENCY }

@Composable
fun SourceForm(
    book: Book, money: Money, store: LedgerStore, onSaved: () -> Unit, modifier: Modifier = Modifier,
    id: Long? = null,
    /** Moves everything into another source. Null where that isn't offered. */
    onMerge: ((into: Long) -> Unit)? = null,
) {
    var draft by rememberSaveable { mutableStateOf(if (id == null) SourceDraft(book.main) else SourceDraft.of(id, book, money)) }
    Form(modifier, draft.build(money), { (name, balance, currency) ->
        if (id == null) store.addSource(name, balance, currency) else store.updateSource(id, name, balance, currency)
    }, onSaved) { wrong ->
        Items(SOURCE_ITEMS.forCurrency(draft.currency, book)) { field, label ->
            when (field) {
                Field.NAME -> NameField(label, draft.name, { draft = draft.copy(name = it) }, wrong(field))
                Field.CURRENCY -> {
                    CurrencyField(label, draft.currency, book, store, { draft = draft.copy(currency = it) })
                    if (id != null && id in book.sourceNames && draft.currency != book.currencyOf(id)) Text(
                        stringResource(R.string.source_currency_text), Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.bodySmall,
                    )
                }
                Field.STARTING_BALANCE -> AmountInput(
                    label, money.of(draft.currency), draft.startingBalance, { draft = draft.copy(startingBalance = it) },
                    stringResource(R.string.balance_error).takeIf { wrong(field) }, signed = true,
                )
                else -> error("$field is not a source field")
            }
        }
        if (id != null && onMerge != null && book.mergeable(id).isNotEmpty()) MergeSource(id, book, onMerge)
    }
}

/** Only money of the same currency can be put together. */
private fun Book.mergeable(id: Long): Map<Long, String> = sourceNames.filterKeys { it != id && currencyOf(it) == currencyOf(id) }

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
                Choice(stringResource(R.string.source), book.mergeable(id).toList(), into, { into = it }) { other, text -> LetterTile(text, other, 32.dp) }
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CorrectBalanceSheet(source: Long, book: Book, money: Money, onDismiss: () -> Unit, onSave: (actual: Long) -> Unit) {
    val now = book.ledger.balance(source)
    var typed by rememberSaveable { mutableStateOf("") }
    var negative by rememberSaveable { mutableStateOf(now < 0) }
    val actual = money.typedAmount(typed, negative)?.takeIf { abs(it) <= Ledger.MAX_AMOUNT }
    ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)), containerColor = palette.panel) {
        Column(Modifier.padding(horizontal = Space.edge + 4.dp).padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.correct_balance), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.correct_balance_text), color = palette.mutedInk)
        }
        AmountKeys(typed, negative, money, { typed = it }, onNegative = { negative = it }, placeholder = abs(now)) {
            MainButton(stringResource(R.string.save), enabled = actual != null && actual != now) { actual?.let(onSave) }
        }
    }
}

@Composable
fun CategoryForm(
    book: Book, store: LedgerStore, onSaved: () -> Unit, modifier: Modifier = Modifier,
    id: Long? = null,
) {
    var name by rememberSaveable { mutableStateOf(id?.let { book.categoryNames[it] }.orEmpty()) }
    val built = if (name.isBlank()) Built.Incomplete(setOf(Field.NAME)) else Built.Ready(name.trim())
    Form(modifier, built, { if (id == null) store.addCategory(it) else store.renameCategory(id, it) }, onSaved) { wrong ->
        Items(CATEGORY_ITEMS) { field, label -> NameField(label, name, { name = it }, wrong(field)) }
    }
}

@Composable
fun BudgetForm(
    book: Book, money: Money, store: LedgerStore, today: LocalDate, onSaved: () -> Unit, modifier: Modifier = Modifier,
    id: Long? = null,
) {
    var draft by rememberSaveable { mutableStateOf(if (id == null) BudgetDraft.startingWith(today, book.main) else BudgetDraft.of(id, book, money)) }
    Form(modifier, draft.build(money), { (name, post) ->
        if (id == null) store.addBudgetPost(name, post) else store.updateBudgetPost(name, post)
    }, onSaved) { wrong ->
        Items(BUDGET_ITEMS.forCurrency(draft.currency, book)) { field, label ->
            when (field) {
                Field.NAME -> NameField(label, draft.name, { draft = draft.copy(name = it) }, wrong(field))
                Field.SPENDING_LIMIT -> AmountInput(
                    label, money.of(draft.currency), draft.limit, { draft = draft.copy(limit = it) },
                    stringResource(R.string.amount_error).takeIf { wrong(field) },
                )
                Field.CURRENCY -> CurrencyField(label, draft.currency, book, store, { draft = draft.withCurrency(it, store.book.value?.rates ?: book.rates, money) })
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
                Field.CATEGORY_RULES -> {
                    CategoryRules(label, draft, { draft = it }, book, wrong(field))
                    if (book.sourceNames.size > 1 || draft.sourceIds != null) CountedSources(draft, { draft = it }, book)
                }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CountedSources(draft: BudgetDraft, onChange: (BudgetDraft) -> Unit, book: Book) {
    @Composable
    fun Option(name: String, chosen: Boolean, onClick: () -> Unit) = FilterChip(shape = CircleShape, selected = chosen, onClick = onClick, label = { Text(name) })
    Text(stringResource(R.string.counted_accounts), Modifier.padding(horizontal = 4.dp), palette.mutedInk, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Option(stringResource(R.string.all_accounts), draft.sourceIds == null) { onChange(draft.copy(sourceIds = null)) }
        book.sourceNames.forEach { (id, name) ->
            val chosen = id in draft.sourceIds.orEmpty()
            // Without any left, it is all of them again.
            Option(name, chosen) { onChange(draft.copy(sourceIds = (if (chosen) draft.sourceIds.orEmpty() - id else draft.sourceIds.orEmpty() + id).ifEmpty { null })) }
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
        Field.CURRENCY -> R.string.currency
        Field.ARRIVED -> R.string.arrives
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
    val touch = rememberTouch()
    var tried by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // Belongs to what was tried, so it disappears as soon as the user changes something.
    var refused by remember(built) { mutableStateOf<Refusal?>(null) }
    return Saver(saving, refused, { tried && built is Built.Incomplete && it in built.fields }) {
        tried = true
        if (built !is Built.Ready) touch(Touch.REFUSED)
        else if (!saving) {
            saving = true
            scope.launch {
                when (val result = save(built.item)) {
                    is SaveResult.Saved -> {
                        touch(Touch.DONE)
                        onSaved()
                    }
                    is SaveResult.Refused -> {
                        touch(Touch.REFUSED)
                        refused = result.reason
                    }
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
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.edge, vertical = 8.dp),
            Arrangement.spacedBy(Space.gap),
        ) { fields(saver.wrong) }
        // Always in reach, however long the form is.
        saver.refused?.let {
            Text(refusalText(it), Modifier.padding(horizontal = Space.edge + 4.dp, vertical = 4.dp), palette.danger.content)
        }
        FormBottom {
            MainButton(stringResource(R.string.save), enabled = !saver.saving) {
                saver.submit()
            }
        }
    }
}
