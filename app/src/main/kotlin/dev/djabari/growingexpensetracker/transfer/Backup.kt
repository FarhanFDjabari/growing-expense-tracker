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
import dev.djabari.growingexpensetracker.ai.AppSetting
import dev.djabari.growingexpensetracker.ai.Wish
import dev.djabari.growingexpensetracker.ai.canBeRestored
import dev.djabari.growingexpensetracker.data.Attachment
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Details
import dev.djabari.growingexpensetracker.data.OwnRate
import dev.djabari.growingexpensetracker.data.Rates
import dev.djabari.growingexpensetracker.data.Repeat
import dev.djabari.growingexpensetracker.data.RepeatEvery
import dev.djabari.growingexpensetracker.data.Settings
import dev.djabari.growingexpensetracker.data.attachments
import dev.djabari.growingexpensetracker.data.fittingTo
import dev.djabari.growingexpensetracker.data.toRateOrNull
import dev.djabari.growingexpensetracker.data.wholeDigits
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Everything a file holds, ready to replace what is in the app. [spec] is null if the file has no usable layout. */
data class Import(val book: Book, val spec: InterfaceSpec?, /** How the app was set up. */ val settings: List<Wish> = emptyList())

sealed interface BackupResult {
    data class Ready(val import: Import) : BackupResult

    /** [line] is the line in the file, or null if it isn't about one line. */
    data class Broken(val problem: Problem, val line: Int? = null, val detail: String = "") : BackupResult

    enum class Problem {
        /** Not a table at all, or a quote that never ends. */
        UNREADABLE,
        /** Or another ZIP file. An Excel file is only written. */
        EXCEL,
        /** Made by a newer version of the app. */
        TOO_NEW,
        MISSING_SETTINGS,
        BAD_VALUE,
        /** The values are readable, but together they break a rule of the Ledger. */
        BREAKS_RULE,
    }
}

/**
 * The app's own CSV format: one file with a row for every item, so it can be opened in a spreadsheet and restored
 * without losing anything. The first column says what kind of row it is.
 *
 * Items refer to each other by ID. The columns with names are only for people reading the file.
 */
object Backup {
    private const val VERSION = 4

    /** Enough for a file that needs nothing newer, so older versions of the app can still read it. They would ignore what they don't know, and show other totals. */
    private const val WITH_ONE_CURRENCY = 1
    private const val WITH_SEVERAL_CURRENCIES = 2
    private const val WITH_LEFT_OUT = 3

    /** For a budget that counts no source at all, because nothing means all of them. */
    private const val NONE = "none"

    private val COLUMNS = listOf(
        "record", "id", "name", "date", "amount", "direction", "kind", "source", "to_source", "category", "budget",
        "due_date", "paid", "person", "notes", "repeat_every", "repeat_start", "repeat_next",
        "source_id", "to_source_id", "category_id", "budget_id", "repays_id", "series_id",
        "end_date", "cycle", "rule", "rule_category_ids", "decimals", "count_loans",
        "currency", "arrived", "rate", "time", "budget_source_ids", "not_in_budget_ids", "skipped", "attachments",
    )

    fun isBackup(table: CsvTable): Boolean = table.rows.firstOrNull()?.map { it.trim() }?.take(3) == COLUMNS.take(3)

    // ---------- Export ----------

    fun export(book: Book, spec: InterfaceSpec?, settings: List<Wish> = emptyList()): String = Csv.write(rows(book, spec, settings))

    private fun versionFor(book: Book): Int = when {
        // To an older version it would be a bill that still has to be paid.
        book.details.values.any { it.skipped } -> VERSION
        book.ledger.budgets.any { it.sourceIds != null } || book.ledger.transactions.any { it.outsideBudgets.isNotEmpty() } -> WITH_LEFT_OUT
        book.currencies.size > 1 -> WITH_SEVERAL_CURRENCIES
        else -> WITH_ONE_CURRENCY
    }

