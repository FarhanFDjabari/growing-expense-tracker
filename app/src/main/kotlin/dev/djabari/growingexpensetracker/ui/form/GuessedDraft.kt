package dev.djabari.growingexpensetracker.ui.form

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.FoundPaymentRow
import dev.djabari.growingexpensetracker.data.MEANINGLESS
import dev.djabari.growingexpensetracker.data.simplified
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.ui.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Turns [spoken] into a form the user can check, using the items on this phone. The rest stays as in [start]. */
fun TransactionDraft.Companion.of(
    spoken: SpokenTransaction, book: Book, money: Money, today: LocalDate, start: TransactionDraft = startingWith(book, today),
): TransactionDraft {
    val date = spoken.dateOrNull() ?: start.date
    // Money in another currency can only come from a source that has it.
    val inCurrency = book.sourceNames.filterKeys { spoken.currency == null || book.currencyOf(it) == spoken.currency }
    val source = bestMatch(spoken.sourceGuesses, inCurrency)
    val target = bestMatch(spoken.toSourceGuesses, book.sourceNames).takeIf { it != source }
    return start.copy(
        // A bill is entered today and has to be paid on that day.
        date = if (spoken.kind == Kind.UPCOMING || spoken.kind == Kind.SUBSCRIPTION) today else date,
        dueDate = date,
        amount = spoken.amountOrNull()?.typedIn(money).orEmpty(),
        // Only what the user said decides. A guess that fits nothing must not look like an answer.
        sourceId = source ?: (start.sourceId?.takeIf { it in inCurrency } ?: inCurrency.keys.singleOrNull().takeIf { spoken.currency != null }).takeIf { spoken.sourceGuesses.isEmpty() && (it == null || it != target) },
        toSourceId = target,
        person = spoken.person.orEmpty(),
        notes = spoken.notes.trim(),
        time = spoken.timeOrNull() ?: start.time,
    ).withDirection(spoken.direction).withKind(spoken.kind, book)
        .let { it.copy(categoryId = categoryFor(spoken, book) ?: it.categoryId) }
}

/** The way the user would type it. Empty if it is more than the app can count. */
internal fun BigDecimal.typedIn(money: Money): String = setScale(money.decimals, RoundingMode.HALF_UP).movePointRight(money.decimals).toBigInteger()
    .takeIf { it.bitLength() < Long.SIZE_BITS }?.let { money.toInput(it.toLong()) }.orEmpty()

/**
 * Takes over what changed from [before] to [after], while the user writes on. What they chose themselves in the form stays,
 * unless the new words say something else about it.
 */
fun TransactionDraft.following(before: TransactionDraft, after: TransactionDraft): TransactionDraft {
    fun <T> pick(of: (TransactionDraft) -> T): T = if (of(before) != of(after)) of(after) else of(this)
    return copy(
        date = pick { it.date }, amount = pick { it.amount }, direction = pick { it.direction }, kind = pick { it.kind },
        categoryId = pick { it.categoryId }, sourceId = pick { it.sourceId }, toSourceId = pick { it.toSourceId },
        dueDate = pick { it.dueDate }, person = pick { it.person }, notes = pick { it.notes }, time = pick { it.time },
    )
}

/** Takes over what changed from [before] to [after], but only where the user hasn't chosen something else since. */
fun TransactionDraft.completedFrom(before: TransactionDraft, after: TransactionDraft): TransactionDraft {
    fun <T> pick(of: (TransactionDraft) -> T): T = if (of(this) == of(before)) of(after) else of(this)
    val direction = pick { it.direction }
    return copy(
        date = pick { it.date }, amount = pick { it.amount }, direction = direction, kind = pick { it.kind },
        // A category fits one direction.
        categoryId = if (direction == after.direction) pick { it.categoryId } else categoryId, sourceId = pick { it.sourceId },
        dueDate = pick { it.dueDate }, notes = pick { it.notes }, time = pick { it.time },
    )
}

