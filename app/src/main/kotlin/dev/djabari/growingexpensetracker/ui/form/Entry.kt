package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import calculation.Direction
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.entry.Correction
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.NumberWords
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.receipts.ReceiptFacts
import dev.djabari.growingexpensetracker.receipts.ReceiptProblem
import dev.djabari.growingexpensetracker.receipts.ReceiptReader
import dev.djabari.growingexpensetracker.receipts.ReceiptRow
import dev.djabari.growingexpensetracker.receipts.ReceiptScanner
import dev.djabari.growingexpensetracker.receipts.ReceiptWords
import dev.djabari.growingexpensetracker.receipts.Scanned
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.text
import java.io.Serializable
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything about an entry, to go on with it somewhere else. */
data class Filled(
    /** What it was before anything was written. */
    val empty: TransactionDraft,
    val line: String,
    /** What the words say, one for each payment. */
    val written: List<TransactionDraft>,
    /** The first of them, with what the user changed by hand. */
    val draft: TransactionDraft,
    /** What it was filled in from, instead of words. */
    val receipt: Receipt? = null,
) : Serializable {
    companion object {
        /** A new one from a [receipt], which is attached to it. */
        fun from(receipt: Attachment, empty: TransactionDraft) = Filled(empty, "", emptyList(), empty.copy(attachments = listOf(receipt)), Receipt(receipt))
    }
}

/** A receipt that the form is filled in from. It starts to be read as soon as the form is there, also again if Android closed the app. */
data class Receipt(
    val attachment: Attachment,
    val isRead: Boolean = false,
    /** What is printed on it, for an AI. */
    val text: String = "",
    /** Other amounts on it, in case the one that was filled in is wrong. */
    val others: List<String> = emptyList(),
    val problem: ReceiptProblem? = null,
) : Serializable

/** A new transaction while the user writes about it. The form and the quick entry share it. */
@Stable
internal class Entry(filled: Filled) {
    val empty = filled.empty
    var line by mutableStateOf(filled.line)
        private set
    var written by mutableStateOf(filled.written)
        private set
    /** Its amount is what was typed, which may be a calculation. */
    var draft by mutableStateOf(filled.draft)
    var problem by mutableStateOf<AiFailure?>(null)
        private set
    /** The AI saw no amount in the line. */
    var nothingFound by mutableStateOf(false)
        private set
    var asking by mutableStateOf(false)
        private set
    /** The AI that filled in the form, until the user goes on. */
    var readBy by mutableStateOf<LineAssistant?>(null)
        private set
    /** What was said has no amount, such as noise, or words that were heard wrong. */
    var noAmountHeard by mutableStateOf(false)
        private set

    /** How many come after the one that is shown. */
    val more get() = (written.size - 1).coerceAtLeast(0)
    // A list that Android can keep.
    val filled get() = Filled(empty, line, ArrayList(written), draft, receipt)

    var receipt by mutableStateOf(filled.receipt)
        private set
    private var facts: ReceiptFacts? = null
    /** The phone gets what it needs to read a receipt. */
    var downloading by mutableStateOf(false)
        private set

    internal lateinit var reader: LineReader
    internal lateinit var receiptReader: ReceiptReader
    internal lateinit var toDraft: (SpokenTransaction) -> TransactionDraft

    fun write(new: String) {
        line = new
        asking = false
        fillIn(reader.read(new))
    }

    /** Adds what was spoken to what is there. */
    fun hear(words: String) {
        write(if (line.isBlank()) words else "${line.trimEnd()} $words")
        noAmountHeard = !hasNumber(line)
    }


    /**
     * After [hear]. People speak less orderly than they write, so an AI on the phone reads it right away. One the user
     * connected only gets what they send it themselves. Without a number there is nothing to work out, only to make up.
     */
    suspend fun readHeard(assistant: LineAssistant?, currency: String?) {
        if (assistant?.isOnPhone == true && hasNumber(line)) ask(assistant, currency, byItself = true)
    }

