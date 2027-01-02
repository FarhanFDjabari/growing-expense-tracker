package dev.djabari.growingexpensetracker.receipts

import calculation.Direction
import dev.djabari.growingexpensetracker.data.simplified
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.entry.Topics
import java.time.LocalDate

/** What an AI gets of a receipt, and what the app takes from its answer. */
internal object ReceiptWords {
    private const val LONGEST = 6000

    /** Numbers of cards, accounts and phones, and email addresses. None of them says what was paid. */
    private val PRIVATE = listOf(
        Regex("\\S+@\\S+"), Regex("(?:[0-9xX*•]{4}[ -]){2,}[0-9xX*•]{2,4}"), Regex("(?<![0-9])(?:\\+[0-9]{2}|0)[ -]?[0-9]{2,3}[ -][0-9]{3,4}[ -]?[0-9]{3,5}"), Regex("[0-9]{9,}"),
    )

    fun toSend(text: String): String = shortened(PRIVATE.fold(text) { left, pattern -> pattern.replace(left, "…") }, LONGEST)

    /** The name is at the top and the total further down, so the middle can go. */
    fun shortened(text: String, most: Int): String = if (text.length <= most) text else text.take(most / 3) + "\n…\n" + text.takeLast(most - most / 3)

    /**
     * What the [rules] found, with what an AI knows better. An amount only counts if it is on the receipt: an AI can make one
     * up. If the user [asked] for it, they saw that the rules were wrong. Otherwise a total that the receipt confirms stays.
     * Null if nothing says what was paid.
     */
    fun together(rules: ReceiptFacts, ai: SpokenTransaction, text: String, asked: Boolean, today: LocalDate): SpokenTransaction? {
        val numbers = ReceiptReader.numbersIn(text)
        val amount = ai.amountOrNull()?.takeIf { it.stripTrailingZeros() in numbers }
        if (asked && amount == null) return null
        val known = rules.transaction
        val printed = text.simplified().split(' ').toSet()
        val isPrinted = ai.notes.simplified().split(' ').filter { it.length > 2 }.let { words -> words.isNotEmpty() && words.count { it in printed } * 2 >= words.size }
        return known.copy(
            amount = if (amount == null || (rules.isSure && !asked)) known.amount else amount.toPlainString(),
            direction = ai.direction.takeIf { it == Direction.INCOME } ?: known.direction,
            notes = if (isPrinted && (asked || !rules.knowsShop)) ai.notes.trim() else known.notes,
            categoryGuesses = ai.categoryGuesses + Topics.guesses(ai.notes) + known.categoryGuesses,
            sourceGuesses = known.sourceGuesses + ai.sourceGuesses,
            date = ai.dateOrNull()?.takeIf { asked && it <= today }?.toString() ?: known.date,
            time = ai.timeOrNull()?.takeIf { asked }?.toString() ?: known.time,
            currency = known.currency ?: ai.currency,
        ).takeIf { it.amount.isNotEmpty() }
    }
}
