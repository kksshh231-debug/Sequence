package com.shiftmaster.app.shift

import android.content.Context

/** 내장 프리셋 로더. */
object PresetCatalog {
    private const val ASSET = "presets/korean_shift_presets.json"

    fun load(context: Context): List<ShiftPreset> =
        ShiftPreset.parse(context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
}
