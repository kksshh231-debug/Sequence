package com.shiftmaster.app.ui.preset

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shiftmaster.app.R
import com.shiftmaster.app.data.AppliedPreset
import com.shiftmaster.app.shift.ShiftPreset
import com.shiftmaster.app.util.TimeUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 프리셋 → 조 → 기준일을 고르면 1년 치 근무표를 만든다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetDialog(
    presets: List<ShiftPreset>,
    current: AppliedPreset?,
    onDismiss: () -> Unit,
    onApply: (ShiftPreset, String, LocalDate, Boolean) -> Unit,
) {
    var preset by remember { mutableStateOf(presets.firstOrNull { it.id == current?.presetId } ?: presets.first()) }
    var team by remember { mutableStateOf(current?.team ?: preset.teamOffsets.keys.first()) }
    var reference by remember { mutableStateOf(current?.referenceDate ?: LocalDate.now()) }
    var enableAlarms by remember { mutableStateOf(true) }
    var pickDate by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preset_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.preset_pattern), style = MaterialTheme.typography.titleSmall)
                presets.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = item.id == preset.id,
                            onClick = {
                                preset = item
                                if (team !in item.teamOffsets) team = item.teamOffsets.keys.first()
                            },
                        )
                        Text("${item.companyOrCategory} · ${item.name}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(stringResource(R.string.preset_team), style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    preset.teamOffsets.keys.forEach { key ->
                        FilterChip(
                            selected = key == team,
                            onClick = { team = key },
                            label = { Text(stringResource(R.string.preset_team_value, key)) },
                        )
                    }
                }
                Text(stringResource(R.string.preset_reference), style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = { pickDate = true }) { Text(TimeUtils.formatFullDate(reference)) }
                Text(stringResource(R.string.preset_reference_hint), style = MaterialTheme.typography.bodySmall)

                Text(stringResource(R.string.preset_preview), style = MaterialTheme.typography.titleSmall)
                val today = LocalDate.now()
                preset.generate(team, reference, today, today.plusDays(13)).forEach { (date, code) ->
                    Text(
                        "${TimeUtils.formatDayMonth(date)}  ${preset.labels[code] ?: code}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = enableAlarms, onCheckedChange = { enableAlarms = it })
                    Text(stringResource(R.string.preset_alarms), style = MaterialTheme.typography.bodyMedium)
                }
                Text(stringResource(R.string.settings_alarm_holiday_warning), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.preset_apply_note), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(preset, team, reference, enableAlarms) }) {
                Text(stringResource(R.string.preset_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = reference.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let {
                            reference = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        pickDate = false
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) { DatePicker(state = state) }
    }
}
