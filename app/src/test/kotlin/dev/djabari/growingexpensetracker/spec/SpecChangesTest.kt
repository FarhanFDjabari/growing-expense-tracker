package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.ai.layout
import dev.djabari.growingexpensetracker.spec.SpecChange.Action.ADDED
import dev.djabari.growingexpensetracker.spec.SpecChange.Action.CHANGED
import dev.djabari.growingexpensetracker.spec.SpecChange.Action.MOVED
import dev.djabari.growingexpensetracker.spec.SpecChange.Action.REMOVED
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpecChangesTest {
    private val basic = layout(ReadyLayout.BASIC)
    private val chart = ComponentSpec("chart", ComponentType.CATEGORY_CHART, label = "Where it goes")

    private fun InterfaceSpec.home(change: (List<ComponentSpec>) -> List<ComponentSpec>) =
        copy(screens = screens.map { if (it.id == "home") it.copy(components = change(it.components)) else it })

    private fun changes(new: InterfaceSpec) = basic.changesTo(new)

    @Test
    fun `one change at a time`() {
        assertEquals(emptyList(), changes(basic))
        assertEquals(listOf(SpecChange(ADDED, ComponentType.CATEGORY_CHART, "Where it goes")), changes(basic.home { it + chart }))
        assertEquals(listOf(SpecChange(REMOVED, ComponentType.SOURCE_LIST, "Accounts")), changes(basic.home { it.filter { c -> c.id != "sources" } }))
        assertEquals(
            listOf(SpecChange(CHANGED, ComponentType.SOURCE_LIST, "Wallets")),
            changes(basic.home { it.map { c -> if (c.id == "sources") c.copy(label = "Wallets") else c } }),
        )
        assertEquals(
            listOf(SpecChange(MOVED, ComponentType.TRANSACTION_LIST, "Recent")),
            changes(basic.home { listOf(it.last()) + it.dropLast(1) }),
        )
    }

    @Test
    fun `another type under the same ID is a removal`() {
        assertEquals(
            listOf(SpecChange(ADDED, ComponentType.CATEGORY_CHART, "Where it goes"), SpecChange(REMOVED, ComponentType.SOURCE_LIST, "Accounts")),
            changes(basic.home { it.map { c -> if (c.id == "sources") chart.copy(id = "sources") else c } }),
        )
    }

    @Test
    fun `a component on another screen is moved, and screens count as one`() {
        val moved = basic.home { it.filter { c -> c.id != "sources" } }.let {
            it.copy(
                tabs = it.tabs + TabSpec("money", TabIcon.WALLET),
                screens = it.screens + ScreenSpec("money", "Money", null, listOf(basic.screens[0].components.first { c -> c.id == "sources" }, chart)),
            )
        }
        assertEquals(listOf(SpecChange(ADDED, label = "Money"), SpecChange(MOVED, ComponentType.SOURCE_LIST, "Accounts")), changes(moved))
        assertEquals(
            listOf(SpecChange(MOVED, ComponentType.SOURCE_LIST, "Accounts"), SpecChange(REMOVED, label = "Money")),
            moved.changesTo(basic),
        )
    }

    /** Whatever is thrown away has to be reported, because only then the user is asked first. */
    @Test
    fun `random changes never lose something silently`() {
        val random = Random(1)
        val all = ReadyLayout.entries.map(::layout)
        repeat(3_000) {
            val old = all.random(random)
            var new = if (random.nextInt(4) == 0) all.random(random) else old
            repeat(random.nextInt(4)) {
                new = new.copy(
                    tabs = if (random.nextBoolean()) new.tabs.shuffled(random) else new.tabs.take(random.nextInt(1, 6)),
                    screens = new.screens.map { s ->
                        when (random.nextInt(4)) {
                            0 -> s.copy(components = s.components.shuffled(random))
                            1 -> s.copy(components = s.components.drop(1))
                            else -> s
                        }
                    },
                )
            }
            val changes = old.changesTo(new)
            val kept = new.screens.flatMap { it.components }.map { it.id to it.type }.toSet()
            val lost = old.screens.flatMap { it.components }.filter { (it.id to it.type) !in kept }
            if (lost.isNotEmpty()) assertTrue(changes.any { it.action == REMOVED }, "$lost")
            if (new == old) assertEquals(emptyList(), changes)
        }
    }
}
