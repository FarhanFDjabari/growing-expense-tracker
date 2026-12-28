package dev.djabari.growingexpensetracker.reminders

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BillRemindersTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val stored = context.getSharedPreferences("test_reminders", Context.MODE_PRIVATE)
    private var alarm: LocalDateTime? = null
    private val shown = mutableListOf<List<Long>>()
    private var kept: Set<Long>? = null
    private val notifier = object : BillNotifier {
        override fun show(bills: List<Transaction>, book: Book, today: LocalDate) {
            shown += bills.map { it.id }
        }
        override fun keepOnly(unpaid: Set<Long>) {
            kept = unpaid
        }
    }
    private fun reminders() = BillReminders(stored, { alarm = it }, notifier)

    private fun at(text: String) = LocalDateTime.parse(text)
    private fun bill(id: Long, due: String, paid: Boolean = false) =
        Transaction(id, 4_500_000, Direction.EXPENSE, 1, LocalDate.parse("2027-01-01"), Kind.UPCOMING, dueDate = LocalDate.parse(due), paid = paid)
    private fun book(vararg bills: Transaction, details: Map<Long, Details> = emptyMap()) = Book(
        (Ledger.load(listOf(Source(1, 0)), emptyList(), emptyList(), bills.toList()) as Change.Accepted).ledger, sourceNames = mapOf(1L to "Bank"),
        details = details, settings = Settings("USD", 2),
    )
    private val on = ReminderSettings(on = true, daysBefore = 1, time = LocalTime.of(9, 0))

    @Test
    fun `a bill is announced the day before and on the day`() {
        val book = book(bill(1, "2027-01-10"), bill(2, "2027-01-05", paid = true))
        val reminders = reminders()
        // Nobody asked for reminders yet.
        reminders.follow(book, at("2027-01-01T12:00"))
        assertNull(alarm)
        reminders.change(on, book, at("2027-01-01T12:00"))
        assertEquals(at("2027-01-09T09:00"), alarm)
        reminders.check(book, at("2027-01-09T09:07"))
        assertEquals(listOf(listOf(1L)), shown)
        assertEquals(at("2027-01-10T09:00"), alarm)
        // Opening the app in between changes nothing, and it survives a restart of the app.
        reminders().check(book, at("2027-01-09T20:00"))
        reminders().check(book, at("2027-01-10T09:00"))
        assertEquals(listOf(listOf(1L), listOf(1L)), shown)
        assertNull(alarm)
        assertEquals(on, reminders().settings.value)
        reminders.change(on.copy(on = false), book, at("2027-01-02T12:00"))
        assertNull(alarm)
    }

    @Test
    fun `what was due before they were turned on is no news, and what was missed is told once`() {
        val book = book(bill(1, "2027-01-02"), bill(2, "2027-01-20"), bill(3, "2027-01-20"))
        val reminders = reminders().also { it.change(on, book, at("2027-01-05T12:00")) }
        // The phone was off on both days.
        reminders.check(book, at("2027-01-21T08:00"))
        assertEquals(listOf(listOf(2L, 3L)), shown)
    }

    @Test
    fun `opening the app before a late alarm doesn't lose it`() {
        val book = book(bill(1, "2027-01-10"))
        val reminders = reminders().also { it.change(on, book, at("2027-01-01T12:00")) }
        reminders.follow(book, at("2027-01-09T09:01"))
        // In the past, so Android delivers it at once.
        assertEquals(at("2027-01-09T09:00"), alarm)
        // Paid in the meantime, there is nothing to say, and its notification goes away.
        val paid = book(bill(1, "2027-01-10", paid = true), bill(2, "2027-03-01"))
        reminders.follow(paid, at("2027-01-09T09:02"))
        assertEquals(setOf(2L), kept)
        assertEquals(at("2027-02-28T09:00"), alarm)
    }

    @Test
    fun `a skipped bill is announced no more`() {
        val bill = bill(1, "2027-01-10")
        val reminders = reminders().also { it.change(on, book(bill), at("2027-01-01T12:00")) }
        val skipped = book(bill, bill(2, "2027-02-10"), details = mapOf(1L to Details(skipped = true)))
        reminders.follow(skipped, at("2027-01-09T09:01"))
        assertEquals(setOf(2L), kept)
        reminders.check(skipped, at("2027-01-10T09:00"))
        assertEquals(emptyList(), shown)
        assertEquals(at("2027-02-09T09:00"), alarm)
    }

    /** The user has just typed them in, so they know. */
    @Test
    fun `what was entered or chosen after its time is no news`() {
        val old = bill(1, "2027-01-20")
        val reminders = reminders().also { it.change(on, book(old), at("2027-01-01T12:00")) }
        val more = book(old, bill(2, "2027-01-10"), bill(3, "2027-01-11"))
        reminders.follow(more, at("2027-01-10T15:00"))
        assertEquals(at("2027-01-11T09:00"), alarm)
        // Three days before the 11th is over as well.
        reminders.change(on.copy(daysBefore = 3), more, at("2027-01-10T15:01"))
        assertEquals(at("2027-01-11T09:00"), alarm)
        reminders.check(more, at("2027-01-10T16:00"))
        assertEquals(emptyList(), shown)
    }

    @Test
    fun `a clock that was wrong doesn't silence them`() {
        val book = book(bill(1, "2027-01-10"))
        val reminders = reminders().also { it.change(on, book, at("2029-01-01T12:00")) }
        reminders.follow(book, at("2027-01-02T12:00"))
        assertEquals(at("2027-01-09T09:00"), alarm)
    }

    /** Whatever Android does with the alarms, every reminder comes exactly once, and none for a paid bill. */
    @Test
    fun `nothing is missed or told twice`() {
        repeat(300) { seed ->
            stored.edit().clear().commit()
            shown.clear()
            alarm = null
            val random = Random(seed)
            val settings = on.copy(daysBefore = ReminderSettings.DAYS_BEFORE.random(random), time = ReminderSettings.TIMES.random(random))
            var bills = List(random.nextInt(1, 6)) { bill(it + 1L, "${LocalDate.parse("2027-01-01").plusDays(random.nextLong(0, 30))}") }
            var now = at("2027-01-01T00:00")
            val end = at("2027-02-10T00:00")
            var reminders = reminders().also { it.change(settings, book(*bills.toTypedArray()), now) }
            val expected = bills.flatMap { bill -> setOf(bill.dueDate!!, bill.dueDate!!.minusDays(settings.daysBefore.toLong())).map { it.atTime(settings.time) }.filter { it > now }.map { bill.id to it } }.toMutableList()
            val told = mutableListOf<Pair<Long, LocalDateTime>>()
            while (now < end) {
                val book = book(*bills.toTypedArray())
                val next = now.plusMinutes(random.nextLong(1, 60 * 30))
                val rings = alarm?.plusMinutes(random.nextLong(0, 50))
                now = if (rings != null && rings <= next) maxOf(rings, now) else next
                if (rings != null && rings <= next) {
                    val before = shown.size
                    reminders.check(book, now)
                    shown.drop(before).flatten().forEach { told += it to now }
                } else when (random.nextInt(4)) {
                    0 -> reminders = reminders().also { it.follow(book, now) }
                    1 -> bills.filter { !it.paid }.randomOrNull(random)?.let { paid ->
                        bills = bills.map { if (it.id == paid.id) it.copy(paid = true) else it }
                        expected.removeAll { (id, at) -> id == paid.id && at > now }
                        // One that was due but not delivered yet has become pointless.
                        expected.removeAll { (id, at) -> id == paid.id && told.none { it.first == id && it.second >= at } }
                        reminders.follow(book(*bills.toTypedArray()), now)
                    }
                    else -> reminders.follow(book, now)
                }
            }
            assertEquals(expected.map { it.first }.sorted(), told.map { it.first }.sorted(), "seed $seed")
            assertEquals(emptyList(), told.filter { (id, at) -> expected.none { it.first == id && at >= it.second && at < it.second.plusHours(1) } }, "seed $seed")
        }
    }

    @Test
    fun `with the lock on, a notification says only that there is a bill`() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        PhoneNotifier(context) { true }.show(book(bill(1, "2027-01-11"), details = mapOf(1L to Details("Internet"))).ledger.transactions, book(bill(1, "2027-01-11")), LocalDate.parse("2027-01-10"))
        val told = context.getSystemService(NotificationManager::class.java).activeNotifications.single().notification
        assertEquals("A bill is due", told.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertNull(told.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertNull(told.actions)
    }

    @Test
    fun `the notification says which bill, and nothing of it on a locked screen`() {
        val phone = PhoneNotifier(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val book = book(bill(1, "2027-01-11"), bill(2, "2027-01-10"), bill(3, "2027-01-17"), details = mapOf(1L to Details("Internet")))
        val bills = book.ledger.transactions
        val today = LocalDate.parse("2027-01-10")
        phone.show(bills, book, today)
        assertEquals(0, manager.activeNotifications.size)

        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        phone.show(bills, book, today)
        fun texts() = manager.activeNotifications.filter { it.tag != null }.sortedBy { it.tag }.map { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }
        assertEquals(listOf("Internet is due tomorrow", "A bill is due today", "A bill is due in 7 days"), texts())
        val one = manager.activeNotifications.first { it.tag == "1" }.notification
        assertEquals("$45,000.00 from Bank", one.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("Mark paid", one.actions.single().title.toString())
        assertEquals(Notification.VISIBILITY_PRIVATE, one.visibility)
        assertNull(one.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(4, manager.activeNotifications.size)

        phone.keepOnly(setOf(2))
        assertEquals(listOf("A bill is due today"), texts())
        // With the last bill, the summary goes as well.
        phone.keepOnly(emptySet())
        assertEquals(0, manager.activeNotifications.size)
    }
}
