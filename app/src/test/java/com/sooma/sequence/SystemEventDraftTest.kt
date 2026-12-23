package com.sooma.sequence

import com.shiftmaster.app.calendar.RepeatRule
import com.shiftmaster.app.calendar.SystemEventDraft
import com.shiftmaster.app.calendar.draftTimes
import com.shiftmaster.app.calendar.durationMillis
import com.shiftmaster.app.calendar.movedRRule
import com.shiftmaster.app.calendar.planUpdate
import com.shiftmaster.app.calendar.repeatOf
import com.shiftmaster.app.calendar.timing
import com.shiftmaster.app.calendar.toRRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private fun millis(text: String) = Instant.parse(text).toEpochMilli()

class SystemEventDraftTest {
    private val friday = LocalDate.of(2027, 1, 1)
    private val allDay = SystemEventDraft("여행", friday, friday.plusDays(2), null, null)
    private val timed = SystemEventDraft("회의", friday, friday, 9 * 60, 10 * 60)

    @Test
    fun allDayUsesUtcMidnightAndExclusiveEnd() {
        val timing = allDay.timing()
        assertEquals("UTC", timing.timeZone)
        assertEquals(millis("2027-01-01T00:00:00Z"), timing.start)
        assertEquals(millis("2027-01-04T00:00:00Z"), timing.end)
        assertNull(timing.duration)
        val back = draftTimes(timing.start, timing.end!!, true)
        assertEquals(friday to friday.plusDays(2), back.startDate to back.endDate)
    }

    @Test
    fun timedUsesSeoulAndRecurringUsesDuration() {
        val timing = timed.timing()
        assertEquals("Asia/Seoul", timing.timeZone)
        assertEquals(millis("2027-01-01T00:00:00Z"), timing.start)
        assertEquals(millis("2027-01-01T01:00:00Z"), timing.end)
        val weekly = timed.copy(rrule = RepeatRule.WEEKLY.toRRule()).timing()
        assertNull(weekly.end)
        assertEquals("P3600S", weekly.duration)
        assertEquals("P3D", allDay.copy(rrule = "FREQ=YEARLY").timing().duration)
        assertEquals(3_600_000L, durationMillis(weekly.duration))
        assertEquals(5_400_000L, durationMillis("PT1H30M"))
        assertEquals(86_400_000L, durationMillis("P1D"))
    }

    @Test
    fun rruleRoundTrip() {
        RepeatRule.entries.forEach { assertEquals(it, repeatOf(it.toRRule())) }
        assertEquals(RepeatRule.WEEKLY, repeatOf("FREQ=WEEKLY;WKST=SU;BYDAY=FR"))
        assertNull(repeatOf("FREQ=HOURLY"))
        assertNull(repeatOf(null))
    }

    @Test
    fun movingKeepsLimitsAndRefusesComplexRules() {
        val monday = friday.plusDays(3)
        assertEquals("FREQ=WEEKLY;COUNT=5", movedRRule("FREQ=WEEKLY;COUNT=5;BYDAY=FR", friday, monday))
        assertNull(movedRRule("FREQ=WEEKLY;BYDAY=MO,WE,FR", friday, monday))
        assertNull(movedRRule("FREQ=MONTHLY;BYDAY=2TU", friday, monday))
        assertEquals("FREQ=MONTHLY;BYDAY=2TU", movedRRule("FREQ=MONTHLY;BYDAY=2TU", friday, friday))
    }

    @Test
    fun planWritesOnlyWhatChanged() {
        val current = timed.copy(rrule = "FREQ=WEEKLY;BYDAY=MO,FR", description = "<b>메모</b>")
        val renamed = planUpdate(current, current.copy(title = "새 제목"))!!
        assertTrue(renamed.title && !renamed.description && !renamed.reminders && !renamed.location)
        assertNull(renamed.timing)
        // 시각만 바꾸면 요일 조건은 그대로다.
        assertEquals(current.rrule, planUpdate(current, current.copy(startMinute = 480))!!.timing!!.rrule)
        val moved = friday.plusDays(1)
        assertNull(planUpdate(current, current.copy(startDate = moved, endDate = moved)))
    }
}
