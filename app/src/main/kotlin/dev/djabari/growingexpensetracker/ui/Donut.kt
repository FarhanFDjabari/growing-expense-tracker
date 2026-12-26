package dev.djabari.growingexpensetracker.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.djabari.growingexpensetracker.ui.design.Motion
import dev.djabari.growingexpensetracker.ui.design.filling
import dev.djabari.growingexpensetracker.ui.design.palette
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2

/** One part of a [Donut]. */
internal class Slice(val amount: Long, val color: Color)

/** Which slice is at [angle], in degrees clockwise from the top. */
internal fun List<Long>.sliceAt(angle: Float): Int {
    val sum = sumOf { it.toDouble() }
    var end = 0.0
    return indexOfFirst {
        end += it / sum * 360
        angle < end
    }.takeIf { it >= 0 } ?: lastIndex
}

/**
 * What a whole is made of, clockwise from the top. A tap on a slice chooses it, and what is chosen is named in the
 * middle. Whoever shows it lists the same slices below, because close ones can't be compared by eye.
 */
@Composable
internal fun Donut(slices: List<Slice>, chosen: Int?, onChoose: (Int) -> Unit, onCenter: (() -> Unit)?, title: String, amount: String, description: String, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val choose by rememberUpdatedState(onChoose)
    val center by rememberUpdatedState(onCenter)
    val drawn = filling(1f)
    val amounts = slices.map { it.amount }
    val widths = slices.indices.map { animateFloatAsState(if (it == chosen) 1f else 0f, Motion.screen(), label = "slice").value }
    Box(modifier.size(SIZE).clearAndSetSemantics { contentDescription = description }, Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(amounts) {
                detectTapGestures { at ->
                    val from = at - Offset(size.width / 2f, size.height / 2f)
                    if (from.getDistance() < size.width / 2f - RING.toPx() - GROWTH.toPx() * 2) center?.invoke()
                    else {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        choose(amounts.sliceAt(((atan2(from.y, from.x) * 180 / PI).toFloat() + 450) % 360))
                    }
                }
            },
        ) {
            val sum = amounts.sumOf { it.toDouble() }
            val radius = size.minDimension / 2 - RING.toPx() / 2 - GROWTH.toPx()
            // The same gap everywhere, instead of a border that would eat into thin slices.
            val gap = if (slices.size > 1) Math.toDegrees(2 * asin(1.dp.toPx() / radius).toDouble()).toFloat() else 0f
            var start = -90f
            slices.forEachIndexed { index, slice ->
                val sweep = (slice.amount / sum * 360 * drawn()).toFloat()
                drawArc(
                    if (chosen == null || index == chosen) slice.color else slice.color.copy(alpha = 0.35f),
                    start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), useCenter = false,
                    topLeft = Offset(size.width / 2 - radius, size.height / 2 - radius), size = Size(radius * 2, radius * 2),
                    style = Stroke(RING.toPx() + GROWTH.toPx() * 2 * widths[index]),
                )
                start += sweep
            }
        }
        Column(Modifier.padding(RING + 16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(title, color = palette.mutedInk, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(amount, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

private val SIZE = 208.dp
private val RING = 30.dp
/** How much further the chosen slice reaches, on each side. */
private val GROWTH = 4.dp
