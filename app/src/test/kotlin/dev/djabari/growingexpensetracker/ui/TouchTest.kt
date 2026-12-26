package dev.djabari.growingexpensetracker.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class TouchTest {
    /** Otherwise the same kind of action soon feels different on every screen. */
    @Test
    fun `only one place makes the phone vibrate`() {
        val own = File("src/main/kotlin").walk().filter { it.extension == "kt" && "performHapticFeedback" in it.readText() }.map { it.name }.toList()
        assertEquals(listOf("Touch.kt"), own)
    }
}
