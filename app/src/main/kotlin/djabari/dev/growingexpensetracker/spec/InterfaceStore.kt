package djabari.dev.growingexpensetracker.spec

import djabari.dev.growingexpensetracker.data.AppDatabase
import djabari.dev.growingexpensetracker.data.Book
import djabari.dev.growingexpensetracker.data.InterfaceRow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

/** [spec] is null if no layout was chosen yet, or if an app update can no longer read the saved one. */
data class SavedInterface(val spec: InterfaceSpec?)

/** The only way to read or change the saved interface. */
class InterfaceStore(database: AppDatabase) {
    private val dao = database.interfaceDao()
    private val current = MutableStateFlow<SavedInterface?>(null)

    /** Null until [load] has finished. */
    val saved: StateFlow<SavedInterface?> = current.asStateFlow()

    suspend fun load() {
        if (current.value != null) return
        val spec = dao.get()?.let {
            try {
                InterfaceSpec.parse(it.json)
            } catch (_: SerializationException) {
                null
            }
        }
        current.value = SavedInterface(spec)
    }

    /** Saves [spec] only if it is valid. Returns what is wrong with it, or nothing. */
    suspend fun save(spec: InterfaceSpec, book: Book): List<String> {
        val errors = spec.validate(book)
        if (errors.isEmpty()) {
            withContext(NonCancellable) {
                dao.save(InterfaceRow(json = spec.toJson()))
                current.value = SavedInterface(spec)
            }
        }
        return errors
    }
}

/** The handwritten layouts for using the app without AI. */
enum class ReadyLayout(val file: String) {
    BASIC("layouts/basic.json"),
    BUDGETS("layouts/budgets.json"),
    FULL("layouts/full.json"),
}
