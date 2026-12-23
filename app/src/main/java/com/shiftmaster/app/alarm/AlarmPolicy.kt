package com.shiftmaster.app.alarm

import com.shiftmaster.app.shift.ShiftCategory

/** 근무 태그와 공휴일에 따른 알람 허용 여부. 두 옵션 모두 기본값은 꺼짐이다. */
data class AlarmPolicy(
    val alarmOnRestDays: Boolean = false,
    val alarmOnHolidays: Boolean = false,
) {
    fun allows(category: ShiftCategory, isHoliday: Boolean): Boolean = when {
        category.isRest -> alarmOnRestDays
        // 특근은 공휴일에 일하려고 넣는 근무이므로 공휴일 설정과 무관하게 울린다.
        isHoliday && category != ShiftCategory.SPECIAL -> alarmOnHolidays
        else -> true
    }
}
