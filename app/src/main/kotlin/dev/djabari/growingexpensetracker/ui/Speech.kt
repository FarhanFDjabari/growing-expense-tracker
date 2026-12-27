package dev.djabari.growingexpensetracker.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.R

/** Writes down what the user says. An interface, because a test can't speak. */
fun interface Speech {
    /** Returns what starts listening, or null if the phone can't. */
    @Composable
    fun listener(onHeard: (String) -> Unit): (() -> Unit)?
}

/** The phone's own window for it does the listening, so this app never uses the microphone and needs no permission. */
object PhoneSpeech : Speech {
    @Composable
    override fun listener(onHeard: (String) -> Unit): (() -> Unit)? {
        val context = LocalContext.current
        val example = stringResource(R.string.speech_example)
        val intent = remember(context, example) {
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Language.shown(context).tag)
                // Not EXTRA_PREFER_OFFLINE: despite its name, it means only offline, and fails if the language wasn't downloaded.
                .putExtra(RecognizerIntent.EXTRA_PROMPT, example)
        }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull { it.isNotBlank() }
            val problem = speechProblem(result.resultCode)
            if (heard != null) onHeard(heard) else if (problem != null) Toast.makeText(context, problem, Toast.LENGTH_LONG).show()
        }
        if (remember(context) { intent.resolveActivity(context.packageManager) == null }) return null
        return {
            try {
                launcher.launch(intent)
            } catch (_: ActivityNotFoundException) {
                // It was removed since.
            }
        }
    }
}

/** Why nothing was heard. Null if the user closed the window, or if it said so itself. */
@StringRes
internal fun speechProblem(result: Int): Int? = when (result) {
    RecognizerIntent.RESULT_NETWORK_ERROR, RecognizerIntent.RESULT_SERVER_ERROR -> R.string.speech_no_connection
    RecognizerIntent.RESULT_NO_MATCH, RecognizerIntent.RESULT_AUDIO_ERROR, RecognizerIntent.RESULT_CLIENT_ERROR -> R.string.speech_failed
    else -> null
}

val LocalSpeech = staticCompositionLocalOf<Speech> { PhoneSpeech }
