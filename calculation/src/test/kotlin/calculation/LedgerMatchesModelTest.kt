package calculation

import LedgerModel.Option
import LedgerModel.__default as Model
import dafny.DafnySequence
import dafny.TypeDescriptor
import java.math.BigInteger
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private typealias MLedger = LedgerModel.Ledger
private typealias MTx = LedgerModel.Tx
private typealias MSource = LedgerModel.Source
private typealias MDate = LedgerModel.Date

/**
 * Makes the same random changes to the app's Ledger and to the proven Dafny model, and
 * checks that both accept or refuse the same changes and give the same numbers.
 */
class LedgerMatchesModelTest {
    @Test fun `random ledgers match the model`() {
        val outcomes = sortedMapOf<String, Int>()
        repeat(2_000) { seed -> runOne(Random(seed), seed, outcomes) }
        println("Compared changes: $outcomes")
        assertTrue(outcomes.getValue("repayments compared") > 500, "too few repayments: $outcomes")
        // Without plenty of both outcomes for every change, the comparison would prove little.
        for (op in listOf("addSource", "deleteSource", "add", "update", "delete")) for (result in listOf("accepted", "refused")) {
            assertTrue((outcomes["$op $result"] ?: 0) > 500, "too few '$op $result': $outcomes")
        }
    }

    @Test fun `loading matches the model's definition of valid`() {
        val outcomes = IntArray(2)
        repeat(60_000) { seed ->
            val r = Random(seed)
            val sources = List(r.nextInt(1, 4)) { Source(r.nextLong(1, 7), r.nextLong(-50, 50)) }
            val txs = List(r.nextInt(0, 4)) { r.transaction(emptyList()) }
            val valid = Model.Valid(MLedger(sources.toModelSources(), txs.toModelTxs()))
            assertEquals(valid, Ledger.load(sources, txs) is Change.Accepted, "seed $seed: $sources $txs")
            if (txs.isNotEmpty()) outcomes[if (valid) 1 else 0]++
        }
        println("Loaded ledgers with transactions: ${outcomes[1]} valid, ${outcomes[0]} invalid")
        assertTrue(outcomes.all { it > 1_000 })
    }

    @Test fun `every date and start day gives the model's period`() {
        var date = LocalDate.of(2023, 12, 1)
        while (date < LocalDate.of(2028, 4, 1)) {
            for (startDay in 1..31) {
                val p = BudgetPeriod.containing(date, startDay)
                assertEquals(Model.PeriodStart(date.toModel(), startDay.big), p.start.toModel(), "$date, day $startDay")
                assertEquals(Model.PeriodEnd(date.toModel(), startDay.big), p.endExclusive.toModel(), "$date, day $startDay")
            }
            date = date.plusDays(1)
        }
    }

    private fun runOne(r: Random, seed: Int, outcomes: MutableMap<String, Int>) {
        var app = Ledger.EMPTY
        var model = MLedger(emptyList<Source>().toModelSources(), emptyList<Transaction>().toModelTxs())
        repeat(45) { step ->
            val where = "seed $seed, step $step"
            // Start with a few sources, so that most later changes have something to work with.
            val (op, change, expected) = when (if (step < 5) 0 else r.nextInt(20)) {
                0, 1 -> Source(r.nextLong(1, 7), r.nextLong(-500, 500)).let {
                    Triple("addSource", app.addSource(it), Model.AddSource(model, it.toModel()))
                }
                2 -> r.nextLong(1, 7).let { Triple("deleteSource", app.deleteSource(it), Model.DeleteSource(model, it.big)) }
                3, 4 -> (app.transactions.randomOrNull(r)?.id?.takeIf { r.nextInt(4) > 0 } ?: r.nextLong(1, 16)).let { Triple("delete", app.delete(it), Model.DeleteTx(model, it.big)) }
                in 5..9 -> r.edit(app.transactions).let { Triple("update", app.update(it), Model.UpdateTx(model, it.toModel())) }
                else -> r.transaction(app.transactions).let { Triple("add", app.add(it), Model.AddTx(model, it.toModel())) }
            }
            assertEquals(expected.is_Some, change is Change.Accepted, "$where: $op gave $change on ${app.transactions}")
            outcomes.merge("$op ${if (expected.is_Some) "accepted" else "refused"}", 1, Int::plus)
            if (change is Change.Accepted) {
                app = change.ledger
                model = expected.dtor_value()
            }
            assertEquals(model.dtor_sources(), app.sources.toModelSources(), where)
            assertEquals(model.dtor_txs(), app.transactions.toModelTxs(), where)
            compareNumbers(app, model, r, where)
            if (op == "add" && change is Change.Accepted && app.transactions.last().loanId != null) {
                outcomes.merge("repayments compared", 1, Int::plus)
            }
        }
    }

