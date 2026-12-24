package com.shiftmaster.app.calendar

import java.time.LocalDate

/** 과거에 쓴 일정 제목 하나. */
data class TitleEntry(val title: String, val count: Int, val lastDate: LocalDate)

private const val CHOSEONG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"

/** 빨리 치면 키보드가 합쳐 버리는 겹자음. */
private val COMPOUND = mapOf(
    'ㄳ' to "ㄱㅅ", 'ㄵ' to "ㄴㅈ", 'ㄶ' to "ㄴㅎ", 'ㄺ' to "ㄹㄱ", 'ㄻ' to "ㄹㅁ", 'ㄼ' to "ㄹㅂ",
    'ㄽ' to "ㄹㅅ", 'ㄾ' to "ㄹㅌ", 'ㄿ' to "ㄹㅍ", 'ㅀ' to "ㄹㅎ", 'ㅄ' to "ㅂㅅ",
)

private fun isHangul(c: Char) = c in '가'..'힣'

private fun choseongOf(c: Char): Char = if (isHangul(c)) CHOSEONG[(c - '가') / 588] else c

/**
 * 제목별로 모은다. 앞뒤 공백을 버리고 대소문자를 무시해 합친다. 표기와 날짜는 오늘까지의 가장 최근
 * 것을 쓰고, 앞으로의 일정만 있으면 가장 가까운 것을 쓴다.
 */
fun titleEntries(uses: List<Pair<String, LocalDate>>, today: LocalDate): List<TitleEntry> =
    uses.map { it.first.trim() to it.second }
        .filter { it.first.isNotEmpty() }
        .groupBy { it.first.lowercase() }
        .values
        .map { group ->
            val latest = group.filter { it.second <= today }.maxByOrNull { it.second }
                ?: group.minByOrNull { it.second }!!
            TitleEntry(latest.first, group.size, latest.second)
        }

/** 조합 중인 마지막 글자("벼")는 받침이 붙은 글자("병")와도 맞는다. */
private fun startsAt(title: String, at: Int, query: String): Boolean {
    if (at + query.length > title.length) return false
    return query.indices.all { i ->
        val t = title[at + i]
        val q = query[i]
        t == q || i == query.lastIndex && isHangul(q) && (q - '가') % 28 == 0 && isHangul(t) && t - q in 1..27
    }
}

/** 0 접두, 1 포함, 2 초성. 맞지 않으면 `null`. */
private fun matchRank(title: String, query: String): Int? {
    if (startsAt(title, 0, query)) return 0
    if ((1 until title.length).any { startsAt(title, it, query) }) return 1
    val wanted = query.filterNot { it.isWhitespace() }.map { COMPOUND[it] ?: it.toString() }.joinToString("")
    if (wanted.isEmpty() || wanted.any { it !in CHOSEONG }) return null
    val initials = title.filterNot { it.isWhitespace() }.map(::choseongOf).joinToString("")
    return 2.takeIf { wanted in initials }
}

/** 입력어가 비면 자주·최근 순. 있으면 정확히 같은 제목을 빼고 접두 > 포함 > 초성, 빈도, 최근 순. */
fun suggestTitles(entries: List<TitleEntry>, query: String, limit: Int = 5): List<TitleEntry> {
    val needle = query.trim().lowercase()
    val order = compareByDescending<TitleEntry> { it.count }.thenByDescending { it.lastDate }
    if (needle.isEmpty()) return entries.sortedWith(order).take(limit)
    return entries
        .filter { it.title.lowercase() != needle }
        .mapNotNull { entry -> matchRank(entry.title.lowercase(), needle)?.let { it to entry } }
        .sortedWith(compareBy<Pair<Int, TitleEntry>> { it.first }.then(Comparator { a, b -> order.compare(a.second, b.second) }))
        .take(limit)
        .map { it.second }
}
