package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftmaster.app.R
import com.shiftmaster.app.calendar.CalendarItem
import com.shiftmaster.app.calendar.CellBar
import com.shiftmaster.app.calendar.CellBorderStyle
import com.shiftmaster.app.calendar.CellFill
import com.shiftmaster.app.calendar.LunarMode
import com.shiftmaster.app.calendar.ShiftLabelMode
import com.shiftmaster.app.calendar.laneHeightSp
import com.shiftmaster.app.calendar.monthHeaderMinSp
import com.shiftmaster.app.calendar.shiftRendering
import com.shiftmaster.app.calendar.shortShiftLabel
import com.shiftmaster.app.calendar.ItemKind
import com.shiftmaster.app.calendar.LunarCalendar
import com.shiftmaster.app.calendar.WeekSegment
import com.shiftmaster.app.calendar.fitWeek
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.ui.CalendarPrefs
import com.shiftmaster.app.util.TimeUtils
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

internal val HolidayRed = Color(0xFFEF4444)
internal val SaturdayBlue = Color(0xFF3B82F6)

// 날짜 칸 위쪽의 세로 구성. 머리 높이를 여기서 계산하므로 일정 막대가 근무 알약을 덮지 않는다.
private val CELL_TOP = 3.dp
private val DATE_GAP = 1.dp
private val PILL_GAP = 2.dp
private val CELL_BOTTOM = 3.dp
private const val DATE_SP = 18
private const val LUNAR_SP = 12
private const val PILL_SP = 13

/**
 * 칸 안 글자 한 줄의 높이를 정확히 [lineHeight]로 고정한다. 글꼴 여백이나 기기 글꼴의 줄 간격에
 * 따라 늘어나면 위에서 계산한 높이가 어긋난다.
 */
private fun cellText(size: Int, lineHeight: Int) = cellText(size.toFloat(), lineHeight.toFloat())

