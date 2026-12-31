package dev.djabari.growingexpensetracker.ui.navigation

import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.CHAT
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.CLOUD
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.CONNECT
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.CURRENCIES
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.CURRENCY
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.IMPORT
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.INTERFACE
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.PICK
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.SETTINGS
import dev.djabari.growingexpensetracker.ui.navigation.Stage.Name.WELCOME
import kotlin.test.Test
import kotlin.test.assertEquals

class StagesTest {
    private fun open(vararg covers: Cover, imports: Boolean = false, welcomed: Boolean = true, hasCurrency: Boolean = true, hasLayout: Boolean = true) =
        stages(covers.toList(), imports, welcomed, hasCurrency, hasLayout).map { it.name }

    @Test
    fun `the first start leads from the welcome to the layout`() {
        assertEquals(listOf(WELCOME), open(welcomed = false, hasCurrency = false, hasLayout = false))
        assertEquals(listOf(CURRENCY), open(hasCurrency = false, hasLayout = false))
        assertEquals(listOf(PICK), open(hasLayout = false))
        assertEquals(listOf(INTERFACE), open())
    }

    @Test
    fun `without a currency, only a backup can be opened`() {
        assertEquals(listOf(WELCOME, CLOUD), open(Cover.CLOUD, welcomed = false, hasCurrency = false, hasLayout = false))
        assertEquals(listOf(WELCOME, CLOUD, IMPORT), open(Cover.CLOUD, imports = true, welcomed = false, hasCurrency = false, hasLayout = false))
        assertEquals(listOf(CURRENCY), open(Cover.SETTINGS, hasCurrency = false))
    }

    @Test
    fun `what covers the interface is above it, and an import above everything`() {
        assertEquals(listOf(INTERFACE, SETTINGS, CURRENCIES), open(Cover.SETTINGS, Cover.CURRENCIES))
        assertEquals(listOf(INTERFACE, SETTINGS, IMPORT), open(Cover.SETTINGS, imports = true))
        assertEquals(listOf(INTERFACE, IMPORT), open(imports = true))
    }

    @Test
    fun `without a layout, no way leads from the key back to the chat`() {
        assertEquals(listOf(PICK, CONNECT), open(Cover.CHAT, Cover.CONNECT, hasLayout = false))
        assertEquals(listOf(PICK, CONNECT, SETTINGS), open(Cover.CHAT, Cover.CONNECT, Cover.SETTINGS, hasLayout = false))
        assertEquals(listOf(INTERFACE, CHAT, CONNECT), open(Cover.CHAT, Cover.CONNECT))
        assertEquals(listOf(PICK, CHAT), open(Cover.CHAT, hasLayout = false))
    }

    @Test
    fun `what is opened later is always further in`() {
        val all = stages(listOf(Cover.CHAT, Cover.SETTINGS, Cover.CLOUD), imports = true, welcomed = true, hasCurrency = true, hasLayout = false)
        assertEquals(all.map { it.depth }.sorted().distinct(), all.map { it.depth })
    }
}
