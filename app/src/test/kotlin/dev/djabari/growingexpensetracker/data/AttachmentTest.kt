package dev.djabari.growingexpensetracker.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttachmentTest {
    private val folder: File = Files.createTempDirectory("attachments").toFile()
    private val store = AttachmentStore(File(folder, "files"))

    @AfterTest
    fun clear() {
        folder.deleteRecursively()
    }

    @Test
    fun `the same file is stored once, under its content`() {
        val first = store.add("slip.pdf", Attachment.PDF, "abc".toByteArray())!!
        val again = store.add("copy.pdf", Attachment.PDF, "abc".toByteArray())!!
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", first.hash)
        assertEquals(first.hash, again.hash)
        assertEquals(1, store.file(first).parentFile!!.listFiles()!!.size)
        assertContentEquals("abc".toByteArray(), store.read(again))
        assertEquals("slip ba7816bf8f01cfea.pdf", first.fileName)
        assertEquals("slip.pdf", first.sharedName)
        assertEquals("IMG 1.jpg", first.copy(name = "IMG 1.heic", type = Attachment.JPEG).sharedName)

        assertFalse(store.put(first, "abd".toByteArray()))
        store.delete(setOf(first.hash))
        assertNull(store.read(first))
        assertFalse(store.has(first))
    }

    @Test
    fun `a file that was cut off isn't there, and can be put back`() {
        val slip = store.add("slip.pdf", Attachment.PDF, "abc".toByteArray())!!
        store.file(slip).writeBytes(ByteArray(0))
        assertFalse(store.has(slip))
        assertNull(store.read(slip))
        assertTrue(store.put(slip, "abc".toByteArray()))
        assertContentEquals("abc".toByteArray(), store.read(slip))
    }

    @Test
    fun `only what no transaction has is swept away, and only after a day`() {
        val (used, new, old) = listOf("a", "b", "c").map { store.add(it, Attachment.JPEG, it.toByteArray())!! }
        val now = System.currentTimeMillis()
        listOf(used, old).forEach { store.file(it).setLastModified(now - 25 * 60 * 60 * 1000L) }
        store.sweep(setOf(used.hash), now)
        assertEquals(listOf(true, true, false), listOf(used, new, old).map(store::has))
    }

    @Test
    fun `any name can be used for a file`() {
        val names = mapOf(
            "Slip gaji.pdf" to "Slip gaji.pdf", "../../databases/expenses.db" to "/databases/expenses.db".replace('/', ' ').trim(), "a/b:c*?" to "a b c", "" to "file", "..." to "file",
            " .hidden" to "hidden", "x".repeat(200) to "x".repeat(100), "line\nbreak" to "line break", "\uD83D\uDCB0 pay" to "pay",
        )
        names.forEach { (name, clean) ->
            assertEquals(clean, Attachment.cleanName(name), name)
            assertEquals(clean, Attachment.cleanName(clean))
        }
    }

    /** The hash becomes part of a path, so a prepared file must not be able to name another one. */
    @Test
    fun `only what the app could have written is read`() {
        val good = Attachment("Slip é.pdf", Attachment.PDF, "0123456789abcdef".repeat(4), 5)
        assertEquals(listOf(good), Attachment.fromText(Attachment.toText(listOf(good))))
        assertEquals("", Attachment.toText(emptyList()))
        assertEquals(emptyList(), Attachment.fromText(""))
        val wrong = listOf(good.copy(hash = "../../databases/expenses.db"), good.copy(hash = good.hash.uppercase()), good.copy(type = "text/html"), good.copy(name = "a/b"), good.copy(size = -1))
        wrong.forEach { assertNull(Attachment.fromText(Attachment.toText(listOf(it))), "$it") }
        listOf("[", "{}", "[1]", "nothing").forEach { assertNull(Attachment.fromText(it), it) }
        assertTrue(good.isPdf)
    }
}
