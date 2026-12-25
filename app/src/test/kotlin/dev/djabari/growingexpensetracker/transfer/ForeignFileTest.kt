package dev.djabari.growingexpensetracker.transfer

import calculation.Direction
import dev.djabari.growingexpensetracker.data.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ForeignFileTest {
    private fun file(text: String, decimals: Int = 2) = ForeignFile(Csv.read(text.trimIndent())!!, Settings("USD", decimals))

    @Test
    fun `a usual export is understood without questions`() {
        val file = file(
            """
            Date,Type,Category,Amount,Account,To account,Note
            2026-12-24 18:30,Expense,Food,"1,234.50",Bank,,Dinner
            2026-12-25,Income,Salary,3000,bank,,
            2026-12-25,Transfer,,50.00,Bank,Cash,
            """,
        )
        val result = assertNotNull(file.convert(file.guess()))
        assertEquals(emptyList(), result.leftOut)
        val (dinner, salary, transfer) = result.book.ledger.transactions
        assertEquals(listOf(123_450L, 300_000L, 5_000L), result.book.ledger.transactions.map { it.amount })
        assertEquals(listOf(Direction.EXPENSE, Direction.INCOME, Direction.TRANSFER), result.book.ledger.transactions.map { it.direction })
        assertEquals("2026-12-24", dinner.date.toString())
        assertEquals("Dinner", result.book.details.getValue(dinner.id).notes)
        assertEquals(dinner.sourceId, salary.sourceId)
        assertEquals(listOf("Bank", "Cash"), result.book.sourceNames.values.toList())
        assertEquals("Cash", result.book.sourceNames[transfer.toSourceId])
        assertEquals(listOf("Food", "Salary"), result.book.categoryNames.values.toList())
    }

    @Test
    fun `an unclear date is asked, a clear one isn't`() {
        val unclear = file("date,amount\n03/04/2026,5.00\n05/06/2026,6.00")
        assertNull(unclear.guess().dateOrder)
        assertNull(unclear.convert(unclear.guess()))
        assertEquals(listOf(DateOrder.DAY_FIRST, DateOrder.MONTH_FIRST), unclear.dateOrders(unclear.guess().columns))
        val chosen = unclear.convert(unclear.guess().copy(dateOrder = DateOrder.DAY_FIRST))!!
        assertEquals("2026-04-03", chosen.book.ledger.transactions.first().date.toString())

        val clear = file("date,amount\n03/04/2026,5.00\n25/06/2026,6.00")
        assertEquals(DateOrder.DAY_FIRST, clear.guess().dateOrder)
    }

    @Test
    fun `an unclear amount is asked, a clear one isn't`() {
        fun style(vararg amounts: String) = file("date;amount\n" + amounts.joinToString("\n") { "2026-01-01;$it" }).guess().numberStyle
        assertNull(style("1.000", "2.500"))
        assertEquals(NumberStyle.COMMA, style("1.000", "2.500,50"))
        assertEquals(NumberStyle.POINT, style("1,000", "2,500.50"))
        assertEquals(NumberStyle.POINT, style("12.50"))
        assertEquals(NumberStyle.COMMA, style("12,50"))
        assertNotNull(style("100", "250")) // Both read it the same.
    }

    @Test
    fun `amounts are read exactly or not at all`() {
        fun point(text: String) = NumberStyle.POINT.read(text, 2)
        assertEquals(123_456, point("$1,234.56"))
        assertEquals(-500, point("-5"))
        assertEquals(-500, point("($5.00)"))
        assertEquals(-500, point("−5.0"))
        assertEquals(100_000_000, NumberStyle.COMMA.read("Rp. 1.000.000,00", 2))
        assertEquals(1_000_000, NumberStyle.COMMA.read("1 000 000", 0))
        listOf("", "abc", "1,23", "12,3456.00", "1.234.567", "1.005", "99999999999999999999").forEach { assertNull(point(it), it) }
        assertEquals(150, point("1.500"))
    }

    @Test
    fun `without a type the sign decides`() {
        val signs = file("date,amount\n2026-01-01,-5\n2026-01-02,7")
        assertEquals(listOf(Direction.EXPENSE, Direction.INCOME), signs.convert(signs.guess())!!.book.ledger.transactions.map { it.direction })
        val positive = file("date,amount\n2026-01-01,5\n2026-01-02,7")
        assertEquals(true, positive.guess().allExpenses)
    }

    @Test
    fun `every line that can't be used is reported`() {
        val file = file(
            """
            date,amount,type,account
            2026-01-01,5,expense,Bank
            someday,5,expense,Bank
            2026-02-30,5,expense,Bank
            2026-01-01,five,expense,Bank
            2026-01-01,0,expense,Bank
            2026-01-01,5,transfer,Bank
            2026-01-01,5,mystery,Bank
            """,
        )
        assertEquals(
            listOf(
                3 to LeftOut.NO_DATE, 4 to LeftOut.NO_DATE, 5 to LeftOut.NO_AMOUNT, 6 to LeftOut.ZERO,
                7 to LeftOut.NO_DESTINATION, 8 to LeftOut.SKIPPED,
            ),
            file.convert(file.guess())!!.leftOut,
        )
    }

    @Test
    fun `missing columns and accounts`() {
        val file = file("when,what\n2026-01-01,5")
        assertNull(file.convert(file.guess()))
        val mapped = file.withColumns(mapOf(ForeignField.DATE to 0, ForeignField.AMOUNT to 1))
        assertEquals(listOf("Imported"), file.convert(mapped)!!.book.sourceNames.values.toList())
        assertEquals(0, file("date,amount").run { convert(guess().copy(dateOrder = DateOrder.YEAR_FIRST, numberStyle = NumberStyle.POINT)) }!!.book.ledger.transactions.size)
    }

    @Test
    fun `many ways to write a date`() {
        mapOf(
            "2026-12-05T10:00:00Z" to DateOrder.YEAR_FIRST, "20261205" to DateOrder.YEAR_FIRST, "2026/12/5" to DateOrder.YEAR_FIRST,
            "5.12.2026" to DateOrder.DAY_FIRST, "05-12-26" to DateOrder.DAY_FIRST, "12/5/2026 9:30 PM" to DateOrder.MONTH_FIRST,
            "5 Dec 2026" to DateOrder.MONTH_NAME, "December 5, 2026" to DateOrder.MONTH_NAME,
        ).forEach { (text, order) -> assertEquals("2026-12-05", order.read(text)?.toString(), text) }
    }
}
