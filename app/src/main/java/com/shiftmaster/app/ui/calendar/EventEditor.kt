package com.shiftmaster.app.ui.calendar

import android.Manifest
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.shiftmaster.app.R
import com.shiftmaster.app.calendar.RepeatRule
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.ui.components.TimePickerDialog
import com.shiftmaster.app.ui.components.hasNotificationPermission
import com.shiftmaster.app.util.TimeUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class Picking { START_DATE, END_DATE, START_TIME, END_TIME }

@Composable
internal fun repeatLabel(rule: RepeatRule?): String = stringResource(
    when (rule) {
        null -> R.string.repeat_none
        RepeatRule.DAILY -> R.string.repeat_daily
        RepeatRule.WEEKLY -> R.string.repeat_weekly
        RepeatRule.MONTHLY -> R.string.repeat_monthly
        RepeatRule.YEARLY -> R.string.repeat_yearly
    },
)

@Composable
private fun reminderLabel(minutes: Int?, allDay: Boolean): String = stringResource(
    when (minutes) {
        null -> R.string.reminder_none
        0 -> if (allDay) R.string.reminder_same_day else R.string.reminder_at_start
        10 -> R.string.reminder_10m
        30 -> R.string.reminder_30m
        60 -> R.string.reminder_1h
        else -> if (allDay) R.string.reminder_day_before else R.string.reminder_1d
    },
)

