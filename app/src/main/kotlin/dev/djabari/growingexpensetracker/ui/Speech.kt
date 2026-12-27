package dev.djabari.growingexpensetracker.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
                .putExtra(RecognizerIntent.EXTRA_PROMPT, example)
                // On the phone itself, if it has the language for that.
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull { it.isNotBlank() }?.let(onHeard)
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

val LocalSpeech = staticCompositionLocalOf<Speech> { PhoneSpeech }
