package dev.djabari.growingexpensetracker.data

import calculation.Direction
import calculation.Transaction
import java.text.Normalizer

/**
 * Which category went with which notes before. It is worked out once for a [Book], because it is asked with every letter
 * the user types, and there can be years of transactions.
 */
internal class PastNotes(transactions: List<Transaction>, details: Map<Long, Details>) {
    private val byNotes = mutableMapOf<Pair<Direction, String>, Newest>()
    private val byWord = mutableMapOf<Pair<Direction, String>, Newest>()

    private class Newest(val transaction: Long, val category: Long)

    init {
        // A later one takes the place of an earlier one.
        transactions.filter { it.categoryId != null }.sortedBy { it.id }.forEach {
            val notes = details[it.id]?.notes?.simplified().orEmpty()
            val newest = Newest(it.id, it.categoryId!!)
            if (notes.isNotEmpty()) byNotes[it.direction to notes] = newest
            notes.meaningfulWords().forEach { word -> byWord[it.direction to word] = newest }
        }
    }

    fun sameAs(notes: String, direction: Direction): Long? = byNotes[direction to notes.simplified()]?.category

    /** The newest one that shares a word that says something. */
    fun similarTo(notes: String, direction: Direction): Long? =
        notes.simplified().meaningfulWords().mapNotNull { byWord[direction to it] }.maxByOrNull { it.transaction }?.category
}

private fun String.meaningfulWords(): Set<String> = split(' ').filter { it.length > 3 && it !in MEANINGLESS && !it.first().isDigit() }.toSet()

/** In too many names to say anything. Other short words stay, because many banks are called BCA or DBS. */
internal val MEANINGLESS = setOf("a", "an", "and", "at", "dan", "di", "for", "from", "in", "my", "of", "on", "or", "out", "the", "to", "untuk", "with", "dengan", "sama")

/** Lowercase words without accents and punctuation. */
internal fun String.simplified(): String = Normalizer.normalize(this, Normalizer.Form.NFD).lowercase()
    .filter { it.isLetterOrDigit() || it.isWhitespace() || it in "-/&" }.split(SEPARATORS).filter { it.isNotEmpty() }.joinToString(" ")

private val SEPARATORS = Regex("[\\s\\-/&]+")
