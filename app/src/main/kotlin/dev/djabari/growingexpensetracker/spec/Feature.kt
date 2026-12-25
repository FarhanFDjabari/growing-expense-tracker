package dev.djabari.growingexpensetracker.spec

/**
 * The parts of the app that a layout can show in part. The app decides where they lead, so the same tap does the same in
 * every layout:
 *
 * - Each of them has one home. If the layout shows all of it in a screen, that screen is the home. Otherwise the app has
 *   a complete screen of its own, made of [components].
 * - A component that shows only some of it leads to the home.
 *
 * What is about one item, such as a budget, needs no home: its detail screen is the same everywhere.
 */
enum class Feature(val components: List<ComponentSpec>) {
    HISTORY(listOf(ComponentSpec("history", ComponentType.TRANSACTION_LIST))),
    NET_WORTH(listOf(ComponentSpec("net_worth", ComponentType.NET_WORTH_CHART), ComponentSpec("net_worth_sources", ComponentType.SOURCE_LIST))),
    BILLS(listOf(ComponentSpec("bills", ComponentType.BILL_LIST))),
    SOURCES(listOf(ComponentSpec("sources", ComponentType.SOURCE_LIST))),
    ;

    /** The component of [screen] that shows all of this, if there is one. */
    fun homeIn(screen: ScreenSpec): ComponentSpec? = if (screen.form != null) null else screen.components.find {
        when (this) {
            // With a filter bar, the user can get from what it starts with to everything.
            HISTORY -> it.showsEverything || (it.type == ComponentType.TRANSACTION_LIST && it.limit == null && screen.components.any { bar -> bar.type == ComponentType.FILTER_BAR })
            NET_WORTH -> it.type == ComponentType.NET_WORTH_CHART
            BILLS -> it.type == ComponentType.BILL_LIST && it.limit == null && (it.status == null || it.status == BillStatus.ALL)
            SOURCES -> it.type == ComponentType.SOURCE_LIST && it.limit == null
        }
    }

    companion object {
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
