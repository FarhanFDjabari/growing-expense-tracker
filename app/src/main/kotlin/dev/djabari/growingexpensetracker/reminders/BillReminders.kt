package dev.djabari.growingexpensetracker.reminders

import android.content.SharedPreferences
import androidx.core.content.edit
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** On the day a bill is due, and [daysBefore] that as well, if it isn't 0. */
data class ReminderSettings(val on: Boolean = false, val daysBefore: Int = 1, val time: LocalTime = LocalTime.of(9, 0)) {
    companion object {
        val DAYS_BEFORE = listOf(0, 1, 3, 7)
        val TIMES = listOf(8, 9, 12, 18, 20).map { LocalTime.of(it, 0) }
    }
}

/** Wakes the app up once, at about the given time. */
fun interface Alarm {
    /** Replaces the one before. Null means none. */
    fun set(at: LocalDateTime?)
}

/** What the user sees. An interface, because a test has no notifications. */
interface BillNotifier {
    fun show(bills: List<Transaction>, book: Book, today: LocalDate)

    /** Takes away what is about a bill that isn't in [unpaid] any more. */
    fun keepOnly(unpaid: Set<Long>)
}

/**
 * Reminds of unpaid bills, all on the phone. There is only ever one alarm, for the next moment that anything is due. After
 * every change and every reminder it is set again, so nothing has to be kept in step with the bills.
 */
class BillReminders(private val stored: SharedPreferences, private val alarm: Alarm, private val notifier: BillNotifier) {
    private val current = MutableStateFlow(read())
    val settings: StateFlow<ReminderSettings> = current.asStateFlow()

    /** Everything up to here is settled. What was due before the reminders were turned on is no news. */
    private var checked by StoredTime(CHECKED)

    /** What the alarm is set to. If that has passed, Android has yet to deliver it, or lost it. */
    private var next by StoredTime(NEXT)

    @Synchronized
    fun change(new: ReminderSettings, book: Book?, now: LocalDateTime) {
        if (new.on && !current.value.on) {
            checked = now
            next = null
        }
        stored.edit {
            putBoolean(ON, new.on)
            putInt(DAYS, new.daysBefore)
            putInt(TIME, new.time.toSecondOfDay())
        }
        current.value = new
        follow(book ?: Book(), now)
    }

    /** After the bills changed: takes away reminders of paid ones, and sets the alarm for the next one. */
    @Synchronized
    fun follow(book: Book, now: LocalDateTime) {
        notifier.keepOnly(book.ledger.transactions.filter { !it.paid }.map { it.id }.toSet())
        if (!current.value.on) return alarm.set(null)
        // Nothing was missed until now, so a bill that is entered after its time isn't news. But an alarm that has passed is
        // set again, and then comes at once.
        val missed = next?.let { it <= now } == true
        val from = if (missed) since(now) else maxOf(since(now), now)
        checked = from
        next = moments(book).map { it.second }.filter { it > from }.minOrNull()
        alarm.set(next)
    }

    /** At the alarm, and whenever one may have been missed, such as while the phone was off. */
    @Synchronized
    fun check(book: Book, now: LocalDateTime) {
        if (current.value.on) {
            val since = since(now)
            // Several reminders of the same bill that were missed are one.
            val due = moments(book).filter { (_, at) -> at > since && at <= now }.map { it.first }.distinct().sortedBy { it.dueDate }
            checked = maxOf(since, now)
            next = null
            if (due.isNotEmpty()) notifier.show(due, book, now.toLocalDate())
        }
        follow(book, now)
    }

    /**
     * After a journey to another time zone it can be a few hours ahead, and nothing is reminded of twice. Further ahead, the
     * clock was wrong, and waiting for it would silence the reminders.
     */
    private fun since(now: LocalDateTime): LocalDateTime = checked?.takeIf { it < now.plusDays(1) } ?: now

    private fun moments(book: Book): List<Pair<Transaction, LocalDateTime>> = book.ledger.transactions.filter { !it.paid }.flatMap { bill ->
        val due = bill.dueDate!!
        setOf(due.minusDays(current.value.daysBefore.toLong()), due).map { bill to it.atTime(current.value.time) }
    }

    private fun read() = ReminderSettings().let { usual ->
        ReminderSettings(stored.getBoolean(ON, usual.on), stored.getInt(DAYS, usual.daysBefore), LocalTime.ofSecondOfDay(stored.getInt(TIME, usual.time.toSecondOfDay()).toLong()))
    }

    /** Whole seconds, without a time zone: a reminder at 9:00 stays at 9:00 on a journey. */
    private inner class StoredTime(private val key: String) : ReadWriteProperty<Any?, LocalDateTime?> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) =
            stored.getLong(key, -1).takeIf { it >= 0 }?.let { LocalDateTime.ofEpochSecond(it, 0, ZoneOffset.UTC) }

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: LocalDateTime?) =
            stored.edit { putLong(key, value?.toEpochSecond(ZoneOffset.UTC) ?: -1) }
    }

    companion object {
        const val STORE = "reminders"
        private const val ON = "on"
        private const val DAYS = "days_before"
        private const val TIME = "time"
        private const val CHECKED = "checked"
        private const val NEXT = "next"
    }
}
