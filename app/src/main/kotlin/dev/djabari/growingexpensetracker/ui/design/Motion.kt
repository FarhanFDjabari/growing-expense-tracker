package dev.djabari.growingexpensetracker.ui.design

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import java.util.UUID

// How things move. Compose follows the phone's "Remove animations" setting by itself, so nothing here has to check it.

object Motion {
    /** Fast at first, then settling. */
    private val settling = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** A screen, or an item growing into one. */
    fun <T> screen(): FiniteAnimationSpec<T> = tween(350, easing = settling)

    /** Amounts, bars and lines. Slower, because the change itself is the message. */
    fun <T> number(): FiniteAnimationSpec<T> = tween(700, easing = settling)

    /** One screen replaces another. Going back moves the other way. */
    fun between(forward: Boolean): ContentTransform {
        val side = if (forward) 1 else -1
        return (fadeIn(screen()) + slideInHorizontally(screen()) { it / 8 * side }) togetherWith
            (fadeOut(tween(120)) + slideOutHorizontally(screen()) { -it / 8 * side })
    }

    /** For tabs, which are next to each other instead of one inside the other, and under a growing item. */
    fun fade(): ContentTransform = fadeIn(screen()) togetherWith fadeOut(screen())
}

/** Lets an item grow into the screen it opens, and the screen shrink back into the item. */
@OptIn(ExperimentalSharedTransitionApi::class)
class Growth(
    val transitions: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    /** Gets the ID of the item just before it opens something. */
    val onOpen: (id: String) -> Unit,
)

/** Null where nothing grows, such as in a preview or on the import screen. */
val LocalGrowth = compositionLocalOf<Growth?> { null }

/** What holding something does. [label] is for a screen reader. */
class Hold(val label: String, val action: () -> Unit)

/** Clickable, and what [onClick] opens grows out of this item. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.opens(shape: Shape = RoundedCornerShape(Radius.panel), role: Role? = null, /** What holding it does instead. */ onHold: Hold? = null, onClick: () -> Unit): Modifier {
    fun Modifier.reacts(click: () -> Unit) = if (onHold == null) clickable(role = role, onClick = click)
    else combinedClickable(role = role, onLongClickLabel = onHold.label, onLongClick = onHold.action, onClick = click)
    val growth = LocalGrowth.current ?: return clip(shape).reacts(onClick)
    // Saved with the screen, so the same item is found again on the way back.
    val id = rememberSaveable { UUID.randomUUID().toString() }
    return grown(growth, id, shape).clip(shape).reacts {
        growth.onOpen(id)
        onClick()
    }
}

/** The screen that grew out of the item with this [id]. */
@Composable
fun Modifier.grownFrom(id: String?): Modifier {
    val growth = LocalGrowth.current
    return if (id == null || growth == null) this else grown(growth, id, RoundedCornerShape(Radius.panel))
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.grown(growth: Growth, id: String, shape: Shape): Modifier = with(growth.transitions) {
    this@grown.sharedBounds(
        rememberSharedContentState(id), growth.visibility,
        boundsTransform = { _, _ -> Motion.screen() },
        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
        clipInOverlayDuringTransition = OverlayClip(shape),
    )
}

/** A screen on its way out must not react to a second tap. */
fun Modifier.ignoreTouches(ignore: Boolean): Modifier = if (!ignore) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/**
 * [target], or on the way to it. The last amount is saved with the screen, so coming back after adding an expense
 * shows the total change. The first time there is nothing to count from, so it is shown at once.
 */
@Composable
fun rolling(target: Long): Long {
    var seen by rememberSaveable { mutableLongStateOf(target) }
    var shown by remember { mutableLongStateOf(seen) }
    LaunchedEffect(target) {
        val from = shown
        seen = target
        // Only what is shown in between is rounded. The end is exact.
        if (from != target) {
            // Without cents before and after, there are none on the way either.
            val step = if (from % 100 == 0L && target % 100 == 0L) 100 else 1
            animate(0f, 1f, animationSpec = Motion.number()) { done, _ ->
                shown = (from + ((target.toDouble() - from) * done).toLong()) / step * step
            }
        }
        shown = target
    }
    return shown
}

/** A bar or line starts at 0 the first time it is seen, and afterwards moves from where it was. */
@Composable
fun filling(target: Float): () -> Float {
    var seen by rememberSaveable { mutableFloatStateOf(0f) }
    val shown = remember { Animatable(seen) }
    LaunchedEffect(target) {
        seen = target
        shown.animateTo(target, Motion.number())
    }
    return { shown.value }
}
