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
        val setup = AiSetup(AiService.OPENROUTER, "some/model")
        vault.save("example-key-0123456789", setup)
        assertTrue(vault.hasKey.value)
        assertFalse("example" in file.all.toString())
        val restarted = KeystoreVault(context)
        assertEquals("example-key-0123456789", restarted.read()!!.key)
        assertEquals(setup, restarted.read()!!.setup)
        restarted.useModel("other/model")
        assertEquals(setup.copy(model = "other/model"), restarted.setup.value)
        assertEquals("example-key-0123456789", restarted.read()!!.key)
        vault.remove()
        assertFalse(vault.hasKey.value)
        assertNull(vault.read())
    }

    /** A key from before there was a choice. */
    @Test
    fun aKeyWithoutAServiceIsForGemini() = runBlocking {
        KeystoreVault(context).save("example-key-0123456789")
        file.edit().remove("service").remove("model").remove("address").commit()
        assertEquals(AiSetup(AiService.GEMINI), KeystoreVault(context).read()!!.setup)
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
