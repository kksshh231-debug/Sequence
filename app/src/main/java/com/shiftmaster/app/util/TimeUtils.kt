package com.shiftmaster.app.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Utilidades de fecha/hora compartidas por toda la aplicación. */
object TimeUtils {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    /** 앱 문자열이 있는 언어(한국어/영어)에 맞춘다. */
    private val korean: Boolean get() = Locale.getDefault().language == "ko"
    private val locale: Locale get() = if (korean) Locale.KOREA else Locale.US

    private fun format(date: LocalDate, ko: String, en: String): String =
        DateTimeFormatter.ofPattern(if (korean) ko else en, locale).format(date)

    /** [date]가 속한 주의 첫날. [firstDay]는 일요일 또는 월요일. */
    fun startOfWeek(date: LocalDate, firstDay: DayOfWeek = DayOfWeek.MONDAY): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(firstDay))

    /** Los siete días de la semana que comienza en [weekStart]. */
    fun weekDates(weekStart: LocalDate): List<LocalDate> = (0L..6L).map { weekStart.plusDays(it) }

    /** Primer día del mes al que pertenece [date]. */
    fun startOfMonth(date: LocalDate): LocalDate = date.withDayOfMonth(1)

    /**
     * Días que forman la cuadrícula mensual de [anchor]: desde el lunes de la semana del día 1
     * hasta el domingo de la semana del último día del mes (semanas completas de lunes a domingo).
     */
    fun monthGrid(anchor: LocalDate, firstDay: DayOfWeek = DayOfWeek.MONDAY): List<LocalDate> {
        val first = startOfMonth(anchor)
        val lastDay = first.withDayOfMonth(first.lengthOfMonth())
        val gridStart = startOfWeek(first, firstDay)
        val gridEnd = startOfWeek(lastDay, firstDay).plusDays(6)
        val days = ArrayList<LocalDate>(42)
        var current = gridStart
        while (!current.isAfter(gridEnd)) {
            days.add(current)
            current = current.plusDays(1)
        }
        return days
    }

    /** Formatea minutos desde medianoche como `HH:mm`. */
    fun formatMinuteOfDay(minute: Int): String {
        val normalized = ((minute % 1440) + 1440) % 1440
        return timeFormatter.format(
            LocalDateTime.of(2000, 1, 1, normalized / 60, normalized % 60),
        )
    }

    /** `8시간 30분` / `8 h 30 min` */
    fun formatDuration(totalMinutes: Int): String {
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        val hourUnit = if (korean) "시간" else " h"
        val minuteUnit = if (korean) "분" else " min"
        return when {
            hours == 0 -> "$minutes$minuteUnit"
            minutes == 0 -> "$hours$hourUnit"
            else -> "$hours$hourUnit $minutes$minuteUnit"
        }
    }

    fun formatDayMonth(date: LocalDate): String = format(date, "M월 d일", "MMM d")

    /** `12월 25일 (금)` / `Fri, Dec 25` */
    fun formatDayWithWeekday(date: LocalDate): String = format(date, "M월 d일 (E)", "EEE, MMM d")

    /** `오후 3:00` / `3:00 PM` */
    fun formatAmPmTime(minute: Int): String =
        DateTimeFormatter.ofPattern(if (korean) "a h:mm" else "h:mm a", locale)
            .format(LocalTime.of(minute / 60, minute % 60))

    fun formatFullDate(date: LocalDate): String = format(date, "M월 d일 EEEE", "EEEE, MMMM d")

    fun formatDayOfWeek(date: LocalDate): String = format(date, "EEEE", "EEEE")

    fun formatWeekRange(weekStart: LocalDate): String =
        "${formatDayMonth(weekStart)} – ${formatDayMonth(weekStart.plusDays(6))}"

    fun formatMonthYear(date: LocalDate): String = format(date, "yyyy년 M월", "MMMM yyyy")

    /** 요일 한 글자 (1 = 월 … 7 = 일). */
    fun dayLetter(dayOfWeek: Int): String =
        DayOfWeek.of(dayOfWeek).getDisplayName(TextStyle.NARROW, locale)

    /** Convierte un [LocalDateTime] a milisegundos desde la época usando la zona del dispositivo. */
    fun toEpochMillis(dateTime: LocalDateTime): Long =
        dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
