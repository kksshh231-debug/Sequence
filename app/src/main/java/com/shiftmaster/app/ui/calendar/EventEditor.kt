package com.shiftmaster.app.ui.calendar

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.shiftmaster.app.R
import com.shiftmaster.app.calendar.DeviceCalendar
import com.shiftmaster.app.calendar.RepeatRule
import com.shiftmaster.app.calendar.TitleEntry
import com.shiftmaster.app.calendar.suggestTitles
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.ui.EditorState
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
private fun reminderLabel(minutes: Int?, allDay: Boolean, external: Boolean): String = when {
    allDay && external && minutes == 0 -> stringResource(R.string.reminder_midnight)
    allDay && external && minutes == 900 -> stringResource(R.string.reminder_day_before)
    minutes != null && (minutes !in listOf(0, 10, 30, 60, 1440) || allDay && external && minutes != 0) -> stringResource(R.string.reminder_custom, minutes)
    else -> stringResource(
    when (minutes) {
        null -> R.string.reminder_none
        0 -> if (allDay) R.string.reminder_same_day else R.string.reminder_at_start
        10 -> R.string.reminder_10m
        30 -> R.string.reminder_30m
        60 -> R.string.reminder_1h
        else -> if (allDay) R.string.reminder_day_before else R.string.reminder_1d
    },
    )
}

