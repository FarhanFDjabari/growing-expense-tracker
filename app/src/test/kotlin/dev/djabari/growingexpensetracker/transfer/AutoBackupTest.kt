package dev.djabari.growingexpensetracker.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.data.RepeatEvery
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutoBackupTest {
    private val monday = LocalDate.parse("2026-12-21")
    private val folder = FakeFolder()
    private fun backup(store: String = "backup") =
        AutoBackup(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(store, Context.MODE_PRIVATE), folder)

    private fun name(day: LocalDate) = "expense-tracker-backup-$day.sqlite"
    private fun texts() = folder.files.values.associate { (name, bytes) -> name to textOf(bytes) }

    @Test
    fun `without a folder nothing is saved`() = runBlocking {
        backup().save("a", monday)
        assertTrue(folder.files.isEmpty())
        assertNull(backup().state.value.folderName)
    }

    @Test
    fun `a day has one file, with its last content`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        backup.save("first", monday)
        backup.save("second", monday)
        assertEquals(mapOf(name(monday) to "second"), texts())
        assertEquals(AutoBackup.State("money", monday), backup.state.value)

        // Nothing changed, so the next day gets no file, also after a restart.
        backup().save("second", monday.plusDays(1))
        assertEquals(1, folder.files.size)
        backup().save("third", monday.plusDays(1))
        assertEquals(listOf("second", "third"), texts().values.toList())
    }

    @Test
    fun `only the newest files stay, and only its own are deleted`() = runBlocking {
        folder.files["mine"] = "expense-tracker-backup-2020-01-01.sqlite" to bytesOf("old phone")
        val backup = backup()
        backup.useFolder("money")
        repeat(3) { backup.save("$it", monday.plusDays(it.toLong())) }
        assertEquals(4, folder.files.size)
        // The fourth takes the place of the earliest.
        backup.save("3", monday.plusDays(3))
        val own = (1L..3).map { name(monday.plusDays(it)) }
        assertEquals(listOf("expense-tracker-backup-2020-01-01.sqlite") + own, texts().keys.toList())
    }

    /** Someone reinstalls the app, chooses the folder again, and records something on the same day. */
    @Test
    fun `a new installation never overwrites an older backup`() = runBlocking {
        backup("old").apply { useFolder("money") }.save("years of data", monday)
        backup("new").apply { useFolder("money") }.save("almost nothing", monday)
        assertEquals(listOf("years of data", "almost nothing"), folder.files.values.map { textOf(it.second) })
    }

    @Test
    fun `a failure is shown until it works again`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        backup.save("a", monday)
        folder.gone = true
        backup.save("b", monday)
        assertEquals(BackupProblem.GONE, backup.state.value.problem)
        assertTrue(backup().state.value.needsUser)
        folder.gone = false
        backup.save("b", monday)
        assertNull(backup.state.value.problem)
        assertEquals(mapOf(name(monday) to "b"), texts())
    }

    @Test
    fun `a week, a month or a year has one file, with its last content`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        backup.startNew(RepeatEvery.WEEK)
        assertEquals(RepeatEvery.WEEK, backup().state.value.every)
        // Up to Sunday, and across the end of the year.
        val sunday = LocalDate.parse("2027-01-03")
        listOf(LocalDate.parse("2026-12-28"), sunday, sunday.plusDays(1)).forEach { backup.save("$it", it) }
        assertEquals(mapOf("expense-tracker-backup-2026-W53.sqlite" to "$sunday", "expense-tracker-backup-2027-W01.sqlite" to "2027-01-04"), texts())

        // The files so far still count, so nothing is lost by choosing.
        backup.startNew(RepeatEvery.MONTH)
        assertEquals(2, folder.files.size)
        backup.save("a", LocalDate.parse("2027-01-05"))
        backup.save("b", LocalDate.parse("2027-01-31"))
        backup.startNew(RepeatEvery.YEAR)
        backup.save("c", LocalDate.parse("2027-02-01"))
        assertEquals(
            mapOf("expense-tracker-backup-2027-W01.sqlite" to "2027-01-04", "expense-tracker-backup-2027-01.sqlite" to "b", "expense-tracker-backup-2027.sqlite" to "c"), texts(),
        )
        // Another folder keeps the choice.
        backup.useFolder("other")
        assertEquals(RepeatEvery.YEAR, backup.state.value.every)
    }

    /** Up to version 3.1, the files were CSVs. */
    @Test
    fun `a database takes the place of the CSV of the same day, once it is saved`() = runBlocking {
        val stored = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("backup", Context.MODE_PRIVATE)
        val days = (0L..2).map { monday.minusDays(it) }
        days.forEach { folder.files["csv$it"] = "expense-tracker-backup-$it.csv" to bytesOf("old") }
        stored.edit().putString("folder", "money").putString("files", days.joinToString("\n") { "$it csv$it $it" }).putString("last", "$monday").commit()
        val backup = backup()
        folder.gone = true
        backup.save("a", monday)
        assertEquals(3, folder.files.size)
        folder.gone = false
        backup.save("a", monday)
        // The CSV of today is gone, the others stay until there are newer ones.
        assertEquals(
            setOf("expense-tracker-backup-${monday.minusDays(1)}.csv", "expense-tracker-backup-${monday.minusDays(2)}.csv", name(monday)), texts().keys,
        )
        backup().save("b", monday)
        assertEquals("b", texts()[name(monday)])
        assertEquals(3, folder.files.size)
        backup().save("c", monday.plusDays(1))
        assertEquals(setOf("expense-tracker-backup-${monday.minusDays(1)}.csv", name(monday), name(monday.plusDays(1))), texts().keys)
    }

    /** Earlier versions kept seven, and only knew days. */
    @Test
    fun `what is too many goes with the next backup`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        repeat(3) { backup.save("$it", monday.plusDays(it.toLong())) }
        val stored = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("backup", Context.MODE_PRIVATE)
        val more = (1L..4).map { "${monday.minusDays(it)} older$it" }
        (1L..4).forEach { folder.files["older$it"] = name(monday.minusDays(it)) to bytesOf("old") }
        stored.edit().putString("files", (more + stored.getString("files", "")!!.lines()).joinToString("\n")).commit()
        backup.save("3", monday.plusDays(3))
        assertEquals((1L..3).map { name(monday.plusDays(it)) }, texts().keys.toList())
    }

    @Test
    fun `a file the user deleted is made again`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        backup.save("a", monday)
        folder.files.clear()
        backup.save("b", monday)
        assertEquals(mapOf(name(monday) to "b"), texts())
    }

    /** Android may stop an upload at any time. */
    @Test
    fun `a file made while it is stopped is still remembered`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        val creating = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        folder.beforeCreate = {
            creating.complete(Unit)
            finish.await()
        }
        val saving = launch { backup.save("a", monday) }
        creating.await()
        saving.cancel()
        finish.complete(Unit)
        saving.join()
        backup.save("b", monday)
        assertEquals(mapOf(name(monday) to "b"), texts())
        assertEquals(1, folder.files.size)
    }

    @Test
    fun `turning it off or changing the folder leaves the files alone`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        backup.save("a", monday)
        backup.useFolder("other")
        backup.save("a", monday)
        assertEquals(listOf("money"), folder.released)
        backup.turnOff()
        backup.save("b", monday)
        assertEquals(listOf("a", "a"), folder.files.values.map { textOf(it.second) })
        assertEquals(listOf("money", "other"), folder.released)
        assertNull(backup.state.value.folderName)
    }
}

