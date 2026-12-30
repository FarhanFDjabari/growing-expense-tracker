package dev.djabari.growingexpensetracker.assistant

import android.content.SharedPreferences
import androidx.core.content.edit
import calculation.Direction
import calculation.Transaction
import dev.djabari.growingexpensetracker.Destination
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.SettingChange
import dev.djabari.growingexpensetracker.ai.SettingsDesk
import dev.djabari.growingexpensetracker.ai.Wish
import dev.djabari.growingexpensetracker.ai.follow
import dev.djabari.growingexpensetracker.ai.id
import dev.djabari.growingexpensetracker.ai.undo
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.FoundPaymentRow
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.data.SaveResult
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
import dev.djabari.growingexpensetracker.payments.PaymentInbox
import dev.djabari.growingexpensetracker.spec.CurrencyMode
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.LayoutPart
import dev.djabari.growingexpensetracker.spec.LayoutScreen
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import dev.djabari.growingexpensetracker.spec.Step
import dev.djabari.growingexpensetracker.spec.hiding
import dev.djabari.growingexpensetracker.spec.showing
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
    fun show(change: SettingChange)
    fun hide(setting: AppSetting)
    /** The layout was changed. Its button brings back the one from before the assistant began. */
    fun showLayout()
    fun hideLayout()
}

/** The ready-made layouts, and the words in them. */
interface Layouts {
    fun read(layout: ReadyLayout): InterfaceSpec
    /** What the app itself writes into a layout, in any of its languages, to the one it is shown in. */
    fun words(): Map<String, String>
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

    /** [open] is where the user finds it, or does what only they can do. */
    data class Done(override val message: String, val open: Destination? = null) : Reply
    /** Nothing was changed. The [message] says how to do better. */
    data class Refused(val why: Why, override val message: String) : Reply

    enum class Why { OFF, LOCKED, NOT_READY, INVALID, NOT_FOUND }
}

private fun <T : Enum<T>> List<T>.named(name: String): T? = find { it.id == name.trim().lowercase() }

private fun String?.given(): String? = this?.trim()?.ifEmpty { null }

/** Where the user does what an assistant can't. */
private val AppSetting.place: Destination get() = when (this) {
    AppSetting.REMINDERS -> Destination.REMINDERS
    AppSetting.MAIN_CURRENCY -> Destination.CURRENCIES
    AppSetting.PAYMENTS_FROM_NOTIFICATIONS -> Destination.PAYMENT_NOTIFICATIONS
    else -> Destination.SETTINGS
}

/**
 * What an assistant such as Gemini can do in this app. It is off until the user turns it on, goes through the same rules as
 * the app itself, and never tells an assistant anything about the user's money: only what it was told, and whether it worked.
 */
