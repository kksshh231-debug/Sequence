package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shiftmaster.app.R
import com.shiftmaster.app.alarm.AlarmPlanner
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.ui.components.LabeledRow
import com.shiftmaster.app.ui.components.SectionHeader
import com.shiftmaster.app.ui.components.ShiftColorDot
import com.shiftmaster.app.ui.components.TimePickerDialog
import com.shiftmaster.app.ui.components.labelRes
import com.shiftmaster.app.util.TimeUtils
import java.time.LocalDate

/**
 * Hoja inferior que se muestra al tocar un día del calendario: permite añadir turnos al día,
 * marcarlos como recurrentes semanales y gestionar los ya asignados.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignmentSheet(
    date: LocalDate,
    shiftTypes: List<ShiftType>,
    assigned: List<ShiftAssignment>,
    shiftsById: Map<Long, ShiftType>,
    onDismiss: () -> Unit,
    onAdd: (Long, Boolean) -> Unit,
    onEdit: (ShiftAssignment) -> Unit,
    onToggleMute: (ShiftAssignment) -> Unit,
    onRemove: (ShiftAssignment, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var repeatWeekly by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<ShiftAssignment?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.assign_title, TimeUtils.formatFullDate(date)),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))

            if (assigned.isNotEmpty()) {
                SectionHeader(stringResource(R.string.assignment_assigned))
                assigned.forEach { assignment ->
                    AssignmentRow(
                        assignment = assignment,
                        shift = shiftsById[assignment.shiftTypeId],
                        onEdit = { onEdit(assignment) },
                        onToggleMute = { onToggleMute(assignment) },
                        onRemove = { confirmRemove = assignment },
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(12.dp))
            }

            SectionHeader(stringResource(R.string.assignment_add))
            if (shiftTypes.isEmpty()) {
                Text(
                    text = stringResource(R.string.assign_no_shift_types),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = repeatWeekly, onCheckedChange = { repeatWeekly = it })
                    Text(
                        text = stringResource(R.string.assign_repeat_weekly),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(4.dp))
                shiftTypes.forEach { shift ->
                    AddShiftRow(
                        shift = shift,
                        alreadyAssigned = assigned.any { it.shiftTypeId == shift.id },
                        onClick = { onAdd(shift.id, repeatWeekly) },
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }

    confirmRemove?.let { target ->
        val shiftName = shiftsById[target.shiftTypeId]?.name ?: stringResource(R.string.unknown_shift)
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(stringResource(R.string.assignment_remove)) },
            text = { Text(stringResource(R.string.assignment_remove_confirm, shiftName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemove(target, false)
                        confirmRemove = null
                    },
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun AssignmentRow(
    assignment: ShiftAssignment,
    shift: ShiftType?,
    onEdit: () -> Unit,
    onToggleMute: () -> Unit,
    onRemove: () -> Unit,
) {
    val startMinute = shift?.let { AlarmPlanner.effectiveStartMinute(it, assignment) }
    val endMinute = shift?.let { AlarmPlanner.effectiveEndMinute(it, assignment) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShiftColorDot(colorArgb = shift?.colorArgb ?: 0xFF64748B.toInt())
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shift?.name ?: stringResource(R.string.unknown_shift),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (startMinute != null && endMinute != null && shift?.isRest != true) {
                    Text(
                        text = "${TimeUtils.formatMinuteOfDay(startMinute)}–" +
                            "${TimeUtils.formatMinuteOfDay(endMinute)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (assignment.patternId != null) {
                    Text(
                        text = stringResource(R.string.assignment_keep_pattern),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = if (assignment.alarmsMuted) Icons.Outlined.AlarmOff else Icons.Outlined.Alarm,
                    contentDescription = if (assignment.alarmsMuted) {
                        stringResource(R.string.assignment_enable_alarm)
                    } else {
                        stringResource(R.string.assignment_mute_alarm)
                    },
                    tint = if (assignment.alarmsMuted) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
            }
        }
    }
}

@Composable
private fun AddShiftRow(
    shift: ShiftType,
    alreadyAssigned: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShiftColorDot(colorArgb = shift.colorArgb)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shift.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = if (shift.isRest) {
                        stringResource(shift.shiftCategory.labelRes)
                    } else {
                        "${TimeUtils.formatMinuteOfDay(shift.startMinuteOfDay)}–" +
                            "${TimeUtils.formatMinuteOfDay(shift.endMinuteOfDay)}  ·  " +
                            TimeUtils.formatDuration(shift.durationMinutes)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (alreadyAssigned) {
                Icon(
                    imageVector = Icons.Outlined.Repeat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.assignment_add),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * Diálogo de personalización de una ocurrencia concreta: horario propio, silencio puntual,
 * nota y eliminación (de una sola ocurrencia o de toda la repetición semanal).
 */
@Composable
fun AssignmentEditDialog(
    assignment: ShiftAssignment,
    shift: ShiftType,
    onDismiss: () -> Unit,
    onSave: (ShiftAssignment) -> Unit,
    onRemove: (Boolean) -> Unit,
) {
    var customHours by remember {
        mutableStateOf(assignment.customStartMinuteOfDay != null || assignment.customEndMinuteOfDay != null)
    }
    var startMinute by remember {
        mutableStateOf(assignment.customStartMinuteOfDay ?: shift.startMinuteOfDay)
    }
    var endMinute by remember {
        mutableStateOf(assignment.customEndMinuteOfDay ?: shift.endMinuteOfDay)
    }
    var muted by remember { mutableStateOf(assignment.alarmsMuted) }
    var note by remember { mutableStateOf(assignment.note.orEmpty()) }
    var removePattern by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(shift.name) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                LabeledRow(label = stringResource(R.string.assignment_custom_hours)) {
                    Switch(checked = customHours, onCheckedChange = { customHours = it })
                }
                if (customHours) {
                    Spacer(Modifier.height(4.dp))
                    TimeRow(
                        label = stringResource(R.string.editor_start),
                        value = TimeUtils.formatMinuteOfDay(startMinute),
                        onClick = { pickerTarget = 0 },
                    )
                    TimeRow(
                        label = stringResource(R.string.editor_end),
                        value = TimeUtils.formatMinuteOfDay(endMinute),
                        onClick = { pickerTarget = 1 },
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                LabeledRow(label = stringResource(R.string.assignment_disable_alarm)) {
                    Switch(checked = muted, onCheckedChange = { muted = it })
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.assignment_note)) },
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (assignment.patternId != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = removePattern, onCheckedChange = { removePattern = it })
                        Text(
                            text = stringResource(R.string.assignment_remove_pattern),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        assignment.copy(
                            customized = true,
                            customStartMinuteOfDay = if (customHours) startMinute else null,
                            customEndMinuteOfDay = if (customHours) endMinute else null,
                            alarmsMuted = muted,
                            note = note.trim().ifBlank { null },
                        ),
                    )
                },
            ) { Text(stringResource(R.string.assignment_save)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
                TextButton(onClick = { onRemove(removePattern) }) {
                    Text(
                        text = stringResource(R.string.assignment_remove),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )

    pickerTarget?.let { target ->
        TimePickerDialog(
            title = if (target == 0) {
                stringResource(R.string.editor_start)
            } else {
                stringResource(R.string.editor_end)
            },
            initialMinuteOfDay = if (target == 0) startMinute else endMinute,
            onDismiss = { pickerTarget = null },
            onConfirm = { value ->
                if (target == 0) startMinute = value else endMinute = value
                pickerTarget = null
            },
        )
    }
}

@Composable
private fun TimeRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onClick) { Text(value) }
    }
}
