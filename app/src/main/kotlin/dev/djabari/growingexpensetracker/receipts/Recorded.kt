package dev.djabari.growingexpensetracker.receipts

import calculation.Direction
import calculation.Kind
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.Book
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** A transaction that the receipt probably belongs to. */
data class Recorded(
    val transaction: Transaction,
    /** Whether it has the receipt already, and not only the same amount at the same time. */
    val hasReceipt: Boolean,
)

/** Many payments are recorded before their receipt, such as from a notification. Saved again, they would count twice. */
fun Book.recorded(receipt: Attachment, amount: Long?, currency: String, direction: Direction, date: LocalDate): Recorded? {
    ledger.transactions.find { one -> details[one.id]?.attachments.orEmpty().any { it.hash == receipt.hash } }?.let { return Recorded(it, hasReceipt = true) }
    fun days(one: Transaction) = abs(ChronoUnit.DAYS.between(one.date, date))
    return ledger.transactions.filter {
        it.amount == amount && it.direction == direction && it.paid && it.kind != Kind.CORRECTION && currencyOf(it) == currency &&
            // A bank often books a payment on the next day.
            days(it) <= 1 && details[it.id]?.attachments.orEmpty().size < Attachment.MOST
    }.minWithOrNull(compareBy<Transaction> { days(it) }.thenByDescending { it.id })?.let { Recorded(it, hasReceipt = false) }
}
