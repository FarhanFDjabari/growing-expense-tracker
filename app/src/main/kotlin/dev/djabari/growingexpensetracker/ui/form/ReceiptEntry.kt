package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.receipts.Originals
import dev.djabari.growingexpensetracker.receipts.ReceiptProblem
import dev.djabari.growingexpensetracker.receipts.ReceiptScanner
import dev.djabari.growingexpensetracker.receipts.Recorded
import dev.djabari.growingexpensetracker.receipts.recorded
import dev.djabari.growingexpensetracker.ui.AttachmentIntake
import dev.djabari.growingexpensetracker.ui.AttachmentTools
import dev.djabari.growingexpensetracker.ui.AttachmentViewer
import dev.djabari.growingexpensetracker.ui.LocalAttachments
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.Picked
import dev.djabari.growingexpensetracker.ui.Taken
import dev.djabari.growingexpensetracker.ui.design.Chip
import dev.djabari.growingexpensetracker.ui.design.ChipRow
import dev.djabari.growingexpensetracker.ui.design.ItemRow
import dev.djabari.growingexpensetracker.ui.design.Panel
import dev.djabari.growingexpensetracker.ui.design.Space
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.formatted
import dev.djabari.growingexpensetracker.ui.text
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a form needs to be filled in from a receipt. */
class ReceiptTools(val scanner: ReceiptScanner, val originals: Originals)

/** Null where nothing can be read, such as in a test of something else. */
val LocalReceipts = staticCompositionLocalOf<ReceiptTools?> { null }

/** Copies the receipt that was picked into the app, and hands it to the entry. */
@Stable
internal class ReceiptIntake(
    private val entry: Entry, val tools: AttachmentTools, private val receipts: ReceiptTools, private val folder: File, private val scope: CoroutineScope,
) {
    var isTaking by mutableStateOf(false)
        private set
    private var problem by mutableStateOf<Int?>(null)

    fun take(picked: Picked) {
        scope.launch {
            isTaking = true
            problem = null
            val taken = withContext(Dispatchers.IO) { AttachmentIntake(tools.store, folder, receipts.originals).take(picked.name, picked.open).also { picked.done() } }
            isTaking = false
            when (taken) {
                is Taken.Done -> entry.take(taken.attachment)
                Taken.Unreadable -> problem = R.string.attachment_not_taken
                Taken.TooLarge -> problem = R.string.attachment_too_large
                Taken.NoRoom -> problem = R.string.attachment_no_room
            }
        }
    }

    suspend fun read(assistant: LineAssistant?, currency: String?, today: LocalDate) = entry.readReceipt(receipts.scanner, assistant, currency, today)

    /** Why the file couldn't be taken. */
    @Composable
    fun trouble(): String? = problem?.let { stringResource(it, AttachmentIntake.MOST_PDF_MB) }
}

/** Null where no receipt can be read. Reads a new one as soon as it is there, and then calls [onRead]. */
@Composable
internal fun rememberReceiptIntake(entry: Entry, currency: String?, today: LocalDate, onRead: () -> Unit = {}): ReceiptIntake? {
    val tools = LocalAttachments.current ?: return null
    val receipts = LocalReceipts.current ?: return null
    val folder = LocalContext.current.cacheDir
    val scope = rememberCoroutineScope()
    val assistant = LocalLineAssistant.current
    val intake = remember(entry, tools, receipts) { ReceiptIntake(entry, tools, receipts, folder, scope) }
    // Not again when another AI is chosen in the meantime. One receipt is read once.
    LaunchedEffect(entry.receipt?.attachment, entry.receipt?.isRead == false) {
        if (entry.receipt?.isRead == false) scope.launch {
            intake.read(assistant, currency, today)
            onRead()
        }
    }
    return intake
}

/** Takes one receipt, in one of three ways. */
@Composable
internal fun ReceiptButton(tools: AttachmentTools, onPicked: (Picked) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val picked = { all: List<Picked> -> all.firstOrNull()?.let(onPicked) ?: Unit }
    // Not only while the menu is open, because their answer comes after it was closed.
    val camera = tools.picker.camera(picked)
    val picture = tools.picker.pictures(one = true, picked)
    val file = tools.picker.files(one = true, picked)
    Box {
        IconButton({
            focus.clearFocus()
            open = true
        }) { Icon(painterResource(R.drawable.ic_bill), stringResource(R.string.from_receipt), tint = palette.mutedInk) }
        DropdownMenu(open, { open = false }) {
            @Composable
            fun Way(text: Int, icon: Int, start: () -> Unit) = DropdownMenuItem({ Text(stringResource(text)) }, {
                open = false
                start()
            }, leadingIcon = { Icon(painterResource(icon), null) })
            Text(stringResource(R.string.from_receipt), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), palette.mutedInk, style = MaterialTheme.typography.labelLarge)
            if (camera != null) Way(R.string.take_photo, R.drawable.ic_camera, camera)
            Way(R.string.choose_picture, R.drawable.ic_picture, picture)
            Way(R.string.choose_pdf, R.drawable.ic_file, file)
        }
    }
}

