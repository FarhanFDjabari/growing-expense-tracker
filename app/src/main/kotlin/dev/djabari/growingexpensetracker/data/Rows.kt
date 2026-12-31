package dev.djabari.growingexpensetracker.data

import calculation.BudgetPost
import calculation.CategoryRule
import calculation.Kind
import calculation.Transaction

/** Kinds that come back: by themselves when they are due, or for a subscription when it is paid. */
internal val Kind.repeats: Boolean get() = this == Kind.REPEATING || this == Kind.SUBSCRIPTION

/** Drops a person, schedule or time left over from another kind, such as after changing a loan to an expense. */
internal fun Details.fittingTo(transaction: Transaction) = copy(
    person = person.takeIf { transaction.kind == Kind.LENT || transaction.kind == Kind.BORROWED },
    repeat = repeat.takeIf { transaction.kind.repeats },
    series = series.takeIf { transaction.kind.repeats },
    // A bill has none before it was paid.
    time = time.takeIf { transaction.paid },
    skipped = skipped && !transaction.paid,
)

internal fun Set<Long>.toIds(): String = sorted().joinToString(" ")
internal fun String.fromIds(): Set<Long> = split(' ').filter { it.isNotEmpty() }.map { it.toLong() }.toSet()

internal fun Transaction.toRow(details: Details) = TransactionRow(
    id = id,
    amount = amount,
    direction = direction,
    kind = kind,
    sourceId = sourceId,
    date = date,
    categoryId = categoryId,
    toSourceId = toSourceId,
    loanId = loanId,
    budgetPostId = budgetPostId,
    dueDate = dueDate,
    paid = paid,
    notes = details.notes,
    person = details.person,
    repeatEvery = details.repeat?.every,
    repeatStart = details.repeat?.start,
    repeatNext = details.repeat?.next,
    repeatSeries = details.series,
    arrived = arrived,
    time = details.time,
    skipped = details.skipped,
    attachments = Attachment.toText(details.attachments),
    outsideBudgets = outsideBudgets.toIds(),
)

internal fun TransactionRow.toTransaction() = Transaction(
    id = id,
    amount = amount,
    direction = direction,
    sourceId = sourceId,
    date = date,
    kind = kind,
    categoryId = categoryId,
    toSourceId = toSourceId,
    loanId = loanId,
    budgetPostId = budgetPostId,
    arrived = arrived,
    dueDate = dueDate,
    paid = paid,
    outsideBudgets = outsideBudgets.fromIds(),
)

internal fun TransactionRow.toDetails() = Details(
    notes = notes,
    person = person,
    repeat = if (repeatEvery != null && repeatStart != null && repeatNext != null) {
        Repeat(repeatEvery, repeatStart, repeatNext)
    } else {
        null
    },
    series = repeatSeries,
    time = time,
    skipped = skipped,
    attachments = Attachment.fromText(attachments).orEmpty(),
)

internal fun BudgetPost.toRow(name: String) = BudgetPostRow(
    id = id,
    name = name,
    spendingLimit = limit,
    startDate = start,
    endDate = end,
    cycle = cycle,
    rule = when (rule) {
        CategoryRule.Every -> RuleType.EVERY
        is CategoryRule.Only -> RuleType.ONLY
        is CategoryRule.Except -> RuleType.EXCEPT
        CategoryRule.Chosen -> RuleType.CHOSEN
    },
    currency = currency,
    sourceIds = sourceIds?.toIds(),
)

internal fun BudgetPostRow.toBudgetPost(categoryIds: Set<Long>) = BudgetPost(
    id = id,
    limit = spendingLimit,
    start = startDate,
    end = endDate,
    cycle = cycle,
    rule = when (rule) {
        RuleType.EVERY -> CategoryRule.Every
        RuleType.ONLY -> CategoryRule.Only(categoryIds)
        RuleType.EXCEPT -> CategoryRule.Except(categoryIds)
        RuleType.CHOSEN -> CategoryRule.Chosen
    },
    currency = currency,
    sourceIds = sourceIds?.fromIds(),
)

internal fun Settings.toRow() =
    SettingsRow(currency = currency, decimals = decimals, countLoansInTotals = countLoansInTotals)

internal fun SettingsRow.toSettings() = Settings(currency, decimals, countLoansInTotals)
