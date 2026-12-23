package com.sooma.sequence

import android.app.Application
import com.shiftmaster.app.calendar.LunarCalendar
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** android.icu를 쓰므로 Robolectric에서 돈다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LunarTest {
    private fun label(date: String) = LunarCalendar.of(LocalDate.parse(date)).label

    @Test
    fun koreanLunarHolidays() {
        assertEquals("1.1", label("2026-02-17"))
        assertEquals("8.15", label("2026-09-25"))
        // 중국 음력은 2월 6일이 정월 초하루지만 한국은 7일이다.
        assertEquals("1.1", label("2027-02-07"))
        assertEquals("8.15", label("2027-09-15"))
        assertEquals("4.8", label("2027-05-13"))
    }
}
