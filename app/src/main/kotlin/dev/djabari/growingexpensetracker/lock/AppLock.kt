package dev.djabari.growingexpensetracker.lock

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps someone who holds the unlocked phone out of the app. It hides what is there and encrypts nothing.
 *
 * It is closed when the app starts, and again a minute after it was left, so a look at another app doesn't need a new
 * unlock. [now] counts milliseconds and can't be set back, unlike the clock of the phone.
 */
class AppLock(private val stored: SharedPreferences, val phone: PhoneLock, private val now: () -> Long) {
    private val on = MutableStateFlow(stored.getBoolean(ON, false))
    /** What the user chose. What is seen outside the app, such as the widgets, hides amounts as long as it is on. */
    val isOn: StateFlow<Boolean> = on.asStateFlow()

    private var opened = false
    private var leftAt: Long? = null
    private val locked = MutableStateFlow(closes())
    val isLocked: StateFlow<Boolean> = locked.asStateFlow()

    /** Without a lock on the phone nobody could ever open it again. And whoever removed that one knew it. */
    private fun closes() = on.value && !opened && phone.isSecure()

    /** The app is on the screen. */
    fun entered() {
        check()
        leftAt = null
    }

    fun left() {
        leftAt = now()
    }

    /** Closes it if it was left long enough ago. */
    fun check() {
        if (leftAt?.let { now() - it >= STAYS_OPEN } == true) opened = false
        locked.value = closes()
    }

    /** The user has shown who they are. */
    fun open() {
        opened = true
        leftAt = null
        locked.value = false
    }

    /** Only after [PhoneLock.ask], also to turn it off. */
    fun turn(on: Boolean) {
        stored.edit { putBoolean(ON, on) }
        this.on.value = on
        open()
    }

    companion object {
        const val STORE = "lock"
        const val STAYS_OPEN = 60_000L
        private const val ON = "on"
    }
}
