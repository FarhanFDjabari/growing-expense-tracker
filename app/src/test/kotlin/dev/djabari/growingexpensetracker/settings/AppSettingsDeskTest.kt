package dev.djabari.growingexpensetracker.settings

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import calculation.Transaction
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.entry.QuickEntrySettings
import dev.djabari.growingexpensetracker.nano.Nano
import dev.djabari.growingexpensetracker.nano.NanoAnswer
import dev.djabari.growingexpensetracker.nano.NanoModel
import dev.djabari.growingexpensetracker.nano.NanoStatus
import dev.djabari.growingexpensetracker.reminders.BillNotifier
import dev.djabari.growingexpensetracker.reminders.BillReminders
import dev.djabari.growingexpensetracker.transfer.Answer
import dev.djabari.growingexpensetracker.transfer.AutoBackup
import dev.djabari.growingexpensetracker.transfer.BackupFolder
import dev.djabari.growingexpensetracker.transfer.CloudBackup
import dev.djabari.growingexpensetracker.transfer.Drive
import dev.djabari.growingexpensetracker.transfer.DriveFile
import dev.djabari.growingexpensetracker.transfer.Written
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppSettingsDeskTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder<AppDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
    private val store = LedgerStore(database)
    private fun stored(name: String) = context.getSharedPreferences("desk_$name", Context.MODE_PRIVATE)

    private open class FakeFolder : BackupFolder {
        override suspend fun create(folder: String, name: String, bytes: ByteArray) = Written.Done(name)
        override suspend fun write(file: String, bytes: ByteArray) = Written.Done(file)
        override suspend fun delete(file: String) = Unit
        override fun nameOf(folder: String) = folder
        override fun release(folder: String) = Unit
    }
    private val folder = FakeFolder()
    private val drive = object : FakeFolder(), Drive {
        override var owner: String? = null
        override suspend fun account(token: String?) = Answer.Good("me")
        override suspend fun files() = Answer.Good(emptyList<DriveFile>())
        override suspend fun read(file: String) = Answer.Good(ByteArray(0))
        override val attachments get() = error("Nothing is restored here")
    }
    private val model = object : NanoModel {
        override val isLikely = true
        override suspend fun status() = NanoStatus.READY
        override fun download() = emptyFlow<Long>()
        override suspend fun ask(prompt: String) = NanoAnswer.Text("[]")
    }
    private val notifier = object : BillNotifier {
        override fun show(bills: List<Transaction>, book: Book, today: LocalDate) = Unit
        override fun keepOnly(unpaid: Set<Long>) = Unit
    }
    private val backup = AutoBackup(stored("backup"), folder)
    private val cloud = CloudBackup(stored("cloud"), drive)
    private val desk = AppSettingsDesk(
        store, backup, cloud, Nano(stored("nano"), model, CoroutineScope(Dispatchers.Unconfined)), BillReminders(stored("reminders"), {}, notifier), QuickEntrySettings(stored("quick")),
    )

    @AfterTest
    fun close() = database.close()

    /** The AI is told these values, so each has to work and be read back the same. */
    @Test
    fun `every value the chat can set is really set`() = runBlocking {
        store.load()
        store.chooseCurrency("USD", 2)
        backup.useFolder("Documents")
        assertNull(cloud.turnOn(null))
        for (setting in AppSetting.entries) for (value in setting.values - setting.needsUser) {
            assertTrue(desk.write(setting, value), "$setting $value")
            assertEquals(value, desk.read(setting), "$setting")
        }
    }

    @Test
    fun `what needs the user is only read`() = runBlocking {
        store.load()
        assertEquals("off", desk.read(AppSetting.FOLDER_BACKUP))
        // Off, it has no period, and without a currency there are no decimals.
        assertNull(desk.read(AppSetting.FOLDER_BACKUP_EVERY))
        assertNull(desk.read(AppSetting.DECIMALS))
        backup.useFolder("Documents")
        assertEquals("on", desk.read(AppSetting.FOLDER_BACKUP))
        assertFalse(desk.write(AppSetting.FOLDER_BACKUP, "off"))
        assertFalse(desk.write(AppSetting.LANGUAGE, "indonesian"))
        assertEquals("on", desk.read(AppSetting.FOLDER_BACKUP))
    }
}
