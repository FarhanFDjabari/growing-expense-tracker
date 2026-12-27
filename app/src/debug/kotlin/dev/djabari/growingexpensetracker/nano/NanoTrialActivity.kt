package dev.djabari.growingexpensetracker.nano

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.Generation
import dev.djabari.growingexpensetracker.entry.LineReader
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Compares Gemini Nano with the app's own rules on this phone. Nothing here touches the user's records. */
class NanoTrialActivity : ComponentActivity() {
    private val model by lazy { Generation.getClient() }
    private var status by mutableStateOf("Checking…")
    private var canRun by mutableStateOf(false)
    private var canDownload by mutableStateOf(false)
    private var running by mutableStateOf(false)
    private var progress by mutableStateOf("")
    private var report by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Android only lets the app in front use the model.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            ExpenseTrackerTheme {
                Column(
                    Modifier.fillMaxSize().background(palette.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    Text("Gemini Nano or our own rules?", color = palette.ink, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Takes a few minutes. Reads ${Trial.everyday.size + Trial.hard.size + Trial.fresh.size} example lines with both, and in different ways, to compare them. It stays on this phone, except that Google's " +
                            "library reports how it was used: the phone's model, identifiers, times and errors, but not the text.",
                        color = palette.mutedInk,
                    )
                    Text(status, color = palette.ink)
                    if (canDownload) Button(::download) { Text("Download Gemini Nano") }
                    if (canRun) Button(::run, enabled = !running) { Text(if (running) "Running…" else "Compare") }
                    if (progress.isNotEmpty()) Text(progress, color = palette.mutedInk)
                    if (report.isNotEmpty() && !running) OutlinedButton(::share) { Text("Share the result") }
                    SelectionContainer { Text(report, color = palette.ink, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        lifecycleScope.launch { check() }
    }

    override fun onDestroy() {
        super.onDestroy()
        model.close()
    }

    private suspend fun check() {
        canRun = false
        canDownload = false
        try {
            when (model.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    canRun = true
                    status = "Ready: ${model.getBaseModelName()}"
                }
                FeatureStatus.DOWNLOADABLE -> {
                    canDownload = true
                    status = "This phone can download it. It can be large, so use Wi-Fi."
                }
                FeatureStatus.DOWNLOADING -> status = "It is being downloaded. Open this again later."
                else -> status = "Not available on this phone, or Android hasn't set it up yet. After an update or restart that can take a few hours."
            }
        } catch (problem: GenAiException) {
            status = "Not available: ${problem.describe()}"
        }
    }

    private fun download() {
        canDownload = false
        lifecycleScope.launch {
            try {
                model.download().collect {
                    when (it) {
                        is DownloadStatus.DownloadProgress -> status = "Downloaded ${it.totalBytesDownloaded / 1_000_000} MB"
                        is DownloadStatus.DownloadFailed -> status = "The download failed: ${it.e.describe()}"
                        is DownloadStatus.DownloadCompleted -> check()
                        else -> status = "Downloading…"
                    }
                }
            } catch (problem: GenAiException) {
                status = "The download failed: ${problem.describe()}"
            }
        }
    }

    private fun run() {
        running = true
        lifecycleScope.launch {
            val today = LocalDate.now()
            val rules = Trial.rules(today)
            report = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n$status\n$today\nTrial 2\n"
            // One way after the other, so the phone can keep the instructions it is using.
            compare("New instructions", NanoLineReader(model, BetterInstructions), BetterInstructions, rules, today, "Everyday" to Trial.everyday, "Hard" to Trial.hard, "Fresh" to Trial.fresh)
            compare("First instructions", NanoLineReader(model, FirstInstructions), FirstInstructions, rules, today, "Fresh" to Trial.fresh)
            if (Feature.THINKING_MODE in model.getAvailableFeatures()) {
                compare("New instructions, thinking", NanoLineReader(model, BetterInstructions, thinks = true), BetterInstructions, rules, today, "Hard" to Trial.hard, "Fresh" to Trial.fresh)
            } else {
                report += "\nThinking isn't available.\n"
            }
            progress = ""
            running = false
        }
    }

    private suspend fun compare(name: String, nano: NanoLineReader, instructions: Instructions, rules: LineReader, today: LocalDate, vararg groups: Pair<String, List<TrialLine>>) {
        progress = name
        report += "\n=== $name ===\n"
        // The first request also loads the model, which would be counted for the first line.
        timed { nano.read("roti 5rb", today) }.let { report += "First request: ${it.second} ms\n" }
        val times = mutableListOf<Long>()
        groups.forEach { (title, lines) ->
            var rulesRight = 0
            var nanoRight = 0
            var bothRight = 0
            lines.forEachIndexed { index, line ->
                progress = "$name: $title ${index + 1} of ${lines.size}"
                val byRules = rules.read(line.text)
                val (answer, time) = timed { nano.read(line.text, today) }
                val byNano = instructions.parse(answer, today)
                times += time
                val right = line.isRight(byNano, today)
                val bothAreRight = line.isRight(together(line.text, byRules, byNano), today)
                if (line.isRight(byRules, today)) rulesRight++
                if (right) nanoRight++
                if (bothAreRight) bothRight++
                // Only what went wrong, or the result would be too long to share.
                if (!right || !bothAreRight) report += "nano ${mark(right)} together ${mark(bothAreRight)} ${time}ms  ${line.text}\n" + if (right) "" else "    ${answer.replace(Regex("\\s+"), " ").take(400)}\n"
            }
            report += "$title: rules $rulesRight, nano $nanoRight, together $bothRight of ${lines.size}\n"
        }
        report += "Typical time: ${times.sorted()[times.size / 2]} ms, longest ${times.max()} ms\n"
    }

    /** The answer, or what went wrong. Too many requests in a row are refused, so it waits and tries again. */
    private suspend fun timed(ask: suspend () -> String): Pair<String, Long> {
        repeat(4) { attempt ->
            val start = SystemClock.elapsedRealtime()
            try {
                return ask() to SystemClock.elapsedRealtime() - start
            } catch (problem: GenAiException) {
                if (problem.errorCode != GenAiException.ErrorCode.BUSY || attempt == 3) return "ERROR ${problem.describe()}" to SystemClock.elapsedRealtime() - start
                delay(maxOf(problem.retryDelay.toMillis(), 2_000L shl attempt))
            } catch (problem: IllegalArgumentException) { // A setting this phone's model doesn't have.
                return "ERROR ${problem.message}" to SystemClock.elapsedRealtime() - start
            }
        }
        error("Not reached")
    }

    private fun mark(right: Boolean) = if (right) "ok " else "NO "
    private fun GenAiException.describe() = "$errorCode $message"

    private fun share() = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), null))
}
