package dev.djabari.growingexpensetracker.spec

import kotlinx.serialization.Serializable

/** One difference between two interfaces. [type] is null for a whole screen, whose title is then in [label]. */
@Serializable
data class SpecChange(
    @Serializable(ActionSerializer::class) val action: Action,
    @Serializable(ComponentTypeSerializer::class) val type: ComponentType? = null,
    val label: String? = null,
    /** What it is now, if this is about currencies. Then the others are null. */
    @Serializable(CurrencyModeSerializer::class) val currencies: CurrencyMode? = null,
) {
    enum class Action { ADDED, CHANGED, MOVED, REMOVED }
}

internal object ActionSerializer : LowercaseSerializer<SpecChange.Action>(SpecChange.Action.entries)

/**
 * What is different in [new], found by comparing IDs. The app works this out itself, so the list is right even
 * when the AI's message isn't. The contents of an added or removed screen aren't listed one by one.
 */
fun InterfaceSpec.changesTo(new: InterfaceSpec): List<SpecChange> = buildList {
    if (currencies != new.currencies) add(SpecChange(SpecChange.Action.CHANGED, currencies = new.currencies))
    val oldPlaces = places()
    val newPlaces = new.places()
    val keptScreens = screens.map { it.id }.intersect(new.screens.map { it.id }.toSet())

    // A component that got another type under the same ID is really a different one.
    fun same(id: String) = oldPlaces.getValue(id).second.type == newPlaces[id]?.second?.type

    new.screens.forEach { screen ->
        val before = screen(screen.id)
        when {
            before == null -> {
                add(SpecChange(SpecChange.Action.ADDED, label = screen.title))
                if (screen.isPage) leftOutBy(screen).forEach { add(SpecChange(SpecChange.Action.REMOVED, it)) }
            }
            before.title != screen.title || before.form != screen.form ->
                add(SpecChange(SpecChange.Action.CHANGED, label = screen.title))
        }
    }
    // Which screens are tabs, their order and their icons.
    val oldTabs = tabs.filter { it.screen in keptScreens }
    val newTabs = new.tabs.filter { it.screen in keptScreens }
    newTabs.filter { it !in oldTabs }.forEach { add(SpecChange(SpecChange.Action.MOVED, label = new.screen(it.screen)!!.title)) }
    oldTabs.filter { old -> newTabs.none { it.screen == old.screen } }
        .forEach { add(SpecChange(SpecChange.Action.MOVED, label = new.screen(it.screen)!!.title)) }
    val stayedTabs = oldTabs.map { it.screen }.intersect(newTabs.map { it.screen }.toSet())
    movedIn(oldTabs.map { it.screen }.filter { it in stayedTabs }, newTabs.map { it.screen }.filter { it in stayedTabs })
        .forEach { add(SpecChange(SpecChange.Action.MOVED, label = new.screen(it)!!.title)) }

    newPlaces.forEach { (id, place) ->
        val (screen, component) = place
        val before = oldPlaces[id]
        when {
            before == null || !same(id) -> if (screen in keptScreens) add(component.change(SpecChange.Action.ADDED))
            before.first != screen -> add(component.change(SpecChange.Action.MOVED))
            before.second != component -> add(component.change(SpecChange.Action.CHANGED))
        }
    }
    keptScreens.forEach { id ->
        fun InterfaceSpec.stayed(other: Map<String, Pair<String, ComponentSpec>>) =
            screen(id)!!.components.map { it.id }.filter { other[it]?.first == id }
        movedIn(stayed(newPlaces), new.stayed(oldPlaces)).forEach { add(newPlaces.getValue(it).second.change(SpecChange.Action.MOVED)) }
    }

    screens.filter { it.id !in keptScreens }.forEach { add(SpecChange(SpecChange.Action.REMOVED, label = it.title)) }
    oldPlaces.forEach { (id, place) ->
        if (place.first in keptScreens && !same(id)) add(place.second.change(SpecChange.Action.REMOVED))
    }
}.distinct()

private fun InterfaceSpec.places(): Map<String, Pair<String, ComponentSpec>> =
    screens.flatMap { screen -> screen.components.map { it.id to (screen.id to it) } }.toMap()

private fun ComponentSpec.change(action: SpecChange.Action) = SpecChange(action, type, label)

/** The fewest IDs that have to move to get from one order to the other. Both lists hold the same IDs. */
private fun movedIn(old: List<String>, new: List<String>): List<String> {
    val position = old.withIndex().associate { it.value to it.index }
    // The longest run of IDs that kept their order stays, and the rest moved.
    val best = mutableListOf<List<String>>()
    new.forEach { id ->
        val before = best.filter { position.getValue(it.last()) < position.getValue(id) }.maxByOrNull { it.size }.orEmpty()
        best += listOf(before + id)
    }
    return new - best.maxByOrNull { it.size }.orEmpty().toSet()
}
