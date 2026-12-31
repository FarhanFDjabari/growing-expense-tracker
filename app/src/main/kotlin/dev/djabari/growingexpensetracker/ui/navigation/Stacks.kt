package dev.djabari.growingexpensetracker.ui.navigation

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.ui.FoundOrigin
import dev.djabari.growingexpensetracker.ui.Subject
import dev.djabari.growingexpensetracker.ui.form.Filled
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import java.io.Serializable

/** Where the user can be in their interface. */
internal sealed interface Place : Serializable {
    /** A screen of the interface spec. */
    data class Screen(val id: String) : Place

    /**
     * A complete built-in form. Without an [id] it adds a new item, for a transaction of [startKind] or with what
     * [draft] already holds.
     */
    data class Edit(
        val entity: Entity, val id: Long?, val startKind: Kind? = null, val draft: TransactionDraft? = null,
        val origin: FoundOrigin? = null,
        /** What the user wrote about it already. */
        val line: String = "",
        /** What they already have from the quick entry. */
        val filled: Filled? = null,
        /** Set if the transaction can only be this, because that is what was tapped. */
        val direction: Direction? = null,
        val kind: Kind? = null,
    ) : Place

    /** The transactions behind something that was tapped. [about] is the item, if it is one that can be edited. */
    data class History(val filter: TransactionFilter, val about: Subject?) : Place

    /** The app's own screen for all of a feature that the layout shows only in part. */
    data class Whole(val feature: Feature) : Place
}

/** A [place] the user went to, and the item it grew out of, if any. */
internal data class Stop(val place: Place, val origin: String? = null) : Serializable

/**
 * What is open in each tab, and which [tab] the user is in. A tab is named by its screen, which is always its first stop.
 * Every change is a new value, so this knows nothing of the screen and is tested without one.
 */
internal data class Stacks(val tab: String, private val opened: Map<String, List<Stop>> = emptyMap()) : Serializable {
    operator fun get(tab: String): List<Stop> = opened[tab] ?: listOf(Stop(Place.Screen(tab)))

    /** The stops of the tab the user is in. */
    val here: List<Stop> get() = this[tab]
    val place: Place get() = here.last().place

    /** The tabs that Back leads through. From any other one it goes to the [first], and only from there out of the app. */
    fun trail(first: String): List<String> = listOf(first, tab).distinct()

    fun open(place: Place, origin: String? = null) = with(here + Stop(place, origin))

    /** Closes what was opened last, or else returns to the [first] tab as the user left it. */
    fun back(first: String): Stacks = if (here.size > 1) with(here.dropLast(1)) else copy(tab = first)

    /** To a tab, [asLeft] or from its start. The current one always starts again. */
    fun show(tab: String, asLeft: Boolean = true): Stacks =
        Stacks(tab, if (asLeft && tab != this.tab) opened else opened - tab)

    /** Leaves the form of a deleted [item], and the history that was opened for it. */
    fun without(item: Subject): Stacks = with(here.filterNot { it.place.isAbout(item) })

    /**
     * Only these [tabs], each up to the first stop that is gone. In the tab the user is in, that is only a screen the
     * interface doesn't have anymore. What is about a deleted item stays until [without], because whatever deletes it may
     * still be on that screen.
     */
    fun there(tabs: List<String>, hasScreen: (Place) -> Boolean, hasItem: (Place) -> Boolean): Stacks {
        val now = tab.takeIf { it in tabs } ?: tabs.first()
        return Stacks(
            now,
            opened.filterKeys { it in tabs }.mapValues { (tab, stops) -> stops.takeWhile { hasScreen(it.place) && (tab == now || hasItem(it.place)) } }
                .filterValues { it.isNotEmpty() },
        )
    }

    private fun with(stops: List<Stop>) = copy(opened = opened + (tab to stops))
}

private fun Place.isAbout(item: Subject): Boolean = when (this) {
    is Place.Edit -> id != null && Subject(entity, id) == item
    is Place.History -> about == item
    is Place.Screen, is Place.Whole -> false
}

/** False for a screen this interface doesn't have anymore. */
internal fun InterfaceSpec.has(place: Place): Boolean = place !is Place.Screen || screen(place.id) != null

/** False for what is about a deleted item. */
internal fun Book.has(place: Place): Boolean = when (place) {
    is Place.Edit -> place.id == null || Subject(place.entity, place.id) in this
    is Place.History -> place.about == null || place.about in this
    is Place.Screen, is Place.Whole -> true
}

private operator fun Book.contains(item: Subject): Boolean = when (item.entity) {
    Entity.TRANSACTION -> item.id in details
    Entity.SOURCE -> item.id in sourceNames
    Entity.CATEGORY -> item.id in categoryNames
    Entity.BUDGET -> item.id in budgetPostNames
}
