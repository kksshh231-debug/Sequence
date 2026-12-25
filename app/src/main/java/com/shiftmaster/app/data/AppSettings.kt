package com.shiftmaster.app.data

import android.content.Context
import com.shiftmaster.app.alarm.AlarmPolicy
import com.shiftmaster.app.calendar.AppThemeMode
import com.shiftmaster.app.calendar.CellBorderStyle
import com.shiftmaster.app.calendar.EventTextScale
import com.shiftmaster.app.calendar.LunarMode
import com.shiftmaster.app.calendar.MonthCellStyle
import com.shiftmaster.app.calendar.ShiftLabelMode
import com.shiftmaster.app.calendar.enumOrDefault
import com.shiftmaster.app.calendar.resolveLunarMode
import com.shiftmaster.app.calendar.resolveMonthCellStyle
import com.shiftmaster.app.ui.CalendarViewMode
import java.time.LocalDate

/** 마지막으로 적용한 프리셋. 색칠을 되돌릴 때 원래 근무를 복원하는 데 쓴다. */
data class AppliedPreset(val presetId: String, val team: String, val referenceDate: LocalDate, val years: Int = 1)

/** 작은 설정값 저장소. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("sequence_settings", Context.MODE_PRIVATE)

    var alarmPolicy: AlarmPolicy
        get() = AlarmPolicy(
            alarmOnRestDays = prefs.getBoolean("alarm_rest", false),
            alarmOnHolidays = prefs.getBoolean("alarm_holiday", false),
        )
        set(value) {
            prefs.edit()
                .putBoolean("alarm_rest", value.alarmOnRestDays)
                .putBoolean("alarm_holiday", value.alarmOnHolidays)
                .apply()
        }

    var appliedPreset: AppliedPreset?
        get() {
            val id = prefs.getString("preset_id", null) ?: return null
            val team = prefs.getString("preset_team", null) ?: return null
            val reference = LocalDate.ofEpochDay(prefs.getLong("preset_ref", 0L))
            return AppliedPreset(id, team, reference, prefs.getInt("preset_years", 1))
        }
        set(value) {
            val editor = prefs.edit()
            if (value == null) {
                editor.remove("preset_id").remove("preset_team").remove("preset_ref").remove("preset_years")
            } else {
                editor.putString("preset_id", value.presetId)
                    .putString("preset_team", value.team)
                    .putLong("preset_ref", value.referenceDate.toEpochDay())
                    .putInt("preset_years", value.years)
            }
            editor.apply()
        }

    /** 원격 프리셋을 마지막으로 받은 시각(epoch ms). 받은 적이 없으면 `null`. */
    var presetSyncedAt: Long?
        get() = prefs.getLong("preset_synced_at", 0L).takeIf { it > 0L }
        set(value) {
            val editor = prefs.edit()
            if (value == null) editor.remove("preset_synced_at") else editor.putLong("preset_synced_at", value)
            editor.apply()
        }

    /** 마지막으로 본 달력 보기(년·월·주). 값이 없거나 알 수 없으면 월. */
    var viewMode: CalendarViewMode
        get() = enumOrDefault(prefs.getString("view_mode", null), CalendarViewMode.MONTH)
        set(value) {
            prefs.edit().putString("view_mode", value.name).apply()
        }

    /** 월간 칸을 근무 색으로 꽉 채우는 예전 방식. */
    var monthColorBlocks: Boolean
        get() = prefs.getBoolean("month_blocks", false)
        set(value) {
            prefs.edit().putBoolean("month_blocks", value).apply()
        }

    /** 월간 셀 스타일. 새 키가 없고 예전 `month_blocks`만 켜져 있으면 색 블록으로 읽는다. */
    var themeMode: AppThemeMode
        get() = enumOrDefault(prefs.getString("theme_mode", null), AppThemeMode.SYSTEM)
        set(value) {
            prefs.edit().putString("theme_mode", value.name).apply()
        }

    var monthCellStyle: MonthCellStyle
        get() = resolveMonthCellStyle(prefs.getString("month_cell_style", null), monthColorBlocks)
        set(value) {
            prefs.edit().putString("month_cell_style", value.name).putBoolean("month_blocks", value == MonthCellStyle.COLOR_BLOCK).apply()
        }

    var shiftLabelMode: ShiftLabelMode
        get() = enumOrDefault(prefs.getString("shift_label_mode", null), ShiftLabelMode.FULL)
        set(value) {
            prefs.edit().putString("shift_label_mode", value.name).apply()
        }

    /** 음력 표시. 새 키가 없으면 예전 `lunar`·`lunar_sparse`에서 옮긴다. */
    var lunarMode: LunarMode
        get() = resolveLunarMode(prefs.getString("lunar_mode", null), showLunar, lunarSparse)
        set(value) {
            prefs.edit()
                .putString("lunar_mode", value.name)
                .putBoolean("lunar", value != LunarMode.OFF)
                .putBoolean("lunar_sparse", value == LunarMode.SPARSE)
                .apply()
        }

    var cellBorderStyle: CellBorderStyle
        get() = enumOrDefault(prefs.getString("cell_border", null), CellBorderStyle.SUBTLE)
        set(value) {
            prefs.edit().putString("cell_border", value.name).apply()
        }

    var eventTextScale: EventTextScale
        get() = enumOrDefault(prefs.getString("event_text_scale", null), EventTextScale.NORMAL)
        set(value) {
            prefs.edit().putString("event_text_scale", value.name).apply()
        }

    /** 토요일 파랑·일요일 빨강. */
    var weekendHighlight: Boolean
        get() = prefs.getBoolean("weekend_highlight", true)
        set(value) {
            prefs.edit().putBoolean("weekend_highlight", value).apply()
        }

    var weekStartsMonday: Boolean
        get() = prefs.getBoolean("week_monday", false)
        set(value) {
            prefs.edit().putBoolean("week_monday", value).apply()
        }

    var showLunar: Boolean
        get() = prefs.getBoolean("lunar", true)
        set(value) {
            prefs.edit().putBoolean("lunar", value).apply()
        }

    /** 음력을 초하루와 보름에만 적는다. */
    var lunarSparse: Boolean
        get() = prefs.getBoolean("lunar_sparse", false)
        set(value) {
            prefs.edit().putBoolean("lunar_sparse", value).apply()
        }

    var reminderEventIds: Set<Long>
        get() = prefs.getStringSet("reminder_ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        set(value) {
            prefs.edit().putStringSet("reminder_ids", value.map { it.toString() }.toSet()).apply()
        }

    /** 새 일정을 마지막으로 저장한 캘린더. `null`이면 개인 일정. */
    var lastCalendarId: Long?
        get() = prefs.getLong("last_calendar", -1L).takeIf { it >= 0 }
        set(value) {
            prefs.edit().putLong("last_calendar", value ?: -1L).apply()
        }

    var showPersonalEvents: Boolean
        get() = prefs.getBoolean("show_personal", true)
        set(value) {
            prefs.edit().putBoolean("show_personal", value).apply()
        }

    var systemCalendarEnabled: Boolean
        get() = prefs.getBoolean("syscal_enabled", false)
        set(value) {
            prefs.edit().putBoolean("syscal_enabled", value).apply()
        }

    /** 표시할 캘린더 id. 한 번도 고른 적이 없으면 `null`. */
    var systemCalendarIds: Set<Long>?
        get() = prefs.getStringSet("syscal_ids", null)?.mapNotNull { it.toLongOrNull() }?.toSet()
        set(value) {
            prefs.edit().putStringSet("syscal_ids", value?.map { it.toString() }?.toSet()).apply()
        }

    /** 지금 AlarmManager에 걸려 있는 알람의 assignment id. 삭제된 일정의 알람도 취소하기 위해 보관한다. */
    var scheduledAlarmIds: Set<Long>
        get() = prefs.getStringSet("scheduled_ids", emptySet()).orEmpty().map { it.toLong() }.toSet()
        set(value) {
            prefs.edit().putStringSet("scheduled_ids", value.map { it.toString() }.toSet()).apply()
        }
}
