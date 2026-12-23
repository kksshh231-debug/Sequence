package com.sooma.sequence

import com.shiftmaster.app.alarm.AlarmPolicy
import com.shiftmaster.app.export.IcsEvent
import com.shiftmaster.app.export.IcsExporter
import com.shiftmaster.app.holiday.JsonHolidayProvider
import com.shiftmaster.app.shift.ShiftCategory
import com.shiftmaster.app.shift.ShiftPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun asset(path: String) = File("src/main/assets/$path").readText()

class PresetTest {
    private val presets = ShiftPreset.parse(asset("presets/korean_shift_presets.json")).associateBy { it.id }
    private val ref = LocalDate.of(2026, 1, 1)

    private fun codes(id: String, team: String, days: Long) =
        presets.getValue(id).generate(team, ref, ref, ref.plusDays(days - 1)).joinToString("") { it.second }

    @Test
    fun allEightPresetsLoadWithTimesAndColors() {
        assertEquals(8, presets.size)
        presets.values.forEach { preset ->
            preset.sequence.forEach { code ->
                assertTrue(preset.id, code in preset.colorHex && code in preset.labels)
                if (!ShiftCategory.fromCode(code).isRest) assertTrue(preset.id, code in preset.defaultTimes)
            }
        }
    }

    @Test
    fun cyclesRepeat() {
        assertEquals("DDDDDOONNNNNOOD", codes("kia_hyundai_2", "A", 15))
        assertEquals("NNNNNOODDDDDOO", codes("kia_hyundai_2", "B", 14))
        assertEquals("DDNNBOOODD", codes("four_team_two_shift_8d", "A", 10))
        assertEquals("DDDOOONNNOOOD", codes("four_team_two_shift_3on3off", "A", 13))
        assertEquals("DNBD", codes("three_team_two_shift_3d", "A", 4))
        assertEquals("DDNNBOD", codes("three_team_two_shift_6d", "A", 7))
        assertEquals("DDEENNOOD", codes("four_team_three_shift_8d", "A", 9))
        assertEquals("SBBS", codes("three_team_one_shift_fire", "A", 4))
    }

    /** 교대조가 있는 패턴은 매일 각 근무에 정확히 한 조가 들어가야 한다. */
    @Test
    fun everyShiftIsCoveredByExactlyOneTeam() {
        val expected = mapOf(
            "four_team_two_shift_8d" to listOf("D", "N"),
            "four_team_two_shift_3on3off" to listOf("D", "N"),
            "three_team_two_shift_3d" to listOf("D", "N"),
            "three_team_two_shift_6d" to listOf("D", "N"),
            "four_team_three_shift_8d" to listOf("D", "E", "N"),
            "three_team_one_shift_fire" to listOf("S"),
            "nurse_den" to listOf("D", "E", "N"),
        )
        expected.forEach { (id, shifts) ->
            val preset = presets.getValue(id)
            repeat(preset.cycleDays) { day ->
                val onDay = preset.teamOffsets.keys.map { preset.codeOn(ref.plusDays(day.toLong()), it, ref) }
                shifts.forEach { code -> assertEquals("$id day $day $code", 1, onDay.count { it == code }) }
            }
        }
    }

    @Test
    fun datesBeforeReferenceWrapAround() {
        val preset = presets.getValue("four_team_two_shift_8d")
        assertEquals("O", preset.codeOn(ref.minusDays(1), "A", ref))
        assertEquals("D", preset.codeOn(ref.minusDays(8), "A", ref))
    }

    @Test
    fun oneYearHasEveryDayOnce() {
        val year = presets.getValue("nurse_den").generate("C", ref, ref, ref.plusYears(1).minusDays(1))
        assertEquals(365, year.map { it.first }.distinct().size)
    }
}

class HolidayTest {
    private val holidays = JsonHolidayProvider(asset(JsonHolidayProvider.ASSET))

    @Test
    fun lunarAndSubstituteHolidays() {
        assertEquals("설날", holidays.holidayName(LocalDate.of(2026, 2, 17)))
        assertEquals("추석", holidays.holidayName(LocalDate.of(2027, 9, 15)))
        assertTrue(holidays.isHoliday(LocalDate.of(2026, 3, 2)))
        assertTrue(holidays.isHoliday(LocalDate.of(2027, 2, 9)))
        assertTrue(holidays.isHoliday(LocalDate.of(2026, 7, 17)))
        assertNull(holidays.holidayName(LocalDate.of(2027, 6, 7)))
    }
}

class AlarmPolicyTest {
    @Test
    fun restAndHolidayAreOffByDefault() {
        val policy = AlarmPolicy()
        assertTrue(policy.allows(ShiftCategory.NIGHT, isHoliday = false))
        assertTrue(policy.allows(ShiftCategory.SPECIAL, isHoliday = true))
        assertFalse(policy.allows(ShiftCategory.DAY, isHoliday = true))
        assertFalse(policy.allows(ShiftCategory.ANNUAL_LEAVE, isHoliday = false))
        assertFalse(policy.allows(ShiftCategory.OFF, isHoliday = false))
        assertTrue(AlarmPolicy(alarmOnHolidays = true).allows(ShiftCategory.DAY, isHoliday = true))
        assertTrue(AlarmPolicy(alarmOnRestDays = true).allows(ShiftCategory.OFF, isHoliday = false))
    }
}

class IcsTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val now = Instant.parse("2026-12-23T00:00:00Z")

    @Test
    fun overnightShiftIsWrittenInUtc() {
        val ics = IcsExporter.build(
            listOf(IcsEvent("a@s", "야간", LocalDate.of(2026, 12, 31), 15 * 60 + 30, 10)),
            seoul,
            now,
        )
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n"))
        assertTrue(ics.endsWith("END:VEVENT\r\nEND:VCALENDAR\r\n"))
        assertTrue(ics.contains("DTSTAMP:20261223T000000Z\r\n"))
        assertTrue(ics.contains("DTSTART:20261231T063000Z\r\n"))
        assertTrue(ics.contains("DTEND:20261231T151000Z\r\n"))
    }

    @Test
    fun restDayIsAllDayAndTextIsEscapedAndFolded() {
        val long = "가".repeat(60)
        val ics = IcsExporter.build(
            listOf(IcsEvent("b@s", "연차,휴가;\n$long", LocalDate.of(2027, 1, 1))),
            seoul,
            now,
        )
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270101\r\nDTEND;VALUE=DATE:20270102\r\n"))
        assertTrue(ics.split("\r\n").all { it.toByteArray(Charsets.UTF_8).size <= 75 })
        assertTrue(ics.replace("\r\n ", "").contains("SUMMARY:연차\\,휴가\\;\\n$long\r\n"))
    }
}
