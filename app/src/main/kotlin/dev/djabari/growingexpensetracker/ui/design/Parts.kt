package dev.djabari.growingexpensetracker.ui.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ui.design.Hold
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// The building blocks every component is made of. DESIGN.md says when to use which.

/** A link in the corner of a component: the `opens` parameter. */
class Link(
    val title: String,
    /** A plus if it adds something, otherwise an arrow. */
    @param:DrawableRes val icon: Int,
    /** What the screen is for, shown when the link is a button of its own. */
    @param:DrawableRes val actionIcon: Int,
    val onHold: Hold? = null, val open: () -> Unit,
)

/** The usual container. Its content brings its own side padding, so rows can react across the full width. */
@Composable
fun Panel(
    label: String?,
    modifier: Modifier = Modifier,
    link: Link? = null,
    onClick: (() -> Unit)? = null,
    /** Instead of a link: what changes the content of this panel. */
    corner: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.opens(onClick = onClick) else Modifier)
            .clip(RoundedCornerShape(Radius.panel)).background(palette.panel)
            .padding(top = if (label == null) 12.dp else 6.dp, bottom = 12.dp).animateContentSize(Motion.screen()),
    ) {
        if (label != null) PanelHeader(label, link, Modifier.padding(horizontal = Space.edge), corner = corner)
        content()
    }
}

@Composable
fun PanelHeader(label: String, link: Link?, modifier: Modifier = Modifier, linkColor: Color = palette.primary, corner: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        corner?.invoke()
        if (link != null) {
            Row(
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = link.open)
                    .heightIn(min = 44.dp).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The same words twice would say nothing about what the link does.
                val title = if (link.title.equals(label, ignoreCase = true)) stringResource(R.string.see_all) else link.title
                Text(title, color = linkColor, style = MaterialTheme.typography.labelLarge)
                Icon(painterResource(link.icon), null, Modifier.padding(start = 2.dp).size(18.dp), linkColor)
            }
        }
    }
}

/** One item: what it is on the left, its amount on the right. */
@Composable
fun ItemRow(
    title: String,
    modifier: Modifier = Modifier,
    value: String = "",
    details: String? = null,
    valueColor: Color = Color.Unspecified,
    detailsColor: Color = palette.mutedInk,
    onClick: (() -> Unit)? = null,
    onHold: Hold? = null,
    /** Whether what is around it is read together with it, because that is what can be tapped. */
    isPart: Boolean = false,
    /** A small icon in front of the details, and what it means. */
    mark: Pair<Int, String>? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth()
            // Merged, so a screen reader reads the item and its amount together.
            .then(
                when {
                    onClick != null -> Modifier.opens(RectangleShape, onHold = onHold, onClick = onClick)
                    isPart -> Modifier
                    else -> Modifier.semantics(true) {}
                },
            )
            .heightIn(min = 56.dp).padding(horizontal = Space.edge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (details != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    mark?.let { Mark(it) }
                    Text(
                        details, color = detailsColor, style = MaterialTheme.typography.bodySmall,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (value.isNotEmpty()) {
            Text(
                value.withLargeNumber(SpanStyle(fontSize = 0.85.em, fontWeight = FontWeight.Normal)), color = valueColor,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            )
        }
    }
}

/** As high as a line of details, so it stands in the first one. */
@Composable
fun Mark(mark: Pair<Int, String>) = Icon(painterResource(mark.first), mark.second, Modifier.padding(top = 1.dp).size(14.dp), palette.mutedInk)

/** The first letter of something the user named, in a color that stays the same for that item. */
@Composable
fun LetterTile(name: String, id: Long, size: Dp = 40.dp) {
    val tint = palette.tintFor(id)
    Tile(tint, size) {
        Text(
            name.trim().take(1).uppercase(), Modifier.clearAndSetSemantics {},
            color = tint.content, style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
fun IconTile(@DrawableRes icon: Int, tint: Tint = Tint(palette.quiet, palette.mutedInk), size: Dp = 40.dp) {
    Tile(tint, size) { Icon(painterResource(icon), null, Modifier.size(size / 2), tint.content) }
}

/** A small calendar page, for due dates. */
@Composable
fun DateTile(date: LocalDate, tint: Tint) {
    Tile(tint, 44.dp) {
        Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.format(DateTimeFormatter.ofPattern("MMM")), color = tint.content,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
            )
            Text("${date.dayOfMonth}", color = tint.content, style = MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp))
        }
    }
}

@Composable
private fun Tile(tint: Tint, size: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size).clip(RoundedCornerShape(Radius.tile)).background(tint.container), Alignment.Center) { content() }
}

/** The number is what is read, so everything around it, such as the symbol, steps back in the style [other]. */
private fun String.withLargeNumber(other: SpanStyle): AnnotatedString = buildAnnotatedString {
    append(this@withLargeNumber)
    aroundNumber().forEach { addStyle(other, it.first, it.last + 1) }
}

/** Where a text has something else than its number and the sign in front of it. */
fun String.aroundNumber(): List<IntRange> {
    val first = indexOfFirst { it.isDigit() }
    if (first < 0) return emptyList()
    // The sign belongs to the number, wherever the symbol is.
    val start = if (first() == '−' || first() == '+') 1 else 0
    return listOf(start until first, indexOfLast { it.isDigit() } + 1 until length).filter { !it.isEmpty() }
}

/** A large amount on one line. It gets smaller instead of being cut off, because a cut amount is a wrong amount. */
@Composable
fun BigAmount(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = palette.ink) {
    BasicText(
        text.withLargeNumber(SpanStyle(fontSize = 0.62.em, letterSpacing = 0.em)), modifier, style.copy(color = color),
        maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize, stepSize = 1.sp),
    )
}

/** An amount that counts to its new value when it changes. A screen reader only gets the real one. */
@Composable
fun RollingAmount(
    amount: Long, format: (Long) -> String, style: TextStyle, modifier: Modifier = Modifier, color: Color = palette.ink,
) {
    BigAmount(format(rolling(amount)), style, modifier.clearAndSetSemantics { text = AnnotatedString(format(amount)) }, color)
}

/**
 * How much of something is used. [fraction] may be above 1 or below 0. [marker] is a point on the same scale to
 * compare it with, and is drawn across the bar.
 */
@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 10.dp, marker: Float? = null) {
    val shown = filling(fraction.coerceIn(0f, 1f))
    val track = palette.quiet
    val ink = palette.ink
    Canvas(modifier.fillMaxWidth().height(height)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        val width = size.width * shown()
        clipPath(Path().apply { addRoundRect(RoundRect(size.toRect(), round)) }) {
            if (width > 0f) drawRoundRect(color, size = Size(width.coerceAtLeast(size.height), size.height), cornerRadius = round)
        }
        if (marker != null) {
            val x = size.width * marker.coerceIn(0f, 1f)
            drawLine(ink, Offset(x, -3.dp.toPx()), Offset(x, size.height + 3.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** A short state, such as Unpaid. Always words, never only a color. */
@Composable
fun StatusChip(text: String, tint: Tint) {
    Text(
        text, Modifier.clip(CircleShape).background(tint.container).padding(horizontal = 8.dp, vertical = 2.dp),
        color = tint.content, style = MaterialTheme.typography.labelMedium,
    )
}

/** The shape of one row when several rows together look like one panel. */
fun groupedShape(first: Boolean, last: Boolean): Shape {
    val top = if (first) Radius.panel else 0.dp
    val bottom = if (last) Radius.panel else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.padding(horizontal = Space.edge, vertical = 8.dp),
        color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium,
    )
}
