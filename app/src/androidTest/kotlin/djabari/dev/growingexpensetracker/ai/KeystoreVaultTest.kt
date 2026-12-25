package djabari.dev.growingexpensetracker.ai

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** On an emulator, because only a real Android has a Keystore. */
class KeystoreVaultTest {
    // Its own file, so a key saved in the app on this device is left alone.
    private val context = object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
            super.getSharedPreferences("test_$name", mode)
    }
    private val file = context.getSharedPreferences("ai", Context.MODE_PRIVATE)

    @After
    fun clear() {
        file.edit().clear().commit()
    }

    @Test
    fun keyIsEncryptedAndReadBack() = runBlocking {
        val vault = KeystoreVault(context)
        assertNull(vault.read())
        vault.save("example-key-0123456789")
        assertTrue(vault.hasKey.value)
        assertFalse("example" in file.all.toString())
        assertEquals("example-key-0123456789", KeystoreVault(context).read())
        vault.remove()
        assertFalse(vault.hasKey.value)
        assertNull(vault.read())
    }

    @Test
    fun damagedKeyIsForgotten() = runBlocking {
        val vault = KeystoreVault(context)
        vault.save("example-key-0123456789")
        val stored = file.getString("api_key", null)!!
        file.edit().putString("api_key", stored.reversed().trimStart('=')).commit()
        assertNull(vault.read())
        assertFalse(vault.hasKey.value)
    }
}
