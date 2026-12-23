package com.shiftmaster.app.calendar

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** 시스템 캘린더에 쓰는 시각의 기준 시간대. */
val CALENDAR_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

/** 시스템 캘린더에 쓰거나 읽어 온 일정 내용. [endDate]는 마지막 날(포함)이다. */
data class SystemEventDraft(
    val title: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    /** 종일 일정이면 두 값 모두 `null`. */
    val startMinute: Int?,
    val endMinute: Int?,
    val location: String? = null,
    val description: String? = null,
    val rrule: String? = null,
    val reminderMinutes: Int? = null,
) {
    val allDay: Boolean get() = startMinute == null
}

/** Events 표의 시간 칸. 반복 일정은 `DTEND` 대신 `DURATION`을 써야 한다. */
data class EventTiming(
    val start: Long,
    val end: Long?,
    val duration: String?,
    val allDay: Boolean,
    val timeZone: String,
)

private fun LocalDate.utcMidnight() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun LocalDate.millisAt(minute: Int) =
    atStartOfDay().plusMinutes(minute.toLong()).atZone(CALENDAR_ZONE).toInstant().toEpochMilli()

/** 종일 일정은 UTC 자정부터 마지막 날 다음 날 자정(배타)까지. */
fun SystemEventDraft.timing(): EventTiming {
    val start: Long
    val end: Long
    if (startMinute == null) {
        start = startDate.utcMidnight()
        end = maxOf(startDate, endDate).plusDays(1).utcMidnight()
    } else {
        start = startDate.millisAt(startMinute)
        end = maxOf(start, endDate.millisAt(endMinute ?: startMinute))
    }
    val zone = if (allDay) "UTC" else CALENDAR_ZONE.id
    if (rrule == null) return EventTiming(start, end, null, allDay, zone)
    val length = end - start
    val duration = if (allDay) "P${length / 86_400_000L}D" else "P${length / 1000}S"
    return EventTiming(start, null, duration, allDay, zone)
}

/** `P1D`, `P3600S`, `PT1H30M`, `P1W` 형태의 DURATION을 밀리초로. */
fun durationMillis(value: String?): Long? {
    val match = Regex("""\+?P(?:(\d+)W)?(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""")
        .matchEntire(value ?: return null) ?: return null
    val (w, d, h, m, s) = match.destructured
    fun n(text: String) = text.toLongOrNull() ?: 0L
    return ((n(w) * 7 + n(d)) * 86_400 + n(h) * 3600 + n(m) * 60 + n(s)) * 1000
}

/** 저장된 시각을 날짜·분으로 되돌린다. */
fun draftTimes(start: Long, end: Long, allDay: Boolean): SystemEventDraft {
    val zone = if (allDay) ZoneOffset.UTC else CALENDAR_ZONE
    val from = Instant.ofEpochMilli(start).atZone(zone)
    if (allDay) {
        val last = Instant.ofEpochMilli(maxOf(start, end - 1)).atZone(zone).toLocalDate()
        return SystemEventDraft("", from.toLocalDate(), last, null, null)
    }
    val to = Instant.ofEpochMilli(end).atZone(zone)
    return SystemEventDraft(
        "", from.toLocalDate(), to.toLocalDate(), from.hour * 60 + from.minute, to.hour * 60 + to.minute,
    )
}

fun RepeatRule.toRRule(): String = "FREQ=$name"

private fun parts(rrule: String): Map<String, String> =
    rrule.removePrefix("RRULE:").split(';').filter { '=' in it }
        .associate { it.substringBefore('=').uppercase() to it.substringAfter('=').uppercase() }

/** RRULE의 FREQ. 앱이 다루지 않는 주기면 `null`. */
fun repeatOf(rrule: String?): RepeatRule? = rrule?.let { RepeatRule.of(parts(it)["FREQ"]) }

private fun DayOfWeek.code() = name.take(2)

/**
 * 시작일을 [oldStart]에서 [newStart]로 옮길 때의 RRULE. 옛 시작일을 그대로 가리키는 BY* 조건은
 * 빼고 횟수·종료일·간격은 남긴다. "둘째 화요일", "월·수·금"처럼 옮길 수 없는 규칙이면 `null`.
 */
fun movedRRule(rrule: String, oldStart: LocalDate, newStart: LocalDate): String? {
    if (oldStart == newStart) return rrule
    val all = parts(rrule)
    val movable = all.filterKeys { it.startsWith("BY") }.all { (key, value) ->
        when (key) {
            "BYDAY" -> value == oldStart.dayOfWeek.code()
            "BYMONTHDAY" -> value == oldStart.dayOfMonth.toString()
            "BYMONTH" -> value == oldStart.monthValue.toString()
            else -> false
        }
    }
    if (!movable) return null
    return all.filterKeys { !it.startsWith("BY") }.entries.joinToString(";") { "${it.key}=${it.value}" }
}

/** 고칠 칸만 담은 계획. 바꾸지 않은 내용은 원본(구글 서식·알림 여러 개 등)을 그대로 둔다. */
data class UpdatePlan(
    val title: Boolean,
    val location: Boolean,
    val description: Boolean,
    /** 시간이나 반복이 바뀌었을 때 새로 쓸 값. 그대로면 `null`. */
    val timing: SystemEventDraft?,
    val reminders: Boolean,
)

/** [current]를 [draft]로 바꾸는 계획. 반복 규칙을 옮길 수 없으면 `null`. */
fun planUpdate(current: SystemEventDraft, draft: SystemEventDraft): UpdatePlan? {
    fun times(d: SystemEventDraft) = listOf(d.startDate, d.endDate, d.startMinute, d.endMinute)
    var timing: SystemEventDraft? = null
    if (times(current) != times(draft) || current.rrule != draft.rrule) {
        var rrule = draft.rrule
        if (rrule != null && rrule == current.rrule) {
            rrule = movedRRule(rrule, current.startDate, draft.startDate) ?: return null
        }
        timing = draft.copy(rrule = rrule)
    }
    return UpdatePlan(
        title = current.title != draft.title,
        location = current.location.orEmpty() != draft.location.orEmpty(),
        description = current.description.orEmpty() != draft.description.orEmpty(),
        timing = timing,
        reminders = current.reminderMinutes != draft.reminderMinutes,
    )
}
