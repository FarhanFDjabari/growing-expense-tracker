package dev.djabari.growingexpensetracker.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import dev.djabari.growingexpensetracker.R
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** What the phone itself is unlocked with: the fingerprint, the face, or its PIN, pattern or password. */
interface PhoneLock {
    fun isSecure(): Boolean

    /** Whether the user could show that the phone is theirs. */
    suspend fun ask(activity: ComponentActivity): Boolean
}

class AndroidLock(private val context: Context) : PhoneLock {
    private val keyguard get() = context.getSystemService(KeyguardManager::class.java)

    override fun isSecure(): Boolean = keyguard.isDeviceSecure

    override suspend fun ask(activity: ComponentActivity): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) prompt(activity) else confirm(activity)

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun prompt(activity: ComponentActivity): Boolean = suspendCancellableCoroutine { waiting ->
        val cancel = CancellationSignal()
        waiting.invokeOnCancellation { cancel.cancel() }
        BiometricPrompt.Builder(activity).setTitle(activity.getString(R.string.unlock_title))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            // A look at the phone is enough. Nothing is paid with it.
            .setConfirmationRequired(false).build()
            .authenticate(
                cancel, activity.mainExecutor,
                // A finger that wasn't recognized isn't the end: the prompt stays and lets the user try again.
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = answer(true)
                    override fun onAuthenticationError(code: Int, message: CharSequence) = answer(false)
                    private fun answer(isOwner: Boolean) {
                        if (waiting.isActive) waiting.resume(isOwner)
                    }
                },
            )
    }

    /** Before Android 11, one prompt can't have both. This screen of the phone takes a fingerprint as well. */
    private suspend fun confirm(activity: ComponentActivity): Boolean = suspendCancellableCoroutine { waiting ->
        @Suppress("DEPRECATION")
        val screen = keyguard.createConfirmDeviceCredentialIntent(activity.getString(R.string.unlock_title), null)
        if (screen == null) {
            waiting.resume(false)
            return@suspendCancellableCoroutine
        }
        val asking = activity.activityResultRegistry.register("unlock", ActivityResultContracts.StartActivityForResult()) {
            if (waiting.isActive) waiting.resume(it.resultCode == Activity.RESULT_OK)
        }
        waiting.invokeOnCancellation { asking.unregister() }
        asking.launch(screen)
    }
}

/** Keeps the picture of the app out of the list of recent apps. Before Android 13 that also forbids screenshots. */
fun Activity.hideInRecents(hide: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!hide)
    else if (hide) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
