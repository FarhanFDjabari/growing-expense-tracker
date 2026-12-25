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
private typealias MBudget = LedgerModel.Budget
private typealias MDate = LedgerModel.Date

/**
 * Makes the same random changes to the app's Ledger and to the proven Dafny model, and
 * checks that both accept or refuse the same changes and give the same numbers.
 */
class LedgerMatchesModelTest {
    @Test fun `random ledgers match the model`() {
        val outcomes = sortedMapOf<String, Int>()
        repeat(2_500) { seed -> runOne(Random(seed), seed, outcomes) }
        println("Compared changes: $outcomes")
        assertTrue(outcomes.getValue("repayments compared") > 500, "too few repayments: $outcomes")
        assertTrue(outcomes.getValue("budget expenses compared") > 500, "too few budget expenses: $outcomes")
        // Without plenty of both outcomes for every change, the comparison would prove little.
        val ops = listOf(
            "addSource", "updateSource", "deleteSource", "addCategory", "deleteCategory",
            "addBudget", "updateBudget", "deleteBudget", "add", "update", "delete",
        )
        for (op in ops) for (result in listOf("accepted", "refused")) {
            assertTrue((outcomes["$op $result"] ?: 0) > 500, "too few '$op $result': $outcomes")
        }
    }

    @Test fun `loading matches the model's definition of valid`() {
        val outcomes = IntArray(2)
        repeat(60_000) { seed ->
            val r = Random(seed)
            val sources = List(r.nextInt(1, 4)) { Source(r.nextLong(1, 7), r.nextLong(-50, 50)) }
            val categories = List(r.nextInt(1, 4)) { r.nextLong(1, 5) }
            val budgets = List(r.nextInt(0, 3)) { r.budget() }
            val txs = List(r.nextInt(0, 4)) { r.transaction(Ledger.EMPTY) }
            val valid = Model.Valid(MLedger(sources.toModelSources(), categories.toModelIds(), budgets.toModelBudgets(), txs.toModelTxs()))
            val loaded = Ledger.load(sources, categories, budgets, txs)
            assertEquals(valid, loaded is Change.Accepted, "seed $seed: $loaded $sources $categories $budgets $txs")
            // Loading takes a shorter way than adding one by one, and must end the same, with the same reason.
            var added: Change = Change.Accepted(Ledger.EMPTY)
            fun step(next: (Ledger) -> Change) = (added as? Change.Accepted)?.let { added = next(it.ledger) }
            sources.forEach { step { l -> l.addSource(it) } }
            categories.forEach { step { l -> l.addCategory(it) } }
            budgets.forEach { step { l -> l.addBudget(it) } }
            txs.sortedBy { it.loanId != null }.forEach { step { l -> l.add(it) } }
            assertEquals((added as? Change.Refused)?.reason, (loaded as? Change.Refused)?.reason, "seed $seed")
            if (txs.isNotEmpty()) outcomes[if (valid) 1 else 0]++
        }
        println("Loaded ledgers with transactions: ${outcomes[1]} valid, ${outcomes[0]} invalid")
        assertTrue(outcomes.all { it > 500 })
    }

    @Test fun `every date gives the model's budget period`() {
        val firstDay = LocalDate.of(2023, 12, 1)
        for (offset in 0L..100L) for (cycle in BudgetCycle.entries) for (length in listOf(null, 0L, 45L, 800L)) {
            val start = firstDay.plusDays(offset)
            if (cycle == BudgetCycle.ONCE && length == null) continue // Never accepted.
            val post = BudgetPost(1, 1, start, length?.let(start::plusDays), cycle)
            val model = post.toModel()
            var date = start.minusDays(2)
            while (date < start.plusDays(1_600)) {
                val period = post.periodOn(date)
                assertEquals(Model.Runs(model, date.toModel()), period != null, "$post on $date")
                if (period != null) {
                    assertEquals(Model.PeriodStart(model, date.toModel()), period.start.toModel(), "$post on $date")
                    assertEquals(Model.PeriodEnd(model, date.toModel()), period.endExclusive.toModel(), "$post on $date")
                }
                date = date.plusDays(1)
            }
        }
    }

