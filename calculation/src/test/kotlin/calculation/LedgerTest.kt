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
    private val groceries = 1L
    private val games = 2L
    private val day = LocalDate.of(2026, 12, 10)
    private val start = Ledger.EMPTY.ok { addSource(Source(bank, 100_00)) }.ok { addSource(Source(cash, 0)) }
        .ok { addCategory(groceries) }.ok { addCategory(games) }
        .ok { addBudget(BudgetPost(food, 100_00, LocalDate.of(2026, 1, 31), rule = CategoryRule.Only(setOf(groceries)))) }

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
        assertEquals(listOf(0L, 0L), listOf(l.total(Direction.INCOME), l.total(Direction.EXPENSE)))
    }

    @Test fun `upcoming bill counts only once paid`() {
        val bill = Transaction(1, 20_00, Direction.EXPENSE, bank, day, Kind.UPCOMING, groceries, dueDate = day.plusDays(3), budgetPostId = food, paid = false)
        val period = start.budgets.single().periodOn(day)!!
        val unpaid = start.ok { add(bill) }
        assertEquals(listOf(100_00L, 0L, 0L), listOf(unpaid.balance(bank), unpaid.total(Direction.EXPENSE), unpaid.budgetSpent(food, period)))
        assertEquals(listOf(false, true), listOf(bill.isOverdue(day.plusDays(3)), bill.isOverdue(day.plusDays(4))))
        val paid = unpaid.ok { update(bill.copy(paid = true)) }
        assertEquals(listOf(80_00L, 20_00L, 20_00L), listOf(paid.balance(bank), paid.total(Direction.EXPENSE), paid.budgetSpent(food, period)))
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
        assertEquals(listOf(0L, 0L), listOf(l.total(Direction.INCOME), l.total(Direction.EXPENSE)))
        assertEquals(listOf(20_00L, 50_00L), listOf(l.total(Direction.INCOME, includeLoans = true), l.total(Direction.EXPENSE, includeLoans = true)))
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

    @Test fun `post starting on the 31st uses the last day of short months, then returns to the 31st`() {
        val post = BudgetPost(1, 1, LocalDate.of(2027, 1, 31), end = LocalDate.of(2027, 5, 10))
        val february = DateRange(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31))
        assertEquals(february, post.periodOn(LocalDate.of(2027, 2, 28)))
        assertEquals(february, post.periodOn(LocalDate.of(2027, 3, 30)))
        assertEquals(LocalDate.of(2027, 5, 11), post.periodOn(LocalDate.of(2027, 5, 10))?.endExclusive)
        assertEquals(listOf(null, null), listOf(post.periodOn(LocalDate.of(2027, 1, 30)), post.periodOn(LocalDate.of(2027, 5, 11))))
    }

    @Test fun `budget post takes only the categories it accepts`() {
        val expense = Transaction(1, 5_00, Direction.EXPENSE, bank, day, categoryId = games, budgetPostId = food)
        assertRefused(Refusal.CATEGORY_NOT_ACCEPTED, start.add(expense))
        val l = start.ok { add(expense.copy(categoryId = groceries)) }.ok { add(expense.copy(id = 2, budgetPostId = null)) }
        assertEquals(mapOf<Long?, Long>(groceries to 5_00, games to 5_00), l.totalByCategory(Direction.EXPENSE))
        assertEquals(mapOf<Long?, Long>(food to 5_00, null to 5_00), l.spendingByBudget())
        assertRefused(Refusal.CATEGORY_NOT_ACCEPTED, l.updateBudget(l.budgets.single().copy(rule = CategoryRule.Only(setOf(games)))))
        assertRefused(Refusal.CATEGORY_IN_USE, l.deleteCategory(games))
        assertRefused(Refusal.BUDGET_IN_USE, l.deleteBudget(food))
    }

    @Test fun `percent used is rounded down`() {
        val post = start.budgets.single()
        assertEquals(listOf(99L, 100L, 150L), listOf(post.percentUsed(99_99), post.percentUsed(100_00), post.percentUsed(150_00)))
    }

    @Test fun `load accepts repayments listed before their loan and keeps the order`() {
        val txs = listOf(repay(2, 1, 5), lend(1, 5))
        assertEquals(txs, Ledger.EMPTY.ok { Ledger.load(start.sources, emptyList(), emptyList(), txs) }.transactions)
    }

    @Test fun `amounts over the limit are refused and overflow throws`() {
        assertRefused(Refusal.AMOUNT_TOO_LARGE, start.add(Transaction(1, Ledger.MAX_AMOUNT + 1, Direction.INCOME, bank, day)))
        val huge = (1L..9_300L).map { Transaction(it, Ledger.MAX_AMOUNT, Direction.INCOME, bank, day) }
        val l = Ledger.EMPTY.ok { Ledger.load(start.sources, emptyList(), emptyList(), huge) }
        assertFailsWith<ArithmeticException> { l.balance(bank) }
        assertTrue(l.transactions.size == 9_300)
    }
}
