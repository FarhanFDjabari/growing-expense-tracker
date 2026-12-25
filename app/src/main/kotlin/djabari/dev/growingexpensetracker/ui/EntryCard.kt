package djabari.dev.growingexpensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import calculation.Direction
import calculation.Kind
import calculation.Transaction
import djabari.dev.growingexpensetracker.R
import djabari.dev.growingexpensetracker.ai.EntryState
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.Details
import djabari.dev.growingexpensetracker.data.SaveResult
import djabari.dev.growingexpensetracker.ui.design.IconTile
import djabari.dev.growingexpensetracker.ui.design.ItemRow
import djabari.dev.growingexpensetracker.ui.design.LetterTile
import djabari.dev.growingexpensetracker.ui.design.Panel
import djabari.dev.growingexpensetracker.ui.design.Space
import djabari.dev.growingexpensetracker.ui.design.StatusChip
import djabari.dev.growingexpensetracker.ui.design.palette
import djabari.dev.growingexpensetracker.ui.form.Built
import djabari.dev.growingexpensetracker.ui.form.TransactionDraft
import djabari.dev.growingexpensetracker.ui.form.rememberSaver
import djabari.dev.growingexpensetracker.ui.form.usualLabel
import java.io.Serializable

/** Where a filled-in transaction came from, so its suggestion can be settled once it is saved. */
sealed interface EntryOrigin : Serializable {
    data class Chat(val messageId: Long, val position: Int) : EntryOrigin

    /** Found in a notification of [app]. */
    data class Payment(val id: Long, val app: String) : EntryOrigin
}

/** A transaction someone or something filled in for the user. Nothing is recorded until they save it. */
@Composable
fun EntryCard(
    draft: TransactionDraft, state: EntryState, book: Book, money: Money,
    /** Also settles the suggestion, so it can't be saved twice. */
    save: suspend (Pair<Transaction, Details>) -> SaveResult,
    onEdit: () -> Unit, onDismiss: () -> Unit,
    /** The text it was read from, for something the user didn't write themselves. */
    from: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    val built = draft.build(book, money)
    val saver = rememberSaver(built, save, onSaved = {})
    val categoryId = draft.categoryId
    val category = categoryId?.let { book.categoryNames[it] }
    val transfer = draft.direction == Direction.TRANSFER
    val kind = if (draft.kind == Kind.DEFAULT) null else draft.kind.text()
    val bill = draft.kind == Kind.UPCOMING || draft.kind == Kind.SUBSCRIPTION
    val amount = money.parse(draft.amount)?.let {
        when (draft.direction) {
            Direction.INCOME -> "+" + money.format(it)
            Direction.EXPENSE -> money.format(-it)
            Direction.TRANSFER -> money.format(it)
        }
    }
    Panel(label = null) {
        ItemRow(
            draft.notes.ifBlank { category ?: draft.person.ifBlank { draft.direction.text() } }, value = amount.orEmpty(),
            valueColor = if (draft.direction == Direction.INCOME) palette.income.content else palette.ink,
            details = listOfNotNull(
                kind,
                (category ?: stringResource(R.string.uncategorized)).takeIf { !transfer && kind == null },
                draft.person.takeIf { it.isNotBlank() },
                listOfNotNull(draft.sourceId, draft.toSourceId.takeIf { transfer })
                    .joinToString(" → ") { book.sourceNames[it].orEmpty() }.takeIf { it.isNotEmpty() },
                draft.budgetPostId?.takeIf { draft.direction == Direction.EXPENSE }?.let { book.budgetPostNames[it] },
                if (bill) stringResource(R.string.entry_due, draft.dueDate.formatted()) else draft.date.formatted(),
            ).joinToString(" · "),
        ) {
            if (categoryId != null && category != null) LetterTile(category, categoryId)
            else IconTile(if (transfer) R.drawable.ic_loan else R.drawable.ic_budget)
        }
        if (from != null) {
            Text(
                from, Modifier.padding(horizontal = Space.edge).padding(bottom = 4.dp), color = palette.mutedInk,
                style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
        if (built is Built.Incomplete && state == EntryState.OPEN) {
            val missing = built.fields.map { it.usualLabel() }.joinToString()
            Text(
                stringResource(R.string.entry_incomplete, missing), Modifier.padding(horizontal = Space.edge),
                color = palette.warning.content, style = MaterialTheme.typography.bodySmall,
            )
        }
        saver.refused?.let {
            Text(refusalText(it), Modifier.padding(horizontal = Space.edge), palette.danger.content, style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.padding(horizontal = Space.edge), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            when (state) {
                EntryState.SAVED -> StatusChip(stringResource(R.string.entry_saved), palette.income)
                EntryState.DISMISSED -> StatusChip(stringResource(R.string.entry_dismissed), palette.warning)
                EntryState.OPEN -> {
                    if (built is Built.Ready) {
                        Button({
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            saver.submit()
                        }, enabled = !saver.saving) { Text(stringResource(R.string.save)) }
                    }
                    TextButton(onEdit) { Text(stringResource(R.string.entry_edit)) }
                    TextButton(onDismiss) { Text(stringResource(R.string.entry_dismiss), color = palette.mutedInk) }
                }
            }
        }
    }
}