    private fun rows(book: Book, spec: InterfaceSpec?, wishes: List<Wish>): List<List<String>> {
        val settings = requireNotNull(book.settings) { "There is nothing to export before a currency is chosen" }
        fun amount(minor: Long) = BigDecimal.valueOf(minor, settings.decimals).toPlainString()
        fun row(vararg cells: Pair<String, Any?>): List<String> {
            val values = cells.toMap()
            check(COLUMNS.containsAll(values.keys))
            return COLUMNS.map { values[it]?.toString().orEmpty() }
        }

        val rows = mutableListOf(COLUMNS)
        rows += row(
            "record" to "settings", "id" to versionFor(book), "name" to settings.currency, "decimals" to settings.decimals,
            "count_loans" to settings.countLoansInTotals,
            // Older versions of the app don't look at it, so they can still read the file.
            "notes" to wishes.takeIf { it.isNotEmpty() }?.let { all -> JsonObject(all.associate { it.setting.id to JsonPrimitive(it.value) }) },
        )
        if (spec != null) rows += row("record" to "layout", "notes" to Csv.plainJson(spec.toJson()))
        // 1 of "name" is "rate" in "currency". A date means it is from the public table. Of that, only what is needed here.
        if (book.currencies.size > 1) book.rates.date?.let { date ->
            book.currencies.filter { it != Rates.DOLLAR }.forEach { code ->
                book.rates.perDollar[code]?.let { rows += row("record" to "rate", "name" to Rates.DOLLAR, "currency" to code, "rate" to it.toPlainString(), "date" to date) }
            }
        }
        // With one currency there is nothing to convert, and the first version of the app wouldn't know these rows.
        if (book.currencies.size > 1) book.rates.own.forEach { rows += row("record" to "rate", "name" to it.from, "currency" to it.to, "rate" to it.rate.toPlainString()) }
        book.ledger.sources.forEach {
            rows += row("record" to "source", "id" to it.id, "name" to written(book.sourceNames[it.id]), "amount" to amount(it.openingBalance), "currency" to it.currency)
        }
        book.ledger.categories.forEach {
            rows += row("record" to "category", "id" to it, "name" to written(book.categoryNames[it]))
        }
        book.ledger.budgets.forEach {
            rows += row(
                "record" to "budget", "id" to it.id, "name" to written(book.budgetPostNames[it.id]), "date" to it.start,
                "amount" to amount(it.limit), "end_date" to it.end, "cycle" to it.cycle.id,
                "rule" to when (it.rule) {
                    CategoryRule.Every -> "every"
                    is CategoryRule.Only -> "only"
                    is CategoryRule.Except -> "except"
                    CategoryRule.Chosen -> "chosen"
                },
                "rule_category_ids" to it.rule.mentioned.sorted().joinToString(" "), "currency" to it.currency,
                "budget_source_ids" to it.sourceIds?.sorted()?.joinToString(" ")?.ifEmpty { NONE },
            )
        }
        book.ledger.transactions.forEach {
            val details = book.details[it.id] ?: Details()
            rows += row(
                "record" to "transaction", "id" to it.id, "date" to it.date, "amount" to amount(it.amount),
                "direction" to it.direction.id, "kind" to it.kind.id,
                "source" to written(book.sourceNames[it.sourceId]), "source_id" to it.sourceId,
                "to_source" to written(book.sourceNames[it.toSourceId]), "to_source_id" to it.toSourceId,
                "category" to written(book.categoryNames[it.categoryId]), "category_id" to it.categoryId,
                "budget" to written(book.budgetPostNames[it.budgetPostId]), "budget_id" to it.budgetPostId,
                "due_date" to it.dueDate, "paid" to it.paid, "repays_id" to it.loanId,
                "person" to written(details.person), "notes" to written(details.notes),
                "repeat_every" to details.repeat?.every?.id, "repeat_start" to details.repeat?.start,
                "repeat_next" to details.repeat?.next, "series_id" to details.series,
                "currency" to book.currencyOf(it), "arrived" to it.arrived?.let(::amount), "time" to details.time,
                "not_in_budget_ids" to it.outsideBudgets.sorted().joinToString(" "),
                "skipped" to true.takeIf { _ -> details.skipped },
                // Older versions of the app ignore them, which changes no number.
                "attachments" to Csv.plainJson(Attachment.toText(details.attachments)),
            )
        }
        return rows
    }

    // ---------- The same as tables of a database ----------

