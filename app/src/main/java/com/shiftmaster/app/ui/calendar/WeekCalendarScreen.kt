package com.shiftmaster.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftmaster.app.R
import androidx.compose.ui.graphics.toArgb
import com.shiftmaster.app.calendar.holidayItems
import com.shiftmaster.app.calendar.expandEvents
import com.shiftmaster.app.calendar.ItemKind
import com.shiftmaster.app.calendar.CalendarItem
import com.shiftmaster.app.alarm.AlarmPlanner
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.ui.CalendarViewMode
import com.shiftmaster.app.ui.ShiftMasterViewModel
import com.shiftmaster.app.ui.components.ShiftChip
import com.shiftmaster.app.ui.components.ShiftColorDot
import com.shiftmaster.app.ui.components.rememberExactAlarmAllowed
import com.shiftmaster.app.ui.preset.PresetDialog
import com.shiftmaster.app.util.SystemSettings
import com.shiftmaster.app.util.TimeUtils
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Calendario interactivo con dos modos de vista:
 *
 *  - **Semana**: rejilla de siete columnas en pantallas anchas o lista vertical de días en estrechas.
 *  - **Mes**: cuadrícula mensual con un resumen de color por día.
 *
 * Además del flujo habitual (tocar un día abre la hoja de asignación), existe el **modo pintar**:
 * se elige un turno y basta con ir tocando los días para asignarlo (o quitarlo si ya estaba).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekCalendarScreen(viewModel: ShiftMasterViewModel, modifier: Modifier = Modifier) {
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val currentMonth by viewModel.currentMonth.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val shiftTypes by viewModel.shiftTypes.collectAsStateWithLifecycle()
    val assignments by viewModel.visibleAssignments.collectAsStateWithLifecycle()
    val events by viewModel.visibleEvents.collectAsStateWithLifecycle()
    val systemEvents by viewModel.systemEvents.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchHits by viewModel.searchHits.collectAsStateWithLifecycle()
    val prefs by viewModel.calendarPrefs.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshCalendars()
        onPauseOrDispose {}
    }
    val exactAlarmsAllowed = rememberExactAlarmAllowed()

    var sheetDate by remember { mutableStateOf<LocalDate?>(null) }
    var editingAssignment by remember { mutableStateOf<ShiftAssignment?>(null) }
    var paintMode by rememberSaveable { mutableStateOf(false) }
    var paintShiftId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showPresets by rememberSaveable { mutableStateOf(false) }

    val shiftsById = remember(shiftTypes) { shiftTypes.associateBy { it.id } }
    val assignmentsByDay = remember(assignments) { assignments.groupBy { it.epochDay } }
    val weekDates = remember(weekStart) { TimeUtils.weekDates(weekStart) }
    val monthDates = remember(currentMonth, prefs.firstDay) {
        TimeUtils.monthGrid(currentMonth.atDay(1), prefs.firstDay)
    }
    val visibleDates = when (viewMode) {
        CalendarViewMode.MONTH -> monthDates
        CalendarViewMode.YEAR -> remember(currentMonth.year) {
            val first = LocalDate.of(currentMonth.year, 1, 1)
            List(first.lengthOfYear()) { first.plusDays(it.toLong()) }
        }
        CalendarViewMode.WEEK -> weekDates
    }

    // 화면에 보이는 기간의 일정. 반복은 펼치고, 날짜별로 나뉜 외부 일정은 한 건으로 합친다.
    val gridDates = if (viewMode == CalendarViewMode.MONTH) monthDates else weekDates
    val items = remember(events, systemEvents, gridDates) {
        val zone = ZoneId.systemDefault()
        val personal = expandEvents(events, gridDates.first(), gridDates.last()).map {
            CalendarItem(
                it.event.title, eventColor(it.event).toArgb(), it.start, it.end, ItemKind.PERSONAL,
                it.event.startMinuteOfDay, it.event.endMinuteOfDay,
            )
        }
        val external = systemEvents.values.flatten().distinctBy { it.eventId to it.startMillis }.map {
            val range = it.dates(zone)
            CalendarItem(
                it.title, it.color, range.start, range.endInclusive, ItemKind.EXTERNAL,
                it.minutesOn(range.start, zone).first, it.minutesOn(range.endInclusive, zone).second,
            )
        }
        personal + external
    }
    val monthItems = remember(items, gridDates) {
        items + holidayItems(gridDates, HolidayRed.toArgb(), viewModel::holidayName)
    }
    val entriesByDay = remember(items, gridDates) {
        gridDates.associate { date ->
            date.toEpochDay() to items.filter { date >= it.start && date <= it.end }.map {
                DayEntry(
                    it.title, Color(it.color),
                    it.startMinute.takeIf { _ -> date == it.start }, it.endMinute.takeIf { _ -> date == it.end },
                )
            }
        }.filterValues { it.isNotEmpty() }
    }
    // 고른 날짜가 화면 밖이면 오늘, 그것도 없으면 첫날을 쓴다.
    var pickedDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val selected = LocalDate.ofEpochDay(pickedDay).let { picked ->
        val today = LocalDate.now()
        when {
            picked in gridDates -> picked
            today in gridDates -> today
            viewMode == CalendarViewMode.MONTH -> currentMonth.atDay(1)
            else -> weekStart
        }
    }
    var newEventDate by remember { mutableStateOf<LocalDate?>(null) }

    val periodMinutes = remember(visibleDates, assignments, shiftsById, viewMode, currentMonth) {
        visibleDates.sumOf { date ->
            if (viewMode == CalendarViewMode.MONTH && YearMonth.from(date) != currentMonth) {
                return@sumOf 0
            }
            assignmentsByDay[date.toEpochDay()].orEmpty().sumOf { assignment ->
                val shift = shiftsById[assignment.shiftTypeId] ?: return@sumOf 0
                if (shift.isRest) return@sumOf 0
                val start = AlarmPlanner.effectiveStartMinute(shift, assignment)
                val end = AlarmPlanner.effectiveEndMinute(shift, assignment)
                if (end <= start) end + 1440 - start else end - start
            }
        }
    }

    val painting = paintMode && paintShiftId != null

    /** Acción al tocar un día: pinta el turno seleccionado o abre la hoja de asignación. */
    val onDayClick: (LocalDate) -> Unit = { date ->
        val shiftId = paintShiftId
        if (paintMode && shiftId != null) {
            viewModel.paintShift(date, shiftId)
        } else if (viewMode != CalendarViewMode.MONTH || date == selected) {
            sheetDate = date
        }
        // 월간에서는 처음 누르면 선택, 다시 누르면 그날의 화면을 연다.
        pickedDay = date.toEpochDay()
    }

    Box(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    stringResource(
                        when (viewMode) {
                            CalendarViewMode.WEEK -> R.string.calendar_title
                            CalendarViewMode.MONTH -> R.string.calendar_title_month
                            CalendarViewMode.YEAR -> R.string.calendar_title_year
                        },
                    ),
                )
            },
            actions = {
                IconButton(
                    onClick = {
                        viewModel.openSearch()
                        showSearch = true
                    },
                ) { Icon(Icons.Filled.Search, stringResource(R.string.search_title)) }
                TextButton(onClick = { showPresets = true }) {
                    Text(stringResource(R.string.preset_title))
                }
                TextButton(onClick = viewModel::goToToday) {
                    Text(stringResource(R.string.calendar_today))
                }
            },
        )

        if (!exactAlarmsAllowed) {
            ExactAlarmWarning()
        }

        CalendarControls(
            viewMode = viewMode,
            onViewModeChange = viewModel::setViewMode,
            paintMode = paintMode,
            onTogglePaint = {
                paintMode = !paintMode
                if (!paintMode) paintShiftId = null
            },
        )

        if (paintMode && viewMode != CalendarViewMode.YEAR) {
            if (shiftTypes.isEmpty()) {
                Text(
                    text = stringResource(R.string.calendar_paint_no_types),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                PaintPalette(
                    shiftTypes = shiftTypes,
                    selectedId = paintShiftId,
                    onSelect = { id -> paintShiftId = if (paintShiftId == id) null else id },
                )
                Text(
                    text = stringResource(R.string.calendar_paint_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
        }

        val mode = viewMode
        CalendarNavigator(
            title = when (mode) {
                CalendarViewMode.WEEK -> TimeUtils.formatWeekRange(weekStart)
                CalendarViewMode.MONTH -> TimeUtils.formatMonthYear(currentMonth.atDay(1))
                CalendarViewMode.YEAR -> stringResource(R.string.calendar_year_value, currentMonth.year)
            },
            subtitle = stringResource(
                when (mode) {
                    CalendarViewMode.WEEK -> R.string.calendar_hours_total
                    CalendarViewMode.MONTH -> R.string.calendar_month_hours_total
                    CalendarViewMode.YEAR -> R.string.calendar_year_hours_total
                },
                TimeUtils.formatDuration(periodMinutes),
            ),
            prevDescription = stringResource(
                when (mode) {
                    CalendarViewMode.WEEK -> R.string.calendar_prev_week
                    CalendarViewMode.MONTH -> R.string.calendar_prev_month
                    CalendarViewMode.YEAR -> R.string.calendar_prev_year
                },
            ),
            nextDescription = stringResource(
                when (mode) {
                    CalendarViewMode.WEEK -> R.string.calendar_next_week
                    CalendarViewMode.MONTH -> R.string.calendar_next_month
                    CalendarViewMode.YEAR -> R.string.calendar_next_year
                },
            ),
            onPrevious = {
                when (mode) {
                    CalendarViewMode.WEEK -> viewModel.moveWeek(-1)
                    CalendarViewMode.MONTH -> viewModel.moveMonth(-1)
                    CalendarViewMode.YEAR -> viewModel.moveYear(-1)
                }
            },
            onNext = {
                when (mode) {
                    CalendarViewMode.WEEK -> viewModel.moveWeek(1)
                    CalendarViewMode.MONTH -> viewModel.moveMonth(1)
                    CalendarViewMode.YEAR -> viewModel.moveYear(1)
                }
            },
        )

        when {
            viewMode == CalendarViewMode.YEAR -> YearGrid(
                year = currentMonth.year,
                assignmentsByDay = assignmentsByDay,
                shiftsById = shiftsById,
                holidayName = viewModel::holidayName,
                firstDay = prefs.firstDay,
                onMonthClick = viewModel::openMonth,
            )
            // 월 보기는 근무가 없어도 날짜를 눌러 개인 일정을 넣을 수 있어야 한다.
            viewMode == CalendarViewMode.MONTH -> MonthGrid(
                dates = monthDates,
                month = currentMonth,
                prefs = prefs,
                selected = selected,
                assignmentsByDay = assignmentsByDay,
                items = monthItems,
                shiftsById = shiftsById,
                paintShiftId = if (painting) paintShiftId else null,
                onDayClick = onDayClick,
            )
            shiftTypes.isEmpty() && entriesByDay.isEmpty() -> EmptyState(onChoosePreset = { showPresets = true })
            else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val wideLayout = maxWidth >= 720.dp
                if (wideLayout) {
                    WideWeekGrid(
                        entriesByDay = entriesByDay,
                        holidayName = viewModel::holidayName,
                        alarmAllowed = viewModel::alarmAllowed,
                        weekDates = weekDates,
                        assignmentsByDay = assignmentsByDay,
                        shiftsById = shiftsById,
                        onAddToDay = { sheetDate = it },
                        onOpenAssignment = { editingAssignment = it },
                        onDayClick = onDayClick,
                    )
                } else {
                    CompactWeekList(
                        entriesByDay = entriesByDay,
                        holidayName = viewModel::holidayName,
                        alarmAllowed = viewModel::alarmAllowed,
                        weekDates = weekDates,
                        assignmentsByDay = assignmentsByDay,
                        shiftsById = shiftsById,
                        onAddToDay = { sheetDate = it },
                        onOpenAssignment = { editingAssignment = it },
                        onDayClick = onDayClick,
                    )
                }
            }
        }
    }

    if (viewMode != CalendarViewMode.YEAR) {
        Surface(
            onClick = { newEventDate = selected },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
            shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.event_add_on, selected.monthValue, selected.dayOfMonth),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
            )
        }
    }
    }

    newEventDate?.let { date ->
        EventEditor(
            event = PersonalEvent(epochDay = date.toEpochDay(), title = ""),
            onDismiss = { newEventDate = null },
            onSave = {
                viewModel.savePersonalEvent(it)
                newEventDate = null
            },
            onDelete = { newEventDate = null },
        )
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

    if (showSearch) {
        SearchDialog(
            query = searchQuery,
            hits = searchHits,
            onQueryChange = viewModel::setSearchQuery,
            onPick = {
                viewModel.goToDate(it)
                showSearch = false
            },
            onDismiss = { showSearch = false },
        )
    }

    sheetDate?.let { date ->
        AssignmentSheet(
            date = date,
            shiftTypes = shiftTypes,
            assigned = assignmentsByDay[date.toEpochDay()].orEmpty(),
            shiftsById = shiftsById,
            events = expandEvents(events, date, date).map { it.event },
            externalEvents = systemEvents[date.toEpochDay()].orEmpty(),
            onSaveEvent = viewModel::savePersonalEvent,
            onDeleteEvent = viewModel::deletePersonalEvent,
            onDismiss = { sheetDate = null },
            onAdd = { shiftTypeId, repeatWeekly ->
                viewModel.assignShift(date, shiftTypeId, repeatWeekly)
            },
            onEdit = { assignment ->
                sheetDate = null
                editingAssignment = assignment
            },
            onToggleMute = { assignment ->
                viewModel.updateAssignment(
                    assignment.copy(alarmsMuted = !assignment.alarmsMuted, customized = true),
                )
                sheetDate = null
            },
            onRemove = { assignment, removePattern ->
                viewModel.removeAssignment(assignment, removePattern)
                sheetDate = null
            },
        )
    }

    editingAssignment?.let { assignment ->
        val shift = shiftsById[assignment.shiftTypeId]
        if (shift == null) {
            editingAssignment = null
        } else {
            AssignmentEditDialog(
                assignment = assignment,
                shift = shift,
                onDismiss = { editingAssignment = null },
                onSave = { updated ->
                    viewModel.updateAssignment(updated)
                    editingAssignment = null
                },
                onRemove = { removePattern ->
                    viewModel.removeAssignment(assignment, removePattern)
                    editingAssignment = null
                },
            )
        }
    }
}

