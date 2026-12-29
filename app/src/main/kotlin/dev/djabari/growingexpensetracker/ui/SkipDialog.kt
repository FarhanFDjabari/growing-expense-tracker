package dev.djabari.growingexpensetracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import calculation.Refusal
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.data.Skip
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import kotlinx.coroutines.launch

/** Asks whether to skip this bill. Null where bills can't be skipped, such as in a test of something else. */
val LocalSkip = staticCompositionLocalOf<((bill: Long) -> Unit)?> { null }

/**
 * Says which date of the series of [id] is left out and when it goes on, and asks. [skip] has to be what it was when the
 * dialog opened: once saved, the data has moved on, but the dialog has to stay until it has said so.
 */
@Composable
fun SkipDialog(id: Long, skip: Skip, store: LedgerStore, onSkipped: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    var refused by remember { mutableStateOf<Refusal?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skip_title)) },
        text = {
            Column {
                Text(stringResource(R.string.skip_text, skip.date.formatted(), skip.next.formatted()))
                refused?.let { Text(refusalText(it), color = palette.danger.content) }
            }
        },
        confirmButton = {
            TextButton({
                scope.launch {
                    when (val result = store.skip(id, skip.date)) {
                        is SaveResult.Saved -> {
                            touch(Touch.DONE)
                            onSkipped()
                        }
                        is SaveResult.Refused -> {
                            touch(Touch.REFUSED)
                            refused = result.reason
                        }
                    }
                }
            }) { Text(stringResource(R.string.skip)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
