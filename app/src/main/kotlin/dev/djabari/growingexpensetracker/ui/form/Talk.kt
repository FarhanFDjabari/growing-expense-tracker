package dev.djabari.growingexpensetracker.ui.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import calculation.Direction
import calculation.Kind
import calculation.Refusal
import dev.djabari.growingexpensetracker.ai.AiFailure
import dev.djabari.growingexpensetracker.ai.Described
import dev.djabari.growingexpensetracker.ai.LineAssistant
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.entry.Correction
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.ui.Money
import java.io.Serializable
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The quick entry as a short talk: the user writes or says something, the app shows what it understood, and they add it or
 * say what is wrong. Unlike in [Entry], nothing is read before it is sent.
 */
@Stable
internal class Talk(private val empty: TransactionDraft, kept: Kept = Kept()) {
    data class Kept(val line: String = "", val said: String = "", val cards: List<TransactionDraft> = emptyList(), val read: List<TransactionDraft> = emptyList(), val current: Int = 0, val revises: Boolean = false) : Serializable

    /** What is in the box now. */
    var line by mutableStateOf(kept.line)
        private set
    /** What the cards are about. */
    var said by mutableStateOf(kept.said)
        private set
    var cards by mutableStateOf(kept.cards)
        private set
    /** The card that a correction is about. */
    var current by mutableIntStateOf(kept.current)
    /** The box has the whole text again, and what is sent takes the place of everything. */
    var revises by mutableStateOf(kept.revises)
        private set
    var asking by mutableStateOf(false)
        private set
    var readBy by mutableStateOf<LineAssistant?>(null)
        private set
    var problem by mutableStateOf<AiFailure?>(null)
        private set
    var noAmount by mutableStateOf(false)
        private set
    /** Why the first card couldn't be saved. */
    var refused by mutableStateOf<Refusal?>(null)
        private set
    /** As the words were read, to tell them from what the user changed on a card. */
    private var read = kept.read
    /** Which answer is still wanted. */
    private var round = 0

    val kept get() = Kept(line, said, ArrayList(cards), ArrayList(read), current, revises)

    internal lateinit var reader: LineReader
    internal lateinit var toDraft: (SpokenTransaction, TransactionDraft) -> TransactionDraft

    fun write(new: String) {
        line = new
        noAmount = false
    }

    /** What was said goes behind what is in the box. */
    fun hear(words: String) = write(if (line.isBlank()) words else "${line.trimEnd()} $words")

    /** Takes what is in the box, as something new or as a correction of the card. */
    suspend fun send(assistant: LineAssistant?, currency: String?) {
        val text = line.trim()
        if (text.isEmpty() || asking) return
        val onPhone = assistant?.takeIf { it.isOnPhone }
        if (cards.isEmpty() || revises) return understand(text, onPhone, currency, fresh = true)
        val right = Correction.of(text)
        val spoken = reader.read(right).singleOrNull()
        when {
            Correction.needsTheRest(right) -> understand("$said $right", onPhone, currency, fresh = false)
            spoken != null && (spoken.saysSomething() || Correction.contradicts(text)) -> {
                change(cards[current].corrected(spoken))
                line = ""
                problem = null
            }
            else -> understand("$said $right", onPhone, currency, fresh = false)
        }
    }

    /** Lets an AI read what was said, also one that isn't on the phone, because the user asked for it. */
    suspend fun ask(assistant: LineAssistant, currency: String?) = understand(said, assistant, currency, fresh = false, byItself = false)

    private suspend fun understand(text: String, assistant: LineAssistant?, currency: String?, fresh: Boolean, byItself: Boolean = true) {
        val spoken = reader.read(text)
        val number = ++round
        problem = null
        refused = null
        noAmount = false
        var by: LineAssistant? = null
        var result = spoken
        // Without a number there is nothing to work out, only to make up.
        if (assistant != null && Entry.hasNumber(text)) {
            asking = true
            try {
                val answer = assistant.describe(text, currency, spoken)
                if (number != round) return
                when (answer) {
                    is Described.Done -> if (answer.transactions.isNotEmpty()) {
                        result = answer.transactions
                        by = assistant
                    }
                    is Described.Failed -> if (!byItself || answer.reason == AiFailure.UNSURE) problem = answer.reason
                }
            } finally {
                if (number == round) asking = false
            }
        }
        val drafts = result.map { toDraft(it, empty) }
        if (drafts.none { it.amount.isNotEmpty() }) {
            // It stays in the box, where the user can add what is missing.
            noAmount = true
            return
        }
        // What the user changed on a card stays, unless the words say something else now.
        cards = if (!fresh && drafts.size == cards.size && read.size == cards.size) cards.mapIndexed { i, card -> card.following(read[i], drafts[i]) } else drafts
        read = drafts
        said = text
        current = current.coerceIn(cards.indices).takeIf { !fresh } ?: 0
        readBy = by
        revises = false
        line = ""
    }

    /** Puts the whole text back into the box. */
    fun revise() {
        line = said
        revises = true
    }

    fun change(card: TransactionDraft, at: Int = current) {
        cards = cards.toMutableList().also { it[at] = card }
        refused = null
    }

    fun remove(at: Int) {
        round++
        cards = cards.filterIndexed { i, _ -> i != at }
        read = read.filterIndexed { i, _ -> i != at }
        current = current.coerceAtMost((cards.size - 1).coerceAtLeast(0))
        if (cards.isEmpty()) said = ""
    }

    fun refuse(reason: Refusal) {
        current = 0
        refused = reason
    }

    /** To go on in the form, with the current card first. */
    fun filled(): Filled {
        val first = cards.getOrElse(current) { empty }
        return Filled(empty, if (cards.size == 1) said else "", ArrayList(listOf(first) + cards.filterIndexed { i, _ -> i != current }), first)
    }

    private fun SpokenTransaction.saysSomething() = amount.isNotEmpty() || sourceGuesses.isNotEmpty() || date != null || time != null ||
        direction != Direction.EXPENSE || kind != Kind.DEFAULT

    /** Only what the correction names. */
    private fun TransactionDraft.corrected(spoken: SpokenTransaction): TransactionDraft {
        val new = toDraft(spoken, empty)
        var card = this
        if (spoken.direction != Direction.EXPENSE || spoken.kind != Kind.DEFAULT) {
            card = card.copy(direction = new.direction, kind = new.kind, toSourceId = new.toSourceId, person = new.person, dueDate = new.dueDate)
                .let { if (new.direction == Direction.TRANSFER) it.copy(categoryId = null) else it }
        }
        if (spoken.amount.isNotEmpty()) card = card.copy(amount = new.amount)
        if (spoken.sourceGuesses.isNotEmpty()) card = card.copy(sourceId = new.sourceId)
        if (spoken.date != null) card = card.copy(date = new.date, dueDate = new.dueDate)
        if (spoken.time != null) card = card.copy(time = new.time)
        if (spoken.notes.isNotBlank()) card = card.copy(notes = new.notes, categoryId = new.categoryId ?: card.categoryId)
        return card
    }
}

@Composable
internal fun rememberTalk(book: Book, money: Money, today: LocalDate, start: TransactionDraft): Talk {
    val talk = rememberSaveable(saver = Saver<Talk, Talk.Kept>({ it.kept }, { Talk(start, it) })) { Talk(start) }
    talk.reader = remember(book.sourceNames, book.currencies, today) { LineReader.of(book, today) }
    talk.toDraft = { spoken, empty -> TransactionDraft.of(spoken, book, money, today, empty) }
    // Ready before the first question.
    LaunchedEffect(book) { withContext(Dispatchers.Default) { book.pastNotes } }
    return talk
}
