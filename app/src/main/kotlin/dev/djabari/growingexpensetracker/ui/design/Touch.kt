package dev.djabari.growingexpensetracker.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * What the phone's vibration can say. The same kind of action always feels the same, so this is the only place that
 * vibrates. Opening a screen doesn't, because then nearly every touch would.
 *
 * Android leaves it out if the user turned it off, and phones differ in how much they can tell apart.
 */
enum class Touch(internal val type: HapticFeedbackType) {
    /** One of several was chosen. */
    CHOOSE(HapticFeedbackType.SegmentTick),

    /** The same, while a finger moves along something with many steps. */
    ALONG(HapticFeedbackType.SegmentFrequentTick),
    KEY(HapticFeedbackType.VirtualKey),
    ON(HapticFeedbackType.ToggleOn),
    OFF(HapticFeedbackType.ToggleOff),

    /** Something was really saved, paid, removed or replaced. Never for the tap itself, because it could still fail. */
    DONE(HapticFeedbackType.Confirm),

    /** It wasn't. */
    REFUSED(HapticFeedbackType.Reject),
}

@Composable
fun rememberTouch(): (Touch) -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { { haptics.performHapticFeedback(it.type) } }
}
