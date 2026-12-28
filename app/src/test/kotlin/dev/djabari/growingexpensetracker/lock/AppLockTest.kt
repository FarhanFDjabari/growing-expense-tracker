package dev.djabari.growingexpensetracker.lock

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLockTest {
    private val stored = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("test_lock", Context.MODE_PRIVATE)
    private var time = 5_000L
    private var hasPin = true
    private val phone = object : PhoneLock {
        override fun isSecure() = hasPin
        override suspend fun ask(activity: ComponentActivity) = true
    }
    /** As after a start of the app. */
    private fun lock() = AppLock(stored, phone) { time }

    @Test
    fun `it is off until the user wants it`() {
        val lock = lock()
        lock.entered()
        assertFalse(lock.isLocked.value)
        lock.turn(true)
        // Someone who has just turned it on isn't locked out.
        assertFalse(lock.isLocked.value)
        assertTrue(lock.isOn.value)
        assertTrue(lock().isLocked.value)
        lock.turn(false)
        assertFalse(lock().isLocked.value)
    }

    @Test
    fun `a look at another app keeps it open for a minute`() {
        val lock = lock().apply { turn(true); entered() }
        lock.left()
        time += 59_999
        lock.entered()
        assertFalse(lock.isLocked.value)
        // Being in the app doesn't count, however long it is.
        time += 1_000_000
        lock.check()
        assertFalse(lock.isLocked.value)
        lock.left()
        time += 60_000
        lock.entered()
        assertTrue(lock.isLocked.value)
        // Coming and going opens nothing.
        lock.left()
        lock.entered()
        assertTrue(lock.isLocked.value)
        lock.open()
        assertFalse(lock.isLocked.value)
    }

    @Test
    fun `the quick entry finds it closed without the app being opened`() {
        val lock = lock().apply { turn(true); entered(); left() }
        time += 30_000
        lock.check()
        assertFalse(lock.isLocked.value)
        time += 30_000
        lock.check()
        assertTrue(lock.isLocked.value)
    }

    @Test
    fun `without a lock on the phone nobody is locked out`() {
        lock().turn(true)
        hasPin = false
        val lock = lock()
        assertFalse(lock.isLocked.value)
        // Once there is one again, it closes.
        hasPin = true
        lock.check()
        assertEquals(listOf(true, true), listOf(lock.isLocked.value, lock.isOn.value))
    }
}
