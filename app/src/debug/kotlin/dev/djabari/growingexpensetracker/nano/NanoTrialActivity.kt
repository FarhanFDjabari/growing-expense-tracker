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
import dev.djabari.growingexpensetracker.receipts.ReceiptRow
import dev.djabari.growingexpensetracker.receipts.ReceiptWords
import dev.djabari.growingexpensetracker.ui.design.ExpenseTrackerTheme
import dev.djabari.growingexpensetracker.ui.design.palette
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Compares Gemini Nano with the app's own rules on this phone. Nothing here touches the user's records. */
class NanoTrialActivity : ComponentActivity() {
    private val model by lazy { GeminiNano(applicationContext) }
    private var status by mutableStateOf("Checking…")
    private var canRun by mutableStateOf(false)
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
                        "Takes a few minutes. Reads ${Trial.everyday.size + Trial.hard.size + Trial.fresh.size} example lines and ${Trial.receipts.size} receipts with both, to compare them. It stays on this phone, except that Google's " +
                            "library reports how it was used: the phone's model, identifiers, times and errors, but not the text.",
                        color = palette.mutedInk,
                    )
                    Text(status, color = palette.ink)
                    if (canRun) Button(::run, enabled = !running) { Text(if (running) "Running…" else "Compare") }
                    if (progress.isNotEmpty()) Text(progress, color = palette.mutedInk)
                    if (report.isNotEmpty() && !running) OutlinedButton(::share) { Text("Share the result") }
                    SelectionContainer { Text(report, color = palette.ink, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        lifecycleScope.launch { check() }
    }

    private suspend fun check() {
        val found = model.status()
        canRun = found == NanoStatus.READY
        status = if (canRun) "Ready" else "$found. Turn it on in the app's settings first, under AI settings."
    }

    private fun run() {
        running = true
        lifecycleScope.launch {
            val today = LocalDate.now()
            val rules = Trial.rules(today)
            report = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n$today\nTrial 4\n"
            // The first request also loads the model, which would be counted for the first line.
            report += "First request: ${timed("roti 5rb").second} ms\n"
            val times = mutableListOf<Long>()
            listOf("Everyday" to Trial.everyday, "Hard" to Trial.hard, "Fresh" to Trial.fresh).forEach { (title, lines) ->
                var rulesRight = 0
                var nanoRight = 0
                var bothRight = 0
                lines.forEachIndexed { index, line ->
                    progress = "$title ${index + 1} of ${lines.size}"
                    val byRules = rules.read(line.text)
                    val (answer, time) = timed(line.text)
                    val byNano = (answer as? NanoAnswer.Text)?.let { NanoInstructions.parse(it.text, today) }
                    times += time
                    val right = line.isRight(byNano, today)
                    // The form keeps what the rules read if nothing better comes.
                    val bothAreRight = line.isRight(byNano?.let { together(line.text, byRules, it) } ?: byRules, today)
                    if (line.isRight(byRules, today)) rulesRight++
                    if (right) nanoRight++
                    if (bothAreRight) bothRight++
                    // Only what went wrong, or the result would be too long to share.
                    if (!right || !bothAreRight) report += "nano ${mark(right)} together ${mark(bothAreRight)} ${time}ms  ${line.text}\n" + if (right) "" else "    ${answer.toString().replace(Regex("\\s+"), " ").take(400)}\n"
                }
                report += "$title: rules $rulesRight, nano $nanoRight, together $bothRight of ${lines.size}\n"
            }
            var rulesRight = 0
            var bothRight = 0
            Trial.receipts.forEachIndexed { index, receipt ->
                progress = "Receipts ${index + 1} of ${Trial.receipts.size}"
                val byRules = Trial.receiptRules(today).read(receipt.text.lines().map { ReceiptRow(it) })
                val start = SystemClock.elapsedRealtime()
                val answer = model.ask(NanoReceipt.prompt(receipt.text))
                val time = SystemClock.elapsedRealtime() - start
                val byNano = (answer as? NanoAnswer.Text)?.let { NanoReceipt.parse(it.text) }
                val both = byNano?.let { ReceiptWords.together(byRules, it, receipt.text, asked = false, today) } ?: byRules.transaction
                if (receipt.isRight(byRules.transaction)) rulesRight++
                if (receipt.isRight(both)) bothRight++ else report += "together NO ${time}ms  ${receipt.shop}: ${both.amount} ${both.notes}\n    ${answer.toString().replace(Regex("\\s+"), " ").take(400)}\n"
            }
            report += "Receipts: rules $rulesRight, together $bothRight of ${Trial.receipts.size}\n"
            report += "Typical time: ${times.sorted()[times.size / 2]} ms, longest ${times.max()} ms\n"
            progress = ""
            running = false
        }
    }

    private suspend fun timed(line: String): Pair<NanoAnswer, Long> {
        val start = SystemClock.elapsedRealtime()
        return model.ask(NanoInstructions.prompt(line)) to SystemClock.elapsedRealtime() - start
    }

    private fun mark(right: Boolean) = if (right) "ok " else "NO "

    private fun share() = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), null))
}
