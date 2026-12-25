package dev.djabari.growingexpensetracker.ui.form

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.RuleType
import dev.djabari.growingexpensetracker.ui.Money
import java.io.Serializable
import java.time.LocalDate

// Categories have only a name, so they need no draft.

data class SourceDraft(val name: String = "", val startingBalance: String = "") : Serializable {
    /** The name and starting balance. An empty balance is 0. */
    fun build(money: Money): Built<Pair<String, Long>> {
        val balance = if (startingBalance.isBlank()) 0 else money.parse(startingBalance, allowNegative = true)
        val missing = buildSet {
            if (name.isBlank()) add(Field.NAME)
            if (balance == null) add(Field.STARTING_BALANCE)
        }
        return if (missing.isEmpty()) Built.Ready(name.trim() to balance!!) else Built.Incomplete(missing)
    }

    companion object {
        fun of(id: Long, book: Book, money: Money) = SourceDraft(
            book.sourceNames.getValue(id),
            money.toInput(book.ledger.sources.first { it.id == id }.openingBalance),
        )
    }
}

data class BudgetDraft(
    val start: LocalDate,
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

    /** The lines to show, given the ones a form lists. Dates of its own can't be left out if they are what the budget is about. */
    fun visible(listed: List<FormItem>): List<FormItem> {
        val fields = listed.filterIsInstance<FormItem.Input>().map { it.field }
        if (cycle != BudgetCycle.ONCE || Field.DATE_RANGE in fields) return listed
        val position = listed.indexOfFirst { it is FormItem.Input && it.field == Field.BUDGET_PERIOD } + 1
        return listed.take(position) + FormItem.Input(Field.DATE_RANGE) + listed.drop(position)
    }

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
        return Built.Ready(name.trim() to BudgetPost(id, minor!!, start, end, cycle, categoryRule))
    }

    companion object {
        fun startingWith(today: LocalDate) = BudgetDraft(today).withCycle(BudgetCycle.MONTHLY, today)

        fun of(id: Long, book: Book, money: Money): BudgetDraft {
            val post = book.ledger.budgets.first { it.id == id }
            return BudgetDraft(
                start = post.start,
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
            )
        }
    }
}

internal val RuleType.namesCategories get() = this == RuleType.ONLY || this == RuleType.EXCEPT