/** Turns a payment from a notification into a form the user can check. [source] is the one used last for that app. */
fun TransactionDraft.Companion.of(payment: FoundPaymentRow, source: Long?, book: Book, money: Money, today: LocalDate): TransactionDraft {
    val direction = if (payment.income) Direction.INCOME else Direction.EXPENSE
    // The user said it themselves, so there is nothing to guess from the name of an app.
    if (payment.app == PaymentInbox.ASSISTANT) return of(
        SpokenTransaction(
            payment.amount, direction, categoryGuesses = listOf(payment.category).filter { it.isNotEmpty() }, sourceGuesses = listOf(payment.account).filter { it.isNotEmpty() },
            notes = payment.name.orEmpty(), date = payment.date.toString(), currency = payment.currency.ifEmpty { null },
        ),
        book, money, today,
    ).let { it.copy(categoryId = if (payment.category.isEmpty()) it.categoryId else bestMatch(listOf(payment.category), book.categoryNames)) }
    // An app such as GoPay is often a source of the same name.
    // But only one that can have been paid from in this currency.
    val fitting = book.sourceNames.filterKeys { payment.currency.isEmpty() || book.currencyOf(it) == payment.currency }
    val known = source?.takeIf { it in fitting } ?: bestMatch(listOf(payment.appName), fitting) ?: fitting.keys.firstOrNull().takeIf { book.usualSource()?.let { it !in fitting } == true }
    val draft = of(
        SpokenTransaction(payment.amount, direction, notes = payment.name.orEmpty(), date = payment.date.toString(), time = payment.shownAt()), book, money, today,
    )
    return if (known == null) draft else draft.copy(sourceId = known)
}

private fun FoundPaymentRow.shownAt(): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalTime().truncatedTo(ChronoUnit.MINUTES).toString()

/** What the user did before with the same words says more than any guess. */
private fun categoryFor(spoken: SpokenTransaction, book: Book): Long? =
    if (spoken.direction == Direction.TRANSFER) null
    else book.usualCategory(spoken.notes, spoken.direction) ?: bestMatch(spoken.categoryGuesses, book.categoryNames)
        // Without guesses, the notes are only the name of a shop or person, and many of those share a word.
        ?: if (spoken.categoryGuesses.isEmpty()) null else book.categoryOfSimilar(spoken.notes, spoken.direction)

/** The category of the newest transaction with the same notes. */
internal fun Book.usualCategory(notes: String, direction: Direction): Long? = pastNotes.sameAs(notes, direction)

/** The category of the newest transaction whose notes share a word that says something. */
private fun Book.categoryOfSimilar(notes: String, direction: Direction): Long? = pastNotes.similarTo(notes, direction)

/** The one item the user can have meant with [said]: the same name, or else the only one that shares a whole word. */
internal fun onlyMatch(said: String, names: Map<Long, String>): Long? {
    val known = names.mapValues { it.value.simplified() }
    val wanted = said.simplified()
    known.entries.singleOrNull { it.value == wanted }?.let { return it.key }
    val words = wanted.split(' ').toSet() - MEANINGLESS
    return known.entries.singleOrNull { (_, name) -> name.split(' ').any { it in words } }?.key
}

/**
 * The item that fits one of the [guesses], the first guess first. The same name wins over a name that only shares a
 * whole word, so "Cash" is never "Cashback card" if there is a "Cash".
 */
internal fun bestMatch(guesses: List<String>, names: Map<Long, String>): Long? {
    val wanted = guesses.map { it.simplified() }.filter { it.isNotEmpty() }
    val known = names.mapValues { it.value.simplified() }
    wanted.forEach { guess -> known.entries.find { it.value == guess }?.let { return it.key } }
    wanted.forEach { guess ->
        val words = guess.split(' ').toSet() - MEANINGLESS
        known.entries.find { (_, name) -> name.split(' ').any { it in words } }?.let { return it.key }
    }
    return null
}
