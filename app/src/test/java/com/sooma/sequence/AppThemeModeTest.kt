package com.sooma.sequence

import com.shiftmaster.app.calendar.AppThemeMode
import com.shiftmaster.app.calendar.enumOrDefault
import org.junit.Assert.assertEquals
import org.junit.Test

class AppThemeModeTest {
    @Test
    fun systemFollowsPhoneAndOthersAreFixed() {
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.SYSTEM.resolve(systemDark = false))
        assertEquals(AppThemeMode.AMOLED, AppThemeMode.SYSTEM.resolve(systemDark = true))
        listOf(AppThemeMode.LIGHT, AppThemeMode.DARK_GRAY, AppThemeMode.AMOLED).forEach {
            assertEquals(it, it.resolve(systemDark = false))
            assertEquals(it, it.resolve(systemDark = true))
        }
    }

    @Test
    fun storedNamesRoundTripAndUnknownFallsBackToSystem() {
        AppThemeMode.values().forEach { assertEquals(it, enumOrDefault(it.name, AppThemeMode.SYSTEM)) }
        assertEquals(AppThemeMode.SYSTEM, enumOrDefault(null, AppThemeMode.SYSTEM))
        assertEquals(AppThemeMode.SYSTEM, enumOrDefault("SEPIA", AppThemeMode.SYSTEM))
    }
}
