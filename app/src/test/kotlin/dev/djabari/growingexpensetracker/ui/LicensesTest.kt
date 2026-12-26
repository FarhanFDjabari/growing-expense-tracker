package dev.djabari.growingexpensetracker.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LicensesTest {
    /** A library that is added later has to be named as well. The build says what a release contains. */
    @Test
    fun `everything the app contains is in the list of licenses`() {
        val groups = System.getProperty("releaseGroups")!!.split(',')
        assertTrue("androidx.room3" in groups, "$groups")
        val known = THIRD_PARTIES.flatMap { it.groups }
        assertEquals(emptyList(), groups.filter { group -> known.none { group == it || group.startsWith("$it.") } })
        assertEquals(emptyList(), known.filter { name -> groups.none { it == name || it.startsWith("$name.") } })
    }

    @Test
    fun `the full text of every license is in the app`() {
        fun text(license: License) = File("src/main/assets/${license.file}").readText()
        assertTrue("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION" in text(License.APACHE))
        assertTrue("PERMISSION & CONDITIONS" in text(License.OPEN_FONT))
    }
}
