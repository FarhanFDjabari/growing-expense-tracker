package dev.djabari.growingexpensetracker.ui.navigation

import dev.djabari.growingexpensetracker.spec.Entity
import dev.djabari.growingexpensetracker.spec.Feature
import dev.djabari.growingexpensetracker.spec.TransactionFilter
import dev.djabari.growingexpensetracker.ui.Subject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class StacksTest {
    private val tabs = listOf("home", "accounts", "charts")
    private val cash = Subject(Entity.SOURCE, 2)
    private val aboutCash = Place.History(TransactionFilter(), cash)
    private val editCash = Place.Edit(Entity.SOURCE, 2)
    private val everything: (Place) -> Boolean = { true }
    private fun Stacks.places() = here.map { it.place }

    @Test
    fun `a tab begins with its screen, and what is opened comes on top`() {
        val start = Stacks("accounts")
        assertEquals(listOf<Place>(Place.Screen("accounts")), start.places())
        val opened = start.open(aboutCash, origin = "card").open(editCash)
        assertEquals(listOf(Place.Screen("accounts"), aboutCash, editCash), opened.places())
        assertEquals("card", opened.here[1].origin)
        assertEquals(start.open(aboutCash, origin = "card"), opened.back("home"))
    }

    @Test
    fun `each tab keeps what is open in it`() {
        val inCharts = Stacks("accounts").open(aboutCash).show("charts")
        assertEquals(listOf<Place>(Place.Screen("charts")), inCharts.places())
        assertEquals(aboutCash, inCharts.show("accounts").place)
        // From outside, all of a feature is wanted, whatever was open there.
        assertEquals(Place.Screen("accounts"), inCharts.show("accounts", asLeft = false).place)
    }

    @Test
    fun `the current tab starts again when it is tapped`() {
        val opened = Stacks("accounts").open(aboutCash).open(editCash)
        assertEquals(Place.Screen("accounts"), opened.show("accounts").place)
    }

    @Test
    fun `back leads through what is open, then to the first tab as it was left`() {
        val stacks = Stacks("home").open(Place.Whole(Feature.BILLS)).show("accounts").open(aboutCash)
        assertEquals(listOf("home", "accounts"), stacks.trail("home"))
        val once = stacks.back("home")
        assertEquals(Place.Screen("accounts"), once.place)
        val twice = once.back("home")
        assertEquals("home", twice.tab)
        assertEquals(Place.Whole(Feature.BILLS), twice.place)
        assertEquals(listOf("home"), twice.trail("home"))
    }

    @Test
    fun `a deleted item takes its form and its history along`() {
        assertEquals(Place.Screen("accounts"), Stacks("accounts").open(aboutCash).open(editCash).without(cash).place)
        // The history of an account stays when one of its transactions is deleted.
        assertEquals(aboutCash, Stacks("accounts").open(aboutCash).open(Place.Edit(Entity.TRANSACTION, 2)).without(Subject(Entity.TRANSACTION, 2)).place)
        // A new item has no ID yet.
        val new = Place.Edit(Entity.SOURCE, null)
        assertEquals(new, Stacks("accounts").open(new).without(cash).place)
    }

    @Test
    fun `a tab ends before the first stop that is gone, also while another one is shown`() {
        val stacks = Stacks("accounts").open(aboutCash).open(Place.Edit(Entity.TRANSACTION, 7)).show("home").there(tabs, everything) { it != aboutCash }
        assertEquals("home", stacks.tab)
        assertEquals(Place.Screen("accounts"), stacks.show("accounts").place)
    }

    /** Whatever deletes it is still on that screen, and leaves it when it is done. */
    @Test
    fun `a deleted item stays open where the user is, until it is left`() {
        val stacks = Stacks("accounts").open(aboutCash).open(editCash).there(tabs, everything) { it != aboutCash && it != editCash }
        assertEquals(editCash, stacks.place)
        assertEquals(Place.Screen("accounts"), stacks.without(cash).place)
    }

    @Test
    fun `a screen that left the interface closes everywhere`() {
        val bills = Place.Screen("bills")
        val stacks = Stacks("home").open(bills).open(aboutCash)
        assertEquals(Place.Screen("home"), stacks.there(tabs, { it != bills }, everything).place)
        assertEquals(Place.Screen("home"), stacks.show("charts").there(tabs, { it != bills }, everything).back("home").place)
    }

    @Test
    fun `without its tab, the user is in the first one`() {
        val stacks = Stacks("charts").open(aboutCash)
        assertEquals(Stacks("home"), stacks.there(listOf("home", "accounts"), everything, everything))
        assertEquals(stacks, stacks.there(tabs, everything, everything))
    }

    /** Android may close the app and brings this back when the user returns. */
    @Test
    fun `it can be saved`() {
        val stacks = Stacks("home").open(Place.Whole(Feature.BILLS)).show("accounts").open(aboutCash, "card").open(editCash).back("home").there(tabs, everything, everything)
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(stacks) }.toByteArray()
        assertEquals(stacks, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }
}
