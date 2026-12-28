package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.spec.Parameter.BUDGET
import dev.djabari.growingexpensetracker.spec.Parameter.CATEGORY
import dev.djabari.growingexpensetracker.spec.Parameter.DIRECTION
import dev.djabari.growingexpensetracker.spec.Parameter.FILTERS
import dev.djabari.growingexpensetracker.spec.Parameter.KIND
import dev.djabari.growingexpensetracker.spec.Parameter.LABEL
import dev.djabari.growingexpensetracker.spec.Parameter.LIMIT
import dev.djabari.growingexpensetracker.spec.Parameter.OPENS
import dev.djabari.growingexpensetracker.spec.Parameter.PERIOD
import dev.djabari.growingexpensetracker.spec.Parameter.SETTING
import dev.djabari.growingexpensetracker.spec.Parameter.SOURCE
import dev.djabari.growingexpensetracker.spec.Parameter.STATUS

enum class Entity { TRANSACTION, SOURCE, CATEGORY, BUDGET }
enum class TabIcon { HOME, HISTORY, BUDGET, CHART, WALLET, BILL, LOAN, SETTINGS }
enum class BillStatus { UPCOMING, OVERDUE, ALL }
enum class FilterType { DIRECTION, KIND, DATE, CATEGORY, SOURCE, BUDGET, UNPAID }
enum class Setting { COUNT_LOANS_IN_TOTALS }

/** [entity] is set for parameters that point at one of the user's items. */
enum class Parameter(val entity: Entity? = null) {
    LABEL, PERIOD, DIRECTION, KIND,
    SOURCE(Entity.SOURCE), BUDGET(Entity.BUDGET), CATEGORY(Entity.CATEGORY),
    STATUS, LIMIT, FILTERS, SETTING, OPENS,
}

/**
 * The component catalog: the one list of everything an interface can be made of. The validator and the
 * renderer both use it, and so will the text and schema the AI gets, so they can't disagree.
 */
