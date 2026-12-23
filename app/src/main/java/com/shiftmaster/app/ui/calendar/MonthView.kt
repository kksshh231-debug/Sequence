package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

/** 달력 아래 플로팅 "추가" 알약이 차지하는 높이. */
internal val PILL_SPACE = 46.dp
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
private fun cellText(size: Int, lineHeight: Int) = TextStyle(
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** 요일·날짜 글자색: 일요일과 공휴일은 빨강, 토요일은 파랑. */
internal fun dayColor(day: DayOfWeek, holiday: Boolean, other: Color): Color = when {
    holiday || day == DayOfWeek.SUNDAY -> HolidayRed
    day == DayOfWeek.SATURDAY -> SaturdayBlue
    else -> other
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
    val density = LocalDensity.current
    fun sp(value: Int): Dp = with(density) { value.sp.toDp() }
    // 큰 글꼴·작은 글꼴 설정에서도 칸 머리(날짜·음력·근무 알약)보다 작아지지 않게 한다.
    val content = CELL_TOP + sp(DATE_SP) + PILL_GAP + sp(PILL_SP) + CELL_BOTTOM +
        if (prefs.showLunar) DATE_GAP + sp(LUNAR_SP) else 0.dp
    val headerHeight = maxOf(sp(if (prefs.showLunar) 52 else 38), content)
    val laneHeight = sp(15)
    val weekdayHeight = sp(22)

    // 남은 높이를 주 수로 나눠 화면 끝까지 채운다. 플로팅 알약은 마지막 주 위에 겹쳐 뜬다.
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
                    color = dayColor(date.dayOfWeek, false, MaterialTheme.colorScheme.onSurfaceVariant),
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
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                layout.segments.forEach { segment ->
                    EventBar(
                        segment = segment,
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
        // 스크롤하는 낮은 화면에서는 끝까지 내렸을 때 알약이 마지막 주를 가리지 않게 한다.
        if (rowHeight > fitted) Spacer(Modifier.height(PILL_SPACE))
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
    val colors = assignments.map { Color(shiftsById[it.shiftTypeId]?.colorArgb ?: 0xFF64748B.toInt()) }
    val names = assignments.map { shiftsById[it.shiftTypeId]?.name ?: stringResource(R.string.unknown_shift) }
    val blocks = prefs.colorBlocks && colors.isNotEmpty()
    val onSurface = MaterialTheme.colorScheme.onSurface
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
                when {
                    painted -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    isSelected -> Modifier.border(1.dp, onSurface, shape)
                    else -> Modifier
                },
            ),
    ) {
        // 차분한 방식은 아주 옅은 색만, 컬러 블록은 칸 전체를 근무 색으로 나눠 칠한다.
        Row(Modifier.fillMaxSize()) {
            colors.forEach {
                Box(Modifier.weight(1f).fillMaxHeight().background(if (blocks) it else it.copy(alpha = 0.10f)))
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = CELL_TOP), horizontalAlignment = Alignment.CenterHorizontally) {
            val numberColor = when {
                isToday -> MaterialTheme.colorScheme.surface
                blocks -> contrast(colors.first())
                else -> dayColor(date.dayOfWeek, holiday, onSurface).copy(alpha = if (inMonth) 1f else 0.4f)
            }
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
            if (prefs.showLunar) {
                val lunar = remember(date) { LunarCalendar.of(date) }
                val show = !prefs.lunarSparse || lunar.day == 1 || lunar.day == 15
                Text(
                    text = if (show) lunar.label else "",
                    style = cellText(8, LUNAR_SP),
                    maxLines = 1,
                    modifier = Modifier.padding(top = DATE_GAP),
                    color = if (blocks) contrast(colors.first()) else Color.Gray,
                )
            }
            Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = PILL_GAP)) {
                names.forEachIndexed { index, name ->
                    Text(
                        text = name,
                        style = cellText(9, PILL_SP),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        color = if (blocks) contrast(colors[index]) else onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 1.dp)
                            .background(
                                if (blocks) Color.Transparent else colors[index].copy(alpha = 0.35f),
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

/** 여러 날 일정과 공휴일은 반투명 막대, 하루 일정은 왼쪽 색 세로줄과 제목. */
@Composable
private fun EventBar(segment: WeekSegment, modifier: Modifier) {
    val item = segment.item
    val color = Color(item.color)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val holiday = item.kind == ItemKind.HOLIDAY
    val filled = holiday || item.multiDay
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
            style = cellText(9, 12),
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