/** Selector de modo de vista (semana/mes) y conmutador del modo pintar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarControls(
    viewMode: CalendarViewMode,
    onViewModeChange: (CalendarViewMode) -> Unit,
    paintMode: Boolean,
    onTogglePaint: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SingleChoiceSegmentedButtonRow {
            SegmentedButton(
                selected = viewMode == CalendarViewMode.WEEK,
                onClick = { onViewModeChange(CalendarViewMode.WEEK) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                label = { Text(stringResource(R.string.calendar_view_week)) },
            )
            SegmentedButton(
                selected = viewMode == CalendarViewMode.MONTH,
                onClick = { onViewModeChange(CalendarViewMode.MONTH) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                label = { Text(stringResource(R.string.calendar_view_month)) },
            )
            SegmentedButton(
                selected = viewMode == CalendarViewMode.YEAR,
                onClick = { onViewModeChange(CalendarViewMode.YEAR) },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                label = { Text(stringResource(R.string.calendar_view_year)) },
            )
        }
        Spacer(Modifier.weight(1f))
        if (viewMode != CalendarViewMode.YEAR) FilterChip(
            selected = paintMode,
            onClick = onTogglePaint,
            label = { Text(stringResource(R.string.calendar_paint)) },
            leadingIcon = {
                Icon(
                    imageVector = if (paintMode) Icons.Filled.Check else Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            },
        )
    }
}

/** Paleta horizontal para elegir el turno que se va a «pintar» sobre los días. */
@Composable
private fun PaintPalette(
    shiftTypes: List<ShiftType>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.calendar_paint_pick),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            shiftTypes.forEach { shift ->
                FilterChip(
                    selected = shift.id == selectedId,
                    onClick = { onSelect(shift.id) },
                    label = { Text(shift.name) },
                    leadingIcon = { ShiftColorDot(colorArgb = shift.colorArgb, size = 12.dp) },
                )
            }
        }
    }
}

