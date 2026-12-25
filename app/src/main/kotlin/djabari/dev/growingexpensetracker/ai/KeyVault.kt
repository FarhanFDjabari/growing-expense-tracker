package djabari.dev.growingexpensetracker.ai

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

/** Keeps the user's API key. It is never logged and only ever given to the provider. */
interface KeyVault {
    val hasKey: StateFlow<Boolean>
    suspend fun read(): String?
    suspend fun save(key: String)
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

    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        val stored = file.getString(ENTRY, null) ?: return@withContext null
        try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
        } catch (_: GeneralSecurityException) {
            forget()
        } catch (_: IllegalArgumentException) { // Not even Base64.
            forget()
        }
    }

    override suspend fun save(key: String) = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        val bytes = cipher.iv + cipher.doFinal(key.toByteArray())
        file.edit(commit = true) { putString(ENTRY, Base64.encodeToString(bytes, Base64.NO_WRAP)) }
        has.value = true
    }

    override suspend fun remove() = withContext(Dispatchers.IO) {
        file.edit(commit = true) { remove(ENTRY) }
        has.value = false
    }

    private suspend fun forget(): String? {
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
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