enum class ComponentType(
    /** For the AI: what it shows and when to use it. */
    val description: String,
    val parameters: Set<Parameter> = setOf(LABEL),
    val required: Set<Parameter> = emptySet(),
    /** Set for form fields: the forms this field belongs to. */
    val fieldOf: Set<Entity> = emptySet(),
    /** A form for one of [fieldOf] that leaves this field out can't be saved. */
    val mustBeShown: Boolean = false,
    /** Set for the parts of a page: what the page is about. They are nowhere else. */
    val pageOf: Entity? = null,
) {
    // Display
    SOURCE_LIST(
        "Every source (bank account, cash, wallet) with its balance. Use when the user has more than one place " +
            "for money or wants to see balances.",
        setOf(LABEL, LIMIT),
    ),
    NET_WORTH_CARD(
        "One large number: the money in all sources, plus what others owe the user, minus what the user owes. A " +
            "small line shows the last 6 months. It stands out, so use it once, at the top of a screen.",
        setOf(LABEL),
    ),
    INCOME_EXPENSE_SUMMARY(
        "Total income and total spending in a period. With a direction it shows only that one. Use for " +
            "'how much did I spend this month'. Without a period: this month.",
        setOf(LABEL, PERIOD, DIRECTION),
    ),
    SPENDING_SUMMARY(
        "What a period cost, in more detail: the total, more or less than in the period before, how much a day, the category " +
            "with the most and the largest expense. Use for 'how am I doing' or 'compare with last month'. Without a period: this month.",
        setOf(LABEL, PERIOD),
    ),
    BUDGET_CARD(
        "One budget or all of them: the limit, the amount spent this period and a progress bar. A budget counts every " +
            "expense in its period that fits its categories, also ones recorded earlier. Use when " +
            "the user wants to control spending or know what they can still spend. Tapping it shows its spending day by " +
            "day, categories, earlier periods and transactions, so nothing else is needed for those. Without a budget: all.",
        setOf(LABEL, BUDGET),
    ),
    NET_WORTH_CHART(
        "A line showing how net worth changed over a period. Without a period: the last 6 months.",
        setOf(LABEL, PERIOD),
    ),
    CATEGORY_CHART(
        "A pie chart and bars comparing categories by the amount spent, or earned with direction income. Always shows every category. " +
            "Use for 'where does my money go'. Without a period: this month.",
        setOf(LABEL, PERIOD, DIRECTION),
    ),
    TRANSACTION_LIST(
        "Transactions, newest first, narrowed by any of its parameters. Use with a limit for recent ones, or " +
            "without any parameter for the full history, which can always be searched and filtered. Without a period: all time. " +
            "Not for one budget: tapping its budget_card shows its transactions.",
        setOf(LABEL, PERIOD, DIRECTION, KIND, SOURCE, CATEGORY, LIMIT),
    ),
    BILL_LIST(
        "Unpaid bills and subscriptions with their due dates and a button to mark each as paid. With a limit, the next " +
            "ones. Without, all of them, for a user who mainly wants to manage bills. The history has them, too. Without a status: all.",
        setOf(LABEL, STATUS, LIMIT),
    ),
    LOAN_SUMMARY("Money the user lent or borrowed and what is left of each loan."),
    CATEGORY_LIST("The names of all categories. Use to manage them."),

    // Structure
    SECTION_HEADER("A heading that groups the components or fields below it.", required = setOf(LABEL)),
    FILTER_BAR(
        "Lets the user narrow the one transaction list on the same screen. The full history has one without this.", setOf(FILTERS), setOf(FILTERS),
    ),
    ACTION_BUTTON(
        "A button that opens another screen, such as a form to add an expense. Several directly below each other " +
            "are shown as tiles in a row.", setOf(LABEL, OPENS), setOf(LABEL, OPENS),
    ),
    SETTING_SWITCH(
        "A switch for an app setting. count_loans_in_totals decides whether lent, borrowed and repaid money " +
            "counts in income, spending and budgets.",
        setOf(SETTING), setOf(SETTING),
    ),
    DATA_TOOLS(
        "Buttons to export everything to a file, import a file, and open the app's own settings with the automatic " +
            "backup. Use when the user wants to manage, back up, export or import their data, or wants a settings screen.",
    ),

    // Parts of the page of a budget
    BUDGET_PROGRESS(
        "The shown period with buttons to the ones before and after, the limit, what is spent and what is left. It makes a screen the page of a budget. " +
            "Without a budget: of every budget that has no page of its own.",
        setOf(BUDGET), pageOf = Entity.BUDGET,
    ),
    BUDGET_SPENDING("A line with the spending day by day, against the limit and the period before.", emptySet(), pageOf = Entity.BUDGET),
    BUDGET_CATEGORIES("A pie chart and bars with the spending by category. Tapping one narrows the page to it.", emptySet(), pageOf = Entity.BUDGET),
    BUDGET_PERIODS("The last periods next to each other, to compare them and to go to one.", emptySet(), pageOf = Entity.BUDGET),

    // Parts of the page of a source
    SOURCE_BALANCE(
        "The balance, large, and how many transactions there are. It makes a screen the page of a source. Without a source: of every source that has no page of its own.",
        setOf(SOURCE), pageOf = Entity.SOURCE,
    ),
    SOURCE_ACTIONS("Buttons to transfer from it and to correct its balance.", emptySet(), pageOf = Entity.SOURCE),
    SOURCE_CHART("A line with its balance over the last 6 months.", emptySet(), pageOf = Entity.SOURCE),

    // Parts of the page of a category
    CATEGORY_TOTAL(
        "What its transactions add up to, large, and how many there are. It makes a screen the page of a category. Without a category: of every category that has no page of its own.",
        setOf(CATEGORY), pageOf = Entity.CATEGORY,
    ),
    CATEGORY_MONTHS("The last 6 months next to each other. Tapping one narrows the page to it.", emptySet(), pageOf = Entity.CATEGORY),

    // Form fields
    AMOUNT_FIELD("The amount.", fieldOf = setOf(Entity.TRANSACTION), mustBeShown = true),
    SOURCE_FIELD("The source paid from or into.", fieldOf = setOf(Entity.TRANSACTION), mustBeShown = true),
    CATEGORY_FIELD("The category. Hidden: Uncategorized.", fieldOf = setOf(Entity.TRANSACTION)),
    DATE_FIELD("The date. Hidden: today.", fieldOf = setOf(Entity.TRANSACTION)),
    DIRECTION_FIELD(
        "Income, expense or transfer. Hidden: the form's direction, otherwise expense.", fieldOf = setOf(Entity.TRANSACTION),
    ),
    KIND_FIELD("Normal, bill, subscription, repeating, a loan or a balance correction. Hidden: normal.", fieldOf = setOf(Entity.TRANSACTION)),
    BUDGET_FIELD(
        "Chooses a budget that only counts expenses the user picks for it. Most budgets count by category on their own, " +
            "so leave this out unless the user wants to pick expenses for a budget. The app hides it if there is no such budget.",
        fieldOf = setOf(Entity.TRANSACTION),
    ),
    DESTINATION_FIELD("The source a transfer goes to.", fieldOf = setOf(Entity.TRANSACTION)),
    DUE_DATE_FIELD("When a bill or subscription must be paid.", fieldOf = setOf(Entity.TRANSACTION)),
    REPEAT_FIELD("How often a repeating transaction or a subscription comes back.", fieldOf = setOf(Entity.TRANSACTION)),
    PERSON_FIELD("Who the user lent to or borrowed from.", fieldOf = setOf(Entity.TRANSACTION)),
    LOAN_FIELD("The loan a repayment pays back.", fieldOf = setOf(Entity.TRANSACTION)),
    NOTES_FIELD("A free text. Hidden: empty.", fieldOf = setOf(Entity.TRANSACTION)),
    NAME_FIELD("The name.", fieldOf = setOf(Entity.SOURCE, Entity.CATEGORY, Entity.BUDGET), mustBeShown = true),
    STARTING_BALANCE_FIELD("The balance to start from.", fieldOf = setOf(Entity.SOURCE)),
    SPENDING_LIMIT_FIELD("The most to spend each period.", fieldOf = setOf(Entity.BUDGET), mustBeShown = true),
    BUDGET_PERIOD_FIELD("Whether the budget starts again every month or year, or has a start and end date of its own, such as for a holiday.", fieldOf = setOf(Entity.BUDGET), mustBeShown = true),
    DATE_RANGE_FIELD("When the budget starts and ends.", fieldOf = setOf(Entity.BUDGET)),
    CATEGORY_RULES_FIELD("Which expenses the budget counts: all, some categories, all but some, or only ones the user picks.", fieldOf = setOf(Entity.BUDGET)),
    ;

    val isField: Boolean get() = fieldOf.isNotEmpty()
}
