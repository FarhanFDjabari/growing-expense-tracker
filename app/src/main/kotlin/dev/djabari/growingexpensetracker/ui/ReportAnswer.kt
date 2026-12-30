package dev.djabari.growingexpensetracker.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import dev.djabari.growingexpensetracker.R

/** Where users reach the developer. */
internal const val CONTACT = "farhanf@djabari-dev.my.id"

/**
 * An email to the developer for the user to finish and send. The app has no server that could get it.
 * The [text] isn't part of the address, where some email apps would take "&cc=" in it for somebody else who gets it.
 */
internal fun email(subject: String, text: String) = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
    .putExtra(Intent.EXTRA_EMAIL, arrayOf(CONTACT)).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)

/** Tells the developer about something the AI wrote. The [answer] is all that is filled in, apart from the version of the app. */
@Composable
internal fun ReportDialog(answer: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var hasNoEmail by rememberSaveable { mutableStateOf(false) }
    val subject = stringResource(R.string.report_subject)
    val text = stringResource(R.string.report_email, answer, context.versionName())
    if (hasNoEmail) AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_no_email)) },
        text = { Text(stringResource(R.string.report_copied, CONTACT)) },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
    ) else AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_title)) },
        text = { Text(stringResource(R.string.report_text)) },
        confirmButton = {
            TextButton({
                try {
                    context.startActivity(email(subject, text))
                    onDismiss()
                } catch (_: ActivityNotFoundException) {
                    context.copy(subject, text)
                    hasNoEmail = true
                }
            }) { Text(stringResource(R.string.report_write)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun Context.copy(label: String, text: String) =
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