    private fun runOne(r: Random, seed: Int, outcomes: MutableMap<String, Int>) {
        var app = Ledger.EMPTY
        var model = MLedger(
            emptyList<Source>().toModelSources(), emptyList<Long>().toModelIds(),
            emptyList<BudgetPost>().toModelBudgets(), emptyList<Transaction>().toModelTxs(),
        )
        repeat(50) { step ->
            val where = "seed $seed, step $step"
            // Start with a few sources, categories and budget posts, so later changes have something to work with.
            val choice = if (step < 9) step / 3 else r.nextInt(3, 32)
            val (op, change, expected) = when (choice) {
                0, 3 -> r.source().let { Triple("addSource", app.addSource(it), Model.AddSource(model, it.toModel())) }
                1, 4 -> r.nextLong(1, 5).let { Triple("addCategory", app.addCategory(it), Model.AddCategory(model, it.big)) }
                2, 5 -> r.budget().let { Triple("addBudget", app.addBudget(it), Model.AddBudget(model, it.toModel())) }
                6 -> r.source().let { Triple("updateSource", app.updateSource(it), Model.UpdateSource(model, it.toModel())) }
                7 -> r.nextLong(1, 7).let { Triple("deleteSource", app.deleteSource(it), Model.DeleteSource(model, it.big)) }
                8 -> r.nextLong(1, 5).let { Triple("deleteCategory", app.deleteCategory(it), Model.DeleteCategory(model, it.big)) }
                9, 10 -> r.budget().let { Triple("updateBudget", app.updateBudget(it), Model.UpdateBudget(model, it.toModel())) }
                11 -> r.nextLong(1, 4).let { Triple("deleteBudget", app.deleteBudget(it), Model.DeleteBudget(model, it.big)) }
                in 12..14 -> (app.transactions.randomOrNull(r)?.id?.takeIf { r.nextInt(4) > 0 } ?: r.nextLong(1, 16)).let {
                    Triple("delete", app.delete(it), Model.DeleteTx(model, it.big))
                }
                in 15..20 -> r.edit(app).let { Triple("update", app.update(it), Model.UpdateTx(model, it.toModel())) }
                else -> r.transaction(app).let { Triple("add", app.add(it), Model.AddTx(model, it.toModel())) }
            }
            assertEquals(expected.is_Some, change is Change.Accepted, "$where: $op gave $change on ${app.budgets} ${app.transactions}")
            outcomes.merge("$op ${if (expected.is_Some) "accepted" else "refused"}", 1, Int::plus)
            if (change is Change.Accepted) {
                app = change.ledger
                model = expected.dtor_value()
                if (op == "add") app.transactions.last().let {
                    if (it.loanId != null) outcomes.merge("repayments compared", 1, Int::plus)
                    if (it.budgetPostId != null) outcomes.merge("budget expenses compared", 1, Int::plus)
                }
            }
            assertEquals(model.dtor_sources(), app.sources.toModelSources(), where)
            assertEquals(model.dtor_categories(), app.categories.toModelIds(), where)
            assertEquals(model.dtor_budgets(), app.budgets.toModelBudgets(), where)
            assertEquals(model.dtor_txs(), app.transactions.toModelTxs(), where)
            compareNumbers(app, model, r, where)
        }
    }

    private fun compareNumbers(app: Ledger, model: MLedger, r: Random, where: String) {
        val txs = model.dtor_txs()
        val day = r.date()
        val untilDay = Model.UpTo(txs, day.plusDays(1).toModel())
        for (s in app.sources) {
            assertEquals(Model.Balance(txs, s.toModel()), app.balance(s.id).big, "$where: balance ${s.id}")
            assertEquals(Model.Balance(untilDay, s.toModel()), app.balanceOn(s.id, day).big, "$where: balance ${s.id} on $day")
        }
        assertEquals(Model.NetWorth(model), app.netWorth().big, "$where: net worth")
        assertEquals(Model.NetWorthAt(model, day.plusDays(1).toModel()), app.netWorthOn(day).big, "$where: net worth on $day")
        for (t in app.transactions) {
            assertEquals(Model.Overdue(t.toModel(), day.toModel()), t.isOverdue(day), "$where: overdue ${t.id} on $day")
            if (t.isLoan) assertEquals(Model.Outstanding(txs, t.toModel()), app.outstanding(t.id).big, "$where: outstanding ${t.id}")
        }
        val range = DateRange(day, day.plusDays(r.nextLong(0, 60)))
        val dated = Model.During(txs, range.start.toModel(), range.endExclusive.toModel())
        for (loans in listOf(false, true)) for ((within, modelTxs) in listOf(null to txs, range to dated)) {
            assertEquals(Model.IncomeTotal(modelTxs, loans), app.total(Direction.INCOME, within, loans).big, "$where: income $within")
            assertEquals(Model.SpendingTotal(modelTxs, loans), app.total(Direction.EXPENSE, within, loans).big, "$where: spending $within")
            assertEquals(0, app.total(Direction.TRANSFER, within, loans))
            for (direction in listOf(Direction.INCOME, Direction.EXPENSE)) {
                val groups = app.totalByCategory(direction, within, loans)
                for (key in app.categories + null) assertEquals(
                    Model.GroupTotal(modelTxs, key.toModel(), direction.toModel(), loans),
                    (groups[key] ?: 0L).big, "$where: category $key $within",
                )
            }
        }
        for (post in app.budgets) {
            val period = post.periodOn(day) ?: continue
            for (loans in listOf(false, true)) assertEquals(
                Model.BudgetSpent(txs, post.toModel(), period.start.toModel(), period.endExclusive.toModel(), loans),
                app.budgetSpent(post.id, period, loans).big, "$where: budget ${post.id} in $period",
            )
        }
    }

