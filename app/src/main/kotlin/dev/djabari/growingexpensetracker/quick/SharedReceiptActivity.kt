package dev.djabari.growingexpensetracker.quick

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.MainActivity
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.data.AttachmentStore
import dev.djabari.growingexpensetracker.data.LedgerStore
import dev.djabari.growingexpensetracker.receipts.Originals
import dev.djabari.growingexpensetracker.ui.AttachmentIntake
import dev.djabari.growingexpensetracker.ui.Taken
import dev.djabari.growingexpensetracker.ui.form.Filled
import dev.djabari.growingexpensetracker.ui.form.TransactionDraft
import dev.djabari.growingexpensetracker.ui.picked
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Takes a picture or PDF that the user shared from another app, and opens the form with it. It can't be seen itself. Android
 * only lets this activity read the file, so it is copied before the app opens. Nothing is recorded until the user saves it.
 */
@AndroidEntryPoint
class SharedReceiptActivity : ComponentActivity() {
    @Inject lateinit var store: LedgerStore
    @Inject lateinit var attachments: AttachmentStore
    @Inject lateinit var originals: Originals

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Language.attach(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = sharedFile(intent, packageName)
        lifecycleScope.launch {
            val app = Intent(this@SharedReceiptActivity, MainActivity::class.java)
            store.load()
            val book = store.book.value
            // Without a currency there is nothing to enter yet. The app starts with that.
            if (book?.settings != null) {
                val taken = if (uri == null) Taken.Unreadable else withContext(Dispatchers.IO) { picked(uri).let { AttachmentIntake(attachments, cacheDir, originals).take(it.name, it.open) } }
                val problem = when (taken) {
                    is Taken.Done -> null
                    Taken.Unreadable -> R.string.attachment_not_taken
                    Taken.TooLarge -> R.string.attachment_too_large
                    Taken.NoRoom -> R.string.attachment_no_room
                }
                if (problem != null) {
                    Toast.makeText(this@SharedReceiptActivity, getString(problem, AttachmentIntake.MOST_PDF_MB), Toast.LENGTH_LONG).show()
                    finish()
                    return@launch
                }
                HandedOver.entry = Filled.from((taken as Taken.Done).attachment, TransactionDraft.startingWith(book, LocalDate.now()))
                app.action = MainActivity.ADD
            }
            startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
        }
    }

    internal companion object {
        /** Only what another app offers: this app can read its own files, and nobody else may make it do that. */
        fun sharedFile(intent: Intent, ownPackage: String): Uri? = intent.takeIf { it.action == Intent.ACTION_SEND }
            ?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java) }
            ?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT && it.authority?.startsWith(ownPackage) == false }
    }
}