    /** The table of each kind of row, with the columns such a row can fill. */
    private val TABLE_OF = mapOf(
        "settings" to ("settings" to listOf("id", "name", "decimals", "count_loans", "notes")),
        "layout" to ("layout" to listOf("notes")),
        "source" to ("sources" to listOf("id", "name", "amount", "currency")),
        "category" to ("categories" to listOf("id", "name")),
        "budget" to ("budgets" to listOf("id", "name", "date", "amount", "end_date", "cycle", "rule", "rule_category_ids", "currency", "budget_source_ids")),
        "rate" to ("rates" to listOf("name", "rate", "currency", "date")),
        "transaction" to ("transactions" to COLUMNS - setOf("record", "name", "end_date", "cycle", "rule", "rule_category_ids", "decimals", "count_loans", "rate", "budget_source_ids")),
    )
    val TABLES: Set<String> = TABLE_OF.values.map { it.first }.toSet()
    private val WRITTEN_BY_USER = setOf("name", "source", "to_source", "category", "budget", "person", "notes")

    /** For [SqliteFile.write]: one table for each kind of row, so it can be queried. */
    fun tables(book: Book, spec: InterfaceSpec?, settings: List<Wish> = emptyList()): Map<String, List<List<String>>> {
        val ofType = rows(book, spec, settings).drop(1).map { COLUMNS.zip(it).toMap() }.groupBy { it.getValue("record") }
        return TABLE_OF.entries.associate { (record, table) ->
            val (name, columns) = table
            // Only a spreadsheet needs the apostrophe.
            name to listOf(columns) + ofType[record].orEmpty().map { row -> columns.map { if (it in WRITTEN_BY_USER) unsafe(row.getValue(it)) else row.getValue(it) } }
        }
    }

    /** For the automatic backup: the same file as the export. [folder] is where Android needs it for a moment. */
    fun content(book: Book, spec: InterfaceSpec?, settings: List<Wish>, folder: File, files: AttachmentStore) =
        BackupContent(export(book, spec, settings), book.attachments, files::read) { SqliteFile(folder).write(tables(book, spec, settings)) }

    /** Null if they aren't the tables of this app. */
    fun fromTables(tables: Map<String, List<Map<String, Any?>>>): CsvTable? {
        // Files from before there were several currencies have no rates.
        if (!tables.keys.containsAll(TABLES - "rates")) return null
        val rows = TABLE_OF.flatMap { (record, table) ->
            tables[table.first].orEmpty().map { row ->
                COLUMNS.map { column ->
                    val value = row[column]?.toString().orEmpty()
                    if (column == "record") record else if (column in WRITTEN_BY_USER) safe(value).orEmpty() else value
                }
            }
        }
        return CsvTable(listOf(COLUMNS) + rows, (1..rows.size + 1).toList())
    }

    /**
     * A spreadsheet runs text that starts like a formula. With an apostrophe in front it stays text, and
     * [unsafe] takes it off again.
     */
    private fun safe(text: String?): String? =
        if (text != null && text.isNotEmpty() && text[0] in "=+-@'\t\r") "'$text" else text

    private fun written(text: String?): String? = safe(Csv.plain(text))

    private fun unsafe(text: String) = text.removePrefix("'")

    // ---------- Import ----------

    private class BadValue(val column: String) : Exception()

    private class Row(private val cells: Map<String, String>, val line: Int) {
        fun raw(column: String): String = cells[column].orEmpty()
        fun textOrNull(column: String): String? = unsafe(raw(column)).takeIf { it.isNotEmpty() }
        fun name(): String = textOrNull("name")?.takeIf { it.isNotBlank() } ?: throw BadValue("name")
        fun <T : Any> optional(column: String, read: (String) -> T?): T? =
            raw(column).trim().takeIf { it.isNotEmpty() }?.let { read(it) ?: throw BadValue(column) }
        fun <T : Any> need(column: String, read: (String) -> T?): T = optional(column, read) ?: throw BadValue(column)

        fun idOrNull(column: String) = optional(column) { it.toLongOrNull()?.takeIf { id -> id > 0 } }
        fun ids(column: String): Set<Long> = raw(column).split(' ').filter { it.isNotBlank() }.map { it.toLongOrNull()?.takeIf { id -> id > 0 } ?: throw BadValue(column) }.toSet()
        fun id(column: String = "id") = idOrNull(column) ?: throw BadValue(column)
        fun dateOrNull(column: String) = optional(column, ::readDate)
        fun date(column: String) = need(column, ::readDate)
        fun flag(column: String) = need(column) { it.lowercase().toBooleanStrictOrNull() }
        fun amount(decimals: Int) = amountOrNull(decimals) ?: throw BadValue("amount")
        fun currencyOrNull() = optional("currency") { code -> code.takeIf(::isCurrency) }
        fun amountOrNull(decimals: Int, column: String = "amount") = optional(column) { text ->
            // A spreadsheet may have saved it with a decimal comma.
            val number = text.takeIf { it.length <= 60 }?.replace(',', '.')?.toBigDecimalOrNull()?.takeIf { it.wholeDigits <= 20 && it.scale() <= 60 } ?: return@optional null
            try {
                number.movePointRight(decimals).longValueExact()
            } catch (_: ArithmeticException) {
                null
            }
        }

