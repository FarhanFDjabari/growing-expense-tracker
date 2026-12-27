package dev.djabari.growingexpensetracker.transfer

import java.time.LocalTime

private val CLOCK = Regex("(?:^|[T, ])(\\d{1,2}):(\\d{2})(?::\\d{2}(?:[.,]\\d+)?)?\\s*([AaPp])?")

/** The time in a text such as "14:30", "2:30 PM" or "2026-12-25T14:30:00". A spreadsheet may have written it in another way. */
internal fun clockTime(text: String): LocalTime? {
    val (hourText, minute, half) = CLOCK.find(text)?.destructured ?: return null
    val hour = hourText.toInt()
    val inDay = when {
        half.isEmpty() -> hour
        hour !in 1..12 -> return null
        else -> hour % 12 + if (half.equals("p", ignoreCase = true)) 12 else 0
    }
    return if (inDay > 23 || minute.toInt() > 59) null else LocalTime.of(inDay, minute.toInt())
}

/** Exactly midnight is what a program writes that only knows the day. */
internal fun LocalTime.unlessMidnight(): LocalTime? = takeIf { it != LocalTime.MIDNIGHT }
