package dev.djabari.growingexpensetracker.transfer

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Change
import calculation.Direction
import calculation.Kind
import calculation.Ledger
import calculation.Source
import calculation.Transaction
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.OwnRate
import dev.djabari.growingexpensetracker.data.Rates
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.data.toRateOrNull
import dev.djabari.growingexpensetracker.data.wholeDigits
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Currency
import kotlin.math.abs
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Something in the file that this app can't hold the way it was. */
enum class ForeignRemark {
    /** Left out. */
    WITHOUT_AMOUNT, INCOME_BUDGETS, ARCHIVED_BUDGETS, BUDGET_PERIODS, CATEGORY_LIMITS, UNKNOWN_CURRENCY, NOT_ACCEPTED,

    /** Imported in another way. */
    SUBCATEGORIES, GOALS, INTERVALS, BUDGET_FILTERS, LOAN_CURRENCIES,
}

class ForeignDatabaseResult(
    val import: Import,
    /** The names of what each remark is about, or how many if they have none. */
    val remarks: Map<ForeignRemark, List<String>>,
    /** Accounts whose balance isn't what it was in the other app. Should be empty, and is shown if it isn't. */
    val different: List<String>,
    /** Budgets that show other spending than in the other app, in any period. Should be empty as well. */
    val differentBudgets: List<String> = emptyList(),
)

/**
 * Reads the database that another expense app saves as a backup. Unlike its CSV, it says which transactions are a transfer, what is
 * still owed, how often something repeats and what a budget counts.
 *
 * Which app and version that is, and what becomes of its data, is in CSV_FORMAT.md. Written from its tables, not from its code.
 */
class ForeignDatabase(private val tables: Map<String, List<Map<String, Any?>>>, private val zone: ZoneId = ZoneId.systemDefault()) {
    private class Row(private val values: Map<String, Any?>) {
        fun text(name: String): String = values[name]?.toString()?.trim().orEmpty()
        fun textOrNull(name: String): String? = text(name).takeIf { it.isNotEmpty() }
        fun number(name: String): Int? = (values[name] as? Number)?.toInt()
        fun flag(name: String): Boolean = number(name) == 1
        fun amount(name: String): BigDecimal = (values[name] as? Number)?.let { if (it is Double && !it.isFinite()) ENDLESS else BigDecimal(it.toString()) } ?: BigDecimal.ZERO
        fun seconds(name: String): Long? = (values[name] as? Number)?.toLong()?.takeIf { it in TIMES }
        /** A list of keys, written as JSON. */
        fun keys(name: String): List<String> = (json(text(name)) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    }