/** 새 일정·일정 수정 화면. 반복 일정은 전체가 함께 바뀐다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventEditor(
    state: EditorState,
    titleHistory: List<TitleEntry>,
    calendars: List<DeviceCalendar>,
    canReadCalendars: Boolean,
    onCalendarsGranted: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (PersonalEvent, Long?) -> Unit,
    onDelete: () -> Unit,
) {
    val event = state.event
    val existing = state.systemEventId != null || event.id != 0L
    var calendarId by remember { mutableStateOf(state.calendarId) }
    val external = calendarId != null
    var confirmDelete by remember { mutableStateOf(false) }
    val withWrite = rememberCalendarWriteGate()
    var titleField by remember { mutableStateOf(TextFieldValue(event.title, TextRange(event.title.length))) }
    val title = titleField.text
    var titleFocused by remember { mutableStateOf(false) }
    var suggestionPicked by remember { mutableStateOf(false) }
    val suggestions = remember(titleHistory, title) { suggestTitles(titleHistory, title) }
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

    fun save() {
        val form = event.copy(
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
        )
        val target = calendarId
        if (target == null) onSave(form, null) else withWrite { onSave(form, target) }
    }

    // 키보드가 열려 있으면 입력 중인 줄이 알약 버튼에 가리지 않게 스크롤 영역을 줄인다.
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // 별도 창을 쓰지 않고 Activity 안에 덮어 그린다. Activity의 인셋은 내비게이션 바·키보드를 정확히 알려 준다.
    BackHandler(onBack = onDismiss)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxSize().zIndex(10f),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = if (keyboardOpen) 76.dp else 0.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 104.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(if (existing) R.string.event_edit else R.string.event_new),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    if (existing) {
                        IconButton(onClick = { if (external) confirmDelete = true else onDelete() }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                }

                FormCard {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TitleField(
                            value = titleField,
                            onValueChange = {
                                // 커서만 옮긴 경우에는 닫은 목록을 다시 열지 않는다.
                                if (it.text != title) suggestionPicked = false
                                titleField = it
                            },
                            modifier = Modifier.weight(1f).onFocusChanged { titleFocused = it.isFocused },
                        )
                        // 외부 일정의 색은 캘린더 색을 따른다.
                        if (!external) {
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { showColors = true }
                                    .semantics { contentDescription = colorLabel }
                                    .padding(12.dp)
                                    .background(Color(android.graphics.Color.parseColor(colorHex)), CircleShape),
                            )
                        }
                    }
                }
                if (titleFocused && !suggestionPicked && suggestions.isNotEmpty()) {
                    TitleSuggestions(suggestions) { picked ->
                        titleField = TextFieldValue(picked, TextRange(picked.length))
                        suggestionPicked = true
                    }
                }
                Spacer(Modifier.height(12.dp))

                FormCard {
                    IconRow(Icons.Outlined.Schedule, null) {
                        Text(
                            stringResource(R.string.editor_all_day),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = allDay,
                            onCheckedChange = {
                                allDay = it
                                val dayBefore = if (external) 900 else 1440
                                if (it && reminder != null) reminder = if (reminder == 1440 || reminder == 900) dayBefore else 0
                                if (!it && reminder == 900) reminder = 1440
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DateTimeColumn(
                            stringResource(R.string.editor_start), startDate, start.takeIf { !allDay },
                            onDate = { picking = Picking.START_DATE }, onTime = { picking = Picking.START_TIME },
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        DateTimeColumn(
                            stringResource(R.string.editor_end), endDate, end.takeIf { !allDay },
                            onDate = { picking = Picking.END_DATE }, onTime = { picking = Picking.END_TIME },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (timeOrderWrong) {
                        Text(
                            stringResource(R.string.event_time_order),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    Divider()
                    IconRow(Icons.Outlined.LocationOn, stringResource(R.string.event_location), verticalPadding = 0) {
                        PlainField(location, { location = it }, stringResource(R.string.event_location), Modifier.weight(1f))
                    }
                    Divider()
                    CalendarRow(
                        calendarId = calendarId,
                        localColor = Color(android.graphics.Color.parseColor(colorHex)),
                        calendars = calendars,
                        // 저장한 일정은 다른 저장소로 옮기지 않는다.
                        enabled = !existing,
                        canRead = canReadCalendars,
                        onCalendarsGranted = onCalendarsGranted,
                        onSelect = {
                            // 종일 알림의 "전날 오전 9시"는 저장소마다 분 값이 다르다.
                            if (allDay && reminder == 1440 && it != null) reminder = 900
                            if (allDay && reminder == 900 && it == null) reminder = 1440
                            calendarId = it
                        },
                    )
                    Divider()
                    ChoiceRow(
                        icon = Icons.Outlined.NotificationsNone,
                        label = stringResource(R.string.event_reminder),
                        value = if (reminder == null) {
                            stringResource(R.string.editor_no_reminder)
                        } else {
                            reminderLabel(reminder, allDay, external)
                        },
                        options = when {
                            !allDay -> listOf(null, 0, 10, 30, 60, 1440)
                            external -> listOf(null, 0, 900)
                            else -> listOf(null, 0, 1440)
                        },
                        optionLabel = { reminderLabel(it, allDay, external) },
                        onSelect = {
                            reminder = it
                            if (it != null && Build.VERSION.SDK_INT >= 33 && !context.hasNotificationPermission()) {
                                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    )
                    Divider()
                    ChoiceRow(
                        icon = Icons.Outlined.Repeat,
                        label = stringResource(R.string.event_repeat),
                        value = if (rule == null) stringResource(R.string.editor_no_repeat) else repeatLabel(rule),
                        options = listOf<RepeatRule?>(null) + RepeatRule.entries,
                        optionLabel = { repeatLabel(it) },
                        onSelect = { rule = it },
                    )
                    Divider()
                    IconRow(Icons.AutoMirrored.Outlined.Notes, stringResource(R.string.event_memo), verticalPadding = 0) {
                        PlainField(memo, { memo = it }, stringResource(R.string.event_memo), Modifier.weight(1f), lines = 8)
                    }
                }
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                if (existing && event.repeatRule != null) {
                    Text(
                        stringResource(R.string.event_series_note),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp, start = 8.dp),
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(50),
                shadowElevation = 8.dp,
                // 어두운 테마에서는 그림자가 안 보여 테두리로 카드와 구분한다.
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(bottom = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss, modifier = Modifier.height(52.dp).widthIn(min = 120.dp)) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    VerticalDivider(Modifier.height(20.dp), color = MaterialTheme.colorScheme.outline)
                    TextButton(
                        enabled = title.isNotBlank() && !timeOrderWrong && !state.busy,
                        onClick = { save() },
                        modifier = Modifier.height(52.dp).widthIn(min = 120.dp),
                    ) { Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    if (showColors && !external) {
        AlertDialog(
            onDismissRequest = { showColors = false },
            confirmButton = {
                TextButton(onClick = { showColors = false }) { Text(stringResource(R.string.action_close)) }
            },
            text = { Column { EventColorPicker(selected = colorHex, onSelect = { colorHex = it; showColors = false }) } },
        )
    }

    if (confirmDelete) {
        DeleteSystemEventDialog(
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                withWrite(onDelete)
            },
        )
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
private fun Divider() = HorizontalDivider(
    modifier = Modifier.padding(horizontal = 20.dp),
    color = MaterialTheme.colorScheme.outlineVariant,
)

@Composable
private fun FormCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** 왼쪽에 아이콘을 둔 상세 항목 한 줄. */
@Composable
private fun IconRow(
    icon: ImageVector,
    label: String?,
    onClick: (() -> Unit)? = null,
    verticalPadding: Int = 8,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = verticalPadding.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        content()
    }
}

