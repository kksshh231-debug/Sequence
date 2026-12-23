package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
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
import androidx.core.text.HtmlCompat
import com.shiftmaster.app.R
import com.shiftmaster.app.alarm.AlarmPlanner
import com.shiftmaster.app.calendar.SystemEvent
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.ui.components.LabeledRow
import com.shiftmaster.app.ui.components.SectionHeader
import com.shiftmaster.app.ui.components.ShiftColorDot
import com.shiftmaster.app.ui.components.TimePickerDialog
import com.shiftmaster.app.ui.components.labelRes
import com.shiftmaster.app.util.TimeUtils
import java.time.LocalDate
import java.time.ZoneId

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
    events: List<PersonalEvent>,
    onSaveEvent: (PersonalEvent) -> Unit,
    onDeleteEvent: (Long) -> Unit,
    externalEvents: List<SystemEvent>,
) {
    var editingEvent by remember { mutableStateOf<PersonalEvent?>(null) }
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

            SectionHeader(stringResource(R.string.event_section))
            events.forEach { event ->
                EventRow(event = event, onClick = { editingEvent = event })
                Spacer(Modifier.height(6.dp))
            }
            TextButton(onClick = { editingEvent = PersonalEvent(epochDay = date.toEpochDay(), title = "") }) {
                Text(stringResource(R.string.event_add))
            }
            Spacer(Modifier.height(8.dp))

            if (externalEvents.isNotEmpty()) {
                SectionHeader(stringResource(R.string.syscal_events))
                externalEvents.forEach { event ->
                    ExternalEventCard(event, date)
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(8.dp))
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

    editingEvent?.let { event ->
        EventDialog(
            event = event,
            onDismiss = { editingEvent = null },
            onSave = {
                onSaveEvent(it)
                editingEvent = null
            },
            onDelete = {
                onDeleteEvent(event.id)
                editingEvent = null
            },
        )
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

/** 개인 일정의 점 색. 저장된 값이 잘못됐으면 기본색을 쓴다. */
internal fun eventColor(event: PersonalEvent): Color = Color(
    runCatching { android.graphics.Color.parseColor(event.colorHex) }.getOrDefault(0xFF0EA5E9.toInt()),
)

@Composable
private fun EventRow(event: PersonalEvent, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).background(eventColor(event), CircleShape))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(event.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                val time = event.startMinuteOfDay?.let { start ->
                    TimeUtils.formatMinuteOfDay(start) +
                        event.endMinuteOfDay?.let { "–" + TimeUtils.formatMinuteOfDay(it) }.orEmpty()
                }
                listOfNotNull(time, event.memo).forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EventDialog(
    event: PersonalEvent,
    onDismiss: () -> Unit,
    onSave: (PersonalEvent) -> Unit,
    onDelete: () -> Unit,
) {
    var title by remember { mutableStateOf(event.title) }
    var memo by remember { mutableStateOf(event.memo.orEmpty()) }
    var timed by remember { mutableStateOf(event.startMinuteOfDay != null) }
    var start by remember { mutableStateOf(event.startMinuteOfDay ?: 9 * 60) }
    var end by remember { mutableStateOf(event.endMinuteOfDay ?: 10 * 60) }
    var picking by remember { mutableStateOf<Int?>(null) }
    var colorHex by remember { mutableStateOf(event.colorHex ?: EVENT_COLORS.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (event.id == 0L) R.string.event_new else R.string.event_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.event_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.event_use_time))
                    Switch(checked = timed, onCheckedChange = { timed = it })
                }
                if (timed) {
                    TimeRow(stringResource(R.string.editor_start), TimeUtils.formatMinuteOfDay(start)) { picking = 0 }
                    TimeRow(stringResource(R.string.editor_end), TimeUtils.formatMinuteOfDay(end)) { picking = 1 }
                }
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    label = { Text(stringResource(R.string.event_memo)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                EventColorPicker(selected = colorHex, onSelect = { colorHex = it })
                if (event.id != 0L) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        event.copy(
                            title = title,
                            memo = memo,
                            colorHex = colorHex,
                            startMinuteOfDay = start.takeIf { timed },
                            endMinuteOfDay = end.takeIf { timed },
                        ),
                    )
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )

    picking?.let { target ->
        TimePickerDialog(
            title = stringResource(if (target == 0) R.string.editor_start else R.string.editor_end),
            initialMinuteOfDay = if (target == 0) start else end,
            onDismiss = { picking = null },
            onConfirm = {
                if (target == 0) start = it else end = it
                picking = null
            },
        )
    }
}

/** 개인 일정에 고를 수 있는 색. 첫 값이 기본색이다. */
private val EVENT_COLORS = listOf(
    "#0EA5E9", "#EF4444", "#F97316", "#F59E0B", "#22C55E", "#8B5CF6", "#EC4899", "#64748B",
)

@Composable
private fun EventColorPicker(selected: String, onSelect: (String) -> Unit) {
    val label = stringResource(R.string.event_color)
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EVENT_COLORS.forEachIndexed { index, hex ->
            val color = Color(android.graphics.Color.parseColor(hex))
            val isSelected = hex.equals(selected, ignoreCase = true)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(hex) })
                    .semantics { contentDescription = "$label ${index + 1}" }
                    .then(
                        if (isSelected) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(4.dp)
                    .background(color, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (color.luminance() > 0.4f) Color.Black else Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/** 외부 캘린더 일정. 읽기 전용이라 수정·삭제 버튼이 없다. */
@Composable
private fun ExternalEventCard(event: SystemEvent, date: LocalDate) {
    val (start, end) = event.minutesOn(date, ZoneId.systemDefault())
    val time = if (start == null && end == null) {
        stringResource(R.string.syscal_all_day)
    } else {
        start?.let { TimeUtils.formatMinuteOfDay(it) }.orEmpty() +
            "–" + end?.let { TimeUtils.formatMinuteOfDay(it) }.orEmpty()
    }
    // 구글 캘린더의 메모는 HTML인 경우가 있다.
    val memo = event.description?.let {
        HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(Color(event.color), CircleShape))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(event.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                listOfNotNull("$time · ${event.calendarName}", event.location, memo?.ifEmpty { null }).forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                    )
                }
            }
        }
    }
}
