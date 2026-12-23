package com.sooma.sequence

import com.shiftmaster.app.calendar.DeviceCalendar
import com.shiftmaster.app.calendar.SystemEvent
import com.shiftmaster.app.calendar.copyEntry
import com.shiftmaster.app.calendar.defaultSelection
import com.shiftmaster.app.calendar.groupByDay
import com.shiftmaster.app.calendar.queryWindow
import com.shiftmaster.app.calendar.searchEvents
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.export.IcsEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun millis(text: String) = Instant.parse(text).toEpochMilli()

private fun event(title: String, start: String, end: String, allDay: Boolean = false, location: String? = null) =
    SystemEvent(1, 1, "내 캘린더", title, millis(start), millis(end), allDay, location, null, -1)

class CalendarMappingTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val newYork = ZoneId.of("America/New_York")
    private val day = LocalDate.of(2026, 12, 25)

    @Test
    fun allDayUsesUtcDatesAndExclusiveEnd() {
        val christmas = event("성탄", "2026-12-25T00:00:00Z", "2026-12-26T00:00:00Z", allDay = true)
        assertEquals(day..day, christmas.dates(seoul))
        assertEquals(day..day, christmas.dates(newYork))
        val trip = event("여행", "2026-12-25T00:00:00Z", "2026-12-28T00:00:00Z", allDay = true)
        assertEquals(day..day.plusDays(2), trip.dates(seoul))
    }

    @Test
    fun timedEventsUseDeviceZone() {
        // 서울 12/25 22:00 ~ 12/26 00:00 — 자정에 끝나면 다음 날 칸에는 넣지 않는다.
        val late = event("모임", "2026-12-25T13:00:00Z", "2026-12-25T15:00:00Z")
        assertEquals(day..day, late.dates(seoul))
        val overnight = event("당직", "2026-12-25T13:00:00Z", "2026-12-25T22:00:00Z")
        assertEquals(day..day.plusDays(1), overnight.dates(seoul))
        assertEquals(22 * 60 to null, overnight.minutesOn(day, seoul))
        assertEquals(null to 7 * 60, overnight.minutesOn(day.plusDays(1), seoul))
    }

    @Test
    fun groupingClipsToRangeAndPutsAllDayFirst() {
        val events = listOf(
            event("오전", "2026-12-25T00:00:00Z", "2026-12-25T01:00:00Z"),
            event("휴가", "2026-12-24T00:00:00Z", "2026-12-27T00:00:00Z", allDay = true),
        )
        val grouped = groupByDay(events, day, day, seoul)
        assertEquals(setOf(day.toEpochDay()), grouped.keys)
        assertEquals(listOf("휴가", "오전"), grouped.getValue(day.toEpochDay()).map { it.title })
        val (begin, end) = queryWindow(day, day, seoul)
        assertTrue(begin < millis("2026-12-25T00:00:00Z") && end > millis("2026-12-26T00:00:00Z"))
    }

    @Test
    fun defaultSelectionSkipsHiddenAndOwnCopyCalendar() {
        fun calendar(id: Long, account: String, type: String, visible: Boolean) =
            DeviceCalendar(id, account, type, "c$id", 0, false, 700, visible)
        val calendars = listOf(
            calendar(1, "a@gmail.com", "com.google", true),
            calendar(2, "a@gmail.com", "com.google", false),
            calendar(3, DeviceCalendar.SHIFT_CALENDAR_ACCOUNT, "LOCAL", true),
        )
        assertEquals(setOf(1L), defaultSelection(calendars))
    }

    @Test
    fun searchMatchesBothSourcesUpcomingFirst() {
        val personal = listOf(
            PersonalEvent(epochDay = day.minusDays(10).toEpochDay(), title = "Dentist"),
            PersonalEvent(epochDay = day.plusDays(5).toEpochDay(), title = "치과", memo = "dentist 예약"),
        )
        val external = listOf(event("검진", "2026-12-25T01:00:00Z", "2026-12-25T02:00:00Z", location = "DENTIST 건물"))
        val hits = searchEvents(" dentist ", personal, external, day, seoul)
        assertEquals(listOf("검진", "치과", "Dentist"), hits.map { it.title })
        assertTrue(hits.first().external)
        assertTrue(searchEvents("  ", personal, external, day, seoul).isEmpty())
    }

    @Test
    fun shiftsBecomeTimedOrAllDayEntries() {
        val night = copyEntry(IcsEvent("a", "야간", day, 22 * 60, 6 * 60), seoul)
        assertEquals(millis("2026-12-25T13:00:00Z"), night.startMillis)
        assertEquals(millis("2026-12-25T21:00:00Z"), night.endMillis)
        val off = copyEntry(IcsEvent("b", "휴무", day), seoul)
        assertTrue(off.allDay)
        assertEquals("UTC", off.timeZone)
        assertEquals(millis("2026-12-25T00:00:00Z"), off.startMillis)
    }
}