/** 새 일정·일정 수정 화면. 반복 일정은 전체가 함께 바뀐다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventEditor(
    event: PersonalEvent,
    onDismiss: () -> Unit,
    onSave: (PersonalEvent) -> Unit,
    onDelete: () -> Unit,
) {
    var title by remember { mutableStateOf(event.title) }
    var allDay by remember { mutableStateOf(event.startMinuteOfDay == null) }
    var startDate by remember { mutableStateOf(LocalDate.ofEpochDay(event.epochDay)) }
    var endDate by remember { mutableStateOf(LocalDate.ofEpochDay(event.endEpochDay ?: event.epochDay)) }
    var start by remember { mutableStateOf(event.startMinuteOfDay ?: 9 * 60) }
    var end by remember { mutableStateOf(event.endMinuteOfDay ?: 10 * 60) }
    var location by remember { mutableStateOf(event.location.orEmpty()) }
    var memo by remember { mutableStateOf(event.memo.orEmpty()) }
    var reminder by remember { mutableStateOf(event.reminderMinutes) }
    var rule by remember { mutableStateOf(RepeatRule.of(event.repeatRule)) }
    var colorHex by remember { mutableStateOf(event.colorHex ?: EVENT_COLORS.first()) }
    var showColors by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Picking?>(null) }

    val context = LocalContext.current
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val timeOrderWrong = !allDay && startDate == endDate && end < start
    val colorLabel = stringResource(R.string.event_color)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true),
    ) {
        // 다이얼로그는 별도 창이라 Activity의 adjustResize를 물려받지 않는다. 키보드만큼 창을 줄인다.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            @Suppress("DEPRECATION")
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    Text(
                        stringResource(if (event.id == 0L) R.string.event_new else R.string.event_edit),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlainField(title, { title = it }, stringResource(R.string.event_title), Modifier.weight(1f), large = true)
                        Box(
                            Modifier
                                .size(48.dp)
                                .semantics { contentDescription = colorLabel }
                                .clickable { showColors = !showColors }
                                .padding(10.dp)
                                .background(Color(android.graphics.Color.parseColor(colorHex)), CircleShape),
                        )
                    }
                    if (showColors) {
                        EventColorPicker(selected = colorHex, onSelect = { colorHex = it; showColors = false })
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            FieldRow(stringResource(R.string.syscal_all_day)) {
                                Switch(
                                    checked = allDay,
                                    onCheckedChange = {
                                        allDay = it
                                        if (it && reminder != null && reminder != 1440) reminder = 0
                                    },
                                )
                            }
                            Divider()
                            DateTimeRow(
                                stringResource(R.string.editor_start), startDate, start.takeIf { !allDay },
                                onDate = { picking = Picking.START_DATE }, onTime = { picking = Picking.START_TIME },
                            )
                            DateTimeRow(
                                stringResource(R.string.editor_end), endDate, end.takeIf { !allDay },
                                onDate = { picking = Picking.END_DATE }, onTime = { picking = Picking.END_TIME },
                            )
                            if (timeOrderWrong) {
                                Text(
                                    stringResource(R.string.event_time_order),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Divider()
                            PlainField(location, { location = it }, stringResource(R.string.event_location), Modifier.fillMaxWidth())
                            Divider()
                            FieldRow(stringResource(R.string.event_calendar)) {
                                Text(
                                    stringResource(R.string.event_calendar_local),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                )
                            }
                            Divider()
                            ChoiceRow(
                                label = stringResource(R.string.event_reminder),
                                value = reminderLabel(reminder, allDay),
                                options = if (allDay) listOf(null, 0, 1440) else listOf(null, 0, 10, 30, 60, 1440),
                                optionLabel = { reminderLabel(it, allDay) },
                                onSelect = {
                                    reminder = it
                                    if (it != null && Build.VERSION.SDK_INT >= 33 && !context.hasNotificationPermission()) {
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                            )
                            Divider()
                            ChoiceRow(
                                label = stringResource(R.string.event_repeat),
                                value = repeatLabel(rule),
                                options = listOf<RepeatRule?>(null) + RepeatRule.entries,
                                optionLabel = { repeatLabel(it) },
                                onSelect = { rule = it },
                            )
                            Divider()
                            PlainField(memo, { memo = it }, stringResource(R.string.event_memo), Modifier.fillMaxWidth(), lines = 4)
                        }
                    }
                    if (event.id != 0L) {
                        if (event.repeatRule != null) {
                            Text(
                                stringResource(R.string.event_series_note),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        TextButton(onClick = onDelete) {
                            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 8.dp, bottom = 16.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        TextButton(
                            enabled = title.isNotBlank() && !timeOrderWrong,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onSave(
                                    event.copy(
                                        title = title,
                                        epochDay = startDate.toEpochDay(),
                                        endEpochDay = endDate.toEpochDay().takeIf { endDate > startDate },
                                        startMinuteOfDay = start.takeIf { !allDay },
                                        endMinuteOfDay = end.takeIf { !allDay },
                                        location = location,
                                        memo = memo,
                                        reminderMinutes = reminder,
                                        repeatRule = rule?.name,
                                        colorHex = colorHex,
                                    ),
                                )
                            },
                        ) { Text(stringResource(R.string.action_save)) }
                    }
                }
            }
        }
    }

    when (val target = picking) {
        null -> Unit
        Picking.START_DATE, Picking.END_DATE -> {
            val isStart = target == Picking.START_DATE
            val state = rememberDatePickerState(
                initialSelectedDateMillis = (if (isStart) startDate else endDate)
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(
                        onClick = {
                            state.selectedDateMillis?.let { millis ->
                                val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                                if (isStart) {
                                    // 기간(일수)을 유지한 채 함께 옮긴다.
                                    endDate = date.plusDays(endDate.toEpochDay() - startDate.toEpochDay())
                                    startDate = date
                                } else {
                                    endDate = date
                                    if (date < startDate) startDate = date
                                }
                            }
                            picking = null
                        },
                    ) { Text(stringResource(R.string.action_ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { picking = null }) { Text(stringResource(R.string.action_cancel)) }
                },
            ) { DatePicker(state = state) }
        }
        Picking.START_TIME, Picking.END_TIME -> {
            val isStart = target == Picking.START_TIME
            TimePickerDialog(
                title = stringResource(if (isStart) R.string.editor_start else R.string.editor_end),
                initialMinuteOfDay = if (isStart) start else end,
                onDismiss = { picking = null },
                onConfirm = {
                    if (isStart) {
                        if (startDate == endDate && end >= start) end = (it + end - start).coerceAtMost(1439)
                        start = it
                    } else {
                        end = it
                    }
                    picking = null
                },
            )
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun FieldRow(label: String, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp))
        content()
    }
}

@Composable
private fun DateTimeRow(label: String, date: LocalDate, minute: Int?, onDate: () -> Unit, onTime: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = onDate) { Text("${date.year}. ${TimeUtils.formatDayMonth(date)}") }
        if (minute != null) TextButton(onClick = onTime) { Text(TimeUtils.formatMinuteOfDay(minute)) }
    }
}

@Composable
private fun <T> ChoiceRow(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FieldRow(label, onClick = { open = true }) {
        Box {
            Text(value, color = MaterialTheme.colorScheme.primary)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        onClick = {
                            onSelect(option)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier,
    large: Boolean = false,
    lines: Int = 1,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint) },
        singleLine = lines == 1,
        maxLines = lines,
        textStyle = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier,
    )
}