private fun cellText(size: Float, lineHeight: Float) = TextStyle(
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** 요일·날짜 글자색: 일요일과 공휴일은 빨강, 토요일은 파랑. */
internal fun dayColor(day: DayOfWeek, holiday: Boolean, other: Color, weekend: Boolean = true): Color = when {
    holiday -> HolidayRed
    !weekend -> other
    day == DayOfWeek.SUNDAY -> HolidayRed
    day == DayOfWeek.SATURDAY -> SaturdayBlue
    else -> other
}

/** 칸 머리·일정 줄 높이. 근무 글자 행이 없으면 머리가 낮아져 일정 줄이 더 들어간다. */
internal data class CellMetrics(val headerHeight: Dp, val laneHeight: Dp, val weekdayHeight: Dp)

@Composable
internal fun rememberCellMetrics(prefs: CalendarPrefs): CellMetrics {
    val density = LocalDensity.current
    fun sp(value: Int): Dp = with(density) { value.sp.toDp() }
    val lunarShown = prefs.lunarMode != LunarMode.OFF
    val pillRow = shiftRendering(prefs.cellStyle, prefs.labelMode).text
    // 큰 글꼴·작은 글꼴 설정에서도 칸 머리(날짜·음력·근무 알약)보다 작아지지 않게 한다.
    val content = CELL_TOP + sp(DATE_SP) + CELL_BOTTOM +
        (if (lunarShown) DATE_GAP + sp(LUNAR_SP) else 0.dp) +
        (if (pillRow) PILL_GAP + sp(PILL_SP) else 0.dp)
    return CellMetrics(
        headerHeight = maxOf(sp(monthHeaderMinSp(lunarShown, pillRow)), content),
        laneHeight = sp(laneHeightSp(prefs.eventScale)),
        weekdayHeight = sp(22),
    )
}

/**
 * 월간 달력. 주 행마다 날짜 칸을 깔고 그 위에 일정 막대를 얹는다. 막대는 터치를 받지 않아
 * 아래의 날짜 칸이 그대로 눌린다.
 */
@Composable
internal fun MonthGrid(
    dates: List<LocalDate>,
    month: YearMonth,
    prefs: CalendarPrefs,
    selected: LocalDate,
    assignmentsByDay: Map<Long, List<ShiftAssignment>>,
    items: List<CalendarItem>,
    shiftsById: Map<Long, ShiftType>,
    paintShiftId: Long?,
    onDayClick: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val weeks = remember(dates) { dates.chunked(7) }
    val (headerHeight, laneHeight, weekdayHeight) = rememberCellMetrics(prefs)

    // 남은 높이를 주 수로 나눠 주어진 높이를 꽉 채운다.
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp)) {
    val fitted = (maxHeight - weekdayHeight) / weeks.size.coerceAtLeast(1)
    // 가로 화면처럼 아주 낮을 때만 최소 높이를 지키고 스크롤한다.
    val rowHeight = fitted.coerceAtLeast(headerHeight + laneHeight)
    val availableLines = ((rowHeight - headerHeight) / laneHeight + 0.01f).toInt()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().height(weekdayHeight), verticalAlignment = Alignment.CenterVertically) {
            weeks.firstOrNull().orEmpty().forEach { date ->
                Text(
                    text = TimeUtils.dayLetter(date.dayOfWeek.value),
                    style = MaterialTheme.typography.labelMedium,
                    color = dayColor(date.dayOfWeek, false, MaterialTheme.colorScheme.onSurfaceVariant, prefs.weekendHighlight),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        weeks.forEach { week ->
            val layout = remember(items, week, availableLines) { fitWeek(items, week.first(), availableLines) }
            BoxWithConstraints(Modifier.fillMaxWidth().height(rowHeight)) {
                val cellWidth = maxWidth / 7
                Row(Modifier.fillMaxSize()) {
                    week.forEach { date ->
                        val assignments = assignmentsByDay[date.toEpochDay()].orEmpty()
                        DayCell(
                            date = date,
                            prefs = prefs,
                            inMonth = YearMonth.from(date) == month,
                            isToday = date == today,
                            isSelected = date == selected,
                            holiday = items.any { it.kind == ItemKind.HOLIDAY && date >= it.start && date <= it.end },
                            painted = paintShiftId != null && assignments.any { it.shiftTypeId == paintShiftId },
                            assignments = assignments,
                            shiftsById = shiftsById,
                            titles = items.filter { date >= it.start && date <= it.end }.joinToString { it.title },
                            onClick = { onDayClick(date) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                when (prefs.borderStyle) {
                    CellBorderStyle.NONE -> Unit
                    CellBorderStyle.SUBTLE -> HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    CellBorderStyle.STRONG -> HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                }
                layout.segments.forEach { segment ->
                    EventBar(
                        segment = segment,
                        textScale = prefs.eventScale.scale,
                        modifier = Modifier
                            .offset(x = cellWidth * segment.startColumn, y = headerHeight + laneHeight * segment.lane)
                            .width(cellWidth * (segment.endColumn - segment.startColumn + 1))
                            .height(laneHeight)
                            .padding(
                                start = if (segment.continuesBefore) 0.dp else 1.dp,
                                end = if (segment.continuesAfter) 0.dp else 1.dp,
                                top = 1.dp,
                                bottom = 1.5.dp,
                            ),
                    )
                }
                layout.hidden.forEachIndexed { column, count ->
                    if (count > 0) {
                        Text(
                            text = "+$count",
                            style = cellText(9, 12),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .offset(x = cellWidth * column, y = headerHeight + laneHeight * (layout.lines - 1) + 1.dp)
                                .width(cellWidth),
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    prefs: CalendarPrefs,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    holiday: Boolean,
    painted: Boolean,
    assignments: List<ShiftAssignment>,
    shiftsById: Map<Long, ShiftType>,
    titles: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rendering = remember(prefs.cellStyle, prefs.labelMode) { shiftRendering(prefs.cellStyle, prefs.labelMode) }
    val hidden = prefs.labelMode == ShiftLabelMode.HIDDEN
    // 숨김이면 색도 이름도 칸에 쓰지 않는다.
    val colors = if (hidden) emptyList() else assignments.map { Color(shiftsById[it.shiftTypeId]?.colorArgb ?: 0xFF64748B.toInt()) }
    val names = if (hidden) emptyList() else assignments.map { shiftsById[it.shiftTypeId]?.name ?: stringResource(R.string.unknown_shift) }
    val labels = names.map { if (prefs.labelMode == ShiftLabelMode.SHORT) shortShiftLabel(it) else it }
    val blocks = rendering.fill == CellFill.FULL && colors.isNotEmpty()
    val lunarOn = prefs.lunarMode != LunarMode.OFF
    val onSurface = MaterialTheme.colorScheme.onSurface
    val gridLine = MaterialTheme.colorScheme.outline
    val shape = RoundedCornerShape(8.dp)
    val description = listOf(TimeUtils.formatFullDate(date), names.joinToString(), titles)
        .filter { it.isNotEmpty() }
        .joinToString()
    fun contrast(background: Color) = if (background.luminance() > 0.5f) Color(0xFF11181C) else Color.White

    Box(
        modifier
            .semantics {
                contentDescription = description
                selected = isSelected
            }
            .clickable(onClick = onClick)
            .then(
                if (prefs.borderStyle == CellBorderStyle.STRONG) {
                    Modifier.drawBehind {
                        drawLine(gridLine, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                    }
                } else {
                    Modifier
                },
            )
            .then(
                when {
                    painted -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    isSelected -> Modifier.border(1.dp, onSurface, shape)
                    else -> Modifier
                },
            ),
    ) {
        // 배경: 옅은 틴트·은은한 틴트·칸 전체 색 채움. 근무가 둘이면 나눠 칠한다.
        if (rendering.fill != CellFill.NONE) {
            Row(Modifier.fillMaxSize()) {
                colors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it.copy(alpha = rendering.fill.alpha))) }
            }
        }
        // 색 띠: 칸 위쪽 가로 또는 왼쪽 세로 3dp.
        when (rendering.bar) {
            CellBar.TOP -> Row(Modifier.fillMaxWidth().height(3.dp).align(Alignment.TopCenter)) {
                colors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
            }
            CellBar.SIDE -> Column(Modifier.fillMaxHeight().width(3.dp).align(Alignment.CenterStart)) {
                colors.forEach { Box(Modifier.weight(1f).fillMaxWidth().background(it)) }
            }
            CellBar.NONE -> Unit
        }
        Column(Modifier.fillMaxWidth().padding(top = CELL_TOP), horizontalAlignment = Alignment.CenterHorizontally) {
            val numberColor = when {
                isToday -> MaterialTheme.colorScheme.surface
                blocks -> contrast(colors.first())
                else -> dayColor(date.dayOfWeek, holiday, onSurface, prefs.weekendHighlight).copy(alpha = if (inMonth) 1f else 0.4f)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Box(
                    Modifier
                        .size(with(LocalDensity.current) { DATE_SP.sp.toDp() })
                        .background(if (isToday) onSurface else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = date.dayOfMonth.toString(),
                        style = cellText(11, 14),
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        color = numberColor,
                    )
                }
                // 날짜 옆 작은 색 점(미니멀 도트, 또는 글자를 숨긴 알약·틴트 방식).
                if (rendering.dot && colors.isNotEmpty()) {
                    Spacer(Modifier.width(3.dp))
                    colors.forEach { Box(Modifier.padding(horizontal = 1.dp).size(5.dp).background(it, CircleShape)) }
                }
            }
            if (lunarOn) {
                val lunar = remember(date) { LunarCalendar.of(date) }
                val show = prefs.lunarMode == LunarMode.ALL || lunar.day == 1 || lunar.day == 15
                Text(
                    text = if (show) lunar.label else "",
                    style = cellText(8, LUNAR_SP),
                    maxLines = 1,
                    modifier = Modifier.padding(top = DATE_GAP),
                    color = if (blocks) contrast(colors.first()) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (rendering.text && labels.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = PILL_GAP)) {
                    labels.forEachIndexed { index, label ->
                        Text(
                            text = label,
                            style = cellText(9, PILL_SP),
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            textAlign = TextAlign.Center,
                            color = if (blocks) contrast(colors[index]) else onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 1.dp)
                                .background(
                                    if (rendering.pillBackground) colors[index].copy(alpha = 0.35f) else Color.Transparent,
                                    CircleShape,
                                ),
                        )
                    }
                }
            }
        }
    }
}

/** 설정 화면용 1칸 미리보기: 날짜 24, 근무 하나, 일정 막대 하나를 현재 설정으로 그린다. */
@Composable
internal fun MonthCellPreview(prefs: CalendarPrefs, modifier: Modifier = Modifier) {
    val metrics = rememberCellMetrics(prefs)
    val date = remember { LocalDate.of(2026, 1, 24) }
    val shift = remember {
        ShiftType(id = 1L, name = "", startMinuteOfDay = 9 * 60, endMinuteOfDay = 18 * 60, colorArgb = 0xFF3B82F6.toInt())
    }.copy(name = stringResource(R.string.preview_shift))
    val assignment = remember { ShiftAssignment(shiftTypeId = 1L, epochDay = date.toEpochDay()) }
    val event = CalendarItem(stringResource(R.string.preview_event), 0xFFF59E0B.toInt(), date, date, ItemKind.PERSONAL)
    val segment = WeekSegment(event, 0, 0, 0, continuesBefore = false, continuesAfter = false)
    Box(modifier.width(72.dp).height(metrics.headerHeight + metrics.laneHeight * 2)) {
        DayCell(
            date = date,
            prefs = prefs,
            inMonth = true,
            isToday = false,
            isSelected = false,
            holiday = false,
            painted = false,
            assignments = listOf(assignment),
            shiftsById = mapOf(1L to shift),
            titles = "",
            onClick = {},
            modifier = Modifier.fillMaxSize(),
        )
        EventBar(
            segment = segment,
            textScale = prefs.eventScale.scale,
            modifier = Modifier
                .offset(y = metrics.headerHeight)
                .fillMaxWidth()
                .height(metrics.laneHeight)
                .padding(start = 1.dp, end = 1.dp, top = 1.dp, bottom = 1.5.dp),
        )
    }
}

/** 여러 날 일정·공휴일·종일 일정은 반투명 막대, 시간 지정 일정은 왼쪽 색 세로줄과 제목. */
@Composable
private fun EventBar(segment: WeekSegment, modifier: Modifier, textScale: Float = 1f) {
    val item = segment.item
    val color = Color(item.color)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val holiday = item.kind == ItemKind.HOLIDAY
    val filled = holiday || item.multiDay || item.startMinute == null
    val left = if (segment.continuesBefore) 0.dp else 4.dp
    val right = if (segment.continuesAfter) 0.dp else 4.dp
    // 블록 방식의 진한 칸 위에서도 읽히도록 막대 밑에 바탕색을 깐다.
    Row(
        modifier = modifier
            .background(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                RoundedCornerShape(left, right, right, left),
            )
            .background(
                if (filled) color.copy(alpha = if (holiday) 0.22f else 0.38f) else Color.Transparent,
                RoundedCornerShape(left, right, right, left),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!filled) Box(Modifier.width(2.dp).fillMaxHeight().background(color))
        Text(
            text = item.title,
            style = cellText(9 * textScale, 12 * textScale),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            color = when {
                !holiday -> MaterialTheme.colorScheme.onSurface
                dark -> Color(0xFFFCA5A5)
                else -> Color(0xFFB91C1C)
            },
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
