package com.shiftmaster.app.calendar

import kotlin.math.roundToInt

/** 월간 달력 한 칸의 근무 표시 방식. 저장값은 enum 이름. */
enum class MonthCellStyle { CALM_PILL, COLOR_BLOCK, SOFT_TINT, TOP_BAR, SIDE_BAR, DOT_MINIMAL }

/** 근무 이름을 칸에 적는 방식. */
enum class ShiftLabelMode { FULL, SHORT, DOT_ONLY, HIDDEN }

/** 음력 표시: 끄기, 매일, 초하루·보름만. */
enum class LunarMode { OFF, ALL, SPARSE }

/** 칸 구분선. */
enum class CellBorderStyle { NONE, SUBTLE, STRONG }

/** 일정 막대 글자 크기 배율. */
enum class EventTextScale(val scale: Float) { SMALL(0.9f), NORMAL(1.0f), LARGE(1.12f) }

/** 앱 화면 테마. 저장값은 enum 이름. */
enum class AppThemeMode {
    SYSTEM, LIGHT, DARK_GRAY, AMOLED;

    /** 실제로 적용할 테마. [SYSTEM]만 폰 설정에 따라 [LIGHT]나 [AMOLED]가 된다. */
    fun resolve(systemDark: Boolean): AppThemeMode = when {
        this != SYSTEM -> this
        systemDark -> AMOLED
        else -> LIGHT
    }
}

/** 저장된 이름으로 enum을 찾는다. 없거나 알 수 없으면 [default]. */
inline fun <reified E : Enum<E>> enumOrDefault(stored: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == stored } ?: default

/** 새 키가 있으면 그것, 없고 예전 `month_blocks`가 켜져 있으면 [MonthCellStyle.COLOR_BLOCK], 아니면 기본(차분한 알약). */
fun resolveMonthCellStyle(stored: String?, legacyBlocks: Boolean): MonthCellStyle {
    val parsed = MonthCellStyle.values().firstOrNull { it.name == stored }
    return parsed ?: if (legacyBlocks) MonthCellStyle.COLOR_BLOCK else MonthCellStyle.CALM_PILL
}

/** 새 키가 있으면 그것, 없으면 예전 `lunar`(기본 켬)·`lunar_sparse`에서 옮긴다. */
fun resolveLunarMode(stored: String?, legacyShow: Boolean, legacySparse: Boolean): LunarMode {
    val parsed = LunarMode.values().firstOrNull { it.name == stored }
    return parsed ?: when {
        !legacyShow -> LunarMode.OFF
        legacySparse -> LunarMode.SPARSE
        else -> LunarMode.ALL
    }
}

/** 칸 배경, 색 띠, 점, 글자(알약 행)를 어떻게 그릴지. */
enum class CellFill(val alpha: Float) { NONE(0f), TINT_LIGHT(0.10f), TINT_SOFT(0.20f), FULL(1f) }

enum class CellBar { NONE, TOP, SIDE }

data class ShiftRendering(
    val fill: CellFill,
    val bar: CellBar,
    /** 날짜 옆 작은 색 점. */
    val dot: Boolean,
    /** 근무 이름 글자 행(칸 머리가 이 행만큼 커진다). */
    val text: Boolean,
    /** 글자 뒤에 근무 색 알약. */
    val pillBackground: Boolean,
)

/** [style]과 [mode]의 조합에서 겹침 없이 그릴 요소를 정한다. 숨김이면 아무것도 그리지 않는다. */
fun shiftRendering(style: MonthCellStyle, mode: ShiftLabelMode): ShiftRendering {
    if (mode == ShiftLabelMode.HIDDEN) return ShiftRendering(CellFill.NONE, CellBar.NONE, dot = false, text = false, pillBackground = false)
    val text = mode == ShiftLabelMode.FULL || mode == ShiftLabelMode.SHORT
    return when (style) {
        MonthCellStyle.CALM_PILL -> ShiftRendering(CellFill.TINT_LIGHT, CellBar.NONE, dot = !text, text = text, pillBackground = true)
        MonthCellStyle.COLOR_BLOCK -> ShiftRendering(CellFill.FULL, CellBar.NONE, dot = false, text = text, pillBackground = false)
        MonthCellStyle.SOFT_TINT -> ShiftRendering(CellFill.TINT_SOFT, CellBar.NONE, dot = !text, text = text, pillBackground = false)
        MonthCellStyle.TOP_BAR -> ShiftRendering(CellFill.NONE, CellBar.TOP, dot = false, text = text, pillBackground = false)
        MonthCellStyle.SIDE_BAR -> ShiftRendering(CellFill.NONE, CellBar.SIDE, dot = false, text = text, pillBackground = false)
        MonthCellStyle.DOT_MINIMAL -> ShiftRendering(CellFill.NONE, CellBar.NONE, dot = true, text = false, pillBackground = false)
    }
}

/** 약칭: 영문이면 첫 글자 대문자 1자, 그 밖(한글 등)은 앞 2글자. */
fun shortShiftLabel(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "?"
    val first = trimmed.codePointAt(0)
    if (first < 128 && Character.isLetter(first)) return trimmed.substring(0, 1).uppercase()
    val end = trimmed.offsetByCodePoints(0, minOf(2, trimmed.codePointCount(0, trimmed.length)))
    return trimmed.substring(0, end)
}

/** 칸 머리 최소 높이(sp). 근무 글자 행이 없으면 그만큼 낮춰 일정 막대 줄을 더 확보한다. */
fun monthHeaderMinSp(lunarShown: Boolean, pillRow: Boolean): Int =
    (if (lunarShown) 52 else 38) - if (pillRow) 0 else 14

/** 일정 막대 한 줄의 높이(sp). 글자 배율에 맞춰 늘고 줄어든다. */
fun laneHeightSp(scale: EventTextScale): Int = (15 * scale.scale).roundToInt()
