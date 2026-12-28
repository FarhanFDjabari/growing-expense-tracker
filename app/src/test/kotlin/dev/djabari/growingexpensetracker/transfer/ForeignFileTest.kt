package dev.djabari.growingexpensetracker.transfer

import calculation.CategoryRule
import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.data.Settings
import java.time.LocalDate
import java.time.LocalTime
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
    fun `a time after the date is kept`() {
        assertEquals(
            listOf(LocalTime.of(14, 30), LocalTime.of(14, 30), LocalTime.of(9, 5), null, null),
            listOf("2026-12-25 14:30:59", "12/25/2026, 2:30 PM", "2026-12-25T09:05:00.000Z", "2026-12-25 00:00:00", "2026-12-25").map { clockTime(it)?.unlessMidnight() },
        )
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
        listOf("", "abc", "1,23", "12,3456.00", "1.234.567", "1.005", "99999999999999999999", "1,2345", "1234,567", "1,234,56", "1..2", "1.2.3", "1,,234", "1a2").forEach { assertNull(point(it), it) }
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
    fun `what isn't a date is not read as one`() {
        listOf("", "-", "2026-13-01", "2026-02-30", "2026-1", "1-2-3-4", "2026-01/02", "2026-01-02x", "2026-01-02 lunch", "26-01-02", "12345678901", "abc", "5/6")
            .forEach { assertNull(DateOrder.YEAR_FIRST.read(it), it) }
        assertNull(DateOrder.DAY_FIRST.read("31/04/2026"))
        assertNull(DateOrder.MONTH_FIRST.read("13/04/2026"))
        assertEquals("2024-02-29", DateOrder.DAY_FIRST.read("29/2/24, 9:05")?.toString())
        assertNull(DateOrder.MONTH_NAME.read("31 Feb 2026"))
    }

    @Test
    fun `many ways to write a date`() {
        mapOf(
            "2026-12-05T10:00:00Z" to DateOrder.YEAR_FIRST, "20261205" to DateOrder.YEAR_FIRST, "2026/12/5" to DateOrder.YEAR_FIRST,
            "5.12.2026" to DateOrder.DAY_FIRST, "05-12-26" to DateOrder.DAY_FIRST, "12/5/2026 9:30 PM" to DateOrder.MONTH_FIRST,
            "5 Dec 2026" to DateOrder.MONTH_NAME, "December 5, 2026" to DateOrder.MONTH_NAME,
        ).forEach { (text, order) -> assertEquals("2026-12-05", order.read(text)?.toString(), text) }
    }

    private val today = LocalDate.of(2026, 12, 25)

    /** The columns and values are those of a real app's own export. */
    @Test
    fun `the export of a known app needs only the budget limits`() {
        val file = file(
            """
            account,amount,currency,title,note,date,income,type,category name,subcategory name,color,icon,emoji,budget,objective
            BCA,-45000.0,IDR,Nasi goreng,with Rani,2026-12-01 12:30:00.000,false,null,Food,,,,,Daily life,
            BCA,12500000.0,IDR,Salary,,2026-12-02 09:00:00.000,true,null,Salary,,,,,,
            GoPay,-54000.0,IDR,Spotify,,2026-12-03 00:00:00.000,false,TransactionSpecialType.subscription,Fun,,,,,Fun money,
            BCA,-300000.0,IDR,Rani,,2026-12-04 00:00:00.000,false,TransactionSpecialType.credit,Loans,,,,,,
            """,
        )
        val guess = file.guess()
        assertEquals(listOf("Daily life", "Fun money"), file.questions(guess).budgets)
        val result = file.convert(guess.copy(budgetLimits = mapOf("Daily life" to 200_000_000L)), today)!!
        assertEquals(emptyList(), result.leftOut)
        val (food, salary, spotify, lent) = result.book.ledger.transactions
        assertEquals(listOf(4_500_000L, 1_250_000_000L, 5_400_000L, 30_000_000L), result.book.ledger.transactions.map { it.amount })
        assertEquals(listOf(Kind.DEFAULT, Kind.DEFAULT, Kind.SUBSCRIPTION, Kind.LENT), result.book.ledger.transactions.map { it.kind })
        assertEquals(Direction.INCOME, salary.direction)
        assertEquals(LocalDate.of(2026, 12, 3), spotify.dueDate)
        assertEquals("Nasi goreng · with Rani", result.book.details.getValue(food.id).notes)
        val budget = result.book.ledger.budgets.single()
        // All the food is in it, so it goes on counting food by itself.
        assertEquals(CategoryRule.Only(setOf(food.categoryId!!)), budget.rule)
        assertNull(food.budgetPostId)
        assertEquals(4_500_000L, result.book.ledger.budgetSpent(budget.id, budget.periodOn(food.date)!!))
        assertEquals(LocalDate.of(2026, 12, 1), budget.start)
        assertEquals(200_000_000L, budget.limit)
        assertEquals(Direction.EXPENSE, lent.direction)
    }

    @Test
    fun `a budget with only some expenses of a category keeps to those`() {
        val file = file("date,amount,category,budget\n2026-12-01,-10,Food,Party\n2026-12-02,-20,Food,\n2026-12-03,-5,Taxi,Party\n2026-10-03,-7,Taxi,")
        val result = file.convert(file.guess().copy(budgetLimits = mapOf("Party" to 5_000L)), today)!!.book.ledger
        val party = result.budgets.single()
        assertEquals(CategoryRule.Chosen, party.rule)
        assertEquals(1_500, result.budgetSpent(party.id, party.periodOn(LocalDate.of(2026, 12, 3))!!))
        // Everything there is since it started.
        val all = file("date,amount,category,budget\n2026-10-01,-1,Food,\n2026-12-01,-10,Food,Life\n2026-12-03,-5,,Life")
        assertEquals(CategoryRule.Every, all.convert(all.guess().copy(budgetLimits = mapOf("Life" to 5_000L)), today)!!.book.ledger.budgets.single().rule)
    }

    @Test
    fun `an unpaid line becomes a bill and changes no balance`() {
        val file = file(
            """
            date,amount,account,paid,due date,repeat,notes
            2026-12-01,-10,Bank,yes,,,Lunch
            2026-12-01,-20,Bank,no,2026-12-28,,Electricity
            2026-12-02,-30,Bank,no,,,Water
            2026-12-02,-40,Bank,no,soon,,Gas
            2026-12-05,-50,Bank,no,2026-12-30,monthly,Internet
            """,
        )
        val result = file.convert(file.guess(), today)!!
        assertEquals(listOf(5 to LeftOut.NO_DUE_DATE), result.leftOut)
        val (lunch, electricity, water, internet) = result.book.ledger.transactions
        assertEquals(listOf(true, false, false, false), listOf(lunch, electricity, water, internet).map { it.paid })
        assertEquals(listOf(Kind.DEFAULT, Kind.UPCOMING, Kind.UPCOMING, Kind.SUBSCRIPTION), listOf(lunch, electricity, water, internet).map { it.kind })
        assertEquals(listOf(null, "2026-12-28", "2026-12-02", "2026-12-30"), listOf(lunch, electricity, water, internet).map { it.dueDate?.toString() })
        assertEquals("2027-01-30", result.book.details.getValue(internet.id).repeat!!.next.toString())
        assertEquals(-1_000, result.book.ledger.balance(lunch.sourceId))
    }

    @Test
    fun `only the last line of a series that goes on repeats`() {
        val file = file(
            """
            date,amount,frequency,notes
            2026-10-01,-9,Monthly,Kos
            2026-12-01,-9,Monthly,Kos
            2026-11-01,-9,Monthly,Kos
            2025-01-01,-5,Monthly,Old gym
            2025-02-01,-5,Monthly,Old gym
            """,
        )
        val result = file.convert(file.guess(), today)!!
        assertEquals(List(5) { Kind.REPEATING }, result.book.ledger.transactions.map { it.kind })
        val schedules = result.book.details.filterValues { it.repeat != null }
        assertEquals(setOf(2L), schedules.keys)
        assertEquals("2027-01-01", schedules.getValue(2).repeat!!.next.toString())
        assertEquals(listOf(null, 1L, 1L, null, null), result.book.details.values.map { it.series })
    }

    @Test
    fun `a loan in the wrong direction is reported`() {
        val file = file("date,amount,kind,person\n2026-01-01,-5,lent,Rani\n2026-01-01,5,lent,Rani\n2026-01-01,5,borrowed,Budi")
        val result = file.convert(file.guess(), today)!!
        assertEquals(listOf(3 to LeftOut.WRONG_DIRECTION), result.leftOut)
        assertEquals(listOf("Rani", "Budi"), result.book.details.values.map { it.person })
    }

    @Test
    fun `answers survive a change of another column`() {
        val file = file("date,amount,type,a,b\n03/04/2026,5.00,x,1,2\n05/06/2026,6.00,y,1,2")
        val answered = file.withColumns(file.guess().columns + (ForeignField.TYPE to 2))
            .let { it.copy(dateOrder = DateOrder.DAY_FIRST, types = it.types + ("x" to RowType.INCOME)) }
        val changed = file.withColumns(answered.columns + (ForeignField.NOTES to 3), before = answered)
        assertEquals(DateOrder.DAY_FIRST, changed.dateOrder)
        assertEquals(RowType.INCOME, changed.types["x"])
        assertNull(file.withColumns(answered.columns + (ForeignField.DATE to 3), before = answered).dateOrder)
    }

    /** How one app writes balances: the first one, a correction and both sides of a transfer are all "corrections". */
    @Test
    fun `balances and transfers don't count as income or spending`() {
        val file = file(
            """
            account,amount,title,note,date,income,type,category name
            BCA,-20000.0,,"Updated Total Balance
            BCA: Rp525.000",2026-03-01 08:00:00.000,false,null,Balance Correction
            BCA,500000.0,,"Updated Total Balance
            BCA: Rp500.000",2026-01-01 08:00:00.000,true,null,Balance Correction
            BCA,-45000.0,Lunch,,2026-01-02 12:00:00.000,false,null,Food
            BCA,-100000.0,BCA Transfer Out,"Transferred Balance
            BCA → Cash",2026-02-01 08:00:00.000,false,null,Balance Correction
            Cash,100000.0,Cash Transfer In,"Transferred Balance
            BCA → Cash",2026-02-01 08:00:01.000,true,null,Balance Correction
            Cash,-7000.0,Old Transfer Out,"Transferred Balance
            Cash → Closed",2026-02-02 08:00:00.000,false,null,Balance Correction
            BCA,1000000.0,Salary,,2026-01-25 08:00:00.000,true,null,Salary
            """,
        )
        val result = file.convert(file.guess(), today)!!
        val ledger = result.book.ledger
        assertEquals(emptyList(), result.leftOut)
        assertEquals(mapOf("BCA" to 50_000_000L), result.startingBalances)
        assertEquals(
            listOf(
                Kind.CORRECTION to Direction.EXPENSE, Kind.DEFAULT to Direction.EXPENSE, Kind.DEFAULT to Direction.TRANSFER,
                // The other side isn't in the file, so the balance is all that is known.
                Kind.CORRECTION to Direction.EXPENSE, Kind.DEFAULT to Direction.INCOME,
            ),
            ledger.transactions.map { it.kind to it.direction },
        )
        assertEquals(mapOf("BCA" to 133_500_000L, "Cash" to 9_300_000L), ledger.sources.associate { result.book.sourceNames.getValue(it.id) to ledger.balance(it.id) })
        assertEquals(100_000_000L, ledger.total(Direction.INCOME))
        assertEquals(4_500_000L, ledger.total(Direction.EXPENSE))
        assertEquals(listOf("Food", "Salary"), result.book.categoryNames.values.toList())
    }

    @Test
    fun `more decimals than the currency has are rounded`() {
        val file = file("date,amount\n2026-01-01,-12345.678\n2026-01-02,-0.30000000000000004\n2026-01-03,-5.5")
        assertEquals(listOf(1_234_568L, 30L, 550L), file.convert(file.guess())!!.book.ledger.transactions.map { it.amount })
        val only = file("date,amount\n2026-01-01,12345.678")
        assertEquals(1_234_568L, only.convert(only.guess())!!.book.ledger.transactions.single().amount)
        // One point before three digits still means two things, so it isn't decided here.
        assertNull(NumberStyle.POINT.read("1.005", 2))
    }
}