class Assistant(
    private val stored: SharedPreferences, private val store: LedgerStore, private val payments: PaymentInbox, private val desk: SettingsDesk,
    private val interfaces: InterfaceStore, private val layouts: Layouts, private val functions: FunctionList,
    private val notifier: AssistantNotifier, /** Whether the app waits for the user to unlock it. */ private val isLocked: () -> Boolean, private val scope: CoroutineScope, private val now: () -> LocalDateTime = LocalDateTime::now,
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

    /** Android doesn't know a function yet that came with an update. */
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
        val book = store.book.value?.takeIf { it.settings != null } ?: return NOT_SET_UP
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
        remember { putLong(ASKED, id) }
        return Reply.Done("Not recorded yet, because the account or the category isn't clear. The payment waits in the app, where the user can check and save it.")
    }

    /** The same settings as in the chat, by the same rules. What they are set to isn't told, only what was asked for. */
    suspend fun change(setting: String, value: String): Reply = oneAtATime.withLock {
        if (!isOn.value) return OFF
        if (isLocked()) return LOCKED
        store.load()
        if (store.book.value?.settings == null) return NOT_SET_UP
        val wanted = AppSetting.entries.named(setting) ?: return Reply.Refused(Reply.Why.INVALID, "There is no such setting. Nothing was changed.")
        val new = value.trim().lowercase()
        if (new !in wanted.values) return Reply.Refused(Reply.Why.INVALID, "${wanted.id} can only be ${wanted.values.joinToString()}. Nothing was changed.")
        val change = desk.follow(listOf(Wish(wanted, new))).single()
        // Also if nothing changed, "undo that" must not take back something older.
        if (change.result != SettingChange.Result.REFUSED) forget()
        when (change.result) {
            SettingChange.Result.DONE -> {
                remember { putString(SETTING, change.setting.name).putString(VALUE, change.value).putString(BEFORE, change.before) }
                notifier.show(change)
                Reply.Done("${wanted.id} is $new now.")
            }
            SettingChange.Result.SAME -> Reply.Done("${wanted.id} is $new now.")
            SettingChange.Result.USER -> Reply.Done("Not changed yet. Only the user can do this, in the app.", change.setting.place)
            SettingChange.Result.REFUSED -> Reply.Refused(Reply.Why.INVALID, "The app can't set ${wanted.id} to $new now. Nothing was changed.")
        }
    }

    /** Puts a part of the layout somewhere, whether it is new or there already. The answer says nothing about the rest of the layout. */
    suspend fun showPart(part: String, screen: String?, position: String?, below: String?): Reply {
        val wanted = LayoutPart.entries.named(part) ?: return NO_SUCH_PART
        val on = screen.given()?.let { LayoutScreen.entries.named(it) ?: return NO_SUCH_SCREEN }
        val under = below.given()?.let { LayoutPart.entries.named(it) ?: return NO_SUCH_PART }
        val top = position.given()?.let {
            when (it.lowercase()) {
                "top" -> true
                "bottom" -> false
                else -> return Reply.Refused(Reply.Why.INVALID, "The position can only be top or bottom. Nothing was changed.")
            }
        }
        return changeLayout("${wanted.id} is shown there now.", "It is there already.") { now, _ -> now?.showing(wanted, on, top, under) }
    }

    suspend fun hidePart(part: String, screen: String?): Reply {
        val wanted = LayoutPart.entries.named(part) ?: return NO_SUCH_PART
        val on = screen.given()?.let { LayoutScreen.entries.named(it) ?: return NO_SUCH_SCREEN }
        return changeLayout("${wanted.id} isn't shown there any more. Nothing of the user's data was deleted.", "It isn't on any screen.") { now, _ -> now?.hiding(wanted, on) }
    }

    suspend fun chooseLayout(layout: String): Reply {
        val wanted = ReadyLayout.entries.named(layout) ?: return Reply.Refused(Reply.Why.INVALID, "There is no such layout. Nothing was changed.")
        return changeLayout("The layout is ${wanted.id} now.", "It is the layout already.") { now, book ->
            // Which layout it is has nothing to do with whether there are several currencies.
            val new = layouts.read(wanted).copy(currencies = now?.currencies ?: if (book.currencies.size > 1) CurrencyMode.SEVERAL else CurrencyMode.SINGLE)
            if (new.translated(layouts.words()) == now) Step.Same else Step.Done(new)
        }
    }

    /** [change] gets the layout as the user sees it, or null if there is none yet, and gives null if it needs one. */
    private suspend fun changeLayout(done: String, same: String, change: (InterfaceSpec?, Book) -> Step?): Reply = oneAtATime.withLock {
        if (!isOn.value) return OFF
        if (isLocked()) return LOCKED
        store.load()
        interfaces.load()
        val book = store.book.value?.takeIf { it.settings != null } ?: return NOT_SET_UP
        val before = interfaces.saved.value?.spec
        val step = change(before?.withoutDeletedItems(book), book) ?: return NOT_SET_UP
        if (step is Step.Impossible) return Reply.Refused(
            if (step.why == Step.Why.NOT_THERE) Reply.Why.NOT_FOUND else Reply.Why.INVALID,
            when (step.why) {
                Step.Why.NOT_THERE -> "That part isn't on this screen."
                Step.Why.WHICH_SCREEN -> "It is on more than one screen. Ask the user which one they mean."
                Step.Why.NO_ROOM_FOR_A_TAB -> "It would need a tab of its own, and there is no room for another one."
                Step.Why.NO_SUCH_SCREEN -> "The layout has no such screen."
                Step.Why.DOES_NOT_FIT -> "It doesn't fit there, because the screen shows the same already."
            } + " Nothing was changed.",
        )
        // Also if nothing changed, "undo that" must not take back something older.
        forget()
        if (step !is Step.Done) return Reply.Done(same)
        val after = step.spec.translated(layouts.words())
        // Not as something the chat can undo, or its button would take back this one.
        if (interfaces.save(after, book).isNotEmpty()) return Reply.Refused(Reply.Why.INVALID, "The app can't show it like that. Nothing was changed.")
        if (before != null) {
            val isNext = stored.getString(LAYOUT_NOW, null) == before.toJson() && stored.getLong(LAYOUT_AT, 0) > seconds() - HOUR
            stored.edit {
                if (!isNext) putString(LAYOUT_FIRST, before.toJson())
                putString(LAYOUT_NOW, after.toJson()).putLong(LAYOUT_AT, seconds())
            }
            remember { putString(LAYOUT, before.toJson()) }
            notifier.showLayout()
        }
        Reply.Done(done)
    }

    /** Also while the app is locked, because then it asks the user to unlock it first. */
    fun open(screen: String): Reply {
        if (!isOn.value) return OFF
        val place = Destination.entries.named(screen) ?: return Reply.Refused(Reply.Why.INVALID, "There is no such screen.")
        return Reply.Done("Opens ${place.id}.", place)
    }

    /** Only the last one, only for an hour, and only if it wasn't changed since. So an old "undo that" can't delete something else. */
    suspend fun undo(): Reply = oneAtATime.withLock {
        if (!isOn.value) return OFF
        store.load()
        val id = stored.getLong(LAST, 0)
        val isRecent = stored.getLong(AT, 0) > seconds() - HOUR
        val asked = stored.getLong(ASKED, 0)
        if (asked != 0L && isRecent && payments.takeBack(asked)) {
            forget()
            return Reply.Done("The last payment from the assistant doesn't wait in the app any more.")
        }
        val change = changed()
        if (change != null && isRecent) {
            if (isLocked()) return LOCKED
            if (desk.read(change.setting) == change.value) {
                takeBack(change)
                return Reply.Done("The last change of a setting was taken back.")
            }
        }
        val layout = stored.getString(LAYOUT, null)
        if (layout != null && isRecent) {
            if (isLocked()) return LOCKED
            if (bringBack(layout)) return Reply.Done("The last change of the layout was taken back.")
        }
        if (id == 0L || !isRecent || stored.getString(CONTENT, null) != contentOf(id)) {
            return Reply.Refused(Reply.Why.NOT_FOUND, "There is nothing to take back. Only the last change by the assistant can be, within an hour, and if it wasn't changed in the app.")
        }
        takeBack(id)
        Reply.Done("The last payment from the assistant was taken back.")
    }

    /** With the button of the notification of the payment [id]. The user saw which one it is, so it always works. */
    suspend fun undoByUser(id: Long) = oneAtATime.withLock {
        store.load()
        takeBack(id)
    }

    /** With the button of the notification of this [change]. */
    suspend fun undoByUser(change: SettingChange) = oneAtATime.withLock {
        store.load()
        takeBack(change)
    }

    /** With the button of the notification: everything since the assistant began to change the layout. */
    suspend fun undoLayoutByUser() = oneAtATime.withLock {
        store.load()
        stored.getString(LAYOUT_FIRST, null)?.let { bringBack(it) }
        notifier.hideLayout()
    }

    /** Only if it is still as the assistant left it. */
    private suspend fun bringBack(layout: String): Boolean {
        interfaces.load()
        val book = store.book.value ?: return false
        if (interfaces.saved.value?.spec?.toJson() != stored.getString(LAYOUT_NOW, null)) return false
        // An item in it may have been deleted since.
        val before = InterfaceSpec.parse(layout).withoutDeletedItems(book)
        if (interfaces.save(before, book).isNotEmpty()) return false
        if (stored.contains(LAYOUT)) forget()
        if (layout == stored.getString(LAYOUT_FIRST, null)) {
            stored.edit { remove(LAYOUT_FIRST).remove(LAYOUT_NOW).remove(LAYOUT_AT) }
            notifier.hideLayout()
        } else stored.edit { putString(LAYOUT_NOW, before.toJson()) }
        return true
    }

    private suspend fun takeBack(id: Long) {
        if (contentOf(id) != null) store.deleteTransaction(id)
        if (stored.getLong(LAST, 0) == id) forget()
        notifier.hide(id)
    }

    private suspend fun takeBack(change: SettingChange) {
        desk.undo(listOf(change))
        if (changed()?.setting == change.setting) forget()
        notifier.hide(change.setting)
    }

    /** What the assistant changed last, if that was a setting. */
    private fun changed(): SettingChange? {
        val setting = AppSetting.entries.find { it.name == stored.getString(SETTING, null) } ?: return null
        return SettingChange(setting, stored.getString(VALUE, null) ?: return null, SettingChange.Result.DONE, stored.getString(BEFORE, null))
    }

    private fun remember(id: Long) = remember { putLong(LAST, id).putString(CONTENT, contentOf(id)) }

    /** Only one thing at a time can be taken back. */
    private fun remember(what: SharedPreferences.Editor.() -> Unit) {
        forget()
        stored.edit {
            putLong(AT, seconds())
            what()
        }
    }

    private fun forget() = stored.edit { UNDO.forEach { remove(it) } }

    private fun contentOf(id: Long): String? = store.book.value?.let { book -> book.ledger.transactions.find { it.id == id }?.let { "$it ${book.details[id]}" } }
    private fun seconds() = now().toEpochSecond(ZoneOffset.UTC)

    companion object {
        const val STORE = "assistant"
        private const val ON = "on"
        private const val LAST = "last"
        private const val AT = "at"
        private const val ASKED = "asked"
        private const val CONTENT = "content"
        private const val SETTING = "setting"
        private const val VALUE = "value"
        private const val BEFORE = "before"
        private const val LAYOUT = "layout"
        private val UNDO = listOf(LAST, AT, ASKED, CONTENT, SETTING, VALUE, BEFORE, LAYOUT)

        // What the assistant made of the layout in several steps, for the button of the notification.
        private const val LAYOUT_FIRST = "layout_first"
        private const val LAYOUT_NOW = "layout_now"
        private const val LAYOUT_AT = "layout_at"
        private const val HOUR = 3_600L
        private val AMOUNT = Regex("[0-9]{1,15}(\\.[0-9]+)?")

        /** An assistant could send anything. */
        private const val MAX_NOTES = 300
        private const val MAX_NAME = 60
        private val NO_SUCH_PART = Reply.Refused(Reply.Why.INVALID, "There is no such part. Nothing was changed.")
        private val NO_SUCH_SCREEN = Reply.Refused(Reply.Why.INVALID, "There is no such screen. Nothing was changed.")
        private val NOT_SET_UP = Reply.Refused(Reply.Why.NOT_READY, "The app isn't set up yet. The user has to open it first.")
        private val LOCKED = Reply.Refused(Reply.Why.LOCKED, "The app is locked. The user has to open it and unlock it first. Nothing was changed.")
        private val OFF = Reply.Refused(Reply.Why.OFF, "The user hasn't allowed assistants to use this app.")
    }
}
