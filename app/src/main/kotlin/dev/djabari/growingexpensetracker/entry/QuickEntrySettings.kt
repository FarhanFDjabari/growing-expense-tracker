package dev.djabari.growingexpensetracker.entry

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the quick entry opens. */
class QuickEntrySettings(private val stored: SharedPreferences) {
    data class State(
        /** Off until the user wants it, because it can happen by accident. */
        val shake: Boolean = false,
        /** Whether the user has held the add button before, so they need no hint. */
        val knowsHold: Boolean = false,
    )

    private val current = MutableStateFlow(State(stored.getBoolean(SHAKE, false), stored.getBoolean(KNOWS_HOLD, false)))
    val state: StateFlow<State> = current.asStateFlow()

    fun openByShaking(on: Boolean) = change(current.value.copy(shake = on))

    fun held() {
        if (!current.value.knowsHold) change(current.value.copy(knowsHold = true))
    }

    private fun change(new: State) {
        stored.edit { putBoolean(SHAKE, new.shake).putBoolean(KNOWS_HOLD, new.knowsHold) }
        current.value = new
    }

    companion object {
        const val STORE = "quick_entry"
        private const val SHAKE = "shake"
        private const val KNOWS_HOLD = "knows_hold"
    }
}
