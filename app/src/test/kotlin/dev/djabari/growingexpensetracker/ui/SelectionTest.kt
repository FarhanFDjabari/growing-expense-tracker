package dev.djabari.growingexpensetracker.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SelectionTest {
    @Test
    fun `picking, all of them, and what is gone`() {
        val selection = Selection()
        selection.list("list", setOf(1, 2, 3))
        selection.toggle(2)
        selection.toggle(3)
        selection.toggle(3)
        assertEquals(setOf(2L), selection.ids)
        // Only what the lists show now.
        selection.list("list", setOf(1, 2))
        selection.list("bills", setOf(9))
        selection.selectAll()
        assertEquals(setOf(1L, 2, 9), selection.ids)
        selection.keepOnly(setOf(1, 5))
        assertEquals(setOf(1L), selection.ids)
        // Another screen has other lists.
        selection.leave()
        selection.selectAll()
        assertFalse(selection.isActive)
    }
}
