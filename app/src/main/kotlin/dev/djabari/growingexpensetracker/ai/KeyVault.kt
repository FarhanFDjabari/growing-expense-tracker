package dev.djabari.growingexpensetracker.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Keeps the user's API key and the service it is for. The key is never logged and only ever given to that service. */
interface KeyVault {
    val hasKey: StateFlow<Boolean>
    val setup: StateFlow<AiSetup>
    suspend fun read(): AiConnection?
    suspend fun save(key: String, setup: AiSetup = AiSetup())

    /** The same key and service with another model. */
    suspend fun useModel(model: String)
    suspend fun remove()
}

/**
 * Encrypts the key with another key that never leaves Android Keystore, so a copy of the app's files is useless.
 * After restoring a backup on a new phone it can't be decrypted, and the user is asked for the key again.
 */
class KeystoreVault(context: Context) : KeyVault {
    private val file = context.getSharedPreferences("ai", Context.MODE_PRIVATE)
    private val has = MutableStateFlow(file.contains(ENTRY))
    override val hasKey = has.asStateFlow()
    private val chosen = MutableStateFlow(readSetup())
    override val setup = chosen.asStateFlow()

    override suspend fun read(): AiConnection? = withContext(Dispatchers.IO) {
        val stored = file.getString(ENTRY, null) ?: return@withContext null
        try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            AiConnection(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString(), readSetup())
        } catch (_: GeneralSecurityException) {
            forget()
        } catch (_: IllegalArgumentException) { // Not even Base64.
            forget()
        }
    }

    override suspend fun save(key: String, setup: AiSetup) = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        val bytes = cipher.iv + cipher.doFinal(key.toByteArray())
        // Together, so the key can't end up with another service's address.
        file.edit(commit = true) {
            putString(ENTRY, Base64.encodeToString(bytes, Base64.NO_WRAP))
            putString(SERVICE, setup.service.name).putString(MODEL, setup.model).putString(ADDRESS, setup.address)
        }
        chosen.value = setup
        has.value = true
    }

    override suspend fun useModel(model: String) = withContext(Dispatchers.IO) {
        file.edit(commit = true) { putString(MODEL, model) }
        chosen.value = readSetup()
    }

    /** Without a saved service it is Gemini, the only one there was at first. */
    private fun readSetup() = AiSetup(
        AiService.entries.find { it.name == file.getString(SERVICE, null) } ?: AiService.GEMINI,
        file.getString(MODEL, null).orEmpty(), file.getString(ADDRESS, null).orEmpty(),
    )

    override suspend fun remove() = withContext(Dispatchers.IO) {
        file.edit(commit = true) { remove(ENTRY) }
        has.value = false
    }

    private suspend fun forget(): AiConnection? {
        remove()
        return null
    }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ENTRY, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(ENTRY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ENTRY = "api_key"
        const val SERVICE = "service"
        const val MODEL = "model"
        const val ADDRESS = "address"
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
