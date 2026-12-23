package com.shiftmaster.app.calendar

import com.shiftmaster.app.data.PersonalEvent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** 개인 일정 반복 규칙. DB에는 이름을 문자열로 저장한다. */
enum class RepeatRule { DAILY, WEEKLY, MONTHLY, YEARLY;
    companion object {
        fun of(value: String?): RepeatRule? = entries.firstOrNull { it.name == value }
    }
}

/** 화면에 그릴 한 번의 일정. [start]와 [end]는 둘 다 포함한다. */
data class EventOccurrence(val event: PersonalEvent, val start: LocalDate, val end: LocalDate)

private fun PersonalEvent.spanDays(): Long = ((endEpochDay ?: epochDay) - epochDay).coerceAtLeast(0)

/** n번째 반복의 시작일. 31일·2월 29일처럼 그 달에 없는 날이면 `null`(건너뜀). */
private fun startOfRepeat(first: LocalDate, rule: RepeatRule, n: Long): LocalDate? = when (rule) {
    RepeatRule.DAILY -> first.plusDays(n)
    RepeatRule.WEEKLY -> first.plusWeeks(n)
    RepeatRule.MONTHLY -> first.plusMonths(n).takeIf { it.dayOfMonth == first.dayOfMonth }
    RepeatRule.YEARLY -> first.plusYears(n).takeIf { it.dayOfMonth == first.dayOfMonth }
}

/** [from]~[to]에 걸치는 반복 회차를 모두 펼친다. */
fun occurrences(event: PersonalEvent, from: LocalDate, to: LocalDate): List<EventOccurrence> {
    val first = LocalDate.ofEpochDay(event.epochDay)
    val span = event.spanDays()
    val rule = RepeatRule.of(event.repeatRule)
    if (rule == null) {
        val end = first.plusDays(span)
        return if (first > to || end < from) emptyList() else listOf(EventOccurrence(event, first, end))
    }
    val earliest = from.minusDays(span)
    val unit = when (rule) {
        RepeatRule.DAILY -> ChronoUnit.DAYS
        RepeatRule.WEEKLY -> ChronoUnit.WEEKS
        RepeatRule.MONTHLY -> ChronoUnit.MONTHS
        RepeatRule.YEARLY -> ChronoUnit.YEARS
    }
    var n = (unit.between(first, earliest) - 1).coerceAtLeast(0)
    val result = mutableListOf<EventOccurrence>()
    while (true) {
        val start = startOfRepeat(first, rule, n)
        if (start != null) {
            if (start > to) break
            if (start >= earliest) result += EventOccurrence(event, start, start.plusDays(span))
        } else if (first.plusMonths(if (rule == RepeatRule.YEARLY) n * 12 else n) > to) {
            break
        }
        n++
    }
    return result
}

fun expandEvents(events: List<PersonalEvent>, from: LocalDate, to: LocalDate): List<EventOccurrence> =
    events.flatMap { occurrences(it, from, to) }

/** [today] 이후에 끝나는 첫 회차의 시작일. 지난 일정이면 처음 날짜. */
fun nextStart(event: PersonalEvent, today: LocalDate): LocalDate =
    occurrences(event, today, today.plusYears(9)).firstOrNull()?.start ?: LocalDate.ofEpochDay(event.epochDay)

/** 종일 일정 알림의 기준 시각(오전 9시). */
const val ALL_DAY_REMINDER_MINUTE = 9 * 60

/** [now] 뒤에 울릴 첫 알림 시각. 알림이 없거나 남은 회차가 없으면 `null`. */
fun nextReminder(event: PersonalEvent, now: LocalDateTime): LocalDateTime? {
    val before = event.reminderMinutes ?: return null
    val from = now.toLocalDate()
    return occurrences(event, from, from.plusYears(9))
        .asSequence()
        .map {
            it.start.atStartOfDay()
                .plusMinutes((event.startMinuteOfDay ?: ALL_DAY_REMINDER_MINUTE).toLong())
                .minusMinutes(before.toLong())
        }
        .firstOrNull { it.isAfter(now) }
}
