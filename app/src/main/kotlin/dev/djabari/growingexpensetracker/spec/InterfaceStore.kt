package dev.djabari.growingexpensetracker.spec

import dev.djabari.growingexpensetracker.data.AppDatabase
import dev.djabari.growingexpensetracker.data.Book
import dev.djabari.growingexpensetracker.data.InterfaceRow
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.transfer.Import
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

/** [spec] is null if no layout was chosen yet, or if an app update can no longer read the saved one. */
data class SavedInterface(
    val spec: InterfaceSpec?,
    /** What [InterfaceStore.undo] goes back to. */
    val previous: InterfaceSpec? = null,
)

/** The only way to read or change the saved interface. */
class InterfaceStore(database: AppDatabase) {
    private val dao = database.interfaceDao()
    private val current = MutableStateFlow<SavedInterface?>(null)

    /** Null until [load] has finished. */
    val saved: StateFlow<SavedInterface?> = current.asStateFlow()

    suspend fun load() {
        if (current.value != null) return
        val row = dao.get()
        current.value = SavedInterface(row?.json?.let(::parse), row?.previousJson?.let(::parse))
    }

    /**
     * Saves [spec] only if it is valid. Returns what is wrong with it, or nothing. With [undoable], the current
     * interface is kept for [undo]. Otherwise there is nothing to undo afterwards.
     */
    suspend fun save(spec: InterfaceSpec, book: Book, undoable: Boolean = false): List<String> {
        val errors = spec.validate(book)
        if (errors.isEmpty()) write(SavedInterface(spec, current.value?.spec.takeIf { undoable }))
        return errors
    }

    /**
     * Replaces the data in [store] and, together with it, the interface. The IDs in the current interface would point
     * to the wrong items afterwards, so without a usable layout from the file it asks for them again.
     */
    suspend fun replaceWith(new: Import, store: LedgerStore) {
        val fromFile = new.spec?.tidied()?.takeIf { it.validate(new.book).isEmpty() }
        val spec = fromFile ?: current.value?.spec?.withoutItems()?.run {
            // Such as from another app. Someone who had several there expects to see them.
            if (new.book.currencies.size > 1) copy(currencies = CurrencyMode.SEVERAL) else this
        }
        store.replaceEverything(new.book) {
            if (spec != null) dao.save(InterfaceRow(json = spec.toJson(), previousJson = null))
        }
        current.value = SavedInterface(spec)
    }

    /** Fills in an item the user picked. It belongs to the last change, so undo still goes back before that. */
    suspend fun pick(componentId: String, parameter: Parameter, item: ItemRef, book: Book) {
        val now = current.value ?: return
        val picked = now.spec?.withItem(componentId, parameter, item) ?: return
        if (picked.validate(book).isEmpty()) write(now.copy(spec = picked))
    }

    /** After the language changed. [words] are what the app itself writes into a layout. */
    suspend fun translate(words: Map<String, String>) {
        val now = current.value ?: return
        val new = SavedInterface(now.spec?.translated(words), now.previous?.translated(words))
        if (new != now) write(new)
    }

    /** Not a change to undo, because the switch for it is always there. */
    suspend fun setCurrencies(mode: CurrencyMode) {
        val now = current.value ?: return
        if (now.spec != null) write(now.copy(spec = now.spec.copy(currencies = mode)))
    }

    /** After two items became one. */
    suspend fun replaceItem(old: ItemRef.Item, new: ItemRef.Item) {
        val now = current.value ?: return
        if (now.spec != null) write(SavedInterface(now.spec.replacing(old, new), now.previous?.replacing(old, new)))
    }

    /** Goes back one step. Returns false if there is nothing to go back to. */
    suspend fun undo(): Boolean {
        val previous = current.value?.previous ?: return false
        write(SavedInterface(previous))
        return true
    }

    private suspend fun write(new: SavedInterface) = withContext(NonCancellable) {
        dao.save(InterfaceRow(json = new.spec!!.toJson(), previousJson = new.previous?.toJson()))
        current.value = new
    }

    private fun parse(json: String): InterfaceSpec? = try {
        InterfaceSpec.parse(json).tidied()
    } catch (_: SerializationException) {
        null
    }
}

/** The handwritten layouts for using the app without AI. */
enum class ReadyLayout(val file: String) {
    BASIC("layouts/basic.json"),
    BILLS("layouts/bills.json"),
    BUDGETS("layouts/budgets.json"),
    FULL("layouts/full.json"),
}