/** Files by ID. Like Android, it makes a second file instead of replacing one with the same name. */
class FakeFolder : BackupFolder {
    val files = linkedMapOf<String, Pair<String, ByteArray>>()
    val released = mutableListOf<String>()
    var gone = false
    var beforeCreate: suspend () -> Unit = {}
    private var next = 1

    override suspend fun create(folder: String, name: String, bytes: ByteArray): Written {
        beforeCreate()
        if (gone) return Written.Failed(BackupProblem.GONE)
        return Written.Done("${next++}".also { files[it] = name to bytes })
    }

    override suspend fun write(file: String, bytes: ByteArray): Written {
        val (name) = files[file]?.takeIf { !gone } ?: return Written.Failed(BackupProblem.GONE)
        files[file] = name to bytes
        return Written.Done(file)
    }

    override suspend fun delete(file: String) {
        files -= file
    }

    override fun nameOf(folder: String) = folder
    override fun release(folder: String) {
        released += folder
    }
}

/** The text stands for a whole file here. What is really in one is in BackupTest. */
internal fun bytesOf(text: String) = text.toByteArray()
internal fun textOf(bytes: ByteArray) = bytes.decodeToString()
internal suspend fun AutoBackup.save(text: String, today: LocalDate) = save(BackupContent(text) { bytesOf(text) }, today)
internal suspend fun CloudBackup.save(text: String, today: LocalDate) = save(BackupContent(text) { bytesOf(text) }, today)
