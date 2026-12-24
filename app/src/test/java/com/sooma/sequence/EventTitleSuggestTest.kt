package com.sooma.sequence

import com.shiftmaster.app.calendar.TitleEntry
import com.shiftmaster.app.calendar.suggestTitles
import com.shiftmaster.app.calendar.titleEntries
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class EventTitleSuggestTest {
    private val today = LocalDate.of(2026, 12, 24)
    private fun entry(title: String, count: Int = 1, daysAgo: Long = 0) = TitleEntry(title, count, today.minusDays(daysAgo))
    private fun titles(query: String, vararg entries: TitleEntry) = suggestTitles(entries.toList(), query).map { it.title }

    @Test
    fun mergesTrimmedCaseInsensitiveAndDropsBlank() {
        val merged = titleEntries(
            listOf(" gym " to today.minusDays(9), "Gym" to today.minusDays(1), "GYM" to today.plusDays(30), "  " to today),
            today,
        )
        assertEquals(listOf(TitleEntry("Gym", 3, today.minusDays(1))), merged)
    }

    @Test
    fun exactThenPrefixThenContains() {
        assertEquals(
            listOf("병원", "병원 예약", "어린이 병원"),
            titles("병원", entry("어린이 병원", 9), entry("병원"), entry("병원 예약"), entry("회식")),
        )
    }

    @Test
    fun choseongAndComposingSyllable() {
        val all = arrayOf(entry("병원"), entry("가족 여행"), entry("회식"))
        assertEquals(listOf("병원"), titles("ㅂㅇ", *all))
        assertEquals(listOf("가족 여행"), titles("ㄱㅈㅇㅎ", *all))
        assertEquals(listOf("병원"), titles("벼", *all))
        // 키보드가 ㅂㅅ을 ㅄ으로 합쳐도 찾는다.
        assertEquals(listOf("부서 회의"), titles("ㅄ", entry("부서 회의"), entry("회식")))
    }

    @Test
    fun prefixBeatsContainsBeatsChoseongThenCountThenDate() {
        val result = titles(
            "ㅂ",
            entry("병원", 9),
            entry("ㅂ 메모"),
            entry("새 ㅂ", 5),
        )
        assertEquals(listOf("ㅂ 메모", "새 ㅂ", "병원"), result)
        assertEquals(
            listOf("회의 C", "회의 A", "회의 B"),
            titles("회의", entry("회의 A", 2, 1), entry("회의 B", 2, 5), entry("회의 C", 3, 100)),
        )
    }

    @Test
    fun emptyQueryGivesNothing() {
        val all = arrayOf(entry("병원", 3), entry("회식"))
        assertEquals(emptyList<String>(), titles("", *all))
        assertEquals(emptyList<String>(), titles("  ", *all))
    }

    @Test
    fun singleDigitMatchesPrefixAndContains() {
        val all = arrayOf(entry("2월 모임", 3), entry("S25", 2), entry("2026 신정"), entry("1차 회의"), entry("2"))
        assertEquals(listOf("2", "2월 모임", "2026 신정", "S25"), titles("2", *all))
        assertEquals(listOf("1차 회의"), titles("1", *all))
        assertEquals(emptyList<String>(), titles("   ", *all))
    }

    @Test
    fun oneCharacterTitleComesFirstEvenIfRarelyUsed() {
        val all = arrayOf(entry("2월 모임", 9), entry("2"), entry("휴가", 9), entry("휴"))
        assertEquals(listOf("2", "2월 모임"), titles("2", *all))
        assertEquals(listOf("휴", "휴가"), titles("휴", *all))
    }

    @Test
    fun atMostFive() {
        val entries = (1..8).map { entry("일정$it", it) }.toTypedArray()
        assertEquals(listOf("일정8", "일정7", "일정6", "일정5", "일정4"), titles("일", *entries))
    }
}
