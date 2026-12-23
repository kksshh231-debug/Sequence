package com.shiftmaster.app.export

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** 캘린더에 내보낼 근무 한 건. 시간이 `null`이면 종일 일정(휴무·연차 등)이다. */
data class IcsEvent(
    val uid: String,
    val summary: String,
    val date: LocalDate,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val description: String? = null,
)

/** RFC 5545 iCalendar 생성기(순수 함수). */
object IcsExporter {
    private val DATE = DateTimeFormatter.BASIC_ISO_DATE
    private val UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    fun build(events: List<IcsEvent>, zone: ZoneId, now: Instant): String {
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Sooma//Sequence//KO",
            "CALSCALE:GREGORIAN",
        )
        events.forEach { event ->
            lines += "BEGIN:VEVENT"
            lines += "UID:${event.uid}"
            lines += "DTSTAMP:${UTC.format(now)}"
            val start = event.startMinute
            val end = event.endMinute
            if (start != null && end != null) {
                // 종료가 시작 이하이면 자정을 넘기는 근무다.
                val endDate = if (end <= start) event.date.plusDays(1) else event.date
                lines += "DTSTART:${utc(event.date, start, zone)}"
                lines += "DTEND:${utc(endDate, end, zone)}"
            } else {
                lines += "DTSTART;VALUE=DATE:${DATE.format(event.date)}"
                lines += "DTEND;VALUE=DATE:${DATE.format(event.date.plusDays(1))}"
                lines += "TRANSP:TRANSPARENT"
            }
            lines += "SUMMARY:${escape(event.summary)}"
            event.description?.let { lines += "DESCRIPTION:${escape(it)}" }
            lines += "END:VEVENT"
        }
        lines += "END:VCALENDAR"
        return lines.joinToString(separator = "") { fold(it) + "\r\n" }
    }

    private fun utc(date: LocalDate, minute: Int, zone: ZoneId): String =
        UTC.format(date.atTime(minute / 60, minute % 60).atZone(zone).toInstant())

    private fun escape(text: String): String = text
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\n")

    /** 한 줄은 75옥텟 이하. UTF-8 문자(코드 포인트) 중간에서는 자르지 않는다. */
    private fun fold(line: String): String {
        val out = StringBuilder()
        var octets = 0
        var index = 0
        while (index < line.length) {
            val codePoint = line.codePointAt(index)
            val chars = Character.toChars(codePoint)
            val size = String(chars).toByteArray(Charsets.UTF_8).size
            if (octets + size > 75) {
                out.append("\r\n ")
                octets = 1
            }
            out.append(chars)
            octets += size
            index += chars.size
        }
        return out.toString()
    }
}