    private fun fillIn(spoken: List<SpokenTransaction>) {
        val new = spoken.map(toDraft)
        draft = draft.following(written.firstOrNull() ?: empty, new.firstOrNull() ?: empty)
        written = new
        problem = null
        nothingFound = false
        noAmountHeard = false
        readBy = null
    }

    /** Lets the AI read the line. If the user didn't ask for that, they aren't told why it couldn't, only that amounts are uncertain. */
    suspend fun ask(assistant: LineAssistant, currency: String?, byItself: Boolean = false) {
        val asked = line
        asking = true
        try {
            val answer = assistant.describe(asked, currency, reader.read(asked))
            // The user went on, or saved it already.
            if (line != asked) return
            when (answer) {
                is Described.Failed -> if (!byItself || answer.reason == AiFailure.UNSURE) problem = answer.reason
                is Described.Done -> if (answer.transactions.isNotEmpty()) {
                    fillIn(answer.transactions)
                    readBy = assistant
                } else if (!byItself) nothingFound = true
            }
        } finally {
            if (line == asked) asking = false
        }
    }

    /** Takes a [new] receipt, which is then read with [readReceipt]. */
    fun take(new: Attachment) {
        // Another photo takes the place of one that couldn't be read.
        val before = receipt?.attachment
        receipt = Receipt(new)
        facts = null
        readBy = null
        problem = null
        nothingFound = false
        draft = draft.copy(attachments = (draft.attachments.filter { it != before } + new).distinctBy { it.hash })
    }

    /** Without the receipt, and without what was read on it. */
    fun forgetReceipt() {
        receipt = null
        facts = null
        readBy = null
        problem = null
        nothingFound = false
        written = emptyList()
        draft = empty
    }

    /**
     * What the user writes if the receipt was read wrong, such as "no, 50k" or "dari bca". It changes only what it names.
     * "Shared by 4" is about the [paid] amount, and needs the AI on the phone. False if nothing follows from it.
     */
    suspend fun correct(text: String, paid: BigDecimal?, assistant: LineAssistant?, currency: String?): Boolean {
        val right = Correction.of(text)
        if (!Correction.needsTheRest(right)) {
            val spoken = reader.read(right).firstOrNull() ?: return false
            draft = draft.corrected(spoken, toDraft(spoken))
            return true
        }
        if (paid == null || assistant?.isOnPhone != true) return false
        val line = "${paid.toPlainString()} $right"
        asking = true
        try {
            val share = (assistant.describe(line, currency, reader.read(line)) as? Described.Done)?.transactions?.singleOrNull()?.takeIf { it.amount.isNotEmpty() } ?: return false
            draft = draft.copy(amount = toDraft(share).amount)
            return true
        } finally {
            asking = false
        }
    }

    fun tryReceiptAgain() {
        receipt = receipt?.let { Receipt(it.attachment) }
    }

    /**
     * Fills in the form from the receipt, if that wasn't done yet. An AI on the phone costs nothing and sends nothing, so it
     * looks at it right away as well. One the user connected only gets the text if they ask for that, see [askAboutReceipt].
     */
    suspend fun readReceipt(scanner: ReceiptScanner, assistant: LineAssistant?, currency: String?, today: LocalDate) {
        val reading = receipt?.takeIf { !it.isRead } ?: return
        val scanned = try {
            scanner.scan(reading.attachment) { downloading = true }
        } finally {
            downloading = false
        }
        if (scanned !is Scanned.Text) {
            receipt = reading.copy(isRead = true, problem = (scanned as Scanned.Failed).reason)
            return
        }
        val facts = withContext(Dispatchers.Default) { receiptReader.read(scanned.rows) }
        this.facts = facts
        val text = scanned.rows.joinToString("\n") { it.text }
        fillInReceipt(facts.transaction)
        receipt = reading.copy(isRead = true, text = text, others = if (facts.isSure) emptyList() else ArrayList(facts.others.map { it.toPlainString() }), problem = ReceiptProblem.NO_AMOUNT.takeIf { facts.transaction.amount.isEmpty() })
        if (assistant?.isOnPhone == true) askAboutReceipt(assistant, currency, today, byItself = true)
    }

