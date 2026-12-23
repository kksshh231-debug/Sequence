package com.shiftmaster.app.ui.preset

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.LinearProgressIndicator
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
import com.shiftmaster.app.ui.PresetStatus
import com.shiftmaster.app.util.TimeUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 프리셋 → 조 → 기준일을 고르면 1~2년 치 근무표를 만든다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetDialog(
    presets: List<ShiftPreset>,
    status: PresetStatus,
    onSync: () -> Unit,
    onImport: (Uri) -> Unit,
    current: AppliedPreset?,
    onDismiss: () -> Unit,
    onApply: (ShiftPreset, String, LocalDate, Boolean, Int) -> Unit,
) {
    // id만 기억해야 동기화로 내용이 바뀐 프리셋이 바로 반영된다.
    var presetId by remember { mutableStateOf(current?.presetId) }
    val preset = presets.firstOrNull { it.id == presetId } ?: presets.first()
    var pickedTeam by remember { mutableStateOf(current?.team) }
    val team = pickedTeam?.takeIf { it in preset.teamOffsets } ?: preset.teamOffsets.keys.first()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImport)
    }
    // 직접 고른 날짜는 프리셋을 바꾸기 전까지만 유지한다.
    var pickedReference by remember(preset.id) { mutableStateOf<LocalDate?>(null) }
    val reference = pickedReference ?: preset.initialReferenceDate(
        applied = current?.takeIf { it.presetId == preset.id }?.referenceDate,
        today = LocalDate.now(),
    )
    var years by remember { mutableStateOf(current?.years ?: 1) }
    var enableAlarms by remember { mutableStateOf(true) }
    var pickDate by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preset_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSync, enabled = !status.busy) {
                        Text(stringResource(R.string.preset_sync))
                    }
                    OutlinedButton(
                        // 일부 메신저·파일 앱은 .json을 octet-stream으로 알려 준다. 내용은 읽은 뒤 검증한다.
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                        },
                        enabled = !status.busy,
                    ) { Text(stringResource(R.string.preset_import)) }
                }
                if (status.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                status.message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                Text(stringResource(R.string.preset_pattern), style = MaterialTheme.typography.titleSmall)
                presets.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = item.id == preset.id,
                            onClick = { presetId = item.id },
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
                            onClick = { pickedTeam = key },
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
                Text(stringResource(R.string.preset_period), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2).forEach { value ->
                        FilterChip(
                            selected = years == value,
                            onClick = { years = value },
                            label = { Text(stringResource(R.string.preset_years, value)) },
                        )
                    }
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
            TextButton(onClick = { onApply(preset, team, reference, enableAlarms, years) }) {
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
                            pickedReference = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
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
