package dev.djabari.growingexpensetracker.transfer

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class CsvTest {
    @Test
    fun `any text survives writing and reading`() {
        val random = Random(1)
        val alphabet = "ab,;\"'\n\r\t |=é€漢"
        repeat(2_000) {
            // A first column that is never blank, because empty lines are left out.
            val rows = List(random.nextInt(1, 5)) { listOf("x,y,z") + List(3) { String(CharArray(random.nextInt(6)) { alphabet.random(random) }) } }
            assertEquals(rows, Csv.read(Csv.decode(Csv.encode(Csv.write(rows))))!!.rows)
        }
    }

    /** Some programs show the mark of UTF-8, and whatever else isn't a plain character, as strange letters. */
    @Test
    fun `a file starts with its first cell and has no special characters of its own`() {
        assertEquals("a,café", Csv.encode("a,café").decodeToString())
        // Files from older versions have the mark.
        assertEquals("a,café", Csv.decode("\uFEFFa,café".toByteArray()))
        assertEquals("a,café", Csv.decode(Csv.encode("a,café")))
        assertEquals("Lunch - with Rani", Csv.plain("Lunch · with Rani"))
        val json = """{"title":"Uang 🍜 · é"}"""
        val plain = Csv.plainJson(json)
        assertTrue(plain.all { it.code < 128 }, plain)
        assertEquals(Json.parseToJsonElement(json), Json.parseToJsonElement(plain))
    }

    @Test
    fun `reads what other programs write`() {
        assertEquals(listOf(listOf("a", "b,c"), listOf("1", "2")), Csv.read("a;b,c\n1;2")!!.rows)
        assertEquals(listOf(listOf("a", "b"), listOf("1", "")), Csv.read("sep=;\r\na;b\r\n1;\r\n")!!.rows)
        val table = Csv.read("a\tb\n\n\"x\ny\"\t2\n3\t4")!!
        assertEquals(listOf(1, 3, 5), table.lines)
        assertNull(Csv.read("a,\"b\n1,2"))
        assertEquals("é", Csv.decode(byteArrayOf(0xE9.toByte())))
        assertEquals("a", Csv.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 'a'.code.toByte(), 0)))
    }
}
