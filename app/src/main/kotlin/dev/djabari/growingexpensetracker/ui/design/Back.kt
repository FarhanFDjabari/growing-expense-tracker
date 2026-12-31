package dev.djabari.growingexpensetracker.ui.design

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The way to [target] whenever that changes. While the user swipes back, it follows the finger towards what was [before],
 * so they see where they get to before they let go. Without a [before] there is nothing to go back to here.
 *
 * Android sends the movement of the finger from version 14 on. Before that, and with a button, going back is one step.
 */
@Composable
fun <T : Any> rememberWay(target: T, before: T?, label: String, onBack: () -> Unit): Transition<T> {
    val way = remember { SeekableTransitionState(target) }
    val scope = rememberCoroutineScope()
    // On the way back to where it was, because the user changed their mind.
    val returning = remember { arrayOfNulls<Job>(1) }
    LaunchedEffect(target) {
        returning[0]?.cancel()
        if (way.currentState != target || way.targetState != target) way.animateTo(target)
    }
    val transition = rememberTransition(way, label)
    val previous by rememberUpdatedState(before)
    val now by rememberUpdatedState(target)
    val go by rememberUpdatedState(onBack)
    PredictiveBackHandler(before != null) { swipe ->
        returning[0]?.cancel()
        // Something else may open during the swipe. Then it is no longer about what the user saw when they began.
        val start = now
        try {
            swipe.collect { finger -> if (now == start) previous?.let { way.seekTo(finger.progress, it) } }
            if (now == start) go()
        } catch (cancelled: CancellationException) {
            if (now == start) returning[0] = scope.launch {
                val whole = (transition.totalDurationNanos / 1_000_000).toInt()
                animate(way.fraction, 0f, animationSpec = tween((way.fraction * whole).toInt(), easing = LinearEasing)) { fraction, _ ->
                    launch { way.seekTo(fraction) }
                }
                way.snapTo(way.currentState)
            }
            throw cancelled
        }
    }
    return transition
}
