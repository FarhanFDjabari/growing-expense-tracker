package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyHorizontalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.formatted
import dev.djabari.growingexpensetracker.ui.refusalText
import dev.djabari.growingexpensetracker.ui.text
import java.time.LocalDate
import kotlinx.coroutines.launch

private val QUICK_FIELDS = setOf(
    Field.AMOUNT, Field.DIRECTION, Field.CATEGORY, Field.SOURCE, Field.DESTINATION, Field.BUDGET, Field.DATE, Field.NOTES,
)

/** What the app's own add button asks for. */
val QUICK_ITEMS: List<FormItem> = listOf(
    Field.AMOUNT, Field.DIRECTION, Field.CATEGORY, Field.SOURCE, Field.BUDGET, Field.DATE, Field.NOTES,
).map { FormItem.Input(it) }

/** Whether a form is simple enough for [QuickEntry]. Bills, loans and forms with headings get the full form. */
fun fitsQuickEntry(items: List<FormItem>, kind: Kind?): Boolean =
    (kind == null || kind == Kind.DEFAULT) && items.all { it is FormItem.Input && it.field in QUICK_FIELDS }

/**
 * Adds a transaction with as few taps as possible: the amount on a keypad that also calculates, and everything else
 * as chips that are already on screen. [onMore] continues in the complete form with what was entered so far.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickEntry(
    book: Book,
    money: Money,
    store: LedgerStore,
    today: LocalDate,
    onSaved: () -> Unit,
    onMore: (TransactionDraft) -> Unit,
    modifier: Modifier = Modifier,
    items: List<FormItem> = QUICK_ITEMS,
    direction: Direction? = null,
) {
    // Here the amount of the draft is what was typed, which may be a calculation.
    var draft by rememberSaveable {
        mutableStateOf(TransactionDraft.startingWith(book, today).withDirection(direction ?: Direction.EXPENSE))
    }
    val finished = draft.copy(amount = money.calculated(draft.amount))
    val saver = rememberSaver(finished.build(book, money), { store.saveDraft(it, today) }, onSaved)
    val haptics = LocalHapticFeedback.current
    val showsBudget = items.any { it is FormItem.Input && it.field == Field.BUDGET }

    Column(modifier.fillMaxSize()) {
        TypedAmount(draft.amount, money, wrong = saver.wrong(Field.AMOUNT)) { key -> draft = draft.copy(amount = money.press(draft.amount, key)) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), Arrangement.spacedBy(Space.gap),
        ) {
            draft.visible(items).filterIsInstance<FormItem.Input>().forEach { item ->
                val label = item.label ?: item.field.usualLabel()
                when (item.field) {
                    Field.DIRECTION -> Box(Modifier.padding(horizontal = Space.edge)) {
                        Segments(label, Direction.entries.map { it to it.text() }, draft.direction, { draft = draft.withDirection(it) })
                    }
                    Field.CATEGORY -> Labelled(label) {
                        Categories(book, draft.direction, draft.categoryId, store) { chosen, now ->
                            draft = if (showsBudget) draft.withCategoryAndUsualBudget(chosen, now, today) else draft.withCategory(chosen, now)
                        }
                    }
                    Field.SOURCE -> Labelled(label, stringResource(R.string.source_error).takeIf { saver.wrong(Field.SOURCE) }) {
                        Sources(book.sourceNames, draft.sourceId, store) { draft = draft.copy(sourceId = it) }
                    }
                    Field.DESTINATION -> Labelled(label, stringResource(R.string.destination_error).takeIf { saver.wrong(Field.DESTINATION) }) {
                        Sources(book.sourceNames - setOfNotNull(draft.sourceId), draft.toSourceId, store) { draft = draft.copy(toSourceId = it) }
                    }
                    Field.BUDGET -> {
                        val fitting = book.ledger.budgets.filter { it.rule.accepts(draft.categoryId) && it.periodOn(draft.date) != null }
                        if (fitting.isNotEmpty()) {
                            Labelled(label) {
                                Chips {
                                    fitting.forEach { post ->
                                        val chosen = post.id == draft.budgetPostId
                                        Chip(book.budgetPostNames.getValue(post.id), chosen) {
                                            draft = draft.copy(budgetPostId = if (chosen) null else post.id)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Field.DATE -> Labelled(label) { Dates(draft.date, today) { draft = draft.copy(date = it, dueDate = it) } }
                    Field.NOTES -> Box(Modifier.padding(horizontal = Space.edge)) {
                        TextInput(label, draft.notes, { draft = draft.copy(notes = it) })
                    }
                    else -> Unit // The amount is above.
                }
            }
        }
        saver.refused?.let {
            Text(refusalText(it), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), palette.danger.content)
        }
        // The phone's keyboard takes its place while a note is written.
        AnimatedVisibility(!WindowInsets.isImeVisible) {
            Keypad(money) { keys ->
                haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                draft = draft.copy(amount = keys.fold(draft.amount, money::press))
            }
        }
        Row(Modifier.padding(horizontal = Space.edge, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                { onMore(finished) }, Modifier.heightIn(min = 56.dp), shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.filledTonalButtonColors(palette.quiet, palette.ink),
            ) { Text(stringResource(R.string.more)) }
            Button(
                {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    saver.submit()
                },
                Modifier.weight(1f).heightIn(min = 56.dp), enabled = !saver.saving, shape = MaterialTheme.shapes.medium,
            ) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** What was typed, and below it the result if it is a calculation. */