@Composable
private fun CalendarNavigator(
    title: String,
    subtitle: String,
    prevDescription: String,
    nextDescription: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevious) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = prevDescription,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = nextDescription,
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun WideWeekGrid(
    holidayName: (LocalDate) -> String?,
    alarmAllowed: (ShiftType, LocalDate) -> Boolean,
    weekDates: List<LocalDate>,
    assignmentsByDay: Map<Long, List<ShiftAssignment>>,
    entriesByDay: Map<Long, List<DayEntry>>,
    shiftsById: Map<Long, ShiftType>,
    onAddToDay: (LocalDate) -> Unit,
    onOpenAssignment: (ShiftAssignment) -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        weekDates.forEach { date ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                DayHeader(
                    date = date,
                    holiday = holidayName(date),
                    isToday = date == today,
                    onClick = { onDayClick(date) },
                )
                Spacer(Modifier.height(8.dp))
                assignmentsByDay[date.toEpochDay()].orEmpty().forEach { assignment ->
                    ShiftChip(
                        shift = shiftsById[assignment.shiftTypeId],
                        assignment = assignment,
                        onClick = { onOpenAssignment(assignment) },
                        alarmAllowed = shiftsById[assignment.shiftTypeId]?.let { alarmAllowed(it, date) } == true,
                        modifier = Modifier.padding(bottom = 6.dp),
                        showWeekdayHeader = true,
                    )
                }
                entriesByDay[date.toEpochDay()].orEmpty().forEach { event ->
                    EventLine(event, onClick = { onAddToDay(date) }, modifier = Modifier.padding(bottom = 6.dp))
                }
                OutlinedButton(
                    onClick = { onAddToDay(date) },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CompactWeekList(
    holidayName: (LocalDate) -> String?,
    alarmAllowed: (ShiftType, LocalDate) -> Boolean,
    weekDates: List<LocalDate>,
    assignmentsByDay: Map<Long, List<ShiftAssignment>>,
    entriesByDay: Map<Long, List<DayEntry>>,
    shiftsById: Map<Long, ShiftType>,
    onAddToDay: (LocalDate) -> Unit,
    onOpenAssignment: (ShiftAssignment) -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(weekDates, key = { it.toEpochDay() }) { date ->
            val dayAssignments = assignmentsByDay[date.toEpochDay()].orEmpty()
            DayCard(
                date = date,
                holiday = holidayName(date),
                alarmAllowed = alarmAllowed,
                isToday = date == today,
                assignments = dayAssignments,
                events = entriesByDay[date.toEpochDay()].orEmpty(),
                shiftsById = shiftsById,
                onAdd = { onAddToDay(date) },
                onOpenAssignment = onOpenAssignment,
                onClick = { onDayClick(date) },
            )
        }
    }
}

/** 주 보기의 일정 한 건(개인·외부 공통). */
private data class DayEntry(val title: String, val color: Color, val startMinute: Int?, val endMinute: Int?)

/** 주 보기의 일정 한 줄: 색 점 + 시간 + 제목. */
@Composable
private fun EventLine(event: DayEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val time = if (event.startMinute == null && event.endMinute == null) {
        null
    } else {
        event.startMinute?.let { TimeUtils.formatMinuteOfDay(it) }.orEmpty() +
            event.endMinute?.let { "–" + TimeUtils.formatMinuteOfDay(it) }.orEmpty()
    }
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(event.color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
            text = listOfNotNull(event.title, time).joinToString(" "),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 12개월 미니 달력(3열). 달을 누르면 월간 보기로 연다. */
@Composable
private fun YearGrid(
    year: Int,
    assignmentsByDay: Map<Long, List<ShiftAssignment>>,
    shiftsById: Map<Long, ShiftType>,
    holidayName: (LocalDate) -> String?,
    firstDay: DayOfWeek,
    onMonthClick: (YearMonth) -> Unit,
) {
    val today = remember { LocalDate.now() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (1..12).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { monthNumber ->
                    val month = YearMonth.of(year, monthNumber)
                    Column(Modifier.weight(1f).clickable { onMonthClick(month) }) {
                        Text(
                            text = stringResource(R.string.calendar_mini_month, monthNumber),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val leading = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
                        val cells = List(42) { index ->
                            val day = index - leading + 1
                            if (day in 1..month.lengthOfMonth()) month.atDay(day) else null
                        }
                        cells.chunked(7).forEach { week ->
                            Row {
                                week.forEach { date ->
                                    val color = date
                                        ?.let { assignmentsByDay[it.toEpochDay()]?.firstOrNull() }
                                        ?.let { shiftsById[it.shiftTypeId]?.colorArgb }
                                    MiniDay(
                                        date = date,
                                        shiftColor = color,
                                        holiday = date != null && holidayName(date) != null,
                                        isToday = date == today,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(88.dp))
    }
}

@Composable
private fun MiniDay(date: LocalDate?, shiftColor: Int?, holiday: Boolean, isToday: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .height(18.dp)
            .background(shiftColor?.let { Color(it).copy(alpha = 0.35f) } ?: Color.Transparent, shape)
            .then(if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (date != null) {
            val red = holiday || date.dayOfWeek == DayOfWeek.SUNDAY
            Text(
                text = date.dayOfMonth.toString(),
                fontSize = 9.sp,
                maxLines = 1,
                fontWeight = if (isToday || holiday) FontWeight.Bold else FontWeight.Normal,
                color = if (red) HolidayRed else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun HolidayLabel(name: String, modifier: Modifier = Modifier) {
    Text(
        text = name,
        style = MaterialTheme.typography.labelSmall,
        color = HolidayRed,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(3.dp))
            .padding(horizontal = 2.dp),
    )
}

@Composable
private fun DayCard(
    date: LocalDate,
    holiday: String?,
    alarmAllowed: (ShiftType, LocalDate) -> Boolean,
    isToday: Boolean,
    assignments: List<ShiftAssignment>,
    events: List<DayEntry>,
    shiftsById: Map<Long, ShiftType>,
    onAdd: () -> Unit,
    onOpenAssignment: (ShiftAssignment) -> Unit,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isToday) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isToday) 2.dp else 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.width(52.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = TimeUtils.dayLetter(date.dayOfWeek.value),
                    style = MaterialTheme.typography.labelMedium,
                    color = dayColor(date.dayOfWeek, false, MaterialTheme.colorScheme.onSurfaceVariant),
                )
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = dayColor(
                        date.dayOfWeek, holiday != null,
                        if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    ),
                )
                if (holiday != null) {
                    Text(
                        text = holiday,
                        style = MaterialTheme.typography.labelSmall,
                        color = HolidayRed,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (assignments.isEmpty()) {
                    Text(
                        text = stringResource(R.string.calendar_no_shifts),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                } else {
                    assignments.forEach { assignment ->
                        ShiftChip(
                            shift = shiftsById[assignment.shiftTypeId],
                            assignment = assignment,
                            onClick = { onOpenAssignment(assignment) },
                            alarmAllowed = shiftsById[assignment.shiftTypeId]?.let { alarmAllowed(it, date) } == true,
                            showWeekdayHeader = true,
                        )
                    }
                }
                events.forEach { event -> EventLine(event, onClick = onAdd) }
            }
            IconButton(onClick = onAdd) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.calendar_add_shift),
                )
            }
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate, holiday: String?, isToday: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = TimeUtils.dayLetter(date.dayOfWeek.value),
            style = MaterialTheme.typography.labelMedium,
            color = dayColor(date.dayOfWeek, false, MaterialTheme.colorScheme.onSurfaceVariant),
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = if (isToday) {
                    MaterialTheme.colorScheme.onPrimary
                } else if (holiday != null || date.dayOfWeek == DayOfWeek.SUNDAY) {
                    HolidayRed
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        if (holiday != null) HolidayLabel(holiday)
    }
}

@Composable
private fun ExactAlarmWarning() {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.AlarmOff, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.settings_exact_alarms_desc),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { SystemSettings.openExactAlarmSettings(context) }) {
                Text(stringResource(R.string.settings_grant))
            }
        }
    }
}

@Composable
private fun EmptyState(onChoosePreset: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.calendar_empty_hint),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onChoosePreset) {
            Text(stringResource(R.string.preset_open))
        }
    }
}
