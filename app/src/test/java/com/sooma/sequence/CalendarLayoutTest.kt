package com.sooma.sequence

import com.shiftmaster.app.calendar.CalendarItem
import com.shiftmaster.app.calendar.ItemKind
import com.shiftmaster.app.calendar.expandEvents
import com.shiftmaster.app.calendar.fitWeek
import com.shiftmaster.app.calendar.holidayItems
import com.shiftmaster.app.calendar.layoutWeek
import com.shiftmaster.app.calendar.nextReminder
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

private fun date(text: String) = LocalDate.parse(text)

private fun item(title: String, start: String, end: String = start) =
    CalendarItem(title, 0, date(start), date(end), ItemKind.PERSONAL)

private fun event(start: String, rule: String? = null, end: String? = null, reminder: Int? = null, minute: Int? = null) =
    PersonalEvent(
        epochDay = date(start).toEpochDay(), title = "t", endEpochDay = end?.let { date(it).toEpochDay() },
        repeatRule = rule, reminderMinutes = reminder, startMinuteOfDay = minute,
    )

class CalendarLayoutTest {
    @Test
    fun weekCanStartOnSundayOrMonday() {
        val sunday = date("2027-02-07")
        assertEquals(sunday, TimeUtils.startOfWeek(sunday, DayOfWeek.SUNDAY))
        assertEquals(date("2027-02-01"), TimeUtils.startOfWeek(sunday, DayOfWeek.MONDAY))
        val grid = TimeUtils.monthGrid(date("2027-01-01"), DayOfWeek.SUNDAY)
        assertEquals(date("2026-12-27"), grid.first())
        assertEquals(date("2027-02-06"), grid.last())
        assertEquals(0, grid.size % 7)
    }

    @Test
    fun multiDayBarSplitsAtWeekBoundary() {
        val trip = item("가족여행", "2027-01-08", "2027-01-12") // 금~화
        val first = layoutWeek(listOf(trip), date("2027-01-03"), 3).segments.single()
        assertEquals(5 to 6, first.startColumn to first.endColumn)
        assertTrue(!first.continuesBefore && first.continuesAfter)
        val second = layoutWeek(listOf(trip), date("2027-01-10"), 3).segments.single()
        assertEquals(0 to 2, second.startColumn to second.endColumn)
        assertTrue(second.continuesBefore && !second.continuesAfter)
    }

    @Test
    fun lanesDoNotOverlapAndOverflowIsCounted() {
        val items = listOf(
            item("긴", "2027-01-03", "2027-01-06"),
            item("a", "2027-01-04"),
            item("b", "2027-01-04"),
            item("c", "2027-01-07"),
        )
        val layout = layoutWeek(items, date("2027-01-03"), 2)
        val lanes = layout.segments.associate { it.item.title to it.lane }
        assertEquals(mapOf("긴" to 0, "a" to 1, "c" to 0), lanes)
        assertEquals(listOf(0, 1, 0, 0, 0, 0, 0), layout.hidden)
        assertEquals(3, layout.lines)
    }

    @Test
    fun fitKeepsWithinAvailableLines() {
        val items = (1..4).map { item("e$it", "2027-01-04") }
        val week = date("2027-01-03")
        assertEquals(4, fitWeek(items, week, 5).lines) // 3줄 + "+1"
        val two = fitWeek(items, week, 2)
        assertEquals(2, two.lines)
        assertEquals(3, two.hidden[1])
        assertEquals(4, fitWeek(items, week, 1).hidden[1])
        assertEquals(0, fitWeek(items, week, 0).lines)
        assertEquals(3, fitWeek(items.take(3), week, 3).lines) // 딱 맞으면 "+N" 없이
    }

    @Test
    fun consecutiveHolidaysMerge() {
        val names = mapOf(date("2027-02-06") to "설날", date("2027-02-07") to "설날", date("2027-02-09") to "설날")
        val items = holidayItems((0L..5L).map { date("2027-02-05").plusDays(it) }, 0) { names[it] }
        assertEquals(listOf(date("2027-02-07"), date("2027-02-09")), items.map { it.end })
    }

    @Test
    fun repeatsExpandWithinRange() {
        val weekly = event("2027-01-01", "WEEKLY", end = "2027-01-02")
        val got = expandEvents(listOf(weekly), date("2027-01-09"), date("2027-01-16")).map { it.start }
        assertEquals(listOf(date("2027-01-08"), date("2027-01-15")), got)
        val monthly = event("2027-01-31", "MONTHLY")
        val months = expandEvents(listOf(monthly), date("2027-02-01"), date("2027-05-31")).map { it.start }
        assertEquals(listOf(date("2027-03-31"), date("2027-05-31")), months)
        val leap = event("2028-02-29", "YEARLY")
        assertEquals(listOf(date("2032-02-29")), expandEvents(listOf(leap), date("2029-01-01"), date("2032-12-31")).map { it.start })
        assertTrue(expandEvents(listOf(event("2027-01-01")), date("2027-01-02"), date("2027-01-31")).isEmpty())
    }

    @Test
    fun nextReminderSkipsPastOccurrences() {
        val daily = event("2027-01-01", "DAILY", reminder = 30, minute = 9 * 60)
        assertEquals(
            LocalDateTime.parse("2027-01-06T08:30"),
            nextReminder(daily, LocalDateTime.parse("2027-01-05T08:30")),
        )
        val allDay = event("2027-01-10", reminder = 1440)
        assertEquals(LocalDateTime.parse("2027-01-09T09:00"), nextReminder(allDay, LocalDateTime.parse("2027-01-01T00:00")))
        assertNull(nextReminder(allDay, LocalDateTime.parse("2027-01-09T10:00")))
        assertNull(nextReminder(event("2027-01-10"), LocalDateTime.parse("2027-01-01T00:00")))
    }
}