    // ---------- Random data. Small ranges, so ids collide and limits are hit often. ----------

    private fun Random.date(): LocalDate = LocalDate.of(2024, 1, 15).plusDays(nextLong(0, 75))

    private fun Random.source() = Source(nextLong(1, 7), nextLong(-500, 500))

    private fun Random.budget(): BudgetPost {
        val start = date().minusDays(nextLong(0, 40))
        val ids = List(nextInt(1, 3)) { nextLong(1, 5) }.toSet()
        return BudgetPost(
            id = nextLong(1, 4),
            limit = nextLong(if (nextInt(6) == 0) -1 else 1, 100),
            start = start,
            end = if (nextInt(2) == 0) start.plusDays(nextLong(-10, 100)) else null,
            cycle = BudgetCycle.entries.random(this),
            rule = when (nextInt(6)) {
                2, 3 -> CategoryRule.Chosen
                0 -> CategoryRule.Only(ids)
                1 -> CategoryRule.Except(ids)
                else -> CategoryRule.Every
            },
        )
    }

    /** Usually sensible, sometimes with fields that don't fit together. */
    private fun Random.transaction(ledger: Ledger): Transaction {
        val loan = ledger.transactions.filter { it.isLoan }.randomOrNull(this)
        val kind = if (loan != null && nextInt(3) == 0) Kind.REPAYMENT else Kind.entries.random(this)
        val direction = when (kind) {
            Kind.LENT -> Direction.EXPENSE
            Kind.BORROWED -> Direction.INCOME
            Kind.REPAYMENT -> if (loan?.kind == Kind.LENT) Direction.INCOME else Direction.EXPENSE
            Kind.CORRECTION -> if (nextBoolean()) Direction.INCOME else Direction.EXPENSE
            else -> Direction.entries.random(this)
        }
        // Mostly things that exist in the ledger, otherwise any small id.
        fun pick(ids: List<Long>, until: Long) = ids.randomOrNull(this)?.takeIf { nextInt(10) > 0 } ?: nextLong(1, until)
        val sources = ledger.sources.map { it.id }
        val category = if (nextInt(4) == 0) null else pick(ledger.categories, 5)
        val fittingPosts = ledger.budgets.filter { it.rule == CategoryRule.Chosen }.map { it.id }
        val sensible = Transaction(
            id = nextLong(1, 26),
            amount = nextLong(1, if (kind == Kind.REPAYMENT) 40 else 100),
            direction = direction,
            sourceId = pick(sources, 5),
            date = date(),
            kind = kind,
            categoryId = category,
            dueDate = if (kind == Kind.UPCOMING || kind == Kind.SUBSCRIPTION) date() else null,
            toSourceId = if (direction == Direction.TRANSFER) pick(sources, 5) else null,
            loanId = if (kind == Kind.REPAYMENT) loan?.id ?: nextLong(1, 16) else null,
            budgetPostId = if (direction == Direction.EXPENSE && kind != Kind.CORRECTION && nextBoolean()) pick(fittingPosts, 4) else null,
            paid = (kind != Kind.UPCOMING && kind != Kind.SUBSCRIPTION) || nextBoolean(),
        )
        return if (nextInt(5) == 0) mutate(sensible) else sensible
    }

    private fun Random.edit(ledger: Ledger): Transaction {
        val current = ledger.transactions.randomOrNull(this) ?: return transaction(ledger)
        return if (nextInt(3) == 0) transaction(ledger).copy(id = current.id) else mutate(current)
    }