        private fun readDate(text: String): LocalDate? = try {
            // Otherwise it also takes years with up to nine digits.
            if (text.length == 10) LocalDate.parse(text) else null
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun read(table: CsvTable): BackupResult {
        val header = table.rows.first().map { it.trim() }
        val rows = table.rows.drop(1).mapIndexed { i, cells -> Row(header.zip(cells).toMap(), table.lines[i + 1]) }
        val ofType = rows.groupBy { it.raw("record").trim() }
        val known = setOf("settings", "layout", "source", "category", "budget", "transaction", "rate")
        rows.find { it.raw("record").trim() !in known }?.let {
            return BackupResult.Broken(BackupResult.Problem.BAD_VALUE, it.line, "record")
        }
        var current: Row? = null
        // Remembers the row, so a problem can say where it is.
        fun <T> each(type: String, read: (Row) -> T): List<T> = ofType[type].orEmpty().map {
            current = it
            read(it)
        }

        try {
            val settingsRow = ofType["settings"]?.singleOrNull() ?: return BackupResult.Broken(BackupResult.Problem.MISSING_SETTINGS)
            current = settingsRow
            if (settingsRow.id() > VERSION) return BackupResult.Broken(BackupResult.Problem.TOO_NEW)
            val settings = Settings(
                settingsRow.need("name") { it.takeIf(::isCurrency) },
                settingsRow.need("decimals") { it.toIntOrNull()?.takeIf { n -> n in 0..4 }?.coerceAtLeast(Settings.LEAST_DECIMALS) },
                settingsRow.flag("count_loans"),
            )

            var ledger = Ledger.EMPTY
            fun accept(change: Change): Boolean {
                if (change is Change.Accepted) ledger = change.ledger
                return change is Change.Accepted
            }
            fun refused(detail: String) = BackupResult.Broken(BackupResult.Problem.BREAKS_RULE, current?.line, detail)

            val sources = each("source") { Source(it.id(), it.amount(settings.decimals), it.currencyOrNull() ?: settings.currency) to it.name() }
            val categories = each("category") { it.id() to it.name() }
            val budgets = each("budget") { row ->
                val ids = row.ids("rule_category_ids")
                val rule = row.need("rule") {
                    when (it) {
                        "every" -> CategoryRule.Every
                        "only" -> CategoryRule.Only(ids)
                        "except" -> CategoryRule.Except(ids)
                        "chosen" -> CategoryRule.Chosen
                        else -> null
                    }
                }
                BudgetPost(
                    row.id(), row.amount(settings.decimals), row.date("date"), row.dateOrNull("end_date"),
                    row.need("cycle") { BudgetCycle.entries.byId(it) }, rule, row.currencyOrNull() ?: settings.currency,
                    when (row.raw("budget_source_ids").trim()) {
                        "" -> null
                        NONE -> emptySet()
                        else -> row.ids("budget_source_ids")
                    },
                ) to row.name()
            }
            // In files from before budgets counted by category, every expense names its budget.
            val byCategory = budgets.map { it.first }.filter { it.rule != CategoryRule.Chosen }.map { it.id }.toSet()
            val transactions = each("transaction") { row ->
                val transaction = Transaction(
                    row.id(), row.amount(settings.decimals), row.need("direction") { Direction.entries.byId(it) },
                    row.id("source_id"), row.date("date"), row.need("kind") { Kind.entries.byId(it) },
                    row.idOrNull("category_id"), row.idOrNull("to_source_id"), row.amountOrNull(settings.decimals, "arrived"), row.idOrNull("repays_id"),
                    row.idOrNull("budget_id")?.takeIf { it !in byCategory }, row.dateOrNull("due_date"), row.flag("paid"),
                    row.ids("not_in_budget_ids"),
                )
                val repeat = row.optional("repeat_every") { RepeatEvery.entries.byId(it) }?.let { every ->
                    Repeat(every, row.date("repeat_start"), row.date("repeat_next")).also {
                        // Otherwise the app would add every missed one since then.
                        val day = if (transaction.kind == Kind.SUBSCRIPTION) transaction.dueDate else transaction.date
                        if (it.next <= it.start || (day != null && it.next <= day)) throw BadValue("repeat_next")
                        if (transaction.kind == Kind.REPEATING && !it.canCatchUp(LocalDate.now())) throw BadValue("repeat_next")
                    }
                }
                val details = Details(row.textOrNull("notes").orEmpty(), row.textOrNull("person"), repeat, row.idOrNull("series_id"), row.optional("time", ::clockTime), row.optional("skipped") { it.lowercase().toBooleanStrictOrNull() } == true, row.optional("attachments", Attachment::fromText).orEmpty())
                Triple(transaction, details.fittingTo(transaction), row)
            }

            val rates = each("rate") { row ->
                fun code(column: String) = row.need(column) { it.takeIf(::isCurrency) }
                val rate = row.need("rate") { it.replace(',', '.').toRateOrNull() }
                OwnRate(code("name"), code("currency"), rate) to row.dateOrNull("date")
            }
            val (table, own) = rates.partition { (rate, date) -> date != null && rate.from == Rates.DOLLAR }

            // One at a time, so a refusal can name its line.
            ofType["source"].orEmpty().zip(sources).forEach { (row, item) ->
                current = row
                if (!accept(ledger.addSource(item.first))) return refused("source")
            }
            ofType["category"].orEmpty().zip(categories).forEach { (row, item) ->
                current = row
                if (!accept(ledger.addCategory(item.first))) return refused("category")
            }
            ofType["budget"].orEmpty().zip(budgets).forEach { (row, item) ->
                current = row
                if (!accept(ledger.addBudget(item.first))) return refused("budget")
            }
            // Loans first, so repayments can find them.
            transactions.sortedBy { it.first.loanId != null }.forEach { (transaction, _, row) ->
                current = row
                when (val change = ledger.add(transaction)) {
                    is Change.Accepted -> ledger = change.ledger
                    is Change.Refused -> return refused(change.reason.name)
                }
            }
            // Back in the order of the file.
            val ordered = Ledger.load(ledger.sources, ledger.categories, ledger.budgets, transactions.map { it.first }) as Change.Accepted
            val book = Book(
                ordered.ledger,
                sources.associate { (source, name) -> source.id to name },
                categories.toMap(),
                budgets.associate { (budget, name) -> budget.id to name },
                transactions.associate { (transaction, details, _) -> transaction.id to details },
                settings,
                Rates(table.associate { (rate, _) -> rate.to to rate.rate }, table.firstOrNull()?.second, own.map { it.first }),
            )
            return BackupResult.Ready(Import(book, ofType["layout"]?.singleOrNull()?.let { layout(it.raw("notes")) }, setUp(settingsRow.raw("notes"))))
        } catch (bad: BadValue) {
            return BackupResult.Broken(BackupResult.Problem.BAD_VALUE, current?.line, bad.column)
        }
    }

    /** A layout that can't be read is left out. It isn't worth refusing someone's data for. */
    private fun layout(json: String): InterfaceSpec? = try {
        InterfaceSpec.parse(json)
    } catch (_: SerializationException) {
        null
    }

    /** Whatever of it this version knows. */
    private fun setUp(json: String): List<Wish> = try {
        (Json.parseToJsonElement(json.ifBlank { "{}" }) as? JsonObject).orEmpty().mapNotNull { (id, value) ->
            AppSetting.entries.byId(id)?.let { setting -> (value as? JsonPrimitive)?.contentOrNull?.let { Wish(setting, it) } }
        }.filter { it.canBeRestored }
    } catch (_: SerializationException) {
        emptyList()
    }

    private fun isCurrency(code: String) = code.length == 3 && try {
        java.util.Currency.getInstance(code)
        true
    } catch (_: IllegalArgumentException) {
        false
    }

    private val Enum<*>.id get() = name.lowercase()
    private fun <T : Enum<T>> List<T>.byId(id: String): T? = find { it.id == id }
}
