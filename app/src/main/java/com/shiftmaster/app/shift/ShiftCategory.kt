package com.shiftmaster.app.shift

/** 근무 태그. 알람 분기, 근무시간 합계, 색칠 예외 처리의 기준이 된다. */
enum class ShiftCategory(val isRest: Boolean) {
    DAY(false),
    EVENING(false),
    NIGHT(false),
    DUTY(false),
    SPECIAL(false),
    STANDBY(true),
    OFF(true),
    ANNUAL_LEAVE(true),
    PAID_LEAVE(true),
    ;

    companion object {
        fun from(name: String?): ShiftCategory = entries.firstOrNull { it.name == name } ?: DAY

        /** 프리셋 JSON의 근무 코드 → 태그. */
        fun fromCode(code: String): ShiftCategory = when (code) {
            "D" -> DAY
            "E" -> EVENING
            "N" -> NIGHT
            "S" -> DUTY
            "B" -> STANDBY
            "O" -> OFF
            else -> throw IllegalArgumentException("unknown shift code: $code")
        }
    }
}
