package dev.djabari.growingexpensetracker.ui

import android.content.Intent
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReportAnswerTest {
    /** Whatever the AI wrote can't add somebody else who gets the email. */
    @Test
    fun `an email has the whole answer and only goes to the developer`() {
        val answer = "I added 100% & more?\nWhat about #2 = \"Café\" + tea&cc=someone@example.com"
        val email = email("Answer & more", answer)
        assertEquals(Intent.ACTION_SENDTO, email.action)
        assertEquals("mailto:", email.dataString)
        assertEquals(listOf(CONTACT), email.getStringArrayExtra(Intent.EXTRA_EMAIL)!!.toList())
        assertEquals("Answer & more", email.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals(answer, email.getStringExtra(Intent.EXTRA_TEXT))
    }
}
