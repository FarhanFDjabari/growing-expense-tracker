package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.ui.LocalSpeech
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.design.BigAmount
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.LetterTile
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.formatted
import dev.djabari.growingexpensetracker.ui.refusalText
import dev.djabari.growingexpensetracker.ui.text
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Over whatever the user looks at: they write or say a payment, see what was understood, and save it. What is most often
 * wrong can be changed right here, and [onAll] goes on in the complete form.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickEntry(
    book: Book, money: Money, store: LedgerStore, today: LocalDate, start: TransactionDraft, onAll: (Filled) -> Unit, onDismiss: () -> Unit,
    /** Starts listening each time it grows. */
    listening: Int = 0,
    onSaved: (Transaction) -> Unit = {},
) {
    val entry = rememberEntry(book, money, today) { Filled(start, "", emptyList(), start) }
    val draft = entry.draft
    val scope = rememberCoroutineScope()
    val assistant = LocalLineAssistant.current
    val focus = remember { FocusRequester() }
    var changing by rememberSaveable { mutableStateOf<Field?>(null) }
    val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    val saver = rememberSaver(draft.build(book, money), { built -> store.saveDraft(built, today).also { if (it is SaveResult.Saved) onSaved(built.first) } }) {
        changing = null
        if (!entry.next()) close()
    }

    ModalBottomSheet(onDismiss, sheetState = sheet, containerColor = palette.background) {
        val hear: (String) -> Unit = {
            entry.hear(it)
            scope.launch { entry.readHeard(assistant, book.settings?.currency) }
        }
        val listen = LocalSpeech.current.listener(hear)
        // Not again after the phone was turned.
        var heard by rememberSaveable { mutableIntStateOf(0) }
        LaunchedEffect(listening) {
            focus.requestFocus()
            if (listening > heard) {
                heard = listening
                listen?.invoke()
            }
        }
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
            WrittenLine(
                entry.line, entry::write, entry.more, onHeard = hear, onAsk = assistant?.let { { scope.launch { entry.ask(it, book.settings?.currency) } } },
                entry.asking, entry.trouble(), focus, readBy = entry.reader(),
            )
            val own = money.of(book.currencyOf(draft.sourceId))
            val amount = money.parse(draft.amount)
            BigAmount(
                if (amount == null) own.withSymbol("0") else (if (draft.direction == Direction.INCOME) "+" else "") + own.format(amount),
                MaterialTheme.typography.headlineLarge, Modifier.padding(horizontal = Space.edge + 4.dp), if (amount == null) palette.mutedInk else palette.ink,
            )
            // Nothing can be saved without a source, so it asks for one.
            val open = changing ?: when {
                amount == null -> null
                draft.sourceId == null -> Field.SOURCE
                draft.direction == Direction.TRANSFER && draft.toSourceId == null -> Field.DESTINATION
                else -> null
            }
            fun toggle(field: Field): () -> Unit = { changing = field.takeIf { changing != it } }
            ChipRow {
                if (draft.direction != Direction.TRANSFER) {
                    val name = book.categoryNames[draft.categoryId]
                    Chip(name ?: stringResource(R.string.category), open == Field.CATEGORY, name?.let { { LetterTile(it, draft.categoryId!!, 28.dp) } }, role = Role.DropdownList, onClick = toggle(Field.CATEGORY))
                }
                val from = book.sourceNames[draft.sourceId]
                Chip(from ?: stringResource(R.string.source), open == Field.SOURCE, from?.let { { LetterTile(it, draft.sourceId!!, 28.dp) } }, role = Role.DropdownList, onClick = toggle(Field.SOURCE))
                if (draft.direction == Direction.TRANSFER) {
                    val to = book.sourceNames[draft.toSourceId]
                    Chip("→ " + (to ?: stringResource(R.string.destination)), open == Field.DESTINATION, role = Role.DropdownList, onClick = toggle(Field.DESTINATION))
                }
                val day = if (draft.isBill) draft.dueDate else draft.date
                val near = when (day) {
                    today -> R.string.today
                    today.minusDays(1) -> R.string.yesterday
                    today.plusDays(1) -> R.string.tomorrow
                    else -> null
                }
                Chip(listOfNotNull(near?.let { stringResource(it) } ?: day.formatted(), draft.time?.takeIf { !draft.isBill }?.formatted()).joinToString(), open == Field.DATE, role = Role.DropdownList, onClick = toggle(Field.DATE))
                // The rest has fields of its own, in the form.
                if (draft.kind != Kind.DEFAULT) Chip(listOf(draft.kind.text(), draft.person).filter { it.isNotBlank() }.joinToString(" · "), false, role = Role.Button) { onAll(entry.filled) }
            }
            when (open) {
                Field.CATEGORY -> Categories(book, draft.direction, draft.categoryId, store) { entry.draft = entry.draft.copy(categoryId = it) }
                Field.SOURCE -> Sources(book.sourceNames, draft.sourceId, store) { entry.draft = entry.draft.copy(sourceId = it, arrived = "") }
                Field.DESTINATION -> Sources(book.sourceNames - setOfNotNull(draft.sourceId), draft.toSourceId, store) { entry.draft = entry.draft.copy(toSourceId = it, arrived = "") }
                Field.DATE -> if (draft.isBill) Dates(draft.dueDate, listOf(today to R.string.today, today.plusDays(1) to R.string.tomorrow)) { entry.draft = entry.draft.copy(dueDate = it) }
                else {
                    Dates(draft.date, listOf(today to R.string.today, today.minusDays(1) to R.string.yesterday)) { entry.draft = entry.draft.copy(date = it, dueDate = it) }
                    Time(draft, today) { entry.draft = entry.draft.copy(time = it) }
                }
                else -> Unit
            }
            if (draft.notes.isNotEmpty()) Text(draft.notes, Modifier.padding(horizontal = Space.edge + 4.dp), palette.mutedInk)
            saver.refused?.let { Text(refusalText(it), Modifier.padding(horizontal = Space.edge + 4.dp), palette.danger.content) }
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.edge), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                TextButton({ onAll(entry.filled) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.all_fields)) }
                Box(Modifier.weight(1f)) { MainButton(stringResource(R.string.save), enabled = amount != null && !saver.saving) { saver.submit() } }
            }
        }
    }
}
