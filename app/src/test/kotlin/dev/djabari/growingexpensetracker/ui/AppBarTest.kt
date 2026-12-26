package dev.djabari.growingexpensetracker.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class AppBarTest {
    /** Each screen used to set the size of its title, and they drifted apart. */
    @Test
    fun `every screen uses the app bar that decides the size of the title`() {
        val own = File("src/main/kotlin").walk().filter { it.extension == "kt" && "TopAppBar(" in it.readText() }.map { it.name }.toList()
        assertEquals(listOf("AppBar.kt"), own)
    }
}
