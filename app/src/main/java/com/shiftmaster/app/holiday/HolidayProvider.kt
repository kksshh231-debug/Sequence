package com.shiftmaster.app.holiday

import org.json.JSONObject
import java.time.LocalDate

/**
 * 공휴일 조회. 지금은 내장 JSON을 쓰며, 한국천문연구원 특일 정보 API는 응답을 캐시해
 * 이 인터페이스를 구현하는 방식으로 붙인다.
 */
interface HolidayProvider {
    /** 공휴일이면 이름, 아니면 `null`. */
    fun holidayName(date: LocalDate): String?

    fun isHoliday(date: LocalDate): Boolean = holidayName(date) != null
}

class JsonHolidayProvider(json: String) : HolidayProvider {
    private val holidays: Map<LocalDate, String>

    init {
        val array = JSONObject(json).getJSONArray("holidays")
        holidays = (0 until array.length())
            .map { array.getJSONObject(it) }
            .groupBy({ LocalDate.parse(it.getString("date")) }, { it.getString("name") })
            .mapValues { it.value.joinToString("·") }
    }

    override fun holidayName(date: LocalDate): String? = holidays[date]

    companion object {
        const val ASSET = "holidays/kr_holidays_2026_2027.json"
    }
}
