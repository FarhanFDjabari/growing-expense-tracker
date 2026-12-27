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
import calculation.Direction
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.ui.Money
import java.io.Serializable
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

    /** How many come after the one that is shown. */
    val more get() = (written.size - 1).coerceAtLeast(0)
    // A list that Android can keep.
    val filled get() = Filled(empty, line, ArrayList(written), draft)

    internal lateinit var reader: LineReader
    internal lateinit var toDraft: (SpokenTransaction) -> TransactionDraft

    fun write(new: String) {
        line = new
        fillIn(reader.read(new))
    }

    /** Adds what was spoken to what is there. */
    fun hear(words: String) = write(if (line.isBlank()) words else "${line.trimEnd()} $words")

    private fun fillIn(spoken: List<SpokenTransaction>) {
        val new = spoken.map(toDraft)
        draft = draft.following(written.firstOrNull() ?: empty, new.firstOrNull() ?: empty)
        written = new
        problem = null
        nothingFound = false
    }

    /** Lets the AI read the line. */
    suspend fun ask(assistant: LineAssistant, currency: String?) {
        asking = true
        try {
            when (val answer = assistant.describe(line, currency, reader.read(line))) {
                is Described.Failed -> problem = answer.reason
                is Described.Done -> if (answer.transactions.isEmpty()) nothingFound = true else fillIn(answer.transactions)
            }
        } finally {
            asking = false
        }
    }

    /** After one was saved. False if it was the last one. */
    fun next(): Boolean {
        val next = written.drop(1)
        if (next.isEmpty()) return false
        line = ""
        written = next
        draft = next.first()
        return true
    }
}

/** [start] is only for the first time. With a fixed [direction], every payment has it, whatever the words say. */
@Composable
internal fun rememberEntry(book: Book, money: Money, today: LocalDate, direction: Direction? = null, start: () -> Filled): Entry {
    val entry = rememberSaveable(saver = Saver<Entry, Filled>({ it.filled }, ::Entry)) { Entry(start()) }
    entry.reader = remember(book.sourceNames, book.currencies, today) { LineReader.of(book, today) }
    entry.toDraft = { spoken -> TransactionDraft.of(spoken, book, money, today, entry.empty).let { if (direction == null) it else it.withDirection(direction) } }
    // Ready before the first letter.
    LaunchedEffect(book) { withContext(Dispatchers.Default) { book.pastNotes } }
    return entry
}
