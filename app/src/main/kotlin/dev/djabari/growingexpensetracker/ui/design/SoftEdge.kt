package dev.djabari.growingexpensetracker.ui.design

import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Where a list goes on under a bar, it gets more blurred and paler towards the bottom, instead of ending at a line.
// The list itself is blurred. A blurred copy in the bar would not follow it, because Android keeps the old picture of it.

/** How far above the bar it starts. */
private val above = 28.dp
private val radius = 14.dp

/**
 * Android can blur since version 12, but there a blurred screen isn't drawn again when what is in it moves. Without the
 * blur, [softEdge] alone hides the content.
 */
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
private val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Blurs the bottom of a screen that goes on under a bar with this [height]. [strength] is from 0 to 1. */
fun Modifier.blurredUnder(height: Dp, strength: () -> Float): Modifier =
    if (!canBlur) this else graphicsLayer {
        val now = strength()
        renderEffect = if (now <= 0f || height <= 0.dp || size.height <= 0f) null else {
            val bar = size.height - height.toPx()
            blurredBelow(bar - above.toPx() * now, bar + 16.dp.toPx(), radius.toPx() * now).asComposeRenderEffect()
        }
    }

/** Sharp above [start], and completely blurred from [end] on. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun blurredBelow(start: Float, end: Float, radius: Float): RenderEffect {
    val mask = LinearGradient(0f, start, 0f, end, Color.Transparent.toArgb(), Color.Black.toArgb(), Shader.TileMode.CLAMP)
    val blurred = RenderEffect.createBlendModeEffect(
        RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP), RenderEffect.createShaderEffect(mask), BlendMode.DST_IN,
    )
    val sharp = RenderEffect.createOffsetEffect(0f, 0f)
    return RenderEffect.createBlendModeEffect(sharp, blurred, BlendMode.SRC_OVER)
}

/** The background of a bar over such a screen: [color], fading out above the bar. */
fun Modifier.softEdge(color: Color, strength: () -> Float): Modifier = drawBehind {
    val fade = above.toPx() * strength()
    val height = size.height + fade
    // Pale enough to read the icons on, also without the blur.
    val pale = if (canBlur) 0.7f else 0.88f
    // Without a fade the bar is as solid as the screen.
    val top = color.copy(alpha = 1 - strength())
    val middle = color.copy(alpha = 1 - (1 - pale) * strength())
    drawRect(
        Brush.verticalGradient(0f to top, (fade + 8.dp.toPx()) / height to middle, 1f to color, startY = -fade, endY = size.height),
        Offset(0f, -fade), Size(size.width, height),
    )
}
