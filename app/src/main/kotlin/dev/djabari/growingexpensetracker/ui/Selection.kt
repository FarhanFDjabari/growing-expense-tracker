package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import calculation.Refusal
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.spec.sumOrNull
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import kotlinx.coroutines.launch

/** The transactions the user has picked in a list, to do something with all of them. It starts by holding one. */
@Stable
class Selection(start: Set<Long> = emptySet()) {
    var ids by mutableStateOf(start)
        private set
    val isActive get() = ids.isNotEmpty()

    /** What each list on the screen shows, also below what is in view. */
    private val listed = mutableMapOf<String, Set<Long>>()

    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun list(name: String, all: Set<Long>) {
        listed[name] = all
    }

    fun selectAll() {
        ids = ids + listed.values.flatten()
    }

    fun clear() {
        ids = emptySet()
    }

    /** On another screen. */
    fun leave() {
        clear()
        listed.clear()
    }

    /** Some may be gone, such as after a restore. */
    fun keepOnly(existing: Set<Long>) {
        if (!existing.containsAll(ids)) ids = ids intersect existing
    }
}

/** Null where nothing can be picked. */
val LocalSelection = staticCompositionLocalOf<Selection?> { null }

@Composable
internal fun rememberSelection(): Selection =
    rememberSaveable(saver = Saver<Selection, LongArray>({ it.ids.toLongArray() }, { Selection(it.toSet()) })) { Selection() }

/** How many, and what they add up to, like a day in the list. */
@Composable
internal fun SelectionTitle(ids: Set<Long>, book: Book, money: Money) {
    val picked = remember(ids, book) { book.ledger.transactions.filter { it.id in ids } }
    val sum = remember(picked) { book.sumOrNull(picked) }
    Column {
        Text(pluralStringResource(R.plurals.selected, ids.size, ids.size), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sum != null) Text((if (sum > 0) "+" else "") + money.format(sum), color = palette.mutedInk, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

/** Deletes all of them or, if one can't be deleted, none. */
@Composable
internal fun DeleteSelectedDialog(ids: Set<Long>, book: Book, store: LedgerStore, onDeleted: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    var refused by remember { mutableStateOf<Refusal?>(null) }
    val endsSeries = ids.any { book.details[it]?.repeat != null }
    AlertDialog(
        onDismiss,
        title = { Text(pluralStringResource(R.plurals.delete_selected, ids.size, ids.size)) },
        text = {
            Column {
                Text(stringResource(if (endsSeries) R.string.delete_selected_series else R.string.delete_text))
                if (ids.any { !book.details[it]?.attachments.isNullOrEmpty() }) Text(stringResource(R.string.delete_attachments))
                refused?.let { Text(if (it == Refusal.LOAN_HAS_REPAYMENTS) stringResource(R.string.delete_selected_loan) else refusalText(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton({
                scope.launch {
                    when (val result = store.deleteTransactions(ids)) {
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
            }) { Text(stringResource(R.string.delete), color = palette.danger.content) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
