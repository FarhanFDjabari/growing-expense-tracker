package dev.djabari.growingexpensetracker.spec

/**
 * The parts of the app that a layout can show in part. The app decides where they lead, so the same tap does the same in
 * every layout:
 *
 * - Each of them has one home. If the layout shows all of it in a screen, that screen is the home. Otherwise the app has
 *   a complete screen of its own, made of [components].
 * - A component that shows only some of it leads to the home.
 *
 * What is about one item, such as one budget, needs no home: its detail screen is the same everywhere.
 *
 * Together they are everything the app shows, so the overview in the chat and the choice at the first start use them, too.
 */
enum class Feature(
    val components: List<ComponentSpec>,
    /** What this is only a view of, if it is no feature of its own. Then its home, if no layout has one, is there. */
    val part: Part? = null,
) {
    HISTORY(listOf(ComponentSpec("history", ComponentType.TRANSACTION_LIST))),
    NET_WORTH(listOf(ComponentSpec("net_worth", ComponentType.NET_WORTH_CHART), ComponentSpec("summary", ComponentType.SPENDING_SUMMARY), ComponentSpec("spending", ComponentType.CATEGORY_CHART))),
    /** A bill is a transaction that isn't paid yet, so the history has them all. */
    BILLS(emptyList(), Part(HISTORY, TransactionFilter(unpaid = true))),
    SOURCES(listOf(ComponentSpec("sources", ComponentType.SOURCE_LIST, label = "Accounts"))),
    BUDGETS(listOf(ComponentSpec("budgets", ComponentType.BUDGET_CARD, budget = ItemRef.All))),
    LOANS(listOf(ComponentSpec("loans", ComponentType.LOAN_SUMMARY))),
    CATEGORIES(listOf(ComponentSpec("categories", ComponentType.CATEGORY_LIST))),
    ;

    /** The component of [screen] that shows all of this, if there is one. */
    fun homeIn(screen: ScreenSpec): ComponentSpec? = if (screen.form != null || screen.isPage) null else screen.components.find {
        when (this) {
            // With a filter bar, the user can get from what it starts with to everything.
            HISTORY -> it.showsEverything || (it.type == ComponentType.TRANSACTION_LIST && it.limit == null && screen.components.any { bar -> bar.type == ComponentType.FILTER_BAR })
            NET_WORTH -> it.type == ComponentType.NET_WORTH_CHART
            BILLS -> it.type == ComponentType.BILL_LIST && it.limit == null && (it.status == null || it.status == BillStatus.ALL)
            SOURCES -> it.type == ComponentType.SOURCE_LIST && it.limit == null
            BUDGETS -> it.type == ComponentType.BUDGET_CARD && (it.budget == null || it.budget == ItemRef.All)
            LOANS -> it.type == ComponentType.LOAN_SUMMARY
            CATEGORIES -> it.type == ComponentType.CATEGORY_LIST
        }
    }

    class Part(val of: Feature, val filter: TransactionFilter)

    companion object {
        /** The filters of a history that the layout says nothing about. */
        val FILTERS = listOf(FilterType.DATE, FilterType.UNPAID, FilterType.DIRECTION, FilterType.KIND, FilterType.CATEGORY, FilterType.SOURCE)

        /** What [component] shows only a part of, or null if there is nothing more to see. */
        fun behind(component: ComponentSpec): Feature? = when (component.type) {
            ComponentType.NET_WORTH_CARD -> NET_WORTH
            ComponentType.TRANSACTION_LIST -> HISTORY.takeIf { !component.showsEverything }
            ComponentType.BILL_LIST -> BILLS.takeIf { component.limit != null || (component.status != null && component.status != BillStatus.ALL) }
            ComponentType.SOURCE_LIST -> SOURCES.takeIf { component.limit != null }
            else -> null
        }
    }
}

/** Whether this is a list of all transactions. The app gives it a search and filters by itself. */
val ComponentSpec.showsEverything: Boolean
    get() = type == ComponentType.TRANSACTION_LIST && limit == null && direction == null && kind == null &&
        (period == null || period == Period.ALL_TIME) && items().values.all { it == ItemRef.All }

/** The screen of this interface that shows all of [feature]: a tab if possible, and the one with the least else on it. */
fun InterfaceSpec.homeOf(feature: Feature): ScreenSpec? {
    val homes = screens.filter { feature.homeIn(it) != null }
    fun isTab(screen: ScreenSpec) = tabs.any { it.screen == screen.id }
    return homes.minWithOrNull(compareBy({ !isTab(it) }, { it.components.size }))
}

/** Where [feature] is: on a [screen] of the interface, or on the app's own screen for it. */
class Home(val feature: Feature, val screen: ScreenSpec?, /** What its list has to show. */ val filter: TransactionFilter?)

fun InterfaceSpec.whereIs(feature: Feature): Home {
    val screen = homeOf(feature)
    return if (screen != null || feature.part == null) Home(feature, screen, null) else Home(feature.part.of, homeOf(feature.part.of), feature.part.filter)
}
