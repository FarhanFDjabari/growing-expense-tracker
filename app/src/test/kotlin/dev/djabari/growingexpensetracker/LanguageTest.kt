package dev.djabari.growingexpensetracker

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.spec.InterfaceSpec
import dev.djabari.growingexpensetracker.spec.InterfaceStore
import dev.djabari.growingexpensetracker.spec.ReadyLayout
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
class LanguageTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun inLanguage(language: Language): Context =
        app.createConfigurationContext(Configuration().apply { setLocales(LocaleList.forLanguageTags(language.tag)) })

    private fun read(layout: ReadyLayout) = InterfaceSpec.parse(app.assets.open(layout.file).bufferedReader().readText())
    private fun InterfaceSpec.texts() = screens.flatMap { screen -> listOf(screen.title) + screen.components.mapNotNull { it.label } }

    /** By type and name, without what is the same in every language. */
    private fun texts(folder: String): Map<String, List<String>> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml")).documentElement
        return (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }.filter { it.getAttribute("translatable") != "false" }.associate { element ->
            val items = element.getElementsByTagName("item")
            "${element.tagName} ${element.getAttribute("name")}" to if (items.length == 0) listOf(element.textContent) else List(items.length) { items.item(it).textContent }
        }
    }

    /** A placeholder that is missing in one language hides an amount, and one too many crashes. */
    @Test
    fun `every text has a translation with the same placeholders`() {
        val english = texts("values")
        val indonesian = texts("values-in")
        assertEquals(english.keys, indonesian.keys)
        fun placeholders(texts: List<String>) = Regex("%\\d+\\$[sd]|%%").findAll(texts.last()).map { it.value }.toSet()
        english.forEach { (name, texts) ->
            assertEquals(placeholders(texts), placeholders(indonesian.getValue(name)), name)
            assertTrue(indonesian.getValue(name).all { it.isNotBlank() }, name)
        }
    }

    @Test
    fun `the app knows which language it is shown in`() {
        Language.entries.forEach { assertEquals(it, Language.shown(inLanguage(it))) }
        val listed = Regex("android:name=\"(.*?)\"").findAll(File("src/main/res/xml/languages.xml").readText()).map { it.groupValues[1] }.toList()
        assertEquals(Language.entries.map { it.tag }, listed)
    }

    @Test
    fun `ready-made layouts are translated completely, and back again`() {
        val words = Language.entries.associateWith { Language.wordsOfLayouts(inLanguage(it)) }
        val known = Language.IN_LAYOUTS.map { inLanguage(Language.ENGLISH).getString(it) }
        ReadyLayout.entries.forEach { layout ->
            val english = read(layout)
            assertEquals(emptyList(), english.texts() - known.toSet(), "$layout")
            assertEquals(english, english.translated(words.getValue(Language.ENGLISH)))
            val indonesian = english.translated(words.getValue(Language.INDONESIAN))
            assertEquals(emptyList(), indonesian.texts().filter { it in known }, "$layout")
            assertEquals(english, indonesian.translated(words.getValue(Language.ENGLISH)))
        }
        assertEquals("Beranda", read(ReadyLayout.FULL).translated(words.getValue(Language.INDONESIAN)).screens.first().title)
    }

    @Test
    fun `a saved layout follows the language, but not what someone wrote`() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder<AppDatabase>(app).setDriver(AndroidSQLiteDriver()).build()
        val store = InterfaceStore(database)
        store.load()
        val words = Language.wordsOfLayouts(inLanguage(Language.INDONESIAN))
        // Nothing to translate yet.
        store.translate(words)
        val own = read(ReadyLayout.BASIC).run { copy(screens = screens.map { if (it.id == "home") it.copy(title = "Dompet Rani") else it }) }
        store.save(read(ReadyLayout.FULL), Book())
        store.save(own, Book(), undoable = true)
        store.translate(words)
        assertEquals(listOf("Dompet Rani", "Tambah pengeluaran"), store.saved.value!!.spec!!.screens.map { it.title })
        // Undo leads to the same language.
        assertEquals("Beranda", store.saved.value!!.previous!!.screens.first().title)
        val again = InterfaceStore(database).apply { load() }
        assertEquals(store.saved.value, again.saved.value)
        database.close()
    }
}
