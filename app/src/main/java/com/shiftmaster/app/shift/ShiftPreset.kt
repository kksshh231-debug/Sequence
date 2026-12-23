package com.shiftmaster.app.shift

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 근무 기본 시간(자정 기준 분). 종료가 시작 이하이면 다음 날에 끝난다. */
data class ShiftTimes(val startMinute: Int, val endMinute: Int)

/**
 * 교대 패턴 한 개. JSON 문자열에서 읽으므로 내장 asset 외에 원격 JSON이나 파일 가져오기도
 * [parse]만 호출하면 된다.
 */
data class ShiftPreset(
    val id: String,
    val companyOrCategory: String,
    val name: String,
    val cycleDays: Int,
    val sequence: List<String>,
    /** 조 이름 → 사이클 안에서 A조 대비 앞서는 일수. */
    val teamOffsets: Map<String, Int>,
    val defaultTimes: Map<String, ShiftTimes>,
    val labels: Map<String, String>,
    val colorHex: Map<String, String>,
    /** 프리셋이 권하는 기준일(A조 사이클 1일차). */
    val defaultReferenceDate: LocalDate? = null,
) {
    init {
        require(cycleDays > 0 && sequence.size == cycleDays) { "$id: sequence length must equal cycleDays" }
        require(teamOffsets.isNotEmpty()) { "$id: teamOffsets is empty" }
        require(id.isNotBlank()) { "preset id is blank" }
        require(cycleDays <= MAX_CYCLE_DAYS) { "$id: cycleDays is too large" }
        sequence.forEach {
            require(ShiftCategory.fromCode(it).isRest || it in defaultTimes) { "$id: no defaultTimes for $it" }
        }
        // 외부 파일의 잘못된 색상은 근무표를 만들 때 앱을 멈추게 하므로 여기서 거른다.
        colorHex.values.forEach { require(COLOR.matches(it)) { "$id: bad color $it" } }
    }

    /** 기준일 초깃값: 적용 중인 값 → 프리셋 권장값 → 주 단위 패턴이면 이번 주 월요일 → 오늘. */
    fun initialReferenceDate(applied: LocalDate?, today: LocalDate): LocalDate =
        applied ?: defaultReferenceDate
            ?: if (cycleDays % 7 == 0) today.with(DayOfWeek.MONDAY) else today

    /** [referenceDate]를 A조 사이클 1일차로 볼 때 [team]의 [date] 근무 코드. */
    fun codeOn(date: LocalDate, team: String, referenceDate: LocalDate): String {
        val offset = requireNotNull(teamOffsets[team]) { "$id: unknown team $team" }
        val days = ChronoUnit.DAYS.between(referenceDate, date) + offset
        return sequence[Math.floorMod(days, cycleDays.toLong()).toInt()]
    }

    /** [from]부터 [to]까지(양끝 포함) 날짜별 근무 코드. */
    fun generate(team: String, referenceDate: LocalDate, from: LocalDate, to: LocalDate): List<Pair<LocalDate, String>> =
        generateSequence(from) { it.plusDays(1) }
            .takeWhile { !it.isAfter(to) }
            .map { it to codeOn(it, team, referenceDate) }
            .toList()

    companion object {
        private const val MAX_CYCLE_DAYS = 366
        private val COLOR = Regex("#[0-9a-fA-F]{6}")

        /**
         * `{"presets":[...]}` 또는 프리셋 객체 하나를 읽는다. 잘못된 항목은 건너뛰며,
         * 정상 항목이 하나도 없으면 예외를 던진다.
         */
        fun parse(json: String): List<ShiftPreset> = parseEntries(json).map { it.first }

        /** [parse]와 같되, 저장할 수 있도록 원본 JSON 객체를 함께 돌려준다. */
        internal fun parseEntries(json: String): List<Pair<ShiftPreset, JSONObject>> {
            val root = JSONObject(json.removePrefix("\uFEFF"))
            val objects = if (root.has("presets")) {
                val array = root.getJSONArray("presets")
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            } else {
                listOf(root)
            }
            val valid = objects.mapNotNull { o -> runCatching { fromJson(o) to o }.getOrNull() }
            require(valid.isNotEmpty()) { "no valid preset" }
            return valid
        }

        private fun fromJson(o: JSONObject): ShiftPreset = ShiftPreset(
            id = o.getString("id"),
            companyOrCategory = o.getString("companyOrCategory"),
            name = o.getString("name"),
            cycleDays = o.getInt("cycleDays"),
            sequence = o.getJSONArray("sequence").strings(),
            teamOffsets = o.getJSONObject("teamOffsets").toMap { obj, key -> obj.getInt(key) },
            defaultTimes = o.getJSONObject("defaultTimes").toMap { obj, key ->
                val times = obj.getJSONObject(key)
                ShiftTimes(minuteOf(times.getString("start")), minuteOf(times.getString("end")))
            },
            labels = o.getJSONObject("labels").toMap { obj, key -> obj.getString(key) },
            colorHex = o.getJSONObject("colorHex").toMap { obj, key -> obj.getString(key) },
            defaultReferenceDate = runCatching { LocalDate.parse(o.optString("defaultReferenceDate")) }.getOrNull(),
        )

        private fun minuteOf(text: String): Int {
            val (hour, minute) = text.split(":").map { it.toInt() }
            require(hour in 0..23 && minute in 0..59) { "bad time: $text" }
            return hour * 60 + minute
        }

        private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

        private fun <T> JSONObject.toMap(read: (JSONObject, String) -> T): Map<String, T> =
            keys().asSequence().map { it.toString() }.sorted().associateWith { read(this, it) }
    }
}
