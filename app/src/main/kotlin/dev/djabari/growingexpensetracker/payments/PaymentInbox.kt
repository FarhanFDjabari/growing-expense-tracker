package dev.djabari.growingexpensetracker.payments

import android.content.SharedPreferences
import androidx.core.content.edit
import calculation.Direction
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.FoundPaymentRow
import dev.djabari.growingexpensetracker.data.Settings
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Payments found in notifications, waiting for the user. Only notifications of apps the user chose are read, and only
 * those with a payment in them are kept, until the user has saved or dismissed them, but for [KEEP_DAYS] days at most.
 * Nothing is ever sent anywhere.
 */
class PaymentInbox(
    database: AppDatabase,
    private val stored: SharedPreferences,
    /** The ones in use, the main one first. None before one was chosen, and then nothing can be read. */
    private val currencies: suspend () -> List<String>,
) {
    private val dao = database.paymentDao()
    private val oneAtATime = Mutex()
    private val chosen = MutableStateFlow(stored.getStringSet(APPS, null).orEmpty().toSet())
    private val waiting = MutableStateFlow<List<FoundPaymentRow>>(emptyList())

    /** For a few minutes and only in memory, so an updated notification isn't found again. */
    private val settled = mutableListOf<FoundPaymentRow>()

    /** Package names of the apps to read. Empty means the feature is off. */
    val apps: StateFlow<Set<String>> = chosen.asStateFlow()
    val found: StateFlow<List<FoundPaymentRow>> = waiting.asStateFlow()

    suspend fun load() = oneAtATime.withLock { waiting.value = dao.all() }

    /** [now] is in milliseconds. What the app showed before it was chosen is never read. */
    fun choose(app: String, read: Boolean, now: Long = System.currentTimeMillis()) {
        chosen.value = if (read) chosen.value + app else chosen.value - app
        stored.edit {
            putStringSet(APPS, chosen.value)
            if (read) putLong(HANDLED + app, now) else remove(HANDLED + app)
        }
    }

    /** From [now] on, nothing is missed. An app that was chosen before the app remembered this has no time yet. */
    fun connected(now: Long) = stored.edit {
        chosen.value.filter { !stored.contains(HANDLED + it) }.forEach { putLong(HANDLED + it, now) }
    }

    /**
     * Whether a notification that is still there was shown at [time] without being read, because Android had stopped the
     * app. If nothing is known about its app, it counts as read.
     */
    fun isMissed(app: String, time: Long, now: Long): Boolean =
        app in chosen.value && time > maxOf(stored.getLong(HANDLED + app, now), now - KEEP_DAYS * DAY)

    /** A notification was shown or changed. [time] is in milliseconds. */
    suspend fun received(app: String, appName: String, text: String, day: LocalDate, time: Long) {
        if (app !in chosen.value) return
        find(app, appName, text, day, time)
        // Only now, so it is read again if Android stops the app before this.
        oneAtATime.withLock { stored.edit { putLong(HANDLED + app, maxOf(time, stored.getLong(HANDLED + app, 0))) } }
    }

    private suspend fun find(app: String, appName: String, text: String, day: LocalDate, time: Long) {
        // The main currency first, because several share a mark such as $.
        val (currency, payment) = currencies().firstNotNullOfOrNull { code -> PaymentReader.read(text, Currencies.marksOf(code))?.let { code to it } } ?: return
        val kept = text.take(MAX_TEXT)
        oneAtATime.withLock {
            // Apps update their notifications, and Android then shows them again.
            settled.removeAll { it.time < time - SAME_WITHIN }
            if (settled.any { it.app == app && it.text == kept } || dao.countSince(app, kept, time - SAME_WITHIN) > 0) return
            dao.insert(
                FoundPaymentRow(
                    0, app, appName, kept, payment.amount.toPlainString(), payment.direction == Direction.INCOME,
                    payment.name, day, time, currency,
                ),
            )
            waiting.value = dao.all()
        }
    }

    /** What the user said to an assistant, but isn't clear enough to be recorded. Returns its ID. */
    suspend fun ask(payment: FoundPaymentRow): Long = oneAtATime.withLock {
        dao.insert(payment.copy(app = ASSISTANT, text = payment.text.take(MAX_TEXT))).also { waiting.value = dao.all() }
    }

    /** Returns whether it was still waiting. */
    suspend fun takeBack(id: Long): Boolean = oneAtATime.withLock {
        val isWaiting = dao.all().any { it.id == id }
        dao.delete(id)
        waiting.value = dao.all()
        isWaiting
    }

    /** Deletes what has waited too long. [now] is in milliseconds. */
    suspend fun deleteOld(now: Long) = oneAtATime.withLock {
        settled.removeAll { it.time < now - SAME_WITHIN }
        if (dao.deleteBefore(now - KEEP_DAYS * DAY) > 0) waiting.value = dao.all()
    }

    /** Saved or dismissed. Its text is deleted, too. */
    suspend fun settle(id: Long) = oneAtATime.withLock {
        settled += waiting.value.filter { it.id == id }
        dao.delete(id)
        waiting.value = dao.all()
    }

    /** The source the user used for the last payment from this app. The app offers it the next time. */
    fun sourceOf(app: String): Long? = stored.getLong(SOURCE + app, 0).takeIf { it != 0L }

    fun rememberSource(app: String, source: Long) = stored.edit { putLong(SOURCE + app, source) }

    companion object {
        const val STORE = "payments"

        /** In place of the package name of an app. */
        const val ASSISTANT = "assistant"

        /** The text of a bank's notification is private, so a forgotten one doesn't stay. */
        const val KEEP_DAYS = 3
        private const val DAY = 24 * 60 * 60 * 1000L
        private const val APPS = "apps"
        private const val SOURCE = "source:"

        /** When the newest notification that was read had been shown, for each app. */
        private const val HANDLED = "handled:"
        private const val SAME_WITHIN = 10 * 60 * 1000L

        /** Enough to recognize the payment. */
        private const val MAX_TEXT = 300
    }
}