    /** Lets the AI read the text of the receipt. */
    suspend fun askAboutReceipt(assistant: LineAssistant, currency: String?, today: LocalDate, byItself: Boolean = false) {
        val asked = receipt?.takeIf { it.text.isNotEmpty() } ?: return
        // Gone if Android closed the app, but reading it again is done in a moment.
        val facts = facts ?: withContext(Dispatchers.Default) { receiptReader.read(asked.text.lines().map { ReceiptRow(it) }) }
        asking = true
        problem = null
        nothingFound = false
        try {
            val answer = assistant.readReceipt(asked.text, currency)
            // The user took another one in the meantime.
            if (receipt?.attachment != asked.attachment) return
            when (answer) {
                // Nobody asked for it, and the rules have filled in what they could.
                is Described.Failed -> if (!byItself) problem = answer.reason
                is Described.Done -> {
                    val better = answer.transactions.firstOrNull()?.let { ReceiptWords.together(facts, it, asked.text, asked = !byItself, today) }
                    if (better != null) {
                        fillInReceipt(better, byHandStays = byItself)
                        receipt = asked.copy(problem = null)
                        readBy = assistant
                    } else if (!byItself) {
                        if (answer.transactions.isEmpty()) nothingFound = true else problem = AiFailure.UNSURE
                    }
                }
            }
        } finally {
            asking = false
        }
    }

    /** What the user changed in the meantime stays, unless they asked for a new reading. */
    private fun fillInReceipt(spoken: SpokenTransaction, byHandStays: Boolean = true) {
        val new = toDraft(spoken)
        val before = written.firstOrNull() ?: empty
        draft = if (byHandStays) draft.completedFrom(before, new) else draft.following(before, new)
        written = listOf(new)
    }

    /** After one was saved. False if it was the last one. */
    fun next(): Boolean {
        val next = written.drop(1)
        if (next.isEmpty()) return false
        line = ""
        asking = false
        written = next
        draft = next.first()
        return true
    }

    companion object {
        /** Also written as a word. */
        fun hasNumber(line: String) = NumberWords.toDigits(line).any { it.isDigit() }
    }
}

/** Otherwise nobody could tell what the AI adds to the rules, or that it may be wrong. */
@Composable
internal fun Entry.reader(): String? = readBy?.let { stringResource(if (it.isOnPhone) R.string.line_by_nano else R.string.line_by_ai) }

/** Why there is nothing to save yet, below the line. */
@Composable
internal fun Entry.trouble(): String? = problem?.text() ?: when {
    nothingFound -> stringResource(R.string.line_nothing)
    noAmountHeard -> stringResource(R.string.heard_nothing)
    else -> null
}

/** [start] is only for the first time. With a fixed [direction], every payment has it, whatever the words say. */
@Composable
internal fun rememberEntry(book: Book, money: Money, today: LocalDate, direction: Direction? = null, start: () -> Filled): Entry {
    val entry = rememberSaveable(saver = Saver<Entry, Filled>({ it.filled }, ::Entry)) { Entry(start()) }
    entry.reader = remember(book.sourceNames, book.currencies, today) { LineReader.of(book, today) }
    entry.receiptReader = remember(book.sourceNames, book.currencies, today) { ReceiptReader.of(book, today) }
    entry.toDraft = { spoken ->
        // What a receipt says about the payment can be the bank of the shop. If the user doesn't have it, the usual source is likelier.
        val fitting = if (entry.receipt != null && bestMatch(spoken.sourceGuesses, book.sourceNames) == null) spoken.copy(sourceGuesses = emptyList()) else spoken
        TransactionDraft.of(fitting, book, money, today, entry.empty).let { if (direction == null) it else it.withDirection(direction) }
    }
    // Ready before the first letter.
    LaunchedEffect(book) { withContext(Dispatchers.Default) { book.pastNotes } }
    return entry
}
