package dev.djabari.growingexpensetracker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DocumentsTest {
    @Test
    fun `any file can be picked, starting in the downloads`() {
        val intent = OpenAnyFile.createIntent(ApplicationProvider.getApplicationContext<Context>(), OpenAnyFile.TYPES)
        assertEquals("*/*", intent.type)
        assertEquals(listOf("*/*"), intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)!!.toList())
        val start = IntentCompat.getParcelableExtra(intent, DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
        assertEquals("primary:Download", DocumentsContract.getDocumentId(start))
    }
}
