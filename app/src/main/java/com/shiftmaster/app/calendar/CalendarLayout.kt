package com.shiftmaster.app.calendar

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ItemKind { HOLIDAY, PERSONAL, EXTERNAL }

/** 월간 달력에 막대로 그리는 항목. 색은 ARGB, [start]와 [end]는 둘 다 포함한다. */
data class CalendarItem(
    val title: String,
    val color: Int,
    val start: LocalDate,
    val end: LocalDate,
    val kind: ItemKind,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
) {
    val multiDay: Boolean get() = end > start
}

/** 한 주 행 안의 막대 조각. 열은 0~6, [lane]은 위에서부터의 줄 번호. */
data class WeekSegment(
    val item: CalendarItem,
    val startColumn: Int,
    val endColumn: Int,
    val lane: Int,
    val continuesBefore: Boolean,
    val continuesAfter: Boolean,
)

data class WeekLayout(val segments: List<WeekSegment>, val hidden: List<Int>) {
    /** 막대와 "+N"에 필요한 줄 수. */
    val lines: Int
        get() = (segments.maxOfOrNull { it.lane + 1 } ?: 0) + if (hidden.any { it > 0 }) 1 else 0
}

/**
 * [weekStart]부터 7일에 걸치는 [items]를 줄에 배치한다. 공휴일, 여러 날 일정, 종일, 시각 순이며
 * [maxLanes]줄을 넘는 것은 날짜별 [WeekLayout.hidden] 수로 센다.
 */
fun layoutWeek(items: List<CalendarItem>, weekStart: LocalDate, maxLanes: Int): WeekLayout {
    val weekEnd = weekStart.plusDays(6)
    val sorted = items.filter { it.start <= weekEnd && it.end >= weekStart }
        .sortedWith(
            compareBy<CalendarItem> { it.kind != ItemKind.HOLIDAY }
                .thenBy { !it.multiDay }
                .thenBy { maxOf(it.start, weekStart) }
                .thenByDescending { ChronoUnit.DAYS.between(it.start, it.end) }
                .thenBy { it.startMinute ?: -1 }
                .thenBy { it.title },
        )
    val used = mutableListOf<BooleanArray>()
    val segments = mutableListOf<WeekSegment>()
    val hidden = IntArray(7)
    for (item in sorted) {
        val first = ChronoUnit.DAYS.between(weekStart, maxOf(item.start, weekStart)).toInt()
        val last = ChronoUnit.DAYS.between(weekStart, minOf(item.end, weekEnd)).toInt()
        var lane = used.indexOfFirst { row -> (first..last).none { row[it] } }
        if (lane < 0 && used.size < maxLanes) {
            used.add(BooleanArray(7))
            lane = used.lastIndex
        }
        if (lane < 0) {
            (first..last).forEach { hidden[it]++ }
            continue
        }
        (first..last).forEach { used[lane][it] = true }
        val before = item.start.isBefore(weekStart)
        val after = item.end.isAfter(weekEnd)
        segments += WeekSegment(item, first, last, lane, before, after)
    }
    return WeekLayout(segments, hidden.toList())
}

/**
 * 행에 [availableLines]줄만 들어갈 때의 배치. 넘치는 것이 있으면 "+N" 한 줄을 남긴다.
 * 결과의 [WeekLayout.lines]는 [availableLines]를 넘지 않는다(0줄이면 아무것도 그리지 않는다).
 */
fun fitWeek(items: List<CalendarItem>, weekStart: LocalDate, availableLines: Int, maxLanes: Int = 3): WeekLayout {
    if (availableLines <= 0) return WeekLayout(emptyList(), List(7) { 0 })
    val full = layoutWeek(items, weekStart, minOf(maxLanes, availableLines))
    return if (full.lines <= availableLines) full else layoutWeek(items, weekStart, availableLines - 1)
}

/** 이름이 같은 공휴일이 이어지면 막대 하나로 합친다. */
fun holidayItems(dates: List<LocalDate>, color: Int, name: (LocalDate) -> String?): List<CalendarItem> {
    val result = mutableListOf<CalendarItem>()
    for (date in dates) {
        val title = name(date) ?: continue
        val last = result.lastOrNull()
        if (last != null && last.title == title && last.end.plusDays(1) == date) {
            result[result.lastIndex] = last.copy(end = date)
        } else {
            result += CalendarItem(title, color, date, date, ItemKind.HOLIDAY)
        }
    }
    return result
}
