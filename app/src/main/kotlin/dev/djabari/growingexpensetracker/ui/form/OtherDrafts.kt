package dev.djabari.growingexpensetracker.ui.form

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.Rates
import dev.djabari.growingexpensetracker.data.RuleType
import dev.djabari.growingexpensetracker.ui.Money
import java.io.Serializable
import java.time.LocalDate

// Categories have only a name, so they need no draft.

data class SourceDraft(val currency: String, val name: String = "", val startingBalance: String = "") : Serializable {
    /** The name, starting balance and currency. An empty balance is 0. */
    fun build(money: Money): Built<Triple<String, Long, String>> {
        val balance = if (startingBalance.isBlank()) 0 else money.parse(startingBalance, allowNegative = true)
        val missing = buildSet {
            if (name.isBlank()) add(Field.NAME)
            if (balance == null) add(Field.STARTING_BALANCE)
        }
        return if (missing.isEmpty()) Built.Ready(Triple(name.trim(), balance!!, currency)) else Built.Incomplete(missing)
    }

    companion object {
        fun of(id: Long, book: Book, money: Money) = SourceDraft(
            book.currencyOf(id),
            book.sourceNames.getValue(id),
            money.toInput(book.ledger.sources.first { it.id == id }.openingBalance),
        )
    }
}

data class BudgetDraft(
    val start: LocalDate,
    val currency: String,
    /** Whether the user chose [start]. Until then it follows [cycle]. */
    val startChosen: Boolean = false,
    /** 0 for a new budget post. */
    val id: Long = 0,
    val name: String = "",
    val limit: String = "",
    val cycle: BudgetCycle = BudgetCycle.MONTHLY,
    val end: LocalDate? = null,
    val rule: RuleType = RuleType.EVERY,
    val categoryIds: Set<Long> = emptySet(),
    /** Null counts every source. */
    val sourceIds: Set<Long>? = null,
) : Serializable {
    /** A new month or year counts from its first day, so what was already spent in it is included. */
    fun withCycle(new: BudgetCycle, today: LocalDate) = copy(
        cycle = new,
        start = if (startChosen) start else when (new) {
            BudgetCycle.MONTHLY -> today.withDayOfMonth(1)
            BudgetCycle.YEARLY -> today.withDayOfYear(1)
            BudgetCycle.ONCE -> today
        },
    )

    /** Another currency for the same limit. Without a rate the number stays, and the form says that there is none. */
    fun withCurrency(new: String, rates: Rates, money: Money): BudgetDraft =
        copy(currency = new, limit = money.parse(limit)?.let { rates.convert(it, currency, new) }?.let(money::toInput) ?: limit)

    /** The name and the post. */
    fun build(money: Money): Built<Pair<String, BudgetPost>> {
        val minor = money.parse(limit)?.takeIf { it > 0 }
        val missing = buildSet {
            if (name.isBlank()) add(Field.NAME)
            if (minor == null) add(Field.SPENDING_LIMIT)
            if (if (end == null) cycle == BudgetCycle.ONCE else end < start) add(Field.DATE_RANGE)
            if (rule.namesCategories && categoryIds.isEmpty()) add(Field.CATEGORY_RULES)
        }
        if (missing.isNotEmpty()) return Built.Incomplete(missing)
        val categoryRule = when (rule) {
            RuleType.EVERY -> CategoryRule.Every
            RuleType.ONLY -> CategoryRule.Only(categoryIds)
            RuleType.EXCEPT -> CategoryRule.Except(categoryIds)
            RuleType.CHOSEN -> CategoryRule.Chosen
        }
        return Built.Ready(name.trim() to BudgetPost(id, minor!!, start, end, cycle, categoryRule, currency, sourceIds))
    }

    companion object {
        fun startingWith(today: LocalDate, currency: String) = BudgetDraft(today, currency).withCycle(BudgetCycle.MONTHLY, today)

        fun of(id: Long, book: Book, money: Money): BudgetDraft {
            val post = book.ledger.budgets.first { it.id == id }
            return BudgetDraft(
                start = post.start,
                currency = post.currency,
                startChosen = true,
                id = id,
                name = book.budgetPostNames.getValue(id),
                limit = money.toInput(post.limit),
                cycle = post.cycle,
                end = post.end,
                rule = when (post.rule) {
                    CategoryRule.Every -> RuleType.EVERY
                    is CategoryRule.Only -> RuleType.ONLY
                    is CategoryRule.Except -> RuleType.EXCEPT
                    CategoryRule.Chosen -> RuleType.CHOSEN
                },
                categoryIds = post.rule.mentioned,
                sourceIds = post.sourceIds,
            )
        }
    }
}

internal val RuleType.namesCategories get() = this == RuleType.ONLY || this == RuleType.EXCEPT
