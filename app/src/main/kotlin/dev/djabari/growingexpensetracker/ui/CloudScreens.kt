package dev.djabari.growingexpensetracker.ui

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.transfer.Answer
import dev.djabari.growingexpensetracker.transfer.BackupProblem
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.transfer.DriveFile
import dev.djabari.growingexpensetracker.transfer.PlayDriveKey
import dev.djabari.growingexpensetracker.ui.design.EmptyText
import dev.djabari.growingexpensetracker.ui.design.IconTile
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import java.time.Instant
import kotlinx.coroutines.launch

/** Asks the user for the right to use their Drive. An interface, because a test has no Google account. */
interface CloudAccess {
    /** Whether this phone has Google Play services. Without them, nothing about the Drive is shown. */
    fun isAvailable(context: Context): Boolean

    /**
     * Returns what asks: for the account with an email address, where nobody is asked again who allowed it before, or for
     * one the user chooses. [onAnswer] gets the token for that account.
     */
    @Composable
    fun asker(onAnswer: (Answer<String?>) -> Unit): (account: String?) -> Unit
}

object PlayCloudAccess : CloudAccess {
    override fun isAvailable(context: Context): Boolean = PlayDriveKey.isAvailable(context)

    @Composable
    override fun asker(onAnswer: (Answer<String?>) -> Unit): (account: String?) -> Unit {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            onAnswer(
                try {
                    Answer.Good(Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data).accessToken)
                } catch (refused: ApiException) {
                    Answer.Bad(PlayDriveKey.reasonOf(refused))
                },
            )
        }
        return { account ->
            scope.launch {
                when (val answer = PlayDriveKey(context).ask(account)) {
                    is Answer.Bad -> onAnswer(answer)
                    is Answer.Good -> {
                        val question = answer.value.pendingIntent?.takeIf { answer.value.hasResolution() }
                        if (question == null) onAnswer(Answer.Good(answer.value.accessToken)) else launcher.launch(IntentSenderRequest.Builder(question.intentSender).build())
                    }
                }
            }
        }
    }
}

/** Turns the backup into the user's Drive on, and says how it is going. */
@Composable
internal fun CloudPanel(cloud: CloudBackup, access: CloudAccess, onSave: suspend () -> Unit, onRestore: () -> Unit) {
    val context = LocalContext.current
    if (!remember(context) { access.isAvailable(context) }) return
    val scope = rememberCoroutineScope()
    val touch = rememberTouch()
    val state by cloud.state.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<BackupProblem?>(null) }
    fun work(todo: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            todo()
            busy = false
        }
    }
    val connect = access.asker { answer ->
        work {
            problem = when (answer) {
                is Answer.Good -> cloud.turnOn(answer.value)
                is Answer.Bad -> answer.why
            }
            if (problem == null) onSave()
            touch(if (problem == null) Touch.DONE else Touch.REFUSED)
        }
    }

    Panel(stringResource(R.string.cloud)) {
        val inside = Modifier.padding(horizontal = Space.edge)
        val account = state.folderName
        Text(if (account == null) stringResource(R.string.cloud_text) else stringResource(R.string.cloud_on, account), inside, palette.mutedInk)
        val failed = if (account == null) problem else state.problem
        val last = state.last
        val status = when {
            busy -> stringResource(R.string.cloud_busy)
            failed != null -> failed.text()
            account == null -> null
            last == null -> stringResource(R.string.auto_backup_waiting)
            else -> stringResource(R.string.auto_backup_last, last.formatted())
        }
        if (status != null) {
            Text(status, inside.padding(vertical = 4.dp), if (!busy && failed?.needsUser == true) palette.danger.content else palette.mutedInk)
        }
        if (account != null) BackupFrequency(state.every) { scope.launch { cloud.startNew(it) } }
        Column(Modifier.padding(horizontal = 4.dp)) {
            when {
                account == null || state.problem == BackupProblem.NOT_ALLOWED ->
                    TextButton({ connect(account) }, enabled = !busy) { Text(stringResource(if (account == null) R.string.cloud_connect else R.string.cloud_allow)) }
                else -> TextButton({ work { onSave() } }, enabled = !busy) { Text(stringResource(R.string.cloud_now)) }
            }
            TextButton(onRestore) { Text(stringResource(R.string.restore_from_cloud)) }
            if (account != null) TextButton({ connect(null) }, enabled = !busy) { Text(stringResource(R.string.cloud_other_account)) }
            if (account != null) TextButton({ scope.launch { cloud.turnOff() } }, enabled = !busy) { Text(stringResource(R.string.turn_off)) }
        }
    }
}

