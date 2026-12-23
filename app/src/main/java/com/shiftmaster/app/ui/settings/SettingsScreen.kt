package com.shiftmaster.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftmaster.app.BuildConfig
import com.shiftmaster.app.R
import com.shiftmaster.app.alarm.AlarmEvent
import com.shiftmaster.app.ui.ShiftMasterViewModel
import com.shiftmaster.app.ui.calendar.CalendarDisplaySection
import com.shiftmaster.app.ui.calendar.SystemCalendarSection
import com.shiftmaster.app.ui.components.LabeledRow
import com.shiftmaster.app.ui.components.SectionHeader
import com.shiftmaster.app.ui.components.rememberExactAlarmAllowed
import com.shiftmaster.app.ui.components.rememberNotificationAllowed
import com.shiftmaster.app.ui.components.rememberNotificationPermissionRequester
import com.shiftmaster.app.ui.preset.PresetDialog
import com.shiftmaster.app.util.SystemSettings
import com.shiftmaster.app.util.TimeUtils
import java.text.DateFormat
import java.util.Date

/** Ajustes de permisos, programación de alarmas, datos y acerca de. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: ShiftMasterViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val notificationsAllowed = rememberNotificationAllowed()
    val exactAlarmsAllowed = rememberExactAlarmAllowed()
    val batteryExempt = rememberBatteryExempt()
    val requestNotifications = rememberNotificationPermissionRequester()
    val upcoming by viewModel.upcomingAlarms.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }
    val alarmPolicy by viewModel.alarmPolicy.collectAsStateWithLifecycle()
    val presetList by viewModel.presets.collectAsStateWithLifecycle()
    val syncedAt by viewModel.presetSyncedAt.collectAsStateWithLifecycle()
    val presetState by viewModel.presetStatus.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SectionHeader(stringResource(R.string.settings_shift_section))
            OutlinedButton(onClick = { showPresets = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.preset_open))
            }
            Text(
                text = stringResource(
                    R.string.settings_preset_info,
                    presetList.size,
                    syncedAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) }
                        ?: stringResource(R.string.settings_preset_builtin),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = viewModel::resetRemotePresets,
                enabled = !presetState.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_preset_reset))
            }
            if (!showPresets) {
                presetState.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            OutlinedButton(onClick = { viewModel.exportIcs(context) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.export_ics))
            }
            LabeledRow(label = stringResource(R.string.settings_alarm_rest)) {
                Switch(
                    checked = alarmPolicy.alarmOnRestDays,
                    onCheckedChange = { viewModel.setAlarmPolicy(alarmPolicy.copy(alarmOnRestDays = it)) },
                )
            }
            LabeledRow(label = stringResource(R.string.settings_alarm_holiday)) {
                Switch(
                    checked = alarmPolicy.alarmOnHolidays,
                    onCheckedChange = { viewModel.setAlarmPolicy(alarmPolicy.copy(alarmOnHolidays = it)) },
                )
            }
            Text(
                text = stringResource(R.string.settings_alarm_holiday_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(R.string.settings_holiday_range),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            CalendarDisplaySection(viewModel)
            Spacer(Modifier.height(12.dp))

            SystemCalendarSection(viewModel)
            Spacer(Modifier.height(12.dp))

            SectionHeader(stringResource(R.string.settings_permissions))
            PermissionRow(
                title = stringResource(R.string.settings_notifications),
                description = stringResource(R.string.settings_notifications_desc),
                granted = notificationsAllowed,
                onGrant = { requestNotifications() },
                onOpenSettings = { SystemSettings.openNotificationSettings(context) },
            )
            PermissionRow(
                title = stringResource(R.string.settings_exact_alarms),
                description = stringResource(R.string.settings_exact_alarms_desc),
                granted = exactAlarmsAllowed,
                onGrant = { SystemSettings.openExactAlarmSettings(context) },
                onOpenSettings = { SystemSettings.openExactAlarmSettings(context) },
            )
            PermissionRow(
                title = stringResource(R.string.settings_battery),
                description = stringResource(R.string.settings_battery_desc),
                granted = batteryExempt,
                onGrant = { SystemSettings.requestIgnoreBatteryOptimizations(context) },
                onOpenSettings = { SystemSettings.requestIgnoreBatteryOptimizations(context) },
            )

            Spacer(Modifier.height(12.dp))
            SectionHeader(stringResource(R.string.settings_schedule))
            Text(
                text = stringResource(R.string.settings_scheduled_count, upcoming.size),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = viewModel::rescheduleAlarms,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_reschedule))
            }

            Spacer(Modifier.height(12.dp))
            SectionHeader(stringResource(R.string.settings_upcoming))
            if (upcoming.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_no_upcoming),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                upcoming.take(12).forEach { event ->
                    UpcomingAlarmRow(event)
                    Spacer(Modifier.height(6.dp))
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            SectionHeader(stringResource(R.string.settings_data))
            OutlinedButton(
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.settings_clear),
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            SectionHeader(stringResource(R.string.settings_about))
            Text(
                text = stringResource(
                    R.string.settings_version,
                    BuildConfig.VERSION_NAME,
                    BuildConfig.VERSION_CODE,
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_about_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showPresets) {
        val presets by viewModel.presets.collectAsStateWithLifecycle()
        val presetStatus by viewModel.presetStatus.collectAsStateWithLifecycle()
        PresetDialog(
            presets = presets,
            status = presetStatus,
            onSync = viewModel::syncPresets,
            onImport = viewModel::importPresets,
            current = viewModel.appliedPreset(),
            onDismiss = {
                viewModel.clearPresetStatus()
                showPresets = false
            },
            onApply = { preset, team, reference, alarms, years ->
                viewModel.applyPreset(preset, team, reference, alarms, years)
                viewModel.clearPresetStatus()
                showPresets = false
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.settings_clear)) },
            text = { Text(stringResource(R.string.settings_clear_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllData()
                        confirmClear = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.Alarm else Icons.Outlined.AlarmOff,
                contentDescription = null,
                tint = if (granted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        if (granted) R.string.settings_granted else R.string.settings_denied,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (granted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            TextButton(onClick = { if (granted) onOpenSettings() else onGrant() }) {
                Text(
                    stringResource(
                        if (granted) R.string.settings_open else R.string.settings_grant,
                    ),
                )
            }
        }
    }
}

@Composable
private fun UpcomingAlarmRow(event: AlarmEvent) {
    val triggerTime = remember(event.triggerAtMillis) {
        java.time.Instant.ofEpochMilli(event.triggerAtMillis)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalTime()
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.shiftName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${TimeUtils.formatDayMonth(event.date)} · " +
                        "${TimeUtils.formatMinuteOfDay(event.shiftStartMinute)}–" +
                        TimeUtils.formatMinuteOfDay(event.shiftEndMinute),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = TimeUtils.formatMinuteOfDay(triggerTime.hour * 60 + triggerTime.minute),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** `true` si la app está exenta de la optimización de batería (se revalida al volver del sistema). */
@Composable
private fun rememberBatteryExempt(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var exempt by remember {
        mutableStateOf(SystemSettings.isIgnoringBatteryOptimizations(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exempt = SystemSettings.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return exempt
}
