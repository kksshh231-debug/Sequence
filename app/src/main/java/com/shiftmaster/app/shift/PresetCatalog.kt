package com.shiftmaster.app.shift

/** 프리셋 목록 병합: 내장 asset ← 원격 캐시 ← 사용자가 가져온 JSON. */
object PresetCatalog {
    const val ASSET = "presets/korean_shift_presets.json"

    /** 뒤쪽 목록이 같은 id를 덮어쓰고(순서는 유지), 새 id는 끝에 추가한다. */
    fun merge(vararg layers: List<ShiftPreset>): List<ShiftPreset> {
        val byId = LinkedHashMap<String, ShiftPreset>()
        layers.forEach { layer -> layer.forEach { byId[it.id] = it } }
        return byId.values.toList()
    }

    /** 캐시 파일이 없거나 깨졌으면 그 층만 무시한다. */
    fun load(builtin: String, remote: String?, imported: String?): List<ShiftPreset> = merge(
        ShiftPreset.parse(builtin),
        optional(remote),
        optional(imported),
    )

    private fun optional(json: String?): List<ShiftPreset> =
        json?.let { runCatching { ShiftPreset.parse(it) }.getOrNull() }.orEmpty()
}
