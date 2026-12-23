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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftmaster.app.R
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
    val monthDates = remember(currentMonth) { TimeUtils.monthGrid(currentMonth.atDay(1)) }
    // 개인 일정과 외부 일정을 한 목록으로 합쳐 그린다(개인 일정이 먼저).
    val entriesByDay = remember(events, systemEvents) {
        val zone = ZoneId.systemDefault()
        val merged = HashMap<Long, List<DayEntry>>()
        events.groupBy { it.epochDay }.forEach { (day, list) ->
            merged[day] = list.map { DayEntry(it.title, eventColor(it), it.startMinuteOfDay, it.endMinuteOfDay) }
        }
        systemEvents.forEach { (day, list) ->
            val date = LocalDate.ofEpochDay(day)
            merged[day] = merged[day].orEmpty() + list.map { event ->
                val (start, end) = event.minutesOn(date, zone)
                DayEntry(event.title, Color(event.color), start, end)
            }
        }
        merged
    }
    val visibleDates = when (viewMode) {
        CalendarViewMode.MONTH -> monthDates
        CalendarViewMode.YEAR -> remember(currentMonth.year) {
            val first = LocalDate.of(currentMonth.year, 1, 1)
            List(first.lengthOfYear()) { first.plusDays(it.toLong()) }
        }
        CalendarViewMode.WEEK -> weekDates
    }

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
        } else {
            sheetDate = date
        }
    }

    Column(modifier.fillMaxSize()) {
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
                onMonthClick = viewModel::openMonth,
            )
            // 월 보기는 근무가 없어도 날짜를 눌러 개인 일정을 넣을 수 있어야 한다.
            viewMode == CalendarViewMode.MONTH -> MonthGrid(
                dates = monthDates,
                month = currentMonth,
                assignmentsByDay = assignmentsByDay,
                entriesByDay = entriesByDay,
                shiftsById = shiftsById,
                paintShiftId = if (painting) paintShiftId else null,
                onDayClick = onDayClick,
                holidayName = viewModel::holidayName,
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
            events = events.filter { it.epochDay == date.toEpochDay() },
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

/**
 * Cuadrícula del mes: siete columnas (lunes a domingo) y una fila por semana. Cada celda resume
 * con barras de color los turnos del día.
 */
@Composable
private fun MonthGrid(
    dates: List<LocalDate>,
    month: YearMonth,
    assignmentsByDay: Map<Long, List<ShiftAssignment>>,
    entriesByDay: Map<Long, List<DayEntry>>,
    shiftsById: Map<Long, ShiftType>,
    paintShiftId: Long?,
    onDayClick: (LocalDate) -> Unit,
    holidayName: (LocalDate) -> String?,
) {
    val today = remember { LocalDate.now() }
    val weeks = remember(dates) { dates.chunked(7) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            (1..7).forEach { dayOfWeek ->
                Text(
                    text = TimeUtils.dayLetter(dayOfWeek),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        weeks.forEach { week ->
            // 일정·공휴일이 많은 주만 키워서 글자가 잘리지 않게 한다. sp 기준이라 큰 글꼴도 따라간다.
            val lines = week.maxOf { date ->
                val count = entriesByDay[date.toEpochDay()].orEmpty().size
                minOf(count, MAX_CELL_EVENTS + 1) + if (holidayName(date) != null) 1 else 0
            }
            val height = with(LocalDensity.current) { (36 + lines * 14).sp.toDp() }.coerceAtLeast(72.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                week.forEach { date ->
                    MonthCell(
                        date = date,
                        holiday = holidayName(date),
                        inMonth = YearMonth.from(date) == month,
                        isToday = date == today,
                        assignments = assignmentsByDay[date.toEpochDay()].orEmpty(),
                        shiftsById = shiftsById,
                        paintTarget = paintShiftId != null &&
                            assignmentsByDay[date.toEpochDay()].orEmpty()
                                .any { it.shiftTypeId == paintShiftId },
                        events = entriesByDay[date.toEpochDay()].orEmpty(),
                        onClick = { onDayClick(date) },
                        modifier = Modifier.weight(1f).height(height),
                    )
                }
            }
        }
        Spacer(Modifier.height(88.dp))
    }
}

@Composable
private fun MonthCell(
    date: LocalDate,
    holiday: String?,
    inMonth: Boolean,
    isToday: Boolean,
    assignments: List<ShiftAssignment>,
    shiftsById: Map<Long, ShiftType>,
    paintTarget: Boolean,
    events: List<DayEntry>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val bandColors = assignments.map { assignment ->
        shiftsById[assignment.shiftTypeId]?.colorArgb?.let { Color(it) } ?: Color(0xFF64748B)
    }
    val red = holiday != null || date.dayOfWeek == DayOfWeek.SUNDAY
    Surface(
        onClick = onClick,
        shape = shape,
        color = when {
            assignments.isNotEmpty() -> Color.Transparent
            isToday -> MaterialTheme.colorScheme.primaryContainer
            inMonth -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = modifier.then(
            if (paintTarget || isToday) {
                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
            } else {
                Modifier
            },
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            // 근무가 있는 날은 칸 전체를 근무 색으로 나눠 칠한다.
            Row(Modifier.fillMaxSize()) {
                bandColors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
            }
            // 날짜 → 근무 이름 → 공휴일·개인 일정 순으로 쌓아 서로 겹치지 않게 한다.
            Column(Modifier.fillMaxSize().padding(2.dp)) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    lineHeight = 14.sp,
                    fontWeight = if (isToday || assignments.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        red -> HolidayRed
                        assignments.isNotEmpty() -> contrastingTextColor(bandColors.first()).copy(alpha = 0.85f)
                        isToday -> MaterialTheme.colorScheme.primary
                        inMonth -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    // 근무 색 위에서도 빨간 날짜가 보이도록 흰 바탕을 깐다.
                    modifier = Modifier
                        .background(
                            if (red && assignments.isNotEmpty()) Color.White else Color.Transparent,
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 2.dp),
                )
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    assignments.forEachIndexed { index, assignment ->
                        Text(
                            text = shiftsById[assignment.shiftTypeId]?.name
                                ?: stringResource(R.string.unknown_shift),
                            style = MaterialTheme.typography.labelSmall,
                            lineHeight = 14.sp,
                            color = contrastingTextColor(bandColors[index]),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (holiday != null) HolidayLabel(holiday, Modifier.align(Alignment.CenterHorizontally))
                events.take(MAX_CELL_EVENTS).forEach { CellEvent(it) }
                if (events.size > MAX_CELL_EVENTS) {
                    Text(
                        text = "+${events.size - MAX_CELL_EVENTS}",
                        fontSize = 9.sp,
                        lineHeight = 12.sp,
                        color = Color(0xFF11181C),
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 3.dp),
                    )
                }
            }
        }
    }
}

private const val MAX_CELL_EVENTS = 2

/** 달력에 그리는 일정 한 건(개인·외부 공통). */
private data class DayEntry(val title: String, val color: Color, val startMinute: Int?, val endMinute: Int?)

/** 월간 칸의 일정 한 줄: 색 세로 바 + 옅은 배경의 제목. */
@Composable
private fun CellEvent(event: DayEntry) {
    val color = event.color
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 1.dp)
            .background(lerp(Color.White, color, 0.18f), RoundedCornerShape(3.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(10.dp).background(color))
        Text(
            text = event.title,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            color = Color(0xFF11181C),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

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
                        val leading = month.atDay(1).dayOfWeek.value - 1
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

private val HolidayRed = Color(0xFFDC2626)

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

/** Color de texto legible sobre un fondo de color arbitrario. */
private fun contrastingTextColor(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF11181C) else Color.White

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
                MaterialTheme.colorScheme.surface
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (holiday != null || date.dayOfWeek == DayOfWeek.SUNDAY) {
                        HolidayRed
                    } else if (isToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
