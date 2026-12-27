package dev.djabari.growingexpensetracker.quick

import dev.djabari.growingexpensetracker.ui.form.Filled

/**
 * An entry on its way from the quick entry to the app. Not in the intent, because any app can start this one, and what
 * another app sends must never look like something the user has written.
 */
internal object HandedOver {
    var entry: Filled? = null

    fun take(): Filled? = entry.also { entry = null }
}
