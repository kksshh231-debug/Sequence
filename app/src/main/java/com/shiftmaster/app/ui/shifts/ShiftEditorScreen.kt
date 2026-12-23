package com.shiftmaster.app.ui.shifts

import android.app.Activity
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shiftmaster.app.R
import com.shiftmaster.app.alarm.AlarmPlanner
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.ui.ShiftMasterViewModel
import com.shiftmaster.app.ui.components.LabeledRow
import com.shiftmaster.app.ui.components.SectionHeader
import com.shiftmaster.app.ui.components.labelRes
import com.shiftmaster.app.shift.ShiftCategory
import com.shiftmaster.app.ui.components.TimePickerDialog
import com.shiftmaster.app.util.ShiftPalette
import com.shiftmaster.app.util.TimeUtils
import java.time.LocalDate

/** Formulario de creación y edición de un tipo de turno (horario, color, alarma y repetición). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftEditorScreen(
    shiftId: Long,
    viewModel: ShiftMasterViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val isNew = shiftId == 0L

    var name by remember { mutableStateOf("") }
    var startMinute by remember { mutableStateOf(8 * 60) }
    var endMinute by remember { mutableStateOf(16 * 60) }
    var colorArgb by remember { mutableStateOf(ShiftPalette.nextColor(0)) }
    var alarmEnabled by remember { mutableStateOf(false) }
    var alarmAtFixedTime by remember { mutableStateOf(false) }
    var alarmOffsetMinutes by remember { mutableStateOf(30) }
    var alarmMinuteOfDay by remember { mutableStateOf(7 * 60) }
    var soundEnabled by remember { mutableStateOf(true) }
    var ringtoneUri by remember { mutableStateOf<String?>(null) }
    var vibrate by remember { mutableStateOf(true) }
    var snoozeMinutes by remember { mutableStateOf(5) }
    var category by remember { mutableStateOf(ShiftCategory.DAY) }
    var presetKey by remember { mutableStateOf<String?>(null) }
    val repeatDays = remember { mutableStateListOf<Int>() }
    var nameError by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(shiftId) {
        if (isNew) {
            colorArgb = ShiftPalette.nextColor(viewModel.shiftTypes.value.size)
        } else {
            viewModel.loadShift(shiftId)?.let { shift ->
                name = shift.name
                startMinute = shift.startMinuteOfDay
                endMinute = shift.endMinuteOfDay
                colorArgb = shift.colorArgb
                alarmEnabled = shift.alarmEnabled
                alarmAtFixedTime = shift.alarmAtFixedTime
                alarmOffsetMinutes = shift.alarmOffsetMinutes
                alarmMinuteOfDay = shift.alarmMinuteOfDay
                soundEnabled = shift.soundEnabled
                ringtoneUri = shift.ringtoneUri
                vibrate = shift.vibrate
                snoozeMinutes = shift.snoozeMinutes
                category = shift.shiftCategory
                presetKey = shift.presetKey
            }
            repeatDays.clear()
            repeatDays.addAll(viewModel.loadRepeatDays(shiftId))
        }
    }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(
                    RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                    Uri::class.java,
                )
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            ringtoneUri = picked?.toString()
        }
    }

    val currentShift = ShiftType(
        id = shiftId,
        name = name.ifBlank { "—" },
        startMinuteOfDay = startMinute,
        endMinuteOfDay = endMinute,
        colorArgb = colorArgb,
        alarmEnabled = alarmEnabled,
        alarmOffsetMinutes = alarmOffsetMinutes,
        alarmAtFixedTime = alarmAtFixedTime,
        alarmMinuteOfDay = alarmMinuteOfDay,
        soundEnabled = soundEnabled,
        ringtoneUri = ringtoneUri,
        vibrate = vibrate,
        snoozeMinutes = snoozeMinutes,
        category = category.name,
        presetKey = presetKey,
    )
    val previewAssignment = remember { ShiftAssignment(shiftTypeId = shiftId, epochDay = 0L) }
    val previewTrigger = AlarmPlanner.triggerDateTime(LocalDate.now(), currentShift, previewAssignment)
    val previewTime = TimeUtils.formatMinuteOfDay(previewTrigger.hour * 60 + previewTrigger.minute)

    fun save() {
        if (name.isBlank()) {
            nameError = true
            return
        }
        viewModel.saveShiftType(
            shiftType = currentShift.copy(name = name.trim()),
            repeatDays = repeatDays.toSet(),
        ) { onBack() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    stringResource(
                        if (isNew) R.string.editor_new_title else R.string.editor_edit_title,
                    ),
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_cancel),
                    )
                }
            },
            actions = {
                if (!isNew) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.editor_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SectionHeader(stringResource(R.string.shifts_title))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = false
                },
                label = { Text(stringResource(R.string.editor_name)) },
                placeholder = { Text(stringResource(R.string.editor_name_hint)) },
                isError = nameError,
                supportingText = if (nameError) {
                    { Text(stringResource(R.string.editor_error_name)) }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader(stringResource(R.string.editor_category))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShiftCategory.entries.forEach { item ->
                    FilterChip(
                        selected = item == category,
                        onClick = { category = item },
                        label = { Text(stringResource(item.labelRes)) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader(stringResource(R.string.editor_start))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TimeField(
                    label = stringResource(R.string.editor_start),
                    value = TimeUtils.formatMinuteOfDay(startMinute),
                    onClick = { pickerTarget = 0 },
                    modifier = Modifier.weight(1f),
                )
                TimeField(
                    label = stringResource(R.string.editor_end),
                    value = TimeUtils.formatMinuteOfDay(endMinute),
                    onClick = { pickerTarget = 1 },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.shifts_duration,
                    TimeUtils.formatDuration(currentShift.durationMinutes),
                ) + if (currentShift.crossesMidnight) " · " + stringResource(R.string.shifts_next_day) else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            SectionHeader(stringResource(R.string.editor_color))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ShiftPalette.COLORS.forEach { color ->
                    ColorSwatch(
                        colorArgb = color,
                        selected = color == colorArgb,
                        onClick = { colorArgb = color },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader(stringResource(R.string.editor_alarm_section))
            LabeledRow(label = stringResource(R.string.editor_alarm_enabled)) {
                Switch(checked = alarmEnabled, onCheckedChange = { alarmEnabled = it })
            }

            if (alarmEnabled) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.editor_alarm_mode),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !alarmAtFixedTime,
                        onClick = { alarmAtFixedTime = false },
                        label = { Text(stringResource(R.string.editor_alarm_mode_before)) },
                    )
                    FilterChip(
                        selected = alarmAtFixedTime,
                        onClick = { alarmAtFixedTime = true },
                        label = { Text(stringResource(R.string.editor_alarm_mode_fixed)) },
                    )
                }

                if (alarmAtFixedTime) {
                    Spacer(Modifier.height(8.dp))
                    TimeField(
                        label = stringResource(R.string.editor_alarm_time),
                        value = TimeUtils.formatMinuteOfDay(alarmMinuteOfDay),
                        onClick = { pickerTarget = 2 },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.editor_alarm_offset),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ChipRow(
                        options = listOf(0, 5, 10, 15, 30, 60),
                        selected = alarmOffsetMinutes,
                        labelFor = { stringResource(R.string.editor_minutes, it) },
                        onSelect = { alarmOffsetMinutes = it },
                    )
                }

                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.editor_alarm_preview, previewTime),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                Spacer(Modifier.height(8.dp))
                LabeledRow(label = stringResource(R.string.editor_sound)) {
                    Switch(checked = soundEnabled, onCheckedChange = { soundEnabled = it })
                }
                if (soundEnabled) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { launchRingtonePicker(ringtoneUri, ringtoneLauncher) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = ringtoneTitle(context, ringtoneUri)
                                ?: stringResource(R.string.editor_sound_default),
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.editor_sound_silent),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(8.dp))
                LabeledRow(label = stringResource(R.string.editor_vibrate)) {
                    Switch(checked = vibrate, onCheckedChange = { vibrate = it })
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.editor_snooze),
                    style = MaterialTheme.typography.bodyMedium,
                )
                ChipRow(
                    options = listOf(0, 5, 10, 15, 20, 30),
                    selected = snoozeMinutes,
                    labelFor = { stringResource(R.string.editor_minutes, it) },
                    onSelect = { snoozeMinutes = it },
                )

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { viewModel.testAlarm(currentShift) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.editor_test_alarm))
                }
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader(stringResource(R.string.editor_repeat))
            Text(
                text = stringResource(R.string.editor_repeat_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (1..7).forEach { day ->
                    DayToggle(
                        letter = TimeUtils.dayLetter(day),
                        selected = day in repeatDays,
                        onClick = {
                            if (day in repeatDays) repeatDays.remove(day) else repeatDays.add(day)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = ::save,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.editor_save))
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    pickerTarget?.let { target ->
        val title = when (target) {
            0 -> stringResource(R.string.editor_start)
            1 -> stringResource(R.string.editor_end)
            else -> stringResource(R.string.editor_alarm_time)
        }
        val initial = when (target) {
            0 -> startMinute
            1 -> endMinute
            else -> alarmMinuteOfDay
        }
        TimePickerDialog(
            title = title,
            initialMinuteOfDay = initial,
            onDismiss = { pickerTarget = null },
            onConfirm = { value ->
                when (target) {
                    0 -> startMinute = value
                    1 -> endMinute = value
                    else -> alarmMinuteOfDay = value
                }
                pickerTarget = null
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.shifts_delete_confirm_title)) },
            text = { Text(stringResource(R.string.shifts_delete_confirm_text, name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.deleteShiftType(shiftId) { onBack() }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun TimeField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ColorSwatch(colorArgb: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(Color(colorArgb), CircleShape)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun <T> ChipRow(
    options: List<T>,
    selected: T,
    labelFor: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(labelFor(option)) },
            )
        }
    }
}

@Composable
private fun DayToggle(
    letter: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        shape = CircleShape,
        modifier = modifier.height(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(letter, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun ringtoneTitle(context: android.content.Context, uriString: String?): String? {
    val uri = uriString?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    return runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
}

private fun launchRingtonePicker(
    current: String?,
    launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>,
) {
    val intent = android.content.Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        putExtra(
            RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        )
        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.takeIf { it.isNotBlank() }?.let(Uri::parse))
    }
    runCatching { launcher.launch(intent) }
}
