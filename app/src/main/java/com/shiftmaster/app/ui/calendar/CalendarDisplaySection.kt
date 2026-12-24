package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftmaster.app.R
import com.shiftmaster.app.calendar.AppThemeMode
import com.shiftmaster.app.calendar.CellBorderStyle
import com.shiftmaster.app.calendar.EventTextScale
import com.shiftmaster.app.calendar.LunarMode
import com.shiftmaster.app.calendar.MonthCellStyle
import com.shiftmaster.app.calendar.ShiftLabelMode
import com.shiftmaster.app.ui.ShiftMasterViewModel
import com.shiftmaster.app.ui.components.LabeledRow
import com.shiftmaster.app.ui.components.SectionHeader

/** 설정의 달력 표시 구역. 모두 드롭다운 한 줄씩이고, 셀 스타일 아래에 미니 미리보기가 있다. */
@Composable
fun CalendarDisplaySection(viewModel: ShiftMasterViewModel) {
    val prefs by viewModel.calendarPrefs.collectAsStateWithLifecycle()

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

    SectionHeader(stringResource(R.string.calendar_display))
    DropdownRow(
        label = R.string.theme_mode,
        options = listOf(
            AppThemeMode.SYSTEM to R.string.theme_system,
            AppThemeMode.LIGHT to R.string.theme_light,
            AppThemeMode.DARK_GRAY to R.string.theme_dark_gray,
            AppThemeMode.AMOLED to R.string.theme_amoled,
        ),
        selected = themeMode,
        onSelect = viewModel::setThemeMode,
    )
    DropdownRow(
        label = R.string.month_style,
        options = listOf(
            MonthCellStyle.CALM_PILL to R.string.month_style_calm_pill,
            MonthCellStyle.COLOR_BLOCK to R.string.month_style_color_block,
            MonthCellStyle.SOFT_TINT to R.string.month_style_soft_tint,
            MonthCellStyle.TOP_BAR to R.string.month_style_top_bar,
            MonthCellStyle.SIDE_BAR to R.string.month_style_side_bar,
            MonthCellStyle.DOT_MINIMAL to R.string.month_style_dot_minimal,
        ),
        selected = prefs.cellStyle,
    ) { viewModel.setCalendarPrefs(prefs.copy(cellStyle = it)) }
    Card(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            MonthCellPreview(prefs)
        }
    }
    DropdownRow(
        label = R.string.shift_label_mode,
        options = listOf(
            ShiftLabelMode.FULL to R.string.shift_label_full,
            ShiftLabelMode.SHORT to R.string.shift_label_short,
            ShiftLabelMode.DOT_ONLY to R.string.shift_label_dot,
            ShiftLabelMode.HIDDEN to R.string.shift_label_hidden,
        ),
        selected = prefs.labelMode,
    ) { viewModel.setCalendarPrefs(prefs.copy(labelMode = it)) }
    DropdownRow(
        label = R.string.lunar_mode,
        options = listOf(
            LunarMode.OFF to R.string.lunar_off,
            LunarMode.ALL to R.string.lunar_all,
            LunarMode.SPARSE to R.string.lunar_sparse_mode,
        ),
        selected = prefs.lunarMode,
    ) { viewModel.setCalendarPrefs(prefs.copy(lunarMode = it)) }
    DropdownRow(
        label = R.string.week_start,
        options = listOf(false to R.string.week_start_sunday, true to R.string.week_start_monday),
        selected = prefs.weekStartsMonday,
    ) { viewModel.setCalendarPrefs(prefs.copy(weekStartsMonday = it)) }
    DropdownRow(
        label = R.string.border_style,
        options = listOf(
            CellBorderStyle.NONE to R.string.border_none,
            CellBorderStyle.SUBTLE to R.string.border_subtle,
            CellBorderStyle.STRONG to R.string.border_strong,
        ),
        selected = prefs.borderStyle,
    ) { viewModel.setCalendarPrefs(prefs.copy(borderStyle = it)) }
    DropdownRow(
        label = R.string.event_text_size,
        options = listOf(
            EventTextScale.SMALL to R.string.text_small,
            EventTextScale.NORMAL to R.string.text_normal,
            EventTextScale.LARGE to R.string.text_large,
        ),
        selected = prefs.eventScale,
    ) { viewModel.setCalendarPrefs(prefs.copy(eventScale = it)) }
    LabeledRow(label = stringResource(R.string.weekend_highlight)) {
        Switch(
            checked = prefs.weekendHighlight,
            onCheckedChange = { viewModel.setCalendarPrefs(prefs.copy(weekendHighlight = it)) },
        )
    }
}

/** 라벨 왼쪽, 현재 값과 ▼ 오른쪽. 누르면 메뉴가 열린다. */
@Composable
private fun <T> DropdownRow(label: Int, options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected } ?: options.first()
    LabeledRow(label = stringResource(label)) {
        Box {
            TextButton(onClick = { open = true }) {
                Text(stringResource(current.second))
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(text)) },
                        trailingIcon = if (value == current.first) {
                            { Icon(Icons.Filled.Check, contentDescription = null) }
                        } else {
                            null
                        },
                        modifier = Modifier.semantics { this.selected = value == current.first },
                        onClick = {
                            onSelect(value)
                            open = false
                        },
                    )
                }
            }
        }
    }
}