/** In place of the line: the receipt, and what became of it. */
@Composable
internal fun ReceiptPanel(
    entry: Entry, receipt: Receipt, tools: AttachmentTools, money: Money, onAmount: (BigDecimal) -> Unit,
    /** Null without an AI, or with one that reads by itself. */
    onAsk: (() -> Unit)?,
    /** Another one instead. */
    onPicked: (Picked) -> Unit,
    onRemove: () -> Unit,
) {
    var viewing by rememberSaveable { mutableStateOf(false) }
    Panel(label = null, Modifier.padding(horizontal = Space.edge)) {
        Row(Modifier.fillMaxWidth().padding(start = Space.edge, end = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Thumbnail(receipt.attachment, tools.store) { viewing = true }
            // Once the user has entered an amount, it isn't missing any more.
            val trouble = receipt.problem?.takeIf { it != ReceiptProblem.NO_AMOUNT || entry.draft.amount.isEmpty() }?.text() ?: entry.trouble()
            val works = !receipt.isRead || entry.asking
            val says = when {
                entry.downloading -> stringResource(R.string.receipt_downloading)
                !receipt.isRead -> stringResource(R.string.receipt_reading)
                entry.asking -> stringResource(R.string.receipt_ai_reading)
                trouble != null -> trouble
                else -> entry.reader() ?: stringResource(R.string.receipt_read)
            }
            Text(
                says, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, if (trouble != null && !works) palette.danger.content else palette.mutedInk,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (works) {
                val working = stringResource(R.string.working)
                CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp).semantics { contentDescription = working }, strokeWidth = 2.dp)
            } else ReceiptButton(tools, onPicked)
        }
        if (!receipt.isRead) return@Panel
        if (receipt.problem == ReceiptProblem.OFFLINE || receipt.problem == ReceiptProblem.NOT_YET) {
            TextButton(entry::tryReceiptAgain, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.try_again)) }
        }
        val others = receipt.others.mapNotNull { it.toBigDecimalOrNull() }
        if (others.isNotEmpty() && !entry.asking) Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.receipt_others), Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.labelLarge)
            ChipRow { others.forEach { other -> Chip(money.parse(other.typedIn(money))?.let(money::format) ?: return@forEach, money.parse(other.typedIn(money)) == money.parse(entry.draft.amount)) { onAmount(other) } } }
        }
        if (onAsk != null && !entry.asking && receipt.text.isNotEmpty() && entry.readBy == null) Column {
            TextButton(onAsk, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.line_ask)) }
            Text(stringResource(R.string.receipt_ask_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (viewing) AttachmentViewer(
        receipt.attachment, tools.store,
        onRemove = {
            viewing = false
            onRemove()
        },
        onClose = { viewing = false },
    )
}

/** The payment that was recorded before, if the receipt of this [draft] probably belongs to it. */
@Composable
internal fun rememberRecorded(book: Book, money: Money, draft: TransactionDraft, receipt: Receipt): Recorded? {
    val amount = money.parse(draft.amount)
    // Not asked again when the data changes, because that is when this one is saved.
    return remember(receipt.attachment, amount, draft.sourceId, draft.direction, draft.date) {
        book.recorded(receipt.attachment, amount, book.currencyOf(draft.sourceId), draft.direction, draft.date)
    }.takeIf { receipt.isRead }
}

/** Adds the [receipt] to what was recorded before. */
internal suspend fun LedgerStore.attach(receipt: Attachment, recorded: Recorded): SaveResult {
    val details = book.value?.details?.get(recorded.transaction.id) ?: Details()
    return updateTransaction(recorded.transaction, details.copy(attachments = details.attachments + receipt))
}

/** Says that the payment is there already, and offers to add the receipt to it instead. */
@Composable
internal fun RecordedPanel(recorded: Recorded, book: Book, money: Money, enabled: Boolean, onAttach: () -> Unit) {
    val (transaction, hasReceipt) = recorded
    val name = book.details[transaction.id]?.notes.orEmpty().ifBlank { book.categoryNames[transaction.categoryId] ?: transaction.direction.text() }
    Panel(stringResource(if (hasReceipt) R.string.receipt_known else R.string.receipt_recorded), Modifier.padding(horizontal = Space.edge)) {
        ItemRow(
            name, value = money.of(book.currencyOf(transaction)).format(transaction.amount),
            details = listOfNotNull(book.sourceNames[transaction.sourceId], transaction.date.formatted()).joinToString(" · "),
        )
        if (!hasReceipt) {
            Text(stringResource(R.string.receipt_recorded_text), Modifier.padding(horizontal = Space.edge), palette.mutedInk, style = MaterialTheme.typography.bodySmall)
            TextButton(onAttach, Modifier.padding(horizontal = 4.dp), enabled) { Text(stringResource(R.string.receipt_attach)) }
        }
    }
}

@Composable
private fun ReceiptProblem.text(): String = stringResource(
    when (this) {
        ReceiptProblem.OFFLINE -> R.string.receipt_offline
        ReceiptProblem.NOT_YET -> R.string.receipt_not_yet
        ReceiptProblem.NOT_HERE -> R.string.receipt_not_here
        ReceiptProblem.FAILED -> R.string.receipt_failed
        ReceiptProblem.NO_TEXT -> R.string.receipt_no_text
        ReceiptProblem.LOCKED -> R.string.receipt_locked
        ReceiptProblem.NO_AMOUNT -> R.string.receipt_no_amount
    },
)