    private fun rows(table: String) = tables[table].orEmpty().map(::Row)
    private fun Row.time(name: String): LocalTime? =
        seconds(name)?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES).unlessMidnight() }
    private fun Row.date(name: String): LocalDate? = seconds(name)?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() }

    private val wallets = rows("wallets").sortedBy { it.number("order") ?: 0 }
    private val options = (rows("app_settings").firstNotNullOfOrNull { json(it.text("settings_j_s_o_n")) } as? JsonObject).orEmpty()

    private val remarks = mutableMapOf<ForeignRemark, MutableList<String>>()
    private fun remark(about: ForeignRemark, name: String) {
        remarks.getOrPut(about) { mutableListOf() } += name
    }

    /** Null if no account has a currency this app knows. Every account keeps its own. [current] is what the app uses now. */
    fun read(current: Settings?): ForeignDatabaseResult? {
        val main = mainCurrency() ?: current?.currency ?: return null
        val decimals = wallets.maxOfOrNull { it.number("decimals") ?: 2 } ?: 2
        val settings = Settings(main, decimals.coerceIn(Settings.LEAST_DECIMALS, Settings.DECIMALS.last), current?.countLoansInTotals == true)
        val currencies = wallets.associate { it.text("wallet_pk") to currency(it.text("currency"), main) }
        val known = wallets.filter { wallet ->
            (currencies[wallet.text("wallet_pk")] != null).also { if (!it) remark(ForeignRemark.UNKNOWN_CURRENCY, wallet.text("name")) }
        }
        fun minor(amount: BigDecimal): Long = if (amount.wholeDigits > 14) (Ledger.MAX_AMOUNT + 1) * amount.signum() else amount.setScale(settings.decimals, RoundingMode.HALF_UP).movePointRight(settings.decimals).toLong()

        val sources = known.withIndex().associate { (i, it) -> it.text("wallet_pk") to i + 1L }
        val categories = Categories()
        val goals = rows("objectives").associateBy { it.text("objective_pk") }
        val budgetRows = budgets()
        val budgetIds = budgetRows.withIndex().associate { (i, it) -> it.text("budget_pk") to i + 1L }
        val chosen = budgetRows.filter { it.flag("added_transactions_only") }.map { it.text("budget_pk") }.toSet()

        val all = rows("transactions").filter { it.text("wallet_fk") in sources }.sortedBy { it.seconds("date_created") ?: 0 }
        val transfers = transfers(all)
        val arrivals = transfers.values.map { it.text("transaction_pk") }.toSet()
        val openings = mutableMapOf<Long, Long>()
        val seen = mutableSetOf<Long>()
        val transactions = mutableListOf<Transaction>()
        val details = mutableMapOf<Long, Details>()
        /** What is still open of the loans that belong together and are in one currency, the oldest first. */
        val open = mutableMapOf<Pair<String, String>, MutableList<Pair<Long, Long>>>()

        fun add(row: Row, amount: Long, direction: Direction, kind: Kind, detail: Details, to: Long? = null, loan: Long? = null, paid: Boolean = true, due: LocalDate? = null, arrived: Long? = null): Long {
            val id = transactions.size + 1L
            val plain = direction != Direction.TRANSFER && kind != Kind.CORRECTION && kind != Kind.REPAYMENT
            val budget = row.textOrNull("shared_reference_budget_pk")?.takeIf { it in chosen && direction == Direction.EXPENSE && kind != Kind.CORRECTION }
            transactions += Transaction(
                id, amount, direction, sources.getValue(row.text("wallet_fk")), (if (detail.skipped) due else null) ?: row.date("date_created") ?: LocalDate.now(zone), kind,
                categoryId = if (plain) categories.idOf(row) else null, toSourceId = to, arrived = arrived, loanId = loan, budgetPostId = budget?.let(budgetIds::get),
                dueDate = due, paid = paid,
                outsideBudgets = if (direction == Direction.EXPENSE && kind != Kind.CORRECTION) budgetRows.filter { it.leavesOut(row) }.map { budgetIds.getValue(it.text("budget_pk")) }.toSet() else emptySet(),
            )
            details[id] = if (paid) detail.copy(time = row.time("date_created")) else detail
            return id
        }

        for (row in all) {
            if (row.text("transaction_pk") in arrivals) continue
            val source = sources.getValue(row.text("wallet_fk"))
            val isFirst = seen.add(source)
            val currency = currencies.getValue(row.text("wallet_fk"))!!
            val signed = minor(row.amount("amount"))
            val amount = abs(signed)
            val direction = if (row.flag("income")) Direction.INCOME else Direction.EXPENSE
            val type = row.number("type")
            val isLoan = type == LENT || type == BORROWED
            val paid = row.flag("paid") || isLoan
            val goal = goals[row.textOrNull("objective_fk")]?.text("name")
            if (goal != null) remark(ForeignRemark.GOALS, goal)
            val notes = listOfNotNull(row.textOrNull("name"), row.textOrNull("note"), goal).distinct().joinToString(" · ")
            if (amount == 0L) {
                remark(ForeignRemark.WITHOUT_AMOUNT, row.text("name"))
                continue
            }
            val skipped = !paid && row.flag("skip_paid")
            // Both change the other date to when it was done.
            val due = (if (paid || skipped) row.date("original_date_due") else null) ?: row.date("date_created") ?: LocalDate.now(zone)
            val kind = when {
                type == SUBSCRIPTION || (type == REPEATING && !paid) -> Kind.SUBSCRIPTION
                type == REPEATING -> Kind.REPEATING
                type == UPCOMING || !paid -> Kind.UPCOMING
                else -> Kind.DEFAULT
            }
            val isBill = kind == Kind.SUBSCRIPTION || kind == Kind.UPCOMING

            val arrival = transfers[row.text("transaction_pk")]
            if (arrival != null) {
                val came = abs(minor(arrival.amount("amount")))
                // Money that was exchanged is known on both sides.
                val exchanged = currencies[arrival.text("wallet_fk")] != currency
                if (exchanged && came == 0L) {
                    remark(ForeignRemark.WITHOUT_AMOUNT, row.text("name"))
                    continue
                }
                add(
                    row, amount, Direction.TRANSFER, kind, Details(notes, skipped = skipped), to = sources.getValue(arrival.text("wallet_fk")), paid = paid, due = due.takeIf { isBill },
                    arrived = came.takeIf { exchanged },
                )
                seen += sources.getValue(arrival.text("wallet_fk"))
                // A side that was changed later: what arrived isn't what left.
                val rest = if (exchanged) 0 else came - amount
                if (rest != 0L && paid) add(arrival, abs(rest), if (rest > 0) Direction.INCOME else Direction.EXPENSE, Kind.CORRECTION, Details(notes))
                continue
            }
            if (row.text("category_fk") == BALANCE) {
                // What was in the account before anything else is where it starts.
                if (isFirst && paid) openings[source] = signed
                else if (paid) add(row, amount, direction, Kind.CORRECTION, Details(notes))
                continue
            }
            // One that isn't paid yet is only a bill until then.
            val group = row.textOrNull("objective_loan_fk")?.takeIf { paid }?.let(goals::get)
            if (group != null) {
                val lends = group.flag("income")
                val key = group.text("objective_pk") to currency
                val person = group.text("name")
                if (lends == (direction == Direction.EXPENSE)) {
                    val id = add(row, amount, direction, if (lends) Kind.LENT else Kind.BORROWED, Details(notes, person))
                    open.getOrPut(key) { mutableListOf() } += id to amount
                } else {
                    var left = amount
                    val loans = open[key].orEmpty().toMutableList()
                    while (left > 0 && loans.isNotEmpty()) {
                        val (loan, owed) = loans.removeAt(0)
                        val part = minOf(left, owed)
                        add(row, part, direction, Kind.REPAYMENT, Details(notes), loan = loan)
                        left -= part
                        if (owed > part) loans.add(0, loan to owed - part)
                    }
                    open[key] = loans
                    // A loan is only repaid in its own currency here.
                    if (left > 0 && open.any { (other, some) -> other.first == key.first && other != key && some.isNotEmpty() }) remark(ForeignRemark.LOAN_CURRENCIES, person)
                    // More than was owed is neither income nor spending there.
                    if (left > 0) add(row, left, direction, Kind.CORRECTION, Details(notes))
                }
                continue
            }
            if (isLoan) {
                val lends = type == LENT
                val person = row.textOrNull("name") ?: row.textOrNull("note") ?: categories.nameOf(row)
                val loan = add(row, amount, if (lends) Direction.EXPENSE else Direction.INCOME, if (lends) Kind.LENT else Kind.BORROWED, Details(row.text("note"), person))
                // There, a settled loan is marked as unpaid, so that it counts for nothing. Here it was paid back.
                if (!row.flag("paid")) add(row, amount, if (lends) Direction.INCOME else Direction.EXPENSE, Kind.REPAYMENT, Details(), loan = loan)
                continue
            }
            val every = if (!paid && !skipped && kind == Kind.SUBSCRIPTION) interval(row) else null
            if (!paid && !skipped && kind == Kind.SUBSCRIPTION && every == null) remark(ForeignRemark.INTERVALS, row.textOrNull("name") ?: categories.nameOf(row))
            add(
                row, amount, direction, kind, Details(notes, repeat = every?.let { Repeat.startingOn(due, it) }, skipped = skipped), paid = paid, due = due.takeIf { isBill },
            )
        }

        categories.addUnused()
        val posts = budgetRows.map { row -> post(row, budgetIds.getValue(row.text("budget_pk")), minor(row.amount("amount").abs()), categories).copy(currency = currencies[row.text("wallet_fk")] ?: main, sourceIds = row.wallets()?.mapNotNull(sources::get)?.toSet()) }
        val accounts = sources.map { (key, id) -> Source(id, openings[id] ?: 0, currencies.getValue(key)!!) }
        val ledger = load(accounts, categories.names.keys.toList(), posts, transactions) { remark(ForeignRemark.NOT_ACCEPTED, details[it.id]?.notes.orEmpty()) }
            ?: return null
        details.keys.retainAll(ledger.transactions.map { it.id }.toSet())
        val book = Book(
            ledger, known.associate { sources.getValue(it.text("wallet_pk")) to it.text("name") }, categories.names,
            budgetRows.associate { budgetIds.getValue(it.text("budget_pk")) to it.text("name") }, details, settings, rates(main),
        )
        // The other app's own balance: everything that is marked as paid. Each amount may have been rounded.
        val different = known.filter { wallet ->
            val key = wallet.text("wallet_pk")
            val own = all.filter { it.text("wallet_fk") == key && it.flag("paid") }
            abs(minor(own.sumOf { it.amount("amount") }) - ledger.balance(sources.getValue(key))) > own.size
        }.map { it.text("name") }
        val differentBudgets = budgetRows.filter { row ->
            val post = ledger.budgets.first { it.id == budgetIds.getValue(row.text("budget_pk")) }
            val own = all.filter { row.counts(it) }.groupBy { currencies.getValue(it.text("wallet_fk"))!! to it.date("date_created")?.let(post::periodOn) }
            ledger.byCurrency.any { (currency, part) ->
                val periods = (part.transactions.mapNotNull { post.periodOn(it.date) } + own.keys.mapNotNull { it.second }).distinct()
                periods.any { period ->
                    val counted = own[currency to period].orEmpty()
                    abs(-minor(counted.sumOf { it.amount("amount") }) - part.budgetSpent(post.id, period, settings.countLoansInTotals)) > counted.size
                }
            }
        }.map { it.text("name") }
        return ForeignDatabaseResult(Import(book, null), remarks.mapValues { it.value.toList() }, different, differentBudgets)
    }

    /** If something is refused, such as an amount that is too large, only that is left out. */
    private fun load(sources: List<Source>, categories: List<Long>, budgets: List<BudgetPost>, transactions: List<Transaction>, onRefused: (Transaction) -> Unit): Ledger? {
        (Ledger.load(sources, categories, budgets, transactions) as? Change.Accepted)?.let { return it.ledger }
        var ledger = (Ledger.load(sources, categories, budgets, emptyList()) as? Change.Accepted)?.ledger ?: return null
        // A repayment comes after its loan, so it finds it, or is left out with it.
        transactions.forEach { transaction ->
            when (val change = ledger.add(transaction)) {
                is Change.Accepted -> ledger = change.ledger
                is Change.Refused -> onRefused(transaction)
            }
        }
        return ledger
    }

    // ---------- Currencies ----------

    /** That of the account the user had selected, because the other app counts everything in it. */
    private fun mainCurrency(): String? {
        val selected = (options["selectedWalletPk"] as? JsonPrimitive)?.contentOrNull
        val order = wallets.sortedBy { it.text("wallet_pk") != selected }.map { it.text("currency").uppercase() }
        return order.firstOrNull { code -> runCatching { Currency.getInstance(code) }.isSuccess }
    }

    /** Null for what isn't a currency, such as a coin of the user's own. An account without one is in [main]. */
    private fun currency(code: String, main: String): String? =
        code.uppercase().ifEmpty { main }.takeIf { runCatching { Currency.getInstance(it) }.isSuccess }

    /** The rates in the file, in case there is no connection. The ones the user entered there stay the user's own. */
    private fun rates(main: String): Rates {
        fun table(name: String) = (options[name] as? JsonObject).orEmpty().mapNotNull { (code, value) ->
            val rate = (value as? JsonPrimitive)?.contentOrNull?.toRateOrNull()
            currency(code, main)?.let { known -> rate?.let { known to it } }
        }.toMap()
        val own = table("customCurrencyAmounts").filterKeys { it != Rates.DOLLAR }.map { (code, rate) -> OwnRate(Rates.DOLLAR, code, rate) }
        // The file doesn't say how old they are, so any table of this app is newer.
        val cached = table("cachedCurrencyExchange")
        return Rates(cached, Rates.LONG_AGO.takeIf { cached.isNotEmpty() }, own)
    }

    // ---------- Transfers ----------

    /** From the line where money leaves to the one where it arrives. Older versions of that app only wrote them at the same moment. */
    private fun transfers(all: List<Row>): Map<String, Row> {
        val lines = all.filter { it.text("category_fk") == BALANCE }
        val byKey = lines.associateBy { it.text("transaction_pk") }
        val used = mutableSetOf<String>()
        val found = mutableMapOf<String, Row>()
        fun pair(one: Row, other: Row) {
            if (one.text("transaction_pk") in used || other.text("transaction_pk") in used) return
            if (one.flag("income") == other.flag("income") || one.text("wallet_fk") == other.text("wallet_fk") || one.flag("paid") != other.flag("paid")) return
            val (leaving, arriving) = if (one.flag("income")) other to one else one to other
            if (leaving.amount("amount").signum() == 0 || arriving.amount("amount").signum() == 0) return
            used += listOf(one.text("transaction_pk"), other.text("transaction_pk"))
            found[leaving.text("transaction_pk")] = arriving
        }
        lines.forEach { line -> byKey[line.textOrNull("paired_transaction_fk")]?.let { pair(line, it) } }
        val left = lines.filter { it.text("transaction_pk") !in used && it.text("note").any { char -> char in "→←" } }
        left.forEachIndexed { i, line ->
            val time = line.seconds("date_created") ?: 0
            // In the order of time, so only the next few can be close enough.
            left.drop(i + 1).takeWhile { (it.seconds("date_created") ?: 0) <= time + 1 }.firstOrNull { it.text("note") == line.text("note") }?.let { pair(line, it) }
        }
        return found
    }

    // ---------- Categories ----------

    /** A subcategory becomes a category that names both, because this app has only one level. */
    private inner class Categories {
        private val byKey = rows("categories").associateBy { it.text("category_pk") }
        private val ids = mutableMapOf<String, Long>()
        val names = mutableMapOf<Long, String>()

        private fun id(key: String): Long? {
            val row = byKey[key]?.takeIf { key != BALANCE } ?: return null
            return ids.getOrPut(key) {
                val parent = byKey[row.textOrNull("main_category_pk")]
                if (parent != null) remark(ForeignRemark.SUBCATEGORIES, row.text("name"))
                (names.size + 1L).also { names[it] = listOfNotNull(parent?.text("name"), row.text("name")).joinToString(" · ") }
            }
        }

        fun idOf(transaction: Row): Long? = transaction.textOrNull("sub_category_fk")?.let(::id) ?: id(transaction.text("category_fk"))
        fun nameOf(transaction: Row): String = idOf(transaction)?.let(names::get) ?: "?"
        fun addUnused() = byKey.keys.forEach { id(it) }

        /** With everything below them. */
        fun idsOf(keys: List<String>): Set<Long> =
            byKey.values.filter { it.text("category_pk") in keys || it.textOrNull("main_category_pk") in keys }.mapNotNull { id(it.text("category_pk")) }.toSet()
    }

    // ---------- Budgets ----------

    private fun budgets(): List<Row> {
        rows("category_budget_limits").forEach { _ -> remark(ForeignRemark.CATEGORY_LIMITS, "") }
        return rows("budgets").sortedBy { it.number("order") ?: 0 }.filter { row ->
            val problem = when {
                row.flag("archived") -> ForeignRemark.ARCHIVED_BUDGETS
                row.flag("income") -> ForeignRemark.INCOME_BUDGETS
                row.amount("amount").signum() == 0 -> ForeignRemark.WITHOUT_AMOUNT
                cycle(row) == null || (cycle(row) == BudgetCycle.ONCE && row.date("end_date")!! < row.date("start_date")!!) -> ForeignRemark.BUDGET_PERIODS
                else -> null
            }
            if (problem != null) remark(problem, row.text("name"))
            else if (listOf(INCOME, LOANS, CORRECTIONS).any { row.includes(it) }) remark(ForeignRemark.BUDGET_FILTERS, row.text("name"))
            problem == null
        }
    }

    /** Whether this budget counts what [filter] stands for. Without a list, or with the usual one, it is what that app does by itself. */
    private fun Row.includes(filter: Int): Boolean {
        val chosen = (json(text("budget_transaction_filters")) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
        val isUsual = filter == OF_OTHER_BUDGETS || filter == OF_GOALS
        return if (chosen == null || USUAL in chosen) isUsual else filter in chosen
    }

    /** Null if it counts every account. */
    private fun Row.wallets(): List<String>? = keys("wallet_fks").takeIf { it.isNotEmpty() }

    /** Whether this budget doesn't count [line], although its category fits: the user took it out, or it belongs to something the budget ignores. */
    private fun Row.leavesOut(line: Row): Boolean {
        val key = text("budget_pk")
        if (key in line.keys("budget_fks_exclude")) return true
        if (flag("added_transactions_only")) return false
        val other = line.textOrNull("shared_reference_budget_pk")
        return (other != null && other != key && line.textOrNull("shared_key") == null && !includes(OF_OTHER_BUDGETS)) ||
            (line.textOrNull("objective_fk") != null && !includes(OF_GOALS))
    }

    /** What the other app itself counts in this budget. Only to compare the result with it, so it doesn't use what was made of the budget here. */
    private fun Row.counts(line: Row): Boolean {
        if (!line.flag("paid") || line.flag("income") && !includes(INCOME) || leavesOut(line)) return false
        val type = line.number("type")
        if ((type == LENT || type == BORROWED || line.textOrNull("objective_loan_fk") != null) && !includes(LOANS)) return false
        if (line.text("category_fk") == BALANCE && !includes(CORRECTIONS)) return false
        if (wallets()?.contains(line.text("wallet_fk")) == false) return false
        if (flag("added_transactions_only")) return line.text("shared_reference_budget_pk") == text("budget_pk")
        val own = setOfNotNull(line.textOrNull("category_fk"), line.textOrNull("sub_category_fk"))
        val only = keys("category_fks")
        return (only.isEmpty() || only.any { it in own }) && keys("category_fks_exclude").none { it in own }
    }

    private fun cycle(row: Row): BudgetCycle? {
        if (row.date("start_date") == null) return null
        val length = row.number("period_length") ?: 1
        return when (row.number("reoccurrence")) {
            0, null -> BudgetCycle.ONCE.takeIf { row.date("end_date") != null }
            MONTHLY -> if (length == 1) BudgetCycle.MONTHLY else BudgetCycle.YEARLY.takeIf { length == 12 }
            YEARLY -> BudgetCycle.YEARLY.takeIf { length == 1 }
            else -> null
        }
    }

    private fun post(row: Row, id: Long, limit: Long, categories: Categories): BudgetPost {
        val cycle = cycle(row)!!
        val only = categories.idsOf(row.keys("category_fks"))
        val except = categories.idsOf(row.keys("category_fks_exclude"))
        val rule = when {
            row.flag("added_transactions_only") -> CategoryRule.Chosen
            only.isNotEmpty() -> CategoryRule.Only(only - except)
            except.isNotEmpty() -> CategoryRule.Except(except)
            else -> CategoryRule.Every
        }
        return BudgetPost(id, limit.coerceAtLeast(1), row.date("start_date")!!, row.date("end_date").takeIf { cycle == BudgetCycle.ONCE }, cycle, rule)
    }

    /** Null for what this app can't repeat, such as every 3 months. */
    private fun interval(row: Row): RepeatEvery? = if ((row.number("period_length") ?: 1) != 1) null else when (row.number("reoccurrence")) {
        1 -> RepeatEvery.DAY
        2 -> RepeatEvery.WEEK
        MONTHLY -> RepeatEvery.MONTH
        YEARLY -> RepeatEvery.YEAR
        else -> null
    }

    companion object {
        /** The rest, such as a log of everything ever deleted, is never read. */
        val TABLES = setOf("wallets", "transactions", "categories", "budgets", "category_budget_limits", "objectives", "app_settings")

        fun isOne(tables: Map<String, *>): Boolean = tables.keys.containsAll(listOf("wallets", "transactions", "categories"))

        /** The category of everything that is about a balance. */
        private const val BALANCE = "0"

        // The numbers of transaction types and of periods.
        private const val UPCOMING = 0
        private const val SUBSCRIPTION = 1
        private const val REPEATING = 2

        // The numbers of what a budget can count besides ordinary expenses.
        private const val OF_OTHER_BUDGETS = 0
        private const val INCOME = 2
        private const val LOANS = 3
        private const val OF_GOALS = 4
        private const val USUAL = 5
        private const val CORRECTIONS = 6

        /** Any amount that is too large. The ledger then refuses it. */
        private val ENDLESS = BigDecimal("1e300")

        /** From the year 1 to 9999. */
        private val TIMES = -62_135_510_400..253_402_214_400
        private const val LENT = 3
        private const val BORROWED = 4
        private const val MONTHLY = 3
        private const val YEARLY = 4

        private fun json(text: String) = try {
            if (text.isEmpty()) null else Json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            null
        }
    }
}
