package dev.djabari.growingexpensetracker.ui.form

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.djabari.growingexpensetracker.R
import dev.djabari.growingexpensetracker.ui.IconAction
import dev.djabari.growingexpensetracker.ui.design.Radius
import dev.djabari.growingexpensetracker.ui.design.Touch
import dev.djabari.growingexpensetracker.ui.design.palette
import dev.djabari.growingexpensetracker.ui.design.rememberTouch
import dev.djabari.growingexpensetracker.ui.formatted
import dev.djabari.growingexpensetracker.ui.formattedRange
import dev.djabari.growingexpensetracker.ui.monthAndYear
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.launch

// Material's calendar gives its heading, months, weekdays and buttons margins of their own that can't be changed. Here
// all of them share the same two edges.

/** One day. With [onClear], there can also be none. */
@Composable
internal fun CalendarDialog(date: LocalDate?, onChange: (LocalDate) -> Unit, onDismiss: () -> Unit, onClear: (() -> Unit)? = null) {
    var chosen by rememberSaveable { mutableStateOf(date ?: LocalDate.now()) }
    CalendarFrame(
        stringResource(R.string.date), chosen.formatted(), chosen, chosen, onTap = { chosen = it }, canConfirm = true,
        onConfirm = { onChange(chosen) }, onDismiss, onClear,
    )
}

/** From the first to the last day, both included. A single tap is one day. */
@Composable
internal fun DateRangeDialog(from: LocalDate?, until: LocalDate?, onChange: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    var first by rememberSaveable { mutableStateOf(from) }
    var last by rememberSaveable { mutableStateOf(until) }
    CalendarFrame(
        stringResource(R.string.choose_dates), first?.let { formattedRange(it, last ?: it) } ?: stringResource(R.string.no_dates_yet), first, last,
        onTap = { day ->
            val (newFirst, newLast) = nextRange(first, last, day)
            first = newFirst
            last = newLast
        },
        canConfirm = first != null, onConfirm = { onChange(first!!, last ?: first!!) }, onDismiss,
    )
}

/** What a tap on [day] makes of a range: the second tap ends it, in either direction, and the third starts a new one. */
internal fun nextRange(first: LocalDate?, last: LocalDate?, day: LocalDate): Pair<LocalDate, LocalDate?> = when {
    first == null || last != null -> day to null
    day < first -> day to first
    else -> first to day
}

/** The weeks of [month], from the first day of the week on. Always 6, so the calendar never changes its height. */
internal fun weeksOf(month: YearMonth, locale: Locale): List<List<LocalDate?>> {
    val before = (month.atDay(1).dayOfWeek.value - WeekFields.of(locale).firstDayOfWeek.value + 7) % 7
    return List(6) { week -> List(7) { day -> (week * 7 + day - before + 1).takeIf { it in 1..month.lengthOfMonth() }?.let(month::atDay) } }
}

@Composable
private fun CalendarFrame(
    label: String, headline: String, first: LocalDate?, last: LocalDate?, onTap: (LocalDate) -> Unit, canConfirm: Boolean, onConfirm: () -> Unit,
    onDismiss: () -> Unit, onClear: (() -> Unit)? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(remember { ChronoUnit.MONTHS.between(EARLIEST, YearMonth.from(last ?: first ?: LocalDate.now())).toInt().coerceIn(0, MONTHS - 1) }) { MONTHS }
    var choosesYear by rememberSaveable { mutableStateOf(false) }
    val month = EARLIEST.plusMonths(pager.currentPage.toLong())
    fun finish(action: () -> Unit) {
        action()
        onDismiss()
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(24.dp).widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(Radius.panel)).background(palette.panel)
                .verticalScroll(rememberScrollState()).padding(horizontal = EDGE).padding(top = EDGE, bottom = 12.dp),
        ) {
            Text(label, color = palette.mutedInk, style = MaterialTheme.typography.bodyMedium)
            Text(headline, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(CircleShape).clickable(role = Role.Button) { choosesYear = !choosesYear }.heightIn(min = 44.dp).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(month.atDay(1).monthAndYear(locale), style = MaterialTheme.typography.titleMedium)
                    Icon(
                        painterResource(R.drawable.ic_expand), stringResource(R.string.choose_year),
                        Modifier.padding(start = 2.dp).size(20.dp).rotate(if (choosesYear) 180f else 0f), palette.mutedInk,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (!choosesYear) {
                    // An icon has 12 dp of empty space around it in its button. Without it, it ends where the days do.
                    Row(Modifier.offset(x = 12.dp)) {
                        IconAction(R.drawable.ic_before, R.string.month_before) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
                        IconAction(R.drawable.ic_open, R.string.month_after) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
                    }
                }
            }
            if (choosesYear) {
                Years(month.year) { year ->
                    choosesYear = false
                    scope.launch { pager.scrollToPage(ChronoUnit.MONTHS.between(EARLIEST, month.withYear(year)).toInt()) }
                }
            } else {
                Weekdays(locale)
                HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = EDGE, beyondViewportPageCount = 0) { page ->
                    Month(EARLIEST.plusMonths(page.toLong()), locale, first, last, onTap)
                }
            }
            // The text of a button starts 12 dp inside it.
            Row(Modifier.layout { measurable, constraints ->
                val over = 12.dp.roundToPx()
                val row = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + 2 * over, maxWidth = constraints.maxWidth + 2 * over))
                layout(constraints.maxWidth, row.height) { row.placeRelative(-over, 0) }
            }.padding(top = 8.dp), Arrangement.End) {
                if (onClear != null) {
                    TextButton({ finish(onClear) }) { Text(stringResource(R.string.clear)) }
                    Spacer(Modifier.weight(1f))
                }
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
                TextButton({ finish(onConfirm) }, enabled = canConfirm) { Text(stringResource(R.string.ok)) }
            }
        }
    }
}

