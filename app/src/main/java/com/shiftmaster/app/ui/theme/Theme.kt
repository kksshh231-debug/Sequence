package com.shiftmaster.app.ui.theme

import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.shiftmaster.app.calendar.AppThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE1E1FF),
    onPrimaryContainer = Color(0xFF120C6E),
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD3ECFB),
    onSecondaryContainer = Color(0xFF00344A),
    tertiary = Color(0xFF14B8A6),
    onTertiary = Color(0xFFFFFFFF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F8FC),
    // 편집 화면의 흰 카드가 구분되도록 바탕은 옅은 회색.
    surfaceContainerLowest = Color(0xFFF2F3F7),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F2F8),
    onBackground = Color(0xFF1B1B23),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B23),
    surfaceVariant = Color(0xFFECEEF6),
    onSurfaceVariant = Color(0xFF45464F),
    outline = Color(0xFF767680),
    outlineVariant = Color(0xFFD6D8E0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBFC0FF),
    onPrimary = Color(0xFF1F1B58),
    primaryContainer = Color(0xFF37307E),
    onPrimaryContainer = Color(0xFFE1E1FF),
    secondary = Color(0xFF82CFFF),
    onSecondary = Color(0xFF00344A),
    secondaryContainer = Color(0xFF004C6B),
    onSecondaryContainer = Color(0xFFD3ECFB),
    tertiary = Color(0xFF5EDBD0),
    onTertiary = Color(0xFF003731),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    // AMOLED: 바탕은 순수 블랙, 카드·시트는 #1C1C1E, 구분선은 #262629.
    background = Color(0xFF000000),
    onBackground = Color(0xFFE4E2EC),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFE4E2EC),
    surfaceVariant = Color(0xFF1C1C1E),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF1C1C1E),
    surfaceContainerHighest = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFC6C6D0),
    outline = Color(0xFF90909A),
    outlineVariant = Color(0xFF262629),
)

/** 다크 그레이: [DarkColors]의 글자·강조색에 바탕만 회색 계열로 바꾼다. */
private val DarkGrayColors = DarkColors.copy(
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E22),
    surfaceVariant = Color(0xFF26262B),
    surfaceContainerLowest = Color(0xFF121212),
    surfaceContainerLow = Color(0xFF1E1E22),
    surfaceContainer = Color(0xFF1E1E22),
    surfaceContainerHigh = Color(0xFF1E1E22),
    surfaceContainerHighest = Color(0xFF2E2E34),
    outlineVariant = Color(0xFF2E2E34),
)

/**
 * 앱 테마. 근무 색의 대비를 유지하려고 동적 색상 없이 고정 팔레트를 쓴다.
 * 시스템 바 아이콘과 창 배경도 고른 테마에 맞춘다.
 */
@Composable
fun ShiftMasterTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val mode = themeMode.resolve(isSystemInDarkTheme())
    val colors = when (mode) {
        AppThemeMode.LIGHT -> LightColors
        AppThemeMode.DARK_GRAY -> DarkGrayColors
        else -> DarkColors
    }
    val activity = LocalContext.current as? ComponentActivity
    val light = mode == AppThemeMode.LIGHT
    DisposableEffect(activity, mode) {
        activity?.apply {
            val transparent = android.graphics.Color.TRANSPARENT
            // 밝은 아이콘을 못 바꾸는 구형 기기의 내비게이션 바에는 어두운 가림막을 쓴다.
            val style = if (light) {
                SystemBarStyle.light(transparent, 0x80000000.toInt())
            } else {
                SystemBarStyle.dark(transparent)
            }
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            window.setBackgroundDrawable(ColorDrawable(colors.background.toArgb()))
        }
        onDispose {}
    }
    MaterialTheme(colorScheme = colors, content = content)
}