@Composable
private fun DateTimeColumn(
    label: String,
    date: LocalDate,
    minute: Int?,
    onDate: () -> Unit,
    onTime: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            TimeUtils.formatDayWithWeekday(date),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = label, onClick = onDate)
                .padding(horizontal = 8.dp, vertical = 10.dp),
        )
        if (minute != null) {
            Text(
                TimeUtils.formatAmPmTime(minute),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = label, onClick = onTime)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    icon: ImageVector,
    label: String,
    value: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    IconRow(icon, label, onClick = { open = true }) {
        Box {
            Text(value, style = MaterialTheme.typography.bodyLarge)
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

/** 테두리 없는 입력칸. 줄의 위아래 여백까지 눌러도 입력이 시작된다. */
@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier,
    lines: Int = 1,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = lines == 1,
        maxLines = lines,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier,
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                if (value.isEmpty()) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
                field()
            }
        },
    )
}

/** 커서 위치를 다룰 수 있는 제목 입력칸. 추천을 고르면 커서를 끝에 둔다. */
@Composable
private fun TitleField(value: TextFieldValue, onValueChange: (TextFieldValue) -> Unit, modifier: Modifier) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.editor_title_hint)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier,
    )
}

/** 저장 위치 선택. 개인 일정이거나 쓰기 가능한 시스템(구글) 캘린더. */
@Composable
private fun CalendarRow(
    calendarId: Long?,
    localColor: Color,
    calendars: List<DeviceCalendar>,
    enabled: Boolean,
    canRead: Boolean,
    onCalendarsGranted: () -> Unit,
    onSelect: (Long?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.all { granted -> granted }) onCalendarsGranted()
    }
    val local = stringResource(R.string.event_calendar_local)
    val current = calendars.firstOrNull { it.id == calendarId }
    IconRow(Icons.Outlined.Event, stringResource(R.string.event_calendar), onClick = if (enabled) ({ open = true }) else null) {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (calendarId == null) local else current?.displayName.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val dot = if (calendarId == null) localColor else current?.let { Color(it.color) }
                if (dot != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(10.dp).background(dot, CircleShape))
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text(local) },
                    onClick = {
                        onSelect(null)
                        open = false
                    },
                )
                calendars.forEach { calendar ->
                    DropdownMenuItem(
                        leadingIcon = { Box(Modifier.size(10.dp).background(Color(calendar.color), CircleShape)) },
                        text = {
                            Column {
                                Text(calendar.displayName)
                                Text(calendar.accountName, style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        onClick = {
                            onSelect(calendar.id)
                            open = false
                        },
                    )
                }
                if (!canRead) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.event_calendar_allow)) },
                        onClick = {
                            open = false
                            permissions.launch(CALENDAR_PERMISSIONS)
                        },
                    )
                }
            }
        }
    }
}
