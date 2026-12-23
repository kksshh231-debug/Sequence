package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftmaster.app.R
import com.shiftmaster.app.ui.ShiftMasterViewModel
import com.shiftmaster.app.ui.components.LabeledRow
import com.shiftmaster.app.ui.components.SectionHeader

/** 설정의 달력 표시 구역. */
@Composable
fun CalendarDisplaySection(viewModel: ShiftMasterViewModel) {
    val prefs by viewModel.calendarPrefs.collectAsStateWithLifecycle()

    SectionHeader(stringResource(R.string.calendar_display))
    Text(stringResource(R.string.month_style))
    Choice(R.string.month_style_calm, R.string.month_style_blocks, second = prefs.colorBlocks) {
        viewModel.setCalendarPrefs(prefs.copy(colorBlocks = it))
    }
    Text(stringResource(R.string.week_start))
    Choice(R.string.week_start_sunday, R.string.week_start_monday, second = prefs.weekStartsMonday) {
        viewModel.setCalendarPrefs(prefs.copy(weekStartsMonday = it))
    }
    LabeledRow(label = stringResource(R.string.lunar_show)) {
        Switch(checked = prefs.showLunar, onCheckedChange = { viewModel.setCalendarPrefs(prefs.copy(showLunar = it)) })
    }
    if (prefs.showLunar) {
        LabeledRow(label = stringResource(R.string.lunar_sparse)) {
            Switch(
                checked = prefs.lunarSparse,
                onCheckedChange = { viewModel.setCalendarPrefs(prefs.copy(lunarSparse = it)) },
            )
        }
    }
}

@Composable
private fun Choice(first: Int, secondLabel: Int, second: Boolean, onSelect: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !second, onClick = { onSelect(false) }, label = { Text(stringResource(first)) })
        FilterChip(selected = second, onClick = { onSelect(true) }, label = { Text(stringResource(secondLabel)) })
    }
}
