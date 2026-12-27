package dev.djabari.growingexpensetracker.nano

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.google.mlkit.common.MlKit
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import dev.djabari.growingexpensetracker.ai.AiFailure
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Whether the phone can run Gemini Nano. */
enum class NanoStatus { READY, DOWNLOADABLE, DOWNLOADING, NOT_AVAILABLE }

sealed interface NanoAnswer {
    data class Text(val text: String) : NanoAnswer
    data class Failed(val reason: AiFailure) : NanoAnswer
}

/** The model on the phone. An interface, because no emulator has one. */
interface NanoModel {
    /** Whether it is worth offering at all. Finds that out without starting Google's library. */
    val isLikely: Boolean

    /** This and everything below starts Google's library, which reports to Google how it is used. */
    suspend fun status(): NanoStatus

    /** The megabytes so far. Ends when it is there, or with a [GenAiException]. */
    fun download(): Flow<Long>

    suspend fun ask(prompt: String): NanoAnswer
}

/** Gemini Nano, if the user wants it. Nothing of it runs before they turn it on. */
class Nano(private val stored: SharedPreferences, private val model: NanoModel, private val scope: CoroutineScope) {
    data class State(
        val on: Boolean = false,
        /** Null until the phone was asked. */
        val status: NanoStatus? = null,
        val megabytes: Long = 0,
        val downloadFailed: Boolean = false,
    ) {
        /** Whether it reads lines now. */
        val isReady get() = on && status == NanoStatus.READY
    }

    // What it was last time, so the library doesn't have to start together with the app.
    private val current = MutableStateFlow(stored.getBoolean(ON, false).let { on -> State(on, NanoStatus.READY.takeIf { on && stored.getBoolean(WAS_READY, false) }) })
    val state: StateFlow<State> = current.asStateFlow()
    val isLikely get() = model.isLikely
    private var work: Job? = null
    private var download: Job? = null

    fun turnOn() {
        change { State(on = true) }
        check()
    }

    fun turnOff() {
        work?.cancel()
        download?.cancel()
        change { State() }
    }

    /** Asks the phone again. Only while it is on, and not during a download, which says it itself. */
    fun check() {
        if (!current.value.on || download?.isActive == true) return
        work?.cancel()
        work = scope.launch {
            val status = model.status()
            // Off again, so the library doesn't start for nothing. The user still sees why.
            change { if (status == NanoStatus.NOT_AVAILABLE) State(on = false, status) else it.copy(status = status) }
        }
    }

    fun download() {
        if (!current.value.on || download?.isActive == true) return
        work?.cancel()
        download = scope.launch {
            change { it.copy(status = NanoStatus.DOWNLOADING, megabytes = 0, downloadFailed = false) }
            try {
                model.download().collect { size -> change { it.copy(megabytes = size) } }
                val status = model.status()
                change { it.copy(status = status) }
            } catch (_: GenAiException) {
                change { it.copy(status = NanoStatus.DOWNLOADABLE, downloadFailed = true) }
            }
        }
    }

    suspend fun ask(prompt: String): NanoAnswer {
        val answer = model.ask(prompt)
        // Such as after Android removed it to make room.
        if (answer is NanoAnswer.Failed && answer.reason == AiFailure.PHONE_NOT_READY) check()
        return answer
    }

    private fun change(new: (State) -> State) {
        current.update(new)
        val now = current.value
        stored.edit { putBoolean(ON, now.on).putBoolean(WAS_READY, now.isReady) }
    }

    companion object {
        const val STORE = "nano"
        private const val ON = "on"
        private const val WAS_READY = "was_ready"
    }
}

/** Through Google's library, which asks a part of Android called AICore. */
class GeminiNano(private val context: Context) : NanoModel {
    private val model: GenerativeModel by lazy {
        // The manifest takes away what would start it together with the app.
        if (started.compareAndSet(false, true)) MlKit.initialize(context)
        Generation.getClient()
    }

    override val isLikely: Boolean by lazy {
        try {
            context.packageManager.getPackageInfo("com.google.android.aicore", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    override suspend fun status(): NanoStatus = try {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> NanoStatus.READY
            FeatureStatus.DOWNLOADABLE -> NanoStatus.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> NanoStatus.DOWNLOADING
            else -> NanoStatus.NOT_AVAILABLE
        }
    } catch (_: GenAiException) {
        NanoStatus.NOT_AVAILABLE
    }

    override fun download(): Flow<Long> = model.download().map {
        when (it) {
            is DownloadStatus.DownloadProgress -> it.totalBytesDownloaded / 1_000_000
            is DownloadStatus.DownloadFailed -> throw it.e
            else -> 0
        }
    }

    /**
     * The phone could keep what it made of the instructions, which are the same each time. But that is experimental, and
     * Google's terms don't allow such parts in a release.
     */
    override suspend fun ask(prompt: String): NanoAnswer {
        // Several requests at once make it busy, which is over in a moment.
        repeat(2) { attempt ->
            try {
                val request = GenerateContentRequest.Builder(TextPart(prompt)).apply {
                    // The same line should always be read the same way.
                    temperature = 0f
                    topK = 1
                    maxOutputTokens = 256
                }.build()
                return NanoAnswer.Text(model.generateContent(request).candidates.firstOrNull()?.text.orEmpty())
            } catch (problem: GenAiException) {
                val wait = problem.retryDelay.toMillis()
                if (attempt > 0 || problem.errorCode != GenAiException.ErrorCode.BUSY || wait > LONGEST_WAIT) return NanoAnswer.Failed(reason(problem.errorCode))
                delay(maxOf(wait, 1_000))
            }
        }
        error("Not reached")
    }

    private fun reason(code: Int): AiFailure = when (code) {
        GenAiException.ErrorCode.BUSY -> AiFailure.RATE_LIMITED
        GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> AiFailure.PHONE_RESTS
        GenAiException.ErrorCode.NOT_AVAILABLE, GenAiException.ErrorCode.FEATURE_NOT_FOUND, GenAiException.ErrorCode.NEEDS_SYSTEM_UPDATE,
        GenAiException.ErrorCode.AICORE_INCOMPATIBLE, GenAiException.ErrorCode.NOT_ENOUGH_DISK_SPACE -> AiFailure.PHONE_NOT_READY
        GenAiException.ErrorCode.REQUEST_PROCESSING_ERROR, GenAiException.ErrorCode.RESPONSE_PROCESSING_ERROR -> AiFailure.UNSURE // Its safety rules.
        else -> AiFailure.PHONE_FAILED
    }

    private companion object {
        const val LONGEST_WAIT = 4_000L
        /** For the whole app, because the library can't be started twice. */
        val started = AtomicBoolean()
    }
}