    private fun compareNumbers(app: Ledger, model: MLedger, r: Random, where: String) {
        val txs = model.dtor_txs()
        for (s in app.sources) assertEquals(Model.Balance(txs, s.toModel()), app.balance(s.id).big, "$where: balance ${s.id}")
        assertEquals(Model.NetWorth(model), app.netWorth().big, "$where: net worth")
        for (t in app.transactions) if (t.isLoan) {
            assertEquals(Model.Outstanding(txs, t.toModel()), app.outstanding(t.id).big, "$where: outstanding ${t.id}")
        }
        val period = BudgetPeriod.containing(r.date(), r.nextInt(1, 32))
        for (loans in listOf(false, true)) {
            assertEquals(Model.IncomeTotal(txs, loans), app.incomeTotal(loans).big, "$where: income")
            assertEquals(Model.SpendingTotal(txs, loans), app.spendingTotal(loans).big, "$where: spending")
            for (post in 1L..2L) assertEquals(
                Model.BudgetSpent(txs, post.big, period.start.toModel(), period.endExclusive.toModel(), loans),
                app.budgetSpent(post, period, loans).big, "$where: budget $post in $period",
            )
        }
    }

    // ---------- Random data. Small ranges, so ids collide and limits are hit often. ----------

    private fun Random.date(): LocalDate = LocalDate.of(2024, 1, 15).plusDays(nextLong(0, 75))

    /** Usually sensible, sometimes with fields that don't fit together. */
    private fun Random.transaction(existing: List<Transaction>): Transaction {
        val loan = existing.filter { it.isLoan }.randomOrNull(this)
        val kind = if (loan != null && nextInt(3) == 0) Kind.REPAYMENT else Kind.entries.random(this)
        val direction = when (kind) {
            Kind.LENT -> Direction.EXPENSE
            Kind.BORROWED -> Direction.INCOME
            Kind.REPAYMENT -> if (loan?.kind == Kind.LENT) Direction.INCOME else Direction.EXPENSE
            else -> Direction.entries.random(this)
        }
        val sensible = Transaction(
            id = nextLong(1, 16),
            amount = nextLong(1, if (kind == Kind.REPAYMENT) 40 else 100),
            direction = direction,
            sourceId = nextLong(1, 5),
            date = date(),
            kind = kind,
            toSourceId = if (direction == Direction.TRANSFER) nextLong(1, 5) else null,
            loanId = if (kind == Kind.REPAYMENT) loan?.id ?: nextLong(1, 16) else null,
            budgetPostId = if (direction == Direction.EXPENSE && nextBoolean()) nextLong(1, 3) else null,
            paid = kind != Kind.UPCOMING || nextBoolean(),
        )
        return if (nextInt(5) == 0) mutate(sensible) else sensible
    }

    private fun Random.edit(existing: List<Transaction>): Transaction {
        val current = existing.randomOrNull(this) ?: return transaction(existing)
        return if (nextInt(3) == 0) transaction(existing).copy(id = current.id) else mutate(current)
    }

    private fun Random.mutate(t: Transaction): Transaction = when (nextInt(9)) {
        0 -> t.copy(amount = nextLong(-1, 100))
        1 -> t.copy(direction = Direction.entries.random(this))
        2 -> t.copy(kind = Kind.entries.random(this))
        3 -> t.copy(sourceId = nextLong(1, 7))
        4 -> t.copy(toSourceId = if (nextBoolean()) null else nextLong(1, 7))
        5 -> t.copy(loanId = if (nextBoolean()) null else nextLong(1, 16))
        6 -> t.copy(budgetPostId = if (nextBoolean()) null else nextLong(1, 3))
        7 -> t.copy(paid = !t.paid)
        else -> t.copy(date = date())
    }

    // ---------- Conversion to the model's types ----------

    private val Number.big: BigInteger get() = BigInteger.valueOf(toLong())

    private fun Long?.toModel(): Option<BigInteger> =
        if (this == null) Option.create_None(TypeDescriptor.BIG_INTEGER) else Option.create_Some(TypeDescriptor.BIG_INTEGER, big)

    private fun LocalDate.toModel() = MDate(year.big, monthValue.big, dayOfMonth.big)
    private fun Source.toModel() = MSource(id.big, openingBalance.big)
    private fun Transaction.toModel() = MTx(
        id.big, amount.big,
        when (direction) {
            Direction.INCOME -> LedgerModel.Direction.create_Income()
            Direction.EXPENSE -> LedgerModel.Direction.create_Expense()
            Direction.TRANSFER -> LedgerModel.Direction.create_Transfer()
        },
        when (kind) {
            Kind.DEFAULT -> LedgerModel.Kind.create_Default()
            Kind.UPCOMING -> LedgerModel.Kind.create_Upcoming()
            Kind.SUBSCRIPTION -> LedgerModel.Kind.create_Subscription()
            Kind.LENT -> LedgerModel.Kind.create_Lent()
            Kind.BORROWED -> LedgerModel.Kind.create_Borrowed()
            Kind.REPAYMENT -> LedgerModel.Kind.create_Repayment()
        },
        sourceId.big, toSourceId.toModel(), loanId.toModel(), budgetPostId.toModel(), date.toModel(), paid,
    )

    private fun List<Source>.toModelSources(): DafnySequence<out MSource> =
        DafnySequence.fromList(MSource._typeDescriptor(), map { it.toModel() })
    private fun List<Transaction>.toModelTxs(): DafnySequence<out MTx> =
        DafnySequence.fromList(MTx._typeDescriptor(), map { it.toModel() })
}
