package com.shiftmaster.app.calendar

import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.export.IcsEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** 기기에 동기화된 캘린더 하나. */
data class DeviceCalendar(
    val id: Long,
    val accountName: String,
    val accountType: String,
    val displayName: String,
    val color: Int,
    val isPrimary: Boolean,
    val accessLevel: Int,
    val visible: Boolean,
    val ownerAccount: String = "",
) {
    /** CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR 이상이면 일정을 쓸 수 있다. */
    val writable: Boolean get() = accessLevel >= 500

    /** 읽기 전용 공휴일 캘린더. 사용자가 직접 쓰는 캘린더는 이름에 "휴일"이 있어도 아니다. */
    val isHolidayCalendar: Boolean
        get() = !writable && listOf(displayName, accountName, ownerAccount).any { name ->
            HOLIDAY_MARKS.any { name.contains(it, ignoreCase = true) }
        }

    /** 이 앱이 만든 로컬 교대근무 캘린더. */
    val isShiftCalendar: Boolean get() = accountType == "LOCAL" && accountName == SHIFT_CALENDAR_ACCOUNT

    companion object {
        private val HOLIDAY_MARKS = listOf("#holiday@", "holiday", "공휴일", "휴일")
        const val SHIFT_CALENDAR_ACCOUNT = "시퀀스"
        const val SHIFT_CALENDAR_NAME = "시퀀스 교대근무"
    }
}

/** 제목 추천에 쓸 캘린더: 교대근무 복사본과 공휴일만 빼고 전부. */
fun titleCalendarIds(calendars: List<DeviceCalendar>): Set<Long> =
    calendars.filterNot { it.isShiftCalendar || it.isHolidayCalendar }.map { it.id }.toSet()

/** 처음 연동할 때 고를 캘린더: 화면에 보이는 것 전부. 복사해 둔 교대근무는 중복이라 뺀다. */
fun defaultSelection(calendars: List<DeviceCalendar>): Set<Long> =
    calendars.filter { it.visible && !it.isShiftCalendar }.map { it.id }.toSet()

/** 반복 일정을 펼친 한 건(읽기 전용). */
data class SystemEvent(
    val eventId: Long,
    val calendarId: Long,
    val calendarName: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val location: String?,
    val description: String?,
    val color: Int,
) {
    /**
     * 일정이 걸치는 첫날과 마지막 날. 종일 일정은 UTC 자정으로 저장되므로 UTC 날짜로 읽고,
     * 끝 시각은 포함하지 않는다(자정에 끝나면 전날까지).
     */
    fun dates(zone: ZoneId): ClosedRange<LocalDate> {
        val effective = if (allDay) ZoneOffset.UTC else zone
        val first = Instant.ofEpochMilli(startMillis).atZone(effective).toLocalDate()
        val last = Instant.ofEpochMilli(maxOf(startMillis, endMillis - 1)).atZone(effective).toLocalDate()
        return first..last
    }

    /** [date] 칸에 적을 시작·종료 분. 그날에 시작·종료하지 않으면 해당 값은 `null`. */
    fun minutesOn(date: LocalDate, zone: ZoneId): Pair<Int?, Int?> {
        if (allDay) return null to null
        val start = Instant.ofEpochMilli(startMillis).atZone(zone)
        val end = Instant.ofEpochMilli(endMillis).atZone(zone)
        return Pair(
            (start.hour * 60 + start.minute).takeIf { start.toLocalDate() == date },
            (end.hour * 60 + end.minute).takeIf { end.toLocalDate() == date },
        )
    }
}

/** Instances 조회 범위. 종일 일정(UTC)이 경계에서 빠지지 않도록 앞뒤로 하루씩 넓힌다. */
fun queryWindow(from: LocalDate, to: LocalDate, zone: ZoneId): Pair<Long, Long> =
    from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() to
        to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()

/** [from]~[to]의 날짜별 목록. 여러 날 일정은 날마다 들어가며, 종일 일정이 먼저 온다. */
fun groupByDay(events: List<SystemEvent>, from: LocalDate, to: LocalDate, zone: ZoneId): Map<Long, List<SystemEvent>> {
    val days = HashMap<Long, MutableList<SystemEvent>>()
    events.sortedWith(compareBy<SystemEvent> { !it.allDay }.thenBy { it.startMillis }.thenBy { it.title })
        .forEach { event ->
            val range = event.dates(zone)
            var day = maxOf(range.start, from)
            val last = minOf(range.endInclusive, to)
            while (!day.isAfter(last)) {
                days.getOrPut(day.toEpochDay()) { mutableListOf() }.add(event)
                day = day.plusDays(1)
            }
        }
    return days
}

/** 검색 결과 한 줄. */
data class SearchHit(val date: LocalDate, val title: String, val detail: String?, val color: Int?, val external: Boolean)

/**
 * 제목·메모·장소에서 [query]를 찾는다(대소문자 무시). 오늘 이후를 가까운 순으로 먼저,
 * 지난 일정을 최근 순으로 뒤에 놓는다.
 */
fun searchEvents(
    query: String,
    personal: List<PersonalEvent>,
    external: List<SystemEvent>,
    today: LocalDate,
    zone: ZoneId,
    limit: Int = 50,
): List<SearchHit> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    fun matches(vararg texts: String?) = texts.any { it?.contains(needle, ignoreCase = true) == true }

    val hits = personal.filter { matches(it.title, it.memo, it.location) }
        .map { SearchHit(nextStart(it, today), it.title, it.location ?: it.memo, null, external = false) } +
        external.filter { matches(it.title, it.description, it.location) }
            .map { SearchHit(it.dates(zone).start, it.title, it.location ?: it.calendarName, it.color, external = true) }
    val (upcoming, past) = hits.partition { !it.date.isBefore(today) }
    return (upcoming.sortedBy { it.date } + past.sortedByDescending { it.date }).take(limit)
}

/** 시스템 캘린더에 써 넣을 근무 한 건. */
data class CopyEntry(
    val date: LocalDate,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val timeZone: String,
    val description: String?,
)

/** 시간이 없는 근무(휴무·연차)는 종일 일정, 종료가 시작 이하인 근무는 다음 날 끝난다. */
fun copyEntry(event: IcsEvent, zone: ZoneId): CopyEntry {
    val start = event.startMinute
    val end = event.endMinute
    if (start == null || end == null) {
        val midnight = event.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return CopyEntry(event.date, event.summary, midnight, midnight + 86_400_000L, true, "UTC", event.description)
    }
    fun millis(date: LocalDate, minute: Int) =
        date.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli()
    val endDate = if (end <= start) event.date.plusDays(1) else event.date
    return CopyEntry(
        event.date, event.summary, millis(event.date, start), millis(endDate, end), false, zone.id, event.description,
    )
}
