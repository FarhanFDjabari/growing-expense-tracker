package dev.djabari.growingexpensetracker.payments

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.Change
import calculation.Direction
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.ui.Money
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.form.of
import java.time.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PaymentInboxTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder<AppDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
    private val day = LocalDate.parse("2026-12-25")
    private var others = emptyList<String>()
    private var settings: Settings? = Settings("IDR", 2)
    private fun inbox() = PaymentInbox(database, context.getSharedPreferences("payments", Context.MODE_PRIVATE)) { listOfNotNull(settings?.currency) + others }
    private val minute = 60_000L
    private val text = "Pembayaran Rp45.000 ke KOPI KENANGAN berhasil"

    @AfterTest
    fun close() = database.close()

    private suspend fun PaymentInbox.get(text: String, time: Long = 0, app: String = "com.gojek.gopay") = received(app, "GoPay", text, day, time)

    @Test
    fun `only chosen apps are read, and only payments are kept`() = runBlocking {
        val inbox = inbox()
        inbox.get(text)
        assertTrue(inbox.found.value.isEmpty())
        inbox.choose("com.gojek.gopay", true)
        inbox.get(text)
        inbox.get("Your driver is here")
        inbox.get(text, app = "com.whatsapp")
        assertEquals(listOf("45000"), inbox.found.value.map { it.amount })

        // After a restart it is still there, and so is the choice.
        val restarted = inbox().apply { load() }
        assertEquals(inbox.found.value, restarted.found.value)
        assertEquals(setOf("com.gojek.gopay"), restarted.apps.value)
        restarted.choose("com.gojek.gopay", false)
        restarted.get("Pembayaran Rp1.000 berhasil")
        assertEquals(1, restarted.found.value.size)
    }

    @Test
    fun `an updated notification is one payment, the same one later is another`() = runBlocking {
        val inbox = inbox().apply { choose("com.gojek.gopay", true) }
        inbox.get(text)
        inbox.get(text, time = minute)
        assertEquals(1, inbox.found.value.size)
        inbox.settle(inbox.found.value.single().id)
        inbox.get(text, time = 2 * minute)
        assertTrue(inbox.found.value.isEmpty())
        inbox.get(text, time = 60 * minute)
        assertEquals(1, inbox.found.value.size)
    }

    @Test
    fun `what came while the app was stopped is read, and nothing twice`() = runBlocking {
        val gopay = "com.gojek.gopay"
        val inbox = inbox().apply { choose(gopay, true, now = 10 * minute) }
        // It was there before the user chose the app.
        assertFalse(inbox.isMissed(gopay, 9 * minute, now = 20 * minute))
        inbox.get(text, time = 15 * minute)
        inbox.settle(inbox.found.value.single().id)

        val restarted = inbox().apply { load() }
        assertFalse(restarted.isMissed(gopay, 15 * minute, now = 40 * minute), "Dismissed already")
        assertTrue(restarted.isMissed(gopay, 16 * minute, now = 40 * minute))
        assertFalse(restarted.isMissed("com.whatsapp", 16 * minute, now = 40 * minute))
        // It would be deleted at once.
        val days = 24 * 60 * minute
        assertFalse(restarted.isMissed(gopay, 16 * minute, now = 4 * days))

        // Something without a payment was read, too. An older one that comes later doesn't bring it back.
        restarted.get("Your driver is here", time = 30 * minute)
        restarted.get("Pembayaran Rp1.000 berhasil", time = 20 * minute)
        assertFalse(restarted.isMissed(gopay, 30 * minute, now = 40 * minute))

        // Turned off and on again.
        restarted.choose(gopay, false, now = 41 * minute)
        assertFalse(restarted.isMissed(gopay, 42 * minute, now = 50 * minute))
        restarted.choose(gopay, true, now = 45 * minute)
        assertFalse(restarted.isMissed(gopay, 44 * minute, now = 50 * minute))
        assertTrue(restarted.isMissed(gopay, 46 * minute, now = 50 * minute))
    }

    /** From before the app remembered this. */
    @Test
    fun `an app that was chosen in an older version starts with what comes next`() {
        context.getSharedPreferences("payments", Context.MODE_PRIVATE).edit().putStringSet("apps", setOf("app")).commit()
        val inbox = inbox()
        inbox.connected(6 * minute)
        assertFalse(inbox.isMissed("app", 5 * minute, now = 6 * minute))
        // Stopped before it read anything, and started again.
        val restarted = inbox().apply { connected(9 * minute) }
        assertTrue(restarted.isMissed("app", 8 * minute, now = 9 * minute))
        assertFalse(restarted.isMissed("app", 5 * minute, now = 9 * minute))
    }

    @Test
    fun `a payment nobody checks is deleted after 3 days`() = runBlocking {
        val inbox = inbox().apply { choose("com.gojek.gopay", true) }
        val hour = 60 * minute
        inbox.get(text)
        inbox.get("Pembayaran Rp7.000 berhasil", time = 24 * hour)
        inbox.deleteOld(72 * hour)
        assertEquals(2, inbox.found.value.size)
        inbox.deleteOld(72 * hour + 1)
        assertEquals(listOf("7000"), inbox.found.value.map { it.amount })
        // Also from the database, and without the app having been opened since.
        inbox().deleteOld(96 * hour + 1)
        assertTrue(inbox().apply { load() }.found.value.isEmpty())
    }

    @Test
    fun `nothing is read before there is a currency`() = runBlocking {
        settings = null
        val inbox = inbox().apply { choose("com.gojek.gopay", true) }
        inbox.get(text)
        assertTrue(inbox.found.value.isEmpty())
    }

    @Test
    fun `the source is the one used last for that app, or has its name`() = runBlocking {
        val inbox = inbox().apply { choose("com.gojek.gopay", true) }
        inbox.get(text)
        val payment = inbox.found.value.single()
        val book = Book(
            (Ledger.load(listOf(Source(1, 0, "IDR"), Source(2, 0, "IDR")), emptyList(), emptyList(), emptyList()) as Change.Accepted).ledger,
            sourceNames = mapOf(1L to "Bank", 2L to "GoPay"), settings = settings,
        )
        fun draft(book: Book) = TransactionDraft.of(payment, inbox.sourceOf(payment.app), book, Money(settings!!, Locale.US), day)
        val guessed = draft(book)
        assertEquals(2, guessed.sourceId)
        assertEquals("45000", guessed.amount)
        assertEquals("KOPI KENANGAN", guessed.notes)
        assertEquals(Direction.EXPENSE, guessed.direction)
        inbox.rememberSource(payment.app, 1)
        assertEquals(1, draft(book).sourceId)
        // The source was deleted, or replaced by an import.
        assertNull(draft(book.copy(sourceNames = mapOf(5L to "Other"))).sourceId)
    }

    @Test
    fun `a payment in another currency is offered for an account in it`() = runBlocking {
        others = listOf("USD")
        val inbox = inbox().apply { choose("app", true) }
        inbox.received("app", "Card", "You paid $12.50 at Steam", day, minute)
        val payment = inbox.found.value.single()
        assertEquals("USD" to "12.50", payment.currency to payment.amount)
        val sources = listOf(Source(1, 0, "IDR"), Source(2, 0, "USD"))
        val used = Transaction(1, 5, Direction.EXPENSE, 1, day)
        val book = Book(
            (Ledger.load(sources, emptyList(), emptyList(), listOf(used)) as Change.Accepted).ledger, sourceNames = mapOf(1L to "Bank", 2L to "Dollars"), settings = settings,
        )
        // The account used last is in rupiah, and so is the one remembered for the app.
        inbox.rememberSource("app", 1)
        assertEquals(2, TransactionDraft.of(payment, inbox.sourceOf("app"), book, Money(settings!!, Locale.US), day).sourceId)
    }

    @Test
    fun `knows how a currency is written`() {
        assertContains(Currencies.marksOf("IDR"), "Rp")
        assertContains(Currencies.marksOf("IDR"), "IDR")
        assertContains(Currencies.marksOf("USD"), "$")
        assertContains(Currencies.marksOf("EUR"), "€")
    }
}