@Composable
private fun TypedAmount(typed: String, money: Money, wrong: Boolean, onKey: (Char) -> Unit) {
    val result = money.parse(money.calculated(typed))
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val shown = if (typed.isEmpty()) "0" else money.display(typed)
            BigAmount(
                money.withSymbol(shown), MaterialTheme.typography.displayMedium,
                Modifier.fillMaxWidth(), if (typed.isEmpty()) palette.mutedInk else palette.ink,
            )
            val below = when {
                wrong -> stringResource(R.string.quick_amount_error)
                Calculator.isCalculation(typed) && result != null -> "= ${money.format(result)}"
                else -> ""
            }
            // Always there, so nothing jumps while typing.
            Text(below, color = if (wrong) palette.danger.content else palette.mutedInk, style = MaterialTheme.typography.bodyLarge)
        }
        val clear = stringResource(R.string.clear)
        Box(
            Modifier.size(56.dp).clip(CircleShape).combinedClickable(
                role = Role.Button, onLongClickLabel = clear, onLongClick = { repeat(typed.length) { onKey(Calculator.BACK) } },
            ) { onKey(Calculator.BACK) },
            Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_backspace), stringResource(R.string.delete_digit), tint = palette.mutedInk) }
    }
}

@Composable
private fun Keypad(money: Money, onPress: (keys: String) -> Unit) {
    // Whole currencies have no use for a point.
    val last = if (money.decimals == 0) listOf("00", "0", "000", "+") else listOf(".", "0", "000", "+")
    val names = mapOf(
        "÷" to stringResource(R.string.key_divide), "×" to stringResource(R.string.key_multiply),
        "−" to stringResource(R.string.key_subtract), "+" to stringResource(R.string.key_add), "." to stringResource(R.string.key_point),
    )
    Column(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(6.dp)) {
        listOf(listOf("7", "8", "9", "÷"), listOf("4", "5", "6", "×"), listOf("1", "2", "3", "−"), last).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { key ->
                    val operator = key in listOf("÷", "×", "−", "+")
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(MaterialTheme.shapes.small)
                            .background(if (operator) palette.quiet else palette.panel)
                            .combinedClickable(role = Role.Button) { onPress(key) }
                            .semantics { names[key]?.let { contentDescription = it } },
                        Alignment.Center,
                    ) {
                        // Where a point separates thousands, it would be misleading here.
                        Text(if (key == ".") money.decimalMark.toString() else key, color = if (operator) palette.primary else palette.ink, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun Labelled(label: String, error: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            error ?: label, Modifier.padding(horizontal = 20.dp),
            color = if (error != null) palette.danger.content else palette.mutedInk, style = MaterialTheme.typography.labelLarge,
        )
        content()
    }
}

/** Categories used most often first, in two rows, so most are visible at once. */
@Composable
private fun Categories(book: Book, direction: Direction, selected: Long?, store: LedgerStore, onSelect: (Long?, Book) -> Unit) {
    // Not sorted again while the form is open: a chip must not move under the finger.
    val order = remember(direction) { book.categoriesByUse(direction) }
    val categories = (order + (book.categoryNames.keys - order.toSet())).filter { it in book.categoryNames }
    val rows = if (categories.size > 3) 2 else 1
    LazyHorizontalStaggeredGrid(
        StaggeredGridCells.Fixed(rows), Modifier.fillMaxWidth().height(if (rows == 2) 96.dp else 44.dp),
        contentPadding = PaddingValues(horizontal = Space.edge),
        horizontalItemSpacing = 8.dp, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(categories, key = { it }) { id ->
            val name = book.categoryNames.getValue(id)
            Chip(name, id == selected, { LetterTile(name, id, 28.dp) }) { onSelect(if (id == selected) null else id, book) }
        }
        item(key = "new") {
            NewChip(stringResource(R.string.new_category), { store.addCategory(it) }) { id ->
                // The new one isn't in [book] yet.
                onSelect(id, store.book.value ?: book)
            }
        }
    }
}

@Composable
private fun Sources(names: Map<Long, String>, selected: Long?, store: LedgerStore, onSelect: (Long) -> Unit) {
    Chips {
        names.forEach { (id, name) -> Chip(name, id == selected, { LetterTile(name, id, 28.dp) }) { onSelect(id) } }
        NewChip(stringResource(R.string.new_source), { store.addSource(it) }, onSelect)
    }
}

@Composable
private fun Dates(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val yesterday = today.minusDays(1)
    Chips {
        Chip(stringResource(R.string.today), date == today) { onChange(today) }
        Chip(stringResource(R.string.yesterday), date == yesterday) { onChange(yesterday) }
        val other = date != today && date != yesterday
        Chip(
            if (other) date.formatted() else stringResource(R.string.other_date), other,
            { Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp)) },
        ) { choosing = true }
    }
    if (choosing) CalendarDialog(date, onChange, { choosing = false })
}

/** Chips next to each other. More than fit can be scrolled. */
@Composable
private fun Chips(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.edge), Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Chip(name: String, selected: Boolean, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.height(44.dp).clip(CircleShape).background(if (selected) palette.selected.container else palette.panel)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = if (leading == null) 16.dp else 8.dp, end = 16.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(name, color = if (selected) palette.selected.content else palette.ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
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
