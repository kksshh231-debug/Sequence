package com.sooma.sequence

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.shiftmaster.app.calendar.CellBar
import com.shiftmaster.app.calendar.CellBorderStyle
import com.shiftmaster.app.calendar.CellFill
import com.shiftmaster.app.calendar.EventTextScale
import com.shiftmaster.app.calendar.LunarMode
import com.shiftmaster.app.calendar.MonthCellStyle
import com.shiftmaster.app.calendar.ShiftLabelMode
import com.shiftmaster.app.calendar.enumOrDefault
import com.shiftmaster.app.calendar.laneHeightSp
import com.shiftmaster.app.calendar.monthHeaderMinSp
import com.shiftmaster.app.calendar.resolveLunarMode
import com.shiftmaster.app.calendar.resolveMonthCellStyle
import com.shiftmaster.app.calendar.shiftRendering
import com.shiftmaster.app.calendar.shortShiftLabel
import com.shiftmaster.app.data.AppSettings
import com.shiftmaster.app.ui.CalendarViewMode
import com.shiftmaster.app.util.TimeUtils
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class CalendarOptionsTest {
    @Test fun editor_date_and_time_labels() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.KOREA)
            assertEquals("12월 25일 (금)", TimeUtils.formatDayWithWeekday(LocalDate.of(2026, 12, 25)))
            assertEquals("오전 12:00", TimeUtils.formatAmPmTime(0))
            assertEquals("오후 3:00", TimeUtils.formatAmPmTime(15 * 60))
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test fun month_style_defaults_and_legacy_blocks() {
        assertEquals(MonthCellStyle.CALM_PILL, resolveMonthCellStyle(null, false))
        assertEquals(MonthCellStyle.COLOR_BLOCK, resolveMonthCellStyle(null, true))
        // 새 키가 있으면 예전 값은 무시
        assertEquals(MonthCellStyle.TOP_BAR, resolveMonthCellStyle("TOP_BAR", true))
        assertEquals(MonthCellStyle.CALM_PILL, resolveMonthCellStyle("???", false))
    }

    @Test fun lunar_mode_maps_legacy_flags() {
        assertEquals(LunarMode.ALL, resolveLunarMode(null, true, false))
        assertEquals(LunarMode.SPARSE, resolveLunarMode(null, true, true))
        assertEquals(LunarMode.OFF, resolveLunarMode(null, false, true))
        assertEquals(LunarMode.SPARSE, resolveLunarMode("SPARSE", false, false))
    }

    @Test fun enum_defaults_and_scales() {
        assertEquals(ShiftLabelMode.FULL, enumOrDefault(null, ShiftLabelMode.FULL))
        assertEquals(CellBorderStyle.STRONG, enumOrDefault("STRONG", CellBorderStyle.SUBTLE))
        assertEquals(CellBorderStyle.SUBTLE, enumOrDefault("bogus", CellBorderStyle.SUBTLE))
        assertEquals(0.9f, EventTextScale.SMALL.scale, 0f)
        assertEquals(1.0f, EventTextScale.NORMAL.scale, 0f)
        assertEquals(1.12f, EventTextScale.LARGE.scale, 0f)
    }

    @Test fun rendering_combinations_do_not_overlap() {
        // 숨김은 어떤 스타일에서도 아무것도 그리지 않는다
        MonthCellStyle.values().forEach {
            val r = shiftRendering(it, ShiftLabelMode.HIDDEN)
            assertEquals(CellFill.NONE, r.fill)
            assertEquals(CellBar.NONE, r.bar)
            assertFalse(r.dot || r.text)
        }
        // 도트 스타일은 글자가 없다
        assertFalse(shiftRendering(MonthCellStyle.DOT_MINIMAL, ShiftLabelMode.FULL).text)
        assertTrue(shiftRendering(MonthCellStyle.DOT_MINIMAL, ShiftLabelMode.FULL).dot)
        // 색 점만: 알약·틴트는 점, 띠·블록은 띠·칠이 색을 맡고 점은 없다
        assertTrue(shiftRendering(MonthCellStyle.CALM_PILL, ShiftLabelMode.DOT_ONLY).dot)
        assertFalse(shiftRendering(MonthCellStyle.TOP_BAR, ShiftLabelMode.DOT_ONLY).dot)
        assertEquals(CellBar.TOP, shiftRendering(MonthCellStyle.TOP_BAR, ShiftLabelMode.DOT_ONLY).bar)
        assertEquals(CellBar.SIDE, shiftRendering(MonthCellStyle.SIDE_BAR, ShiftLabelMode.FULL).bar)
        assertEquals(CellFill.FULL, shiftRendering(MonthCellStyle.COLOR_BLOCK, ShiftLabelMode.DOT_ONLY).fill)
        // 글자 + 점이 한 칸에 같이 나오는 조합은 없다
        for (s in MonthCellStyle.values()) for (m in ShiftLabelMode.values()) {
            val r = shiftRendering(s, m)
            assertFalse("$s/$m", r.text && r.dot)
        }
        assertTrue(shiftRendering(MonthCellStyle.CALM_PILL, ShiftLabelMode.SHORT).pillBackground)
        assertFalse(shiftRendering(MonthCellStyle.SOFT_TINT, ShiftLabelMode.FULL).pillBackground)
    }

    @Test fun short_label() {
        assertEquals("주간", shortShiftLabel("주간근무"))
        assertEquals("야", shortShiftLabel("야"))
        assertEquals("D", shortShiftLabel("day"))
        assertEquals("?", shortShiftLabel("  "))
    }

    @Test fun header_gets_shorter_without_text_row_and_lanes_scale() {
        assertEquals(52, monthHeaderMinSp(lunarShown = true, pillRow = true))
        assertEquals(38, monthHeaderMinSp(lunarShown = false, pillRow = true))
        assertTrue(monthHeaderMinSp(true, false) < monthHeaderMinSp(true, true))
        assertTrue(monthHeaderMinSp(false, false) < monthHeaderMinSp(false, true))
        assertEquals(14, laneHeightSp(EventTextScale.SMALL))
        assertEquals(15, laneHeightSp(EventTextScale.NORMAL))
        assertEquals(17, laneHeightSp(EventTextScale.LARGE))
        // 한 행에 들어가는 줄 수: 글자 행이 없으면 같은 높이에서 더 많다
        val row = 100
        val withText = (row - monthHeaderMinSp(true, true)) / laneHeightSp(EventTextScale.NORMAL)
        val without = (row - monthHeaderMinSp(true, false)) / laneHeightSp(EventTextScale.NORMAL)
        assertTrue(without > withText)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CalendarSettingsMigrationTest {
    private fun context(): Context = ApplicationProvider.getApplicationContext()
    private fun raw() = context().getSharedPreferences("sequence_settings", Context.MODE_PRIVATE).also { it.edit().clear().commit() }

    @Test fun fresh_install_uses_defaults() {
        raw()
        val s = AppSettings(context())
        assertEquals(MonthCellStyle.CALM_PILL, s.monthCellStyle)
        assertEquals(ShiftLabelMode.FULL, s.shiftLabelMode)
        assertEquals(LunarMode.ALL, s.lunarMode)
        assertEquals(CellBorderStyle.SUBTLE, s.cellBorderStyle)
        assertEquals(EventTextScale.NORMAL, s.eventTextScale)
        assertTrue(s.weekendHighlight)
    }

    @Test fun legacy_keys_migrate_without_new_keys() {
        raw().edit().putBoolean("month_blocks", true).putBoolean("lunar", true).putBoolean("lunar_sparse", true).commit()
        val s = AppSettings(context())
        assertEquals(MonthCellStyle.COLOR_BLOCK, s.monthCellStyle)
        assertEquals(LunarMode.SPARSE, s.lunarMode)
        raw().edit().putBoolean("lunar", false).commit()
        assertEquals(LunarMode.OFF, AppSettings(context()).lunarMode)
    }

    @Test fun new_values_round_trip_and_keep_legacy_keys_in_sync() {
        val prefs = raw()
        val s = AppSettings(context())
        s.monthCellStyle = MonthCellStyle.SIDE_BAR
        s.shiftLabelMode = ShiftLabelMode.SHORT
        s.lunarMode = LunarMode.SPARSE
        s.cellBorderStyle = CellBorderStyle.STRONG
        s.eventTextScale = EventTextScale.LARGE
        s.weekendHighlight = false
        val again = AppSettings(context())
        assertEquals(MonthCellStyle.SIDE_BAR, again.monthCellStyle)
        assertEquals(ShiftLabelMode.SHORT, again.shiftLabelMode)
        assertEquals(LunarMode.SPARSE, again.lunarMode)
        assertEquals(CellBorderStyle.STRONG, again.cellBorderStyle)
        assertEquals(EventTextScale.LARGE, again.eventTextScale)
        assertFalse(again.weekendHighlight)
        assertTrue(prefs.getBoolean("lunar_sparse", false))
        assertFalse(prefs.getBoolean("month_blocks", true))
    }

    @Test fun view_mode_defaults_to_month_and_round_trips() {
        raw()
        assertEquals(CalendarViewMode.MONTH, AppSettings(context()).viewMode)
        CalendarViewMode.entries.forEach { mode ->
            AppSettings(context()).viewMode = mode
            assertEquals(mode, AppSettings(context()).viewMode)
        }
    }

    @Test fun unknown_view_mode_falls_back_to_month() {
        raw().edit().putString("view_mode", "DAY").commit()
        assertEquals(CalendarViewMode.MONTH, AppSettings(context()).viewMode)
    }
}