    private fun Random.mutate(t: Transaction): Transaction = when (nextInt(11)) {
        0 -> t.copy(amount = nextLong(-1, 100))
        1 -> t.copy(direction = Direction.entries.random(this))
        2 -> t.copy(kind = Kind.entries.random(this))
        3 -> t.copy(sourceId = nextLong(1, 7))
        4 -> t.copy(toSourceId = if (nextBoolean()) null else nextLong(1, 7))
        5 -> t.copy(loanId = if (nextBoolean()) null else nextLong(1, 16))
        6 -> t.copy(budgetPostId = if (nextBoolean()) null else nextLong(1, 4))
        7 -> t.copy(paid = !t.paid)
        8 -> t.copy(categoryId = if (nextInt(3) == 0) null else nextLong(1, 6))
        9 -> t.copy(dueDate = if (nextBoolean()) null else date())
        else -> t.copy(date = date())
    }

    // ---------- Conversion to the model's types ----------

    private val Number.big: BigInteger get() = BigInteger.valueOf(toLong())

    private fun Long?.toModel(): Option<BigInteger> =
        if (this == null) Option.create_None(TypeDescriptor.BIG_INTEGER) else Option.create_Some(TypeDescriptor.BIG_INTEGER, big)

    private fun LocalDate?.toModelOption(): Option<MDate> =
        if (this == null) Option.create_None(MDate._typeDescriptor())
        else Option.create_Some(MDate._typeDescriptor(), MDate(year.big, monthValue.big, dayOfMonth.big))

    private fun Direction.toModel() = when (this) {
        Direction.INCOME -> LedgerModel.Direction.create_Income()
        Direction.EXPENSE -> LedgerModel.Direction.create_Expense()
        Direction.TRANSFER -> LedgerModel.Direction.create_Transfer()
    }

    private fun CategoryRule.toModel() = when (this) {
        CategoryRule.Every -> LedgerModel.Rule.create_Every()
        CategoryRule.Chosen -> LedgerModel.Rule.create_Chosen()
        is CategoryRule.Only -> LedgerModel.Rule.create_Only(categoryIds.toList().toModelIds())
        is CategoryRule.Except -> LedgerModel.Rule.create_Except(categoryIds.toList().toModelIds())
    }

    private fun BudgetCycle.toModel() = when (this) {
        BudgetCycle.MONTHLY -> LedgerModel.Cycle.create_Monthly()
        BudgetCycle.YEARLY -> LedgerModel.Cycle.create_Yearly()
        BudgetCycle.ONCE -> LedgerModel.Cycle.create_Once()
    }

    private fun BudgetPost.toModel() =
        MBudget(id.big, limit.big, rule.toModel(), cycle.toModel(), start.toModel(), end.toModelOption())

    private fun LocalDate.toModel() = MDate(year.big, monthValue.big, dayOfMonth.big)
    private fun Source.toModel() = MSource(id.big, openingBalance.big)
    private fun Transaction.toModel() = MTx(
        id.big, amount.big,
        direction.toModel(),
        when (kind) {
            Kind.DEFAULT -> LedgerModel.Kind.create_Default()
            Kind.UPCOMING -> LedgerModel.Kind.create_Upcoming()
            Kind.SUBSCRIPTION -> LedgerModel.Kind.create_Subscription()
            Kind.REPEATING -> LedgerModel.Kind.create_Repeating()
            Kind.LENT -> LedgerModel.Kind.create_Lent()
            Kind.BORROWED -> LedgerModel.Kind.create_Borrowed()
            Kind.REPAYMENT -> LedgerModel.Kind.create_Repayment()
            Kind.CORRECTION -> LedgerModel.Kind.create_Correction()
        },
        sourceId.big, toSourceId.toModel(), loanId.toModel(), categoryId.toModel(), budgetPostId.toModel(),
        dueDate.toModelOption(), date.toModel(), paid,
    )

    private fun List<Source>.toModelSources(): DafnySequence<out MSource> =
        DafnySequence.fromList(MSource._typeDescriptor(), map { it.toModel() })
    private fun List<Long>.toModelIds(): DafnySequence<out BigInteger> =
        DafnySequence.fromList(TypeDescriptor.BIG_INTEGER, map { it.big })
    private fun List<BudgetPost>.toModelBudgets(): DafnySequence<out MBudget> =
        DafnySequence.fromList(MBudget._typeDescriptor(), map { it.toModel() })
    private fun List<Transaction>.toModelTxs(): DafnySequence<out MTx> =
        DafnySequence.fromList(MTx._typeDescriptor(), map { it.toModel() })
}
