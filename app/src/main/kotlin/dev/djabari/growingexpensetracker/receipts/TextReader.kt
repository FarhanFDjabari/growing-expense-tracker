package dev.djabari.growingexpensetracker.receipts

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.hypot
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Recognizes printed text. An interface, because a test has neither Google's model nor the time for it. */
interface TextReader {
    /** Called before the first [read]. It may have to download something once, and then calls [onDownload]. */
    suspend fun prepare(onDownload: () -> Unit): ReaderState

    /** Null if it failed. */
    suspend fun read(picture: Bitmap): List<Piece>?
}

enum class ReaderState {
    READY, OFFLINE,
    /** The download failed or takes too long. Google Play services goes on with it, so a later try can work. */
    NOT_YET,
    /** A phone without Google Play services. */
    NOT_HERE,
}

/** Google's libraries for recognizing things. They report to Google how they are used, so the manifest takes away what would start them with the app. */
internal object GoogleLibraries {
    private val started = AtomicBoolean()

    /** For the whole app, because it can't be started twice. */
    fun start(context: Context) {
        if (started.compareAndSet(false, true)) MlKit.initialize(context)
    }
}

/** With the model that Google Play services downloads once for all apps. The picture stays on the phone. */
class PlayTextReader(private val context: Context) : TextReader {
    private val recognizer by lazy {
        GoogleLibraries.start(context)
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun prepare(onDownload: () -> Unit): ReaderState {
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS) return ReaderState.NOT_HERE
        val modules = ModuleInstall.getClient(context)
        val isThere = try {
            modules.areModulesAvailable(recognizer).result().areModulesAvailable()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return ReaderState.NOT_YET
        }
        if (isThere) return ReaderState.READY
        if (context.getSystemService(ConnectivityManager::class.java).activeNetwork == null) return ReaderState.OFFLINE
        onDownload()
        val done = CompletableDeferred<Boolean>()
        val listener = InstallStatusListener {
            when (it.installState) {
                InstallState.STATE_COMPLETED -> done.complete(true)
                InstallState.STATE_FAILED, InstallState.STATE_CANCELED -> done.complete(false)
            }
        }
        return try {
            val answer = modules.installModules(ModuleInstallRequest.newBuilder().addApi(recognizer).setListener(listener).build()).result()
            if (answer.areModulesAlreadyInstalled() || withTimeoutOrNull(LONGEST_DOWNLOAD) { done.await() } == true) ReaderState.READY else ReaderState.NOT_YET
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ReaderState.NOT_YET
        } finally {
            modules.unregisterListener(listener)
        }
    }

    override suspend fun read(picture: Bitmap): List<Piece>? = try {
        recognizer.process(InputImage.fromBitmap(picture, 0)).result().textBlocks.flatMap { it.lines }.mapNotNull { line ->
            // The corners lie on the text itself, and the box around a text that leans is larger than it.
            val corners = line.cornerPoints?.takeIf { it.size == 4 } ?: return@mapNotNull null
            fun side(from: Int, to: Int) = hypot((corners[to].x - corners[from].x).toFloat(), (corners[to].y - corners[from].y).toFloat())
            Piece(line.text, corners.map { it.x }.average().toFloat(), corners.map { it.y }.average().toFloat(), side(0, 1), side(1, 2), line.angle)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        val LONGEST_DOWNLOAD = 2.minutes
    }
}

private suspend fun <T> Task<T>.result(): T = suspendCancellableCoroutine { waiting ->
    addOnSuccessListener { waiting.resume(it) }
    addOnFailureListener { waiting.resumeWithException(it) }
    addOnCanceledListener { waiting.cancel() }
}
