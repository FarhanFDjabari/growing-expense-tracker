package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import calculation.Refusal
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import kotlinx.coroutines.launch

/** Says what deleting [id] also changes, asks, and explains it when the item can't be deleted. */
@Composable
fun DeleteDialog(entity: Entity, id: Long, book: Book, store: LedgerStore, onDeleted: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    var refused by remember { mutableStateOf<Refusal?>(null) }

    fun delete(action: suspend () -> SaveResult) {
        scope.launch {
            when (val result = action()) {
                is SaveResult.Saved -> {
                    touch(Touch.DONE)
                    onDeleted()
                }
                is SaveResult.Refused -> {
                    touch(Touch.REFUSED)
                    refused = result.reason
                }
            }
        }
    }

    val transactions = book.ledger.transactions
    val repeats = entity == Entity.TRANSACTION && book.details[id]?.repeat != null
    val canKeepRepeating = entity == Entity.TRANSACTION && book.canKeepRepeating(id)
    val effect = when (entity) {
        Entity.TRANSACTION -> if (repeats && !canKeepRepeating) stringResource(R.string.delete_ends_series) else null
        Entity.SOURCE -> null
        Entity.CATEGORY -> transactions.count { it.categoryId == id }.takeIf { it > 0 }
            ?.let { pluralStringResource(R.plurals.delete_moves_to_uncategorized, it, it) }
        Entity.BUDGET -> transactions.count { it.budgetPostId == id }.takeIf { it > 0 }
            ?.let { pluralStringResource(R.plurals.delete_moves_to_unassigned, it, it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title)) },
        text = {
            Column {
                Text(effect ?: stringResource(R.string.delete_text))
                if (entity == Entity.TRANSACTION && !book.details[id]?.attachments.isNullOrEmpty()) Text(stringResource(R.string.delete_attachments))
                refused?.let { Text(refusalText(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (canKeepRepeating) {
                    TextButton({ delete { store.deleteTransaction(id, keepRepeating = true) } }) {
                        Text(stringResource(R.string.delete_keep_repeating))
                    }
                }
                TextButton({
                    delete {
                        when (entity) {
                            Entity.TRANSACTION -> store.deleteTransaction(id)
                            Entity.SOURCE -> store.deleteSource(id)
                            Entity.CATEGORY -> store.deleteCategory(id, moveTransactions = true)
                            Entity.BUDGET -> store.deleteBudgetPost(id, moveTransactions = true)
                        }
                    }
                }) {
                    Text(stringResource(if (canKeepRepeating) R.string.delete_stop_repeating else R.string.delete))
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
