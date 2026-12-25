package dev.djabari.growingexpensetracker.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutoBackupTest {
    private val monday = LocalDate.parse("2026-12-21")
    private val folder = FakeFolder()
    private fun backup(store: String = "backup") =
        AutoBackup(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(store, Context.MODE_PRIVATE), folder)

    private fun name(day: LocalDate) = "expense-tracker-backup-$day.csv"
    private fun texts() = folder.files.values.associate { (name, bytes) -> name to Csv.decode(bytes) }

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
        folder.files["mine"] = "expense-tracker-backup-2020-01-01.csv" to Csv.encode("old phone")
        val backup = backup()
        backup.useFolder("money")
        repeat(10) { backup.save("$it", monday.plusDays(it.toLong())) }
        val own = (3L..9).map { name(monday.plusDays(it)) }
        assertEquals(listOf("expense-tracker-backup-2020-01-01.csv") + own, texts().keys.toList())
    }

    /** Someone reinstalls the app, chooses the folder again, and records something on the same day. */
    @Test
    fun `a new installation never overwrites an older backup`() = runBlocking {
        backup("old").apply { useFolder("money") }.save("years of data", monday)
        backup("new").apply { useFolder("money") }.save("almost nothing", monday)
        assertEquals(listOf("years of data", "almost nothing"), folder.files.values.map { Csv.decode(it.second) })
    }

    @Test
    fun `a failure is shown until it works again`() = runBlocking {
        val backup = backup()
        backup.useFolder("money")
        backup.save("a", monday)
        folder.gone = true
        backup.save("b", monday)
        assertTrue(backup.state.value.failed)
        assertTrue(backup().state.value.failed)
        folder.gone = false
        backup.save("b", monday)
        assertFalse(backup.state.value.failed)
        assertEquals(mapOf(name(monday) to "b"), texts())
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
        assertEquals(listOf("a", "a"), folder.files.values.map { Csv.decode(it.second) })
        assertEquals(listOf("money", "other"), folder.released)
        assertNull(backup.state.value.folderName)
    }
}

/** Files by ID. Like Android, it makes a second file instead of replacing one with the same name. */
class FakeFolder : BackupFolder {
    val files = linkedMapOf<String, Pair<String, ByteArray>>()
    val released = mutableListOf<String>()
    var gone = false
    private var next = 1

    override suspend fun create(folder: String, name: String): String? {
        if (gone) return null
        return "${next++}".also { files[it] = name to ByteArray(0) }
    }

    override suspend fun write(file: String, bytes: ByteArray): Boolean {
        val (name) = files[file]?.takeIf { !gone } ?: return false
        files[file] = name to bytes
        return true
    }

    override suspend fun delete(file: String) {
        files -= file
    }

    override fun nameOf(folder: String) = folder
    override fun release(folder: String) {
        released += folder
    }
}