@Composable
private fun BackupProblem.text(): String = stringResource(
    when (this) {
        BackupProblem.LATER, BackupProblem.GONE -> R.string.cloud_later
        BackupProblem.NOT_ALLOWED -> R.string.cloud_not_allowed
        BackupProblem.FULL -> R.string.cloud_full
        BackupProblem.NOT_SET_UP -> R.string.cloud_not_set_up
    },
)

/** The backups in the user's Drive, also from other phones. What is in one is shown before it replaces anything. */
@Composable
internal fun CloudRestoreScreen(cloud: CloudBackup, access: CloudAccess, onOpen: (ByteArray) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<DriveFile>?>(null) }
    var problem by remember { mutableStateOf<BackupProblem?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    /** The one that is being downloaded. */
    var opening by remember { mutableStateOf<String?>(null) }
    // Without a backup on this phone, nobody has said yet whose Drive it is.
    val account = remember { cloud.state.value.folderName }
    var isChosen by rememberSaveable { mutableStateOf(account != null) }
    val ask = access.asker { answer ->
        scope.launch {
            when (val chosen = if (answer is Answer.Good) cloud.choose(answer.value) else answer) {
                is Answer.Good -> {
                    isChosen = true
                    tries++
                }
                is Answer.Bad -> problem = chosen.why
            }
        }
    }
    LaunchedEffect(tries) {
        if (!isChosen) return@LaunchedEffect ask(null)
        when (val answer = cloud.list()) {
            is Answer.Good -> files = answer.value
            // Someone who came here wants to, so there is no need for another button.
            is Answer.Bad -> if (answer.why == BackupProblem.NOT_ALLOWED && tries == 0) ask(account) else problem = answer.why
        }
    }

    BuiltInScreen(stringResource(R.string.restore_from_cloud), onBack) {
        val failed = problem
        val found = files
        when {
            failed != null -> Panel(null) {
                Text(if (failed == BackupProblem.LATER) stringResource(R.string.cloud_no_connection) else failed.text(), Modifier.padding(horizontal = Space.edge), palette.mutedInk)
                Button({
                    problem = null
                    if (failed == BackupProblem.NOT_ALLOWED) ask(account) else tries++
                }, Modifier.padding(horizontal = Space.edge, vertical = 8.dp)) { Text(stringResource(if (failed == BackupProblem.NOT_ALLOWED) R.string.cloud_allow else R.string.retry)) }
            }
            found == null -> Text(stringResource(R.string.cloud_busy), Modifier.padding(horizontal = 4.dp), palette.mutedInk)
            found.isEmpty() -> Panel(null) { EmptyText(stringResource(R.string.cloud_empty)) }
            else -> {
                Text(stringResource(R.string.cloud_choose), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge)
                Panel(null) {
                    val context = LocalContext.current
                    found.forEach { file ->
                        ItemRow(
                            file.saved.text(context), value = if (opening == file.id) "…" else "",
                            details = listOf(file.device, Formatter.formatShortFileSize(context, file.bytes)).filter { it.isNotEmpty() }.joinToString(" · "),
                            onClick = {
                                if (opening == null) scope.launch {
                                    opening = file.id
                                    when (val answer = cloud.read(file)) {
                                        is Answer.Good -> onOpen(answer.value)
                                        is Answer.Bad -> problem = answer.why
                                    }
                                    opening = null
                                }
                            },
                        ) { IconTile(R.drawable.ic_calendar) }
                    }
                }
            }
        }
    }
}

/** With the time, because there can be several of one day: from two phones, or from before the app was installed again. */
private fun Instant.text(context: Context): String =
    DateUtils.formatDateTime(context, toEpochMilli(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME)
