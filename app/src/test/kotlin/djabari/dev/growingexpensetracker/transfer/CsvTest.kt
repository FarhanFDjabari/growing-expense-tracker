package djabari.dev.growingexpensetracker.transfer

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
