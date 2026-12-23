package com.shiftmaster.app.ui.calendar

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftmaster.app.R
import com.shiftmaster.app.ui.ShiftMasterViewModel
import com.shiftmaster.app.ui.components.LabeledRow
import com.shiftmaster.app.ui.components.SectionHeader

/** 설정의 시스템 캘린더 연동 구역. 권한은 켜거나 복사할 때만 요청한다. */
@Composable
fun SystemCalendarSection(viewModel: ShiftMasterViewModel) {
    val context = LocalContext.current
    val link by viewModel.calendarLink.collectAsStateWithLifecycle()
    var denied by remember { mutableStateOf(false) }
    var showCopy by remember { mutableStateOf(false) }

    val readLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) viewModel.setCalendarEnabled(true)
    }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        denied = !result.values.all { it }
        if (!denied) {
            viewModel.refreshCalendars()
            showCopy = true
        }
    }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshCalendars()
        onPauseOrDispose {}
    }

    SectionHeader(stringResource(R.string.syscal_section))
    LabeledRow(label = stringResource(R.string.syscal_toggle)) {
        Switch(
            checked = link.enabled && link.canRead,
            onCheckedChange = { on ->
                when {
                    !on -> viewModel.setCalendarEnabled(false)
                    link.canRead -> viewModel.setCalendarEnabled(true)
                    else -> readLauncher.launch(Manifest.permission.READ_CALENDAR)
                }
            },
        )
    }
    Text(
        text = stringResource(R.string.syscal_notice),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (denied || (link.enabled && !link.canRead)) {
        Text(
            text = stringResource(R.string.syscal_denied),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(
            onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
        ) { Text(stringResource(R.string.settings_open)) }
    }

    if (link.enabled && link.canRead) {
        link.calendars.forEach { calendar ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(
                    checked = calendar.id in link.selected,
                    onCheckedChange = { viewModel.selectCalendar(calendar.id, it) },
                )
                Box(Modifier.size(10.dp).background(Color(calendar.color), CircleShape))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(calendar.displayName, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        calendar.accountName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (link.calendars.isEmpty()) {
            Text(stringResource(R.string.syscal_empty), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = viewModel::refreshCalendars, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.syscal_refresh))
        }
    }
    OutlinedButton(
        onClick = {
            writeLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.syscal_copy)) }

    if (showCopy) {
        // null = 앱이 만드는 "시퀀스 교대근무" 로컬 캘린더(기본값).
        var target by remember { mutableStateOf<Long?>(null) }
        var months by remember { mutableStateOf(3) }
        AlertDialog(
            onDismissRequest = { showCopy = false },
            title = { Text(stringResource(R.string.syscal_copy)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CopyTarget(stringResource(R.string.syscal_own_calendar), target == null) { target = null }
                    link.calendars.filter { it.writable && !it.isShiftCalendar }.forEach { calendar ->
                        CopyTarget("${calendar.displayName} (${calendar.accountName})", target == calendar.id) {
                            target = calendar.id
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 3, 6, 12).forEach { value ->
                            FilterChip(
                                selected = months == value,
                                onClick = { months = value },
                                label = { Text(stringResource(R.string.syscal_months, value)) },
                            )
                        }
                    }
                    Text(stringResource(R.string.syscal_copy_note), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.copyShiftsToCalendar(target, months)
                        showCopy = false
                    },
                ) { Text(stringResource(R.string.syscal_copy_run)) }
            },
            dismissButton = {
                TextButton(onClick = { showCopy = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun CopyTarget(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
