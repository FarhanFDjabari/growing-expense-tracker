package dev.djabari.growingexpensetracker.assistant

import android.content.SharedPreferences
import androidx.core.content.edit
import calculation.Direction
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.FoundPaymentRow
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.form.Built
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.of
import dev.djabari.growingexpensetracker.ui.form.onlyMatch
import dev.djabari.growingexpensetracker.ui.form.saveDraft
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Android's list of what this app offers to assistants. An interface, because it only exists from Android 16 on. */
interface FunctionList {
    val isAvailable: Boolean
    suspend fun offer(on: Boolean)
}

/** Tells the user what was recorded without the app being open, with a button to take it back. */
interface AssistantNotifier {
    /** What the assistant is called in the app. */
    val name: String
    fun show(added: Transaction, book: Book)
    fun hide(id: Long)
}

/** What an assistant said about a payment. Everything but the amount is only there if the user said it. */
data class AssistantEntry(
    /** A text, so it stays exact, and because a number without decimals isn't taken for one that can have them. */
    val amount: String, val direction: Direction, val notes: String? = null, val category: String? = null, val account: String? = null,
    val currency: String? = null, val date: LocalDate? = null,
)

/** What an assistant gets to know. The words are for the assistant, so they are in English like its instructions. */
sealed interface Reply {
    val message: String

    data class Done(override val message: String) : Reply
    /** Nothing was changed. The [message] says how to do better. */
    data class Refused(val why: Why, override val message: String) : Reply

    enum class Why { OFF, NOT_READY, INVALID, NOT_FOUND }
}

/**
 * What an assistant such as Gemini can do in this app. It is off until the user turns it on, goes through the same rules as
 * the app itself, and never tells an assistant anything about the user's money: only what it was told, and whether it worked.
 */
