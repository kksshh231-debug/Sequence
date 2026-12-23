package com.shiftmaster.app.calendar

import android.icu.util.Calendar
import android.icu.util.ChineseCalendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.time.LocalDate
import java.time.ZoneId

data class LunarDate(val month: Int, val day: Int, val leap: Boolean) {
    val label: String get() = (if (leap) "윤" else "") + "$month.$day"
}

/**
 * 안드로이드 내장 ICU로 음력을 계산한다. 중국 역법([ChineseCalendar])은 2027년 설날처럼 한국
 * 음력과 하루 어긋나는 때가 있어, ICU의 한국 역법(dangi)을 먼저 쓰고 없을 때만 대신 쓴다.
 */
object LunarCalendar {
    private const val ZONE = "Asia/Seoul"
    private val cache = HashMap<LocalDate, LunarDate>()

    private val calendar: Calendar by lazy {
        val dangi = Calendar.getInstance(ULocale("ko_KR@calendar=dangi"))
        val result = if (dangi.type == "dangi") dangi else ChineseCalendar()
        result.apply { timeZone = TimeZone.getTimeZone(ZONE) }
    }

    @Synchronized
    fun of(date: LocalDate): LunarDate = cache.getOrPut(date) {
        calendar.timeInMillis = date.atTime(12, 0).atZone(ZoneId.of(ZONE)).toInstant().toEpochMilli()
        LunarDate(
            month = calendar.get(Calendar.MONTH) + 1,
            day = calendar.get(Calendar.DAY_OF_MONTH),
            leap = calendar.get(ChineseCalendar.IS_LEAP_MONTH) == 1,
        )
    }
}
