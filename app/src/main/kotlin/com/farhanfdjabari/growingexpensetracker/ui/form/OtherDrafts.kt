package com.farhanfdjabari.growingexpensetracker.ui.form

import calculation.BudgetCycle
import calculation.BudgetPost
import calculation.CategoryRule
import com.farhanfdjabari.growingexpensetracker.data.Book
import com.farhanfdjabari.growingexpensetracker.data.RuleType
import com.farhanfdjabari.growingexpensetracker.ui.Money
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
    /** 0 for a new budget post. */
    val id: Long = 0,
    val name: String = "",
    val limit: String = "",
    val cycle: BudgetCycle = BudgetCycle.MONTHLY,
    val end: LocalDate? = null,
    val rule: RuleType = RuleType.EVERY,
    val categoryIds: Set<Long> = emptySet(),
) : Serializable {
    /** The name and the post. */
    fun build(money: Money): Built<Pair<String, BudgetPost>> {
        val minor = money.parse(limit)?.takeIf { it > 0 }
        val missing = buildSet {
            if (name.isBlank()) add(Field.NAME)
            if (minor == null) add(Field.SPENDING_LIMIT)
            if (end != null && end < start) add(Field.DATE_RANGE)
            if (rule != RuleType.EVERY && categoryIds.isEmpty()) add(Field.CATEGORY_RULES)
        }
        if (missing.isNotEmpty()) return Built.Incomplete(missing)
        val categoryRule = when (rule) {
            RuleType.EVERY -> CategoryRule.Every
            RuleType.ONLY -> CategoryRule.Only(categoryIds)
            RuleType.EXCEPT -> CategoryRule.Except(categoryIds)
        }
        return Built.Ready(name.trim() to BudgetPost(id, minor!!, start, end, cycle, categoryRule))
    }

    companion object {
        fun of(id: Long, book: Book, money: Money): BudgetDraft {
            val post = book.ledger.budgets.first { it.id == id }
            return BudgetDraft(
                start = post.start,
                id = id,
                name = book.budgetPostNames.getValue(id),
                limit = money.toInput(post.limit),
                cycle = post.cycle,
                end = post.end,
                rule = when (post.rule) {
                    CategoryRule.Every -> RuleType.EVERY
                    is CategoryRule.Only -> RuleType.ONLY
                    is CategoryRule.Except -> RuleType.EXCEPT
                },
                categoryIds = post.rule.mentioned,
            )
        }
    }
}
