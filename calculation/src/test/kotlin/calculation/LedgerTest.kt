package calculation

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LedgerTest {
    private val bank = 1L
    private val cash = 2L
    private val food = 7L
    private val day = LocalDate.of(2026, 12, 10)
    private val start = Ledger.EMPTY.ok { addSource(Source(bank, 100_00)) }.ok { addSource(Source(cash, 0)) }

    private fun Ledger.ok(change: Ledger.() -> Change): Ledger = when (val c = change()) {
        is Change.Accepted -> c.ledger
        is Change.Refused -> error("Refused: ${c.reason}")
    }

    private fun assertRefused(reason: Refusal, change: Change) = assertEquals(Change.Refused(reason), change)

    private fun lend(id: Long, amount: Long) = Transaction(id, amount, Direction.EXPENSE, bank, day, Kind.LENT)
    private fun repay(id: Long, loan: Long, amount: Long) =
        Transaction(id, amount, Direction.INCOME, bank, day, Kind.REPAYMENT, loanId = loan)

    @Test fun `transfer moves money but is not income or spending`() {
        val l = start.ok { add(Transaction(1, 30_00, Direction.TRANSFER, bank, day, toSourceId = cash)) }
        assertEquals(listOf(70_00L, 30_00L, 100_00L), listOf(l.balance(bank), l.balance(cash), l.netWorth()))
        assertEquals(listOf(0L, 0L), listOf(l.incomeTotal(), l.spendingTotal()))
    }

    @Test fun `upcoming bill counts only once paid`() {
        val bill = Transaction(1, 20_00, Direction.EXPENSE, bank, day, Kind.UPCOMING, budgetPostId = food, paid = false)
        val period = BudgetPeriod.containing(day, 1)
        val unpaid = start.ok { add(bill) }
        assertEquals(listOf(100_00L, 0L, 0L), listOf(unpaid.balance(bank), unpaid.spendingTotal(), unpaid.budgetSpent(food, period)))
        val paid = unpaid.ok { update(bill.copy(paid = true)) }
        assertEquals(listOf(80_00L, 20_00L, 20_00L), listOf(paid.balance(bank), paid.spendingTotal(), paid.budgetSpent(food, period)))
    }

    @Test fun `loan is repaid in parts and never beyond its amount`() {
        val l = start.ok { add(lend(1, 50_00)) }.ok { add(repay(2, 1, 20_00)) }
        assertEquals(30_00, l.outstanding(1))
        assertRefused(Refusal.MORE_THAN_LOAN, l.add(repay(3, 1, 30_01)))
        assertRefused(Refusal.MORE_THAN_LOAN, l.update(lend(1, 19_99)))
        assertRefused(Refusal.LOAN_HAS_REPAYMENTS, l.delete(1))
        assertEquals(0, l.ok { add(repay(3, 1, 30_00)) }.outstanding(1))
    }

    @Test fun `loan setting changes totals but not balances`() {
        val l = start.ok { add(lend(1, 50_00)) }.ok { add(repay(2, 1, 20_00)) }
        assertEquals(listOf(0L, 0L), listOf(l.incomeTotal(), l.spendingTotal()))
        assertEquals(listOf(20_00L, 50_00L), listOf(l.incomeTotal(includeLoans = true), l.spendingTotal(includeLoans = true)))
        assertEquals(70_00, l.balance(bank))
    }

    @Test fun `lending, borrowing and repaying leave net worth alone`() {
        val lent = start.ok { add(lend(1, 50_00)) }
        assertEquals(listOf(50_00L, 100_00L), listOf(lent.balance(bank), lent.netWorth()))
        val partlyRepaid = lent.ok { add(repay(2, 1, 20_00)) }
        assertEquals(listOf(70_00L, 100_00L), listOf(partlyRepaid.balance(bank), partlyRepaid.netWorth()))
        val borrowed = start.ok { add(Transaction(1, 40_00, Direction.INCOME, bank, day, Kind.BORROWED)) }
        assertEquals(listOf(140_00L, 100_00L), listOf(borrowed.balance(bank), borrowed.netWorth()))
    }

    @Test fun `source in use cannot be deleted`() {
        val l = start.ok { add(Transaction(1, 1, Direction.TRANSFER, bank, day, toSourceId = cash)) }
        assertRefused(Refusal.SOURCE_IN_USE, l.deleteSource(cash))
        assertEquals(1, start.ok { deleteSource(cash) }.sources.size)
    }

    @Test fun `period starting on the 31st uses the last day of short months`() {
        val expected = BudgetPeriod(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31))
        assertEquals(expected, BudgetPeriod.containing(LocalDate.of(2027, 2, 28), 31))
        assertEquals(expected, BudgetPeriod.containing(LocalDate.of(2027, 3, 30), 31))
        assertEquals(LocalDate.of(2027, 1, 31), BudgetPeriod.containing(LocalDate.of(2027, 2, 27), 31).start)
    }

    @Test fun `load accepts repayments listed before their loan and keeps the order`() {
        val txs = listOf(repay(2, 1, 5), lend(1, 5))
        assertEquals(txs, Ledger.EMPTY.ok { Ledger.load(start.sources, txs) }.transactions)
    }

    @Test fun `amounts over the limit are refused and overflow throws`() {
        assertRefused(Refusal.AMOUNT_TOO_LARGE, start.add(Transaction(1, Ledger.MAX_AMOUNT + 1, Direction.INCOME, bank, day)))
        val huge = (1L..9_300L).map { Transaction(it, Ledger.MAX_AMOUNT, Direction.INCOME, bank, day) }
        val l = Ledger.EMPTY.ok { Ledger.load(start.sources, huge) }
        assertFailsWith<ArithmeticException> { l.balance(bank) }
        assertTrue(l.transactions.size == 9_300)
    }
}