class Assistant(
    private val stored: SharedPreferences, private val store: LedgerStore, private val payments: PaymentInbox, private val functions: FunctionList, private val notifier: AssistantNotifier,
    private val scope: CoroutineScope, private val now: () -> LocalDateTime = LocalDateTime::now,
) {
    private val oneAtATime = Mutex()
    private var offering: Job? = null
    private val on = MutableStateFlow(stored.getBoolean(ON, false))
    val isOn: StateFlow<Boolean> = on.asStateFlow()

    /** Not on this phone, or not with this version of Android. */
    val isAvailable: Boolean get() = functions.isAvailable

    fun turn(on: Boolean) {
        stored.edit { putBoolean(ON, on) }
        this.on.value = on
        offer(on)
    }

    /** Android may have forgotten it, such as after an update. */
    fun start() {
        if (isAvailable && isOn.value) offer(true)
    }

    /** It can take minutes. An older one that is still trying must not have the last word. */
    private fun offer(on: Boolean) {
        val before = offering
        offering = scope.launch {
            before?.cancelAndJoin()
            functions.offer(on)
        }
    }

    suspend fun add(entry: AssistantEntry): Reply = oneAtATime.withLock {
        if (!isOn.value) return OFF
        store.load()
        val book = store.book.value?.takeIf { it.settings != null } ?: return Reply.Refused(Reply.Why.NOT_READY, "The app isn't set up yet. The user has to open it first.")
        if (book.sourceNames.isEmpty()) return Reply.Refused(Reply.Why.NOT_READY, "There is no account to record it in. The user has to add one in the app first.")
        val money = Money.of(book)
        // 45.000 is 45 thousand in Indonesia, and 45 elsewhere.
        val amount = entry.amount.trim().takeIf { AMOUNT.matches(it) && it.substringAfter('.', "").length <= money.decimals }?.toBigDecimal()?.takeIf { it.signum() > 0 }
            ?: return Reply.Refused(Reply.Why.INVALID, "The amount has to be above zero and written like 45000 or 12.5, without separators for thousands. Nothing was recorded.")
        val today = now().toLocalDate()
        val currency = entry.currency?.trim()?.uppercase()?.ifEmpty { null }
        val account = entry.account?.trim()?.ifEmpty { null }
        val category = entry.category?.trim()?.ifEmpty { null }
        val notes = entry.notes?.trim().orEmpty().take(MAX_NOTES)
        if (currency != null && book.ledger.sources.none { book.currencyOf(it.id) == currency }) {
            return Reply.Refused(Reply.Why.NOT_FOUND, "The user has no account in $currency. Nothing was recorded.")
        }
        val spoken = SpokenTransaction(
            amount.toPlainString(), entry.direction, categoryGuesses = listOfNotNull(category), sourceGuesses = listOfNotNull(account),
            notes = notes, date = entry.date?.toString(), currency = currency,
        )
        val guessed = TransactionDraft.of(spoken, book, money, today)
        if (money.parse(guessed.amount)?.takeIf { it > 0 } == null) return Reply.Refused(Reply.Why.INVALID, "The amount is too large or too small for this app.")
        val inCurrency = book.sourceNames.filterKeys { currency == null || book.currencyOf(it) == currency }
        val draft = guessed.copy(
            sourceId = if (account == null) guessed.sourceId else onlyMatch(account, inCurrency),
            // A category the user named counts more than what they did before.
            categoryId = if (category == null) guessed.categoryId else onlyMatch(category, book.categoryNames),
        )
        if (draft.sourceId == null || (category != null && draft.categoryId == null)) return ask(entry, spoken, account, category, currency)
        val built = draft.build(book, money) as? Built.Ready ?: return Reply.Refused(Reply.Why.INVALID, "The app can't record this. Nothing was changed.")
        val saved = store.saveDraft(built.item, today) as? SaveResult.Saved ?: return Reply.Refused(Reply.Why.INVALID, "The app can't record this. Nothing was changed.")
        remember(saved.id)
        val after = store.book.value!!
        val transaction = after.ledger.transactions.first { it.id == saved.id }
        notifier.show(transaction, after)
        Reply.Done(
            listOfNotNull(
                "Recorded: ${entry.direction.name.lowercase()} of ${spoken.amount} ${after.currencyOf(transaction)}${if (notes.isEmpty()) "" else ", \"$notes\""}, on ${transaction.date}.",
                "No account was named, so it is in the one used last.".takeIf { account == null },
            ).joinToString(" "),
        )
    }

    /** Nothing is guessed. The user finds it in the app, like a payment from a notification. */
    private suspend fun ask(entry: AssistantEntry, spoken: SpokenTransaction, account: String?, category: String?, currency: String?): Reply {
        val moment = now().atZone(ZoneId.systemDefault())
        val said = listOfNotNull(spoken.amount, currency, spoken.notes.ifEmpty { null }, category, account).joinToString(", ")
        val id = payments.ask(
            FoundPaymentRow(
                0, PaymentInbox.ASSISTANT, notifier.name, said, spoken.amount, entry.direction == Direction.INCOME, spoken.notes.ifEmpty { null },
                entry.date ?: moment.toLocalDate(), moment.toInstant().toEpochMilli(), currency.orEmpty(), account.orEmpty().take(MAX_NAME), category.orEmpty().take(MAX_NAME),
            ),
        )
        stored.edit { remove(LAST).remove(CONTENT).putLong(ASKED, id).putLong(AT, seconds()) }
        return Reply.Done("Not recorded yet, because the account or the category isn't clear. The payment waits in the app, where the user can check and save it.")
    }

    /** Only the last one, only for an hour, and only if it wasn't changed since. So an old "undo that" can't delete something else. */
    suspend fun undo(): Reply = oneAtATime.withLock {
        if (!isOn.value) return OFF
        store.load()
        val id = stored.getLong(LAST, 0)
        val isRecent = stored.getLong(AT, 0) > seconds() - HOUR
        val asked = stored.getLong(ASKED, 0)
        if (asked != 0L && isRecent && payments.takeBack(asked)) {
            stored.edit { remove(ASKED).remove(AT) }
            return Reply.Done("The last payment from the assistant doesn't wait in the app any more.")
        }
        if (id == 0L || !isRecent || stored.getString(CONTENT, null) != contentOf(id)) {
            return Reply.Refused(Reply.Why.NOT_FOUND, "There is nothing to take back. Only the last payment from the assistant can be, within an hour, and if it wasn't changed in the app.")
        }
        takeBack(id)
        Reply.Done("The last payment from the assistant was taken back.")
    }

    /** With the button of the notification of the payment [id]. The user saw which one it is, so it always works. */
    suspend fun undoByUser(id: Long) = oneAtATime.withLock {
        store.load()
        takeBack(id)
    }

    private suspend fun takeBack(id: Long) {
        if (contentOf(id) != null) store.deleteTransaction(id)
        if (stored.getLong(LAST, 0) == id) stored.edit { remove(LAST).remove(AT).remove(CONTENT) }
        notifier.hide(id)
    }

    private fun remember(id: Long) = stored.edit { remove(ASKED).putLong(LAST, id).putLong(AT, seconds()).putString(CONTENT, contentOf(id)) }

    private fun contentOf(id: Long): String? = store.book.value?.let { book -> book.ledger.transactions.find { it.id == id }?.let { "$it ${book.details[id]}" } }
    private fun seconds() = now().toEpochSecond(ZoneOffset.UTC)

    companion object {
        const val STORE = "assistant"
        private const val ON = "on"
        private const val LAST = "last"
        private const val AT = "at"
        private const val ASKED = "asked"
        private const val CONTENT = "content"
        private const val HOUR = 3_600L
        private val AMOUNT = Regex("[0-9]{1,15}(\\.[0-9]+)?")

        /** An assistant could send anything. */
        private const val MAX_NOTES = 300
        private const val MAX_NAME = 60
        private val OFF = Reply.Refused(Reply.Why.OFF, "The user hasn't allowed assistants to use this app.")
    }
}