@Composable
private fun Weekdays(locale: Locale) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics {}) {
        repeat(7) { index ->
            val day = WeekFields.of(locale).firstDayOfWeek.plus(index.toLong())
            Box(Modifier.weight(1f).height(28.dp), Alignment.Center) {
                Text(day.getDisplayName(TextStyle.NARROW_STANDALONE, locale), color = palette.mutedInk, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun Month(month: YearMonth, locale: Locale, first: LocalDate?, last: LocalDate?, onTap: (LocalDate) -> Unit) {
    val today = remember { LocalDate.now() }
    val weeks = remember(month, locale) { weeksOf(month, locale) }
    // Read out with the day of the week.
    val spoken = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEMMMMdy"), locale) }
    val touch = rememberTouch()
    Column(Modifier.fillMaxWidth()) {
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    if (day == null) Spacer(Modifier.weight(1f).height(CELL))
                    else {
                        val isEnd = day == first || day == last
                        val isBetween = first != null && last != null && first < last && day in first..last
                        Box(
                            Modifier.weight(1f).height(CELL).then(if (isBetween) Modifier.band(palette.selected.container, starts = day == first, ends = day == last) else Modifier),
                            Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(CELL - 4.dp).clip(CircleShape).background(if (isEnd) palette.primary else Color.Transparent)
                                    .then(if (day == today && !isEnd) Modifier.border(1.5.dp, palette.primary, CircleShape) else Modifier)
                                    .selectable(isEnd || isBetween, role = Role.Button) {
                                        touch(Touch.CHOOSE)
                                        onTap(day)
                                    }.semantics { contentDescription = day.format(spoken) },
                                Alignment.Center,
                            ) {
                                Text(
                                    "${day.dayOfMonth}", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyMedium,
                                    color = if (isEnd) palette.onPrimary else if (isBetween) palette.selected.content else palette.ink,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Connects the days of a range. At its ends, it starts in the middle of the circle. */
private fun Modifier.band(color: Color, starts: Boolean, ends: Boolean) = drawBehind {
    val fromLeft = layoutDirection == LayoutDirection.Ltr
    val left = if (if (fromLeft) starts else ends) size.width / 2 else 0f
    val right = if (if (fromLeft) ends else starts) size.width / 2 else size.width
    val inset = 2.dp.toPx()
    drawRect(color, Offset(left, inset), Size(right - left, size.height - 2 * inset))
}

/** As high as the weekdays and the month it takes the place of. */
@Composable
private fun Years(current: Int, onChoose: (Int) -> Unit) {
    val years = remember { (EARLIEST.year until EARLIEST.year + MONTHS / 12).toList() }
    val touch = rememberTouch()
    val grid = rememberLazyGridState((years.indexOf(current) - 7).coerceAtLeast(0))
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().height(36.dp + CELL * 6), grid, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(years) { year ->
            val isCurrent = year == current
            Box(
                Modifier.height(CELL).clip(CircleShape).background(if (isCurrent) palette.primary else Color.Transparent).selectable(isCurrent, role = Role.Button) {
                    touch(Touch.CHOOSE)
                    onChoose(year)
                },
                Alignment.Center,
            ) { Text("$year", color = if (isCurrent) palette.onPrimary else palette.ink, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

private val EDGE = 20.dp
private val CELL = 44.dp
private val EARLIEST: YearMonth = YearMonth.of(1970, 1)
/** Until the end of 2099. */
private const val MONTHS = 130 * 12
