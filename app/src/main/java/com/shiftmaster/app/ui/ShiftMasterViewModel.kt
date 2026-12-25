package com.shiftmaster.app.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shiftmaster.app.R
import com.shiftmaster.app.ShiftMasterApplication
import com.shiftmaster.app.alarm.AlarmEvent
import com.shiftmaster.app.alarm.AlarmPlanner
import com.shiftmaster.app.alarm.AlarmPolicy
import com.shiftmaster.app.calendar.AppThemeMode
import com.shiftmaster.app.calendar.CellBorderStyle
import com.shiftmaster.app.calendar.DeviceCalendar
import com.shiftmaster.app.calendar.EventTextScale
import com.shiftmaster.app.calendar.LunarMode
import com.shiftmaster.app.calendar.MonthCellStyle
import com.shiftmaster.app.calendar.RepeatRule
import com.shiftmaster.app.calendar.SearchHit
import com.shiftmaster.app.calendar.ShiftLabelMode
import com.shiftmaster.app.calendar.SystemEvent
import com.shiftmaster.app.calendar.SystemEventDraft
import com.shiftmaster.app.calendar.TitleEntry
import com.shiftmaster.app.calendar.copyEntry
import com.shiftmaster.app.calendar.defaultSelection
import com.shiftmaster.app.calendar.groupByDay
import com.shiftmaster.app.calendar.planUpdate
import com.shiftmaster.app.calendar.repeatOf
import com.shiftmaster.app.calendar.searchEvents
import com.shiftmaster.app.calendar.titleCalendarIds
import com.shiftmaster.app.calendar.titleEntries
import com.shiftmaster.app.calendar.toRRule
import com.shiftmaster.app.data.AppliedPreset
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.data.WeeklyPattern
import com.shiftmaster.app.export.IcsEvent
import com.shiftmaster.app.export.IcsExporter
import com.shiftmaster.app.export.IcsShare
import com.shiftmaster.app.shift.PresetException
import com.shiftmaster.app.shift.ShiftCategory
import com.shiftmaster.app.shift.ShiftPreset
import com.shiftmaster.app.ui.components.labelRes
import com.shiftmaster.app.util.TimeUtils
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Modo de visualización del calendario: por semanas o por meses. */
enum class CalendarViewMode { WEEK, MONTH, YEAR }

/** 시스템 캘린더 연동 상태. [revision]이 바뀌면 일정을 다시 조회한다. */
data class CalendarLink(
    val enabled: Boolean,
    val canRead: Boolean = false,
    val calendars: List<DeviceCalendar> = emptyList(),
    val selected: Set<Long> = emptySet(),
    val revision: Int = 0,
)

/** 달력 표시 설정. */
data class CalendarPrefs(
    val cellStyle: MonthCellStyle = MonthCellStyle.CALM_PILL,
    val labelMode: ShiftLabelMode = ShiftLabelMode.FULL,
    val lunarMode: LunarMode = LunarMode.ALL,
    val borderStyle: CellBorderStyle = CellBorderStyle.SUBTLE,
    val eventScale: EventTextScale = EventTextScale.NORMAL,
    val weekendHighlight: Boolean = true,
    val weekStartsMonday: Boolean = false,
) {
    val firstDay: DayOfWeek get() = if (weekStartsMonday) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
}

/** 일정 편집 화면의 상태. [calendarId]가 `null`이면 개인 일정. */
data class EditorState(
    val event: PersonalEvent,
    val calendarId: Long? = null,
    val systemEventId: Long? = null,
    val originalRRule: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
)

/** 프리셋 동기화·가져오기의 진행 상태와 결과 문구. */
data class PresetStatus(val busy: Boolean = false, val message: String? = null, val isError: Boolean = false)

/**
 * ViewModel único de la aplicación.
 *
 * Expone el estado del calendario, los turnos configurados y las próximas alarmas, y concentra
 * todas las acciones de escritura. Después de cada cambio relevante se recalcula el plan de
 * alarmas para que la programación del sistema siempre refleje la configuración actual.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShiftMasterViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ShiftMasterApplication
    private val repository = app.repository
    private val coordinator = app.alarmCoordinator

    private val _themeMode = MutableStateFlow(app.settings.themeMode)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        app.settings.themeMode = mode
        _themeMode.value = mode
    }

    private val _prefs = MutableStateFlow(
        app.settings.run {
            CalendarPrefs(monthCellStyle, shiftLabelMode, lunarMode, cellBorderStyle, eventTextScale, weekendHighlight, weekStartsMonday)
        },
    )
    val calendarPrefs: StateFlow<CalendarPrefs> = _prefs.asStateFlow()

    fun setCalendarPrefs(prefs: CalendarPrefs) {
        app.settings.run {
            monthCellStyle = prefs.cellStyle
            shiftLabelMode = prefs.labelMode
            lunarMode = prefs.lunarMode
            cellBorderStyle = prefs.borderStyle
            eventTextScale = prefs.eventScale
            weekendHighlight = prefs.weekendHighlight
            weekStartsMonday = prefs.weekStartsMonday
        }
        val weekChanged = prefs.weekStartsMonday != _prefs.value.weekStartsMonday
        _prefs.value = prefs
        // 보고 있던 주의 가운데 날이 든 주로 다시 맞춘다.
        if (weekChanged) _weekStart.value = weekStartOf(_weekStart.value.plusDays(3))
    }

    private fun weekStartOf(date: LocalDate) = TimeUtils.startOfWeek(date, _prefs.value.firstDay)

    private val _weekStart = MutableStateFlow(weekStartOf(LocalDate.now()))
    val weekStart: StateFlow<LocalDate> = _weekStart.asStateFlow()

    private val _month = MutableStateFlow(YearMonth.from(LocalDate.now()))
    val currentMonth: StateFlow<YearMonth> = _month.asStateFlow()

    private val _viewMode = MutableStateFlow(app.settings.viewMode)
    val viewMode: StateFlow<CalendarViewMode> = _viewMode.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    /** Se incrementa tras cada escritura para forzar el recálculo de las consultas derivadas. */
    private val revision = MutableStateFlow(0)

    val shiftTypes: StateFlow<List<ShiftType>> = repository.observeShiftTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val patterns: StateFlow<List<WeeklyPattern>> = repository.observePatterns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Asignaciones del periodo visible (semana o mes), con un día de margen a cada lado. */
    val visibleAssignments: StateFlow<List<ShiftAssignment>> =
        combine(_weekStart, _month, _viewMode, revision, _prefs) { start, month, mode, _, prefs ->
            when (mode) {
                CalendarViewMode.WEEK -> start.minusDays(1) to start.plusDays(7)
                CalendarViewMode.MONTH -> {
                    val grid = TimeUtils.monthGrid(month.atDay(1), prefs.firstDay)
                    grid.first().minusDays(1) to grid.last().plusDays(1)
                }
                CalendarViewMode.YEAR -> LocalDate.of(month.year, 1, 1) to LocalDate.of(month.year, 12, 31)
            }
        }
            .flatMapLatest { (from, to) -> repository.observeAssignments(from, to) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 주·월 화면에 보이는 개인 일정. */
    val visibleEvents: StateFlow<List<PersonalEvent>> =
        combine(_weekStart, _month, _viewMode, _prefs) { start, month, mode, prefs ->
            if (mode == CalendarViewMode.MONTH) {
                val grid = TimeUtils.monthGrid(month.atDay(1), prefs.firstDay)
                grid.first() to grid.last()
            } else {
                start to start.plusDays(6)
            }
        }
            .flatMapLatest { (from, to) -> repository.observePersonalEvents(from, to) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ------------------------------------------------------- 시스템 캘린더(읽기)

    private val _calendarLink = MutableStateFlow(CalendarLink(enabled = app.settings.systemCalendarEnabled))
    val calendarLink: StateFlow<CalendarLink> = _calendarLink.asStateFlow()

    /** 주·월 화면에 보이는 외부 일정(날짜별). */
    val systemEvents: StateFlow<Map<Long, List<SystemEvent>>> =
        combine(_weekStart, _month, _viewMode, _calendarLink, _prefs) { start, month, mode, link, prefs ->
            val range = if (mode == CalendarViewMode.MONTH) {
                val grid = TimeUtils.monthGrid(month.atDay(1), prefs.firstDay)
                grid.first() to grid.last()
            } else {
                start to start.plusDays(6)
            }
            range to link
        }
            .mapLatest { (range, link) ->
                val (from, to) = range
                groupByDay(readSystemEvents(from, to, link), from, to, ZoneId.systemDefault())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private suspend fun readSystemEvents(from: LocalDate, to: LocalDate, link: CalendarLink): List<SystemEvent> {
        if (!link.enabled || !link.canRead) return emptyList()
        // 권한이 방금 해제됐거나 제공자가 실패해도 앱의 나머지는 그대로 동작해야 한다.
        return withContext(Dispatchers.IO) {
            runCatching { app.systemCalendar.queryInstances(from, to, link.selected) }.getOrDefault(emptyList())
        }
    }

    private fun canReadCalendar() =
        app.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** 권한과 캘린더 목록을 다시 읽고 화면의 외부 일정을 새로 조회한다. */
    fun refreshCalendars() {
        viewModelScope.launch {
            val canRead = canReadCalendar()
            val calendars = if (canRead) {
                withContext(Dispatchers.IO) {
                    runCatching { app.systemCalendar.queryCalendars() }.getOrDefault(emptyList())
                }
            } else {
                emptyList()
            }
            val enabled = app.settings.systemCalendarEnabled
            var selected = app.settings.systemCalendarIds
            if (selected == null && enabled && calendars.isNotEmpty()) {
                selected = defaultSelection(calendars)
                app.settings.systemCalendarIds = selected
            }
            _calendarLink.value = CalendarLink(
                enabled, canRead, calendars, selected.orEmpty(), _calendarLink.value.revision + 1,
            )
        }
    }

    fun setCalendarEnabled(enabled: Boolean) {
        app.settings.systemCalendarEnabled = enabled
        refreshCalendars()
    }

    fun selectCalendar(id: Long, selected: Boolean) {
        val ids = _calendarLink.value.selected.let { if (selected) it + id else it - id }
        app.settings.systemCalendarIds = ids
        _calendarLink.value = _calendarLink.value.copy(selected = ids)
    }

    /** [calendarId]가 `null`이면 앱 전용 로컬 캘린더에 쓴다. 이번 달 1일부터 [months]개월. */
    fun copyShiftsToCalendar(calendarId: Long?, months: Int) {
        viewModelScope.launch {
            val from = LocalDate.now().withDayOfMonth(1)
            val to = from.plusMonths(months.toLong()).minusDays(1)
            val message = try {
                val zone = ZoneId.systemDefault()
                val entries = shiftEvents(from, to).map { copyEntry(it, zone) }
                if (entries.isEmpty()) {
                    app.getString(R.string.export_ics_empty)
                } else {
                    val count = withContext(Dispatchers.IO) {
                        val target = calendarId ?: app.systemCalendar.ensureShiftCalendar()
                        app.systemCalendar.copyShifts(target, from, to, entries)
                    }
                    app.getString(R.string.syscal_copied, count)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.getString(R.string.syscal_copy_failed)
            }
            _messages.emit(message)
            refreshCalendars()
        }
    }

    // ------------------------------------------------------------------ 검색

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchCorpus = MutableStateFlow(emptyList<PersonalEvent>() to emptyList<SystemEvent>())

    val searchHits: StateFlow<List<SearchHit>> =
        combine(_searchQuery, _searchCorpus) { query, (personal, external) ->
            searchEvents(query, personal, external, LocalDate.now(), ZoneId.systemDefault())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /** 검색 창을 열 때 한 번 읽는다. 외부 일정은 지난 1년부터 앞으로 2년까지. */
    fun openSearch() {
        _searchQuery.value = ""
        viewModelScope.launch {
            val today = LocalDate.now()
            val personal = repository.allPersonalEvents()
            val external = readSystemEvents(today.minusYears(1), today.plusYears(2), _calendarLink.value)
            _searchCorpus.value = personal to external
        }
    }

    fun goToDate(date: LocalDate) {
        _weekStart.value = weekStartOf(date)
        _month.value = YearMonth.from(date)
        if (_viewMode.value == CalendarViewMode.YEAR) setViewMode(CalendarViewMode.MONTH)
    }

    // ------------------------------------------------------------- 일정 편집

    /** 편집 화면. 화면 최상위에서 덮어 그리려고 여기 둔다. */
    private val _editor = MutableStateFlow<EditorState?>(null)
    val editor: StateFlow<EditorState?> = _editor.asStateFlow()

    private val _titleHistory = MutableStateFlow(emptyList<TitleEntry>())

    /** 제목 추천 후보: 개인 일정과 연동 캘린더의 일정(교대근무 복사본·공휴일 제외). */
    val titleHistory: StateFlow<List<TitleEntry>> = _titleHistory.asStateFlow()

    private fun loadTitleHistory() {
        viewModelScope.launch {
            val today = LocalDate.now()
            val personal = repository.allPersonalEvents().map { it.title to LocalDate.ofEpochDay(it.epochDay) }
            val link = _calendarLink.value
            // 드로어에서 숨긴 캘린더와 읽기 전용 캘린더의 제목도 추천한다.
            val external = if (link.canRead && link.enabled) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val ids = titleCalendarIds(app.systemCalendar.queryCalendars())
                        app.systemCalendar.queryEventTitles(ids)
                    }.onFailure { Log.w("TitleHistory", "캘린더 제목 조회 실패", it) }
                        .getOrDefault(emptyList())
                }
            } else {
                emptyList()
            }
            _titleHistory.value = titleEntries(personal + external, today)
        }
    }

    /** 개인 일정(새 일정은 id 0)을 연다. 새 일정은 마지막에 쓴 캘린더를 고른 채 시작한다. */
    fun openEditor(event: PersonalEvent) {
        loadTitleHistory()
        val remembered = app.settings.lastCalendarId.takeIf { id ->
            event.id == 0L && app.systemCalendar.writableCalendars(_calendarLink.value.calendars).any { it.id == id }
        }
        _editor.value = EditorState(event, calendarId = remembered)
    }

    /** 시스템 캘린더의 기존 일정을 연다. 반복 일정은 첫 회차의 날짜가 보인다. */
    fun openSystemEditor(eventId: Long) {
        loadTitleHistory()
        viewModelScope.launch {
            val stored = withContext(Dispatchers.IO) { app.systemCalendar.loadEvent(eventId) }
            if (stored == null) {
                _messages.emit(app.getString(R.string.syscal_load_failed))
                return@launch
            }
            val draft = stored.draft
            _editor.value = EditorState(
                event = PersonalEvent(
                    epochDay = draft.startDate.toEpochDay(),
                    title = draft.title,
                    startMinuteOfDay = draft.startMinute,
                    endMinuteOfDay = draft.endMinute,
                    memo = draft.description,
                    endEpochDay = draft.endDate.toEpochDay().takeIf { draft.endDate > draft.startDate },
                    location = draft.location,
                    reminderMinutes = draft.reminderMinutes,
                    repeatRule = repeatOf(draft.rrule)?.name,
                ),
                calendarId = stored.calendarId,
                systemEventId = eventId,
                originalRRule = draft.rrule,
            )
        }
    }

    fun closeEditor() {
        _editor.value = null
    }

    fun saveEditor(form: PersonalEvent, calendarId: Long?) {
        val state = _editor.value ?: return
        if (state.busy) return
        val isNew = state.systemEventId == null && state.event.id == 0L
        if (calendarId == null) {
            if (isNew) app.settings.lastCalendarId = null
            // 숨긴 상태로 저장하면 사라진 것처럼 보인다.
            setShowPersonalEvents(true)
            savePersonalEvent(form)
            closeEditor()
            return
        }
        _editor.value = state.copy(busy = true, error = null)
        viewModelScope.launch {
            val draft = form.toDraft(state.originalRRule)
            val error = withContext(Dispatchers.IO) {
                val id = state.systemEventId
                when {
                    id == null -> R.string.syscal_save_failed.takeIf {
                        app.systemCalendar.insertEvent(calendarId, draft) == null
                    }
                    app.systemCalendar.updateEvent(id, calendarId, draft) -> null
                    app.systemCalendar.loadEvent(id)?.let { planUpdate(it.draft, draft) == null } == true ->
                        R.string.syscal_complex_repeat
                    else -> R.string.syscal_save_failed
                }
            }
            if (error != null) {
                _editor.value = _editor.value?.copy(busy = false, error = app.getString(error))
                return@launch
            }
            if (isNew) app.settings.lastCalendarId = calendarId
            showCalendar(calendarId)
            closeEditor()
        }
    }

    /** 저장한 일정이 달력에 보이도록 연동을 켜고 그 캘린더를 선택한다. */
    private fun showCalendar(calendarId: Long) {
        val selected = app.settings.systemCalendarIds ?: defaultSelection(_calendarLink.value.calendars)
        app.settings.systemCalendarIds = selected + calendarId
        app.settings.systemCalendarEnabled = true
        refreshSystemEvents()
    }

    fun refreshSystemEvents() = refreshCalendars()

    private val _showPersonal = MutableStateFlow(app.settings.showPersonalEvents)
    val showPersonalEvents: StateFlow<Boolean> = _showPersonal.asStateFlow()

    fun setShowPersonalEvents(show: Boolean) {
        app.settings.showPersonalEvents = show
        _showPersonal.value = show
    }

    /** 서랍의 체크. 연동이 꺼져 있었다면 켜고 고른 캘린더만 보인다. */
    fun showSystemCalendar(id: Long, show: Boolean) {
        if (_calendarLink.value.enabled) {
            selectCalendar(id, show)
        } else if (show) {
            app.settings.systemCalendarIds = setOf(id)
            setCalendarEnabled(true)
        }
    }

    fun deleteEditor() {
        val state = _editor.value ?: return
        val systemId = state.systemEventId
        if (systemId != null) {
            deleteSystemEvent(systemId)
        } else if (state.event.id != 0L) {
            deletePersonalEvent(state.event.id)
        }
        closeEditor()
    }

    /** 확인은 화면에서 받는다. */
    fun deleteSystemEvent(eventId: Long) {
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) { app.systemCalendar.deleteEvent(eventId) }
            if (!done) _messages.emit(app.getString(R.string.syscal_delete_failed))
            refreshSystemEvents()
        }
    }

    private fun PersonalEvent.toDraft(originalRRule: String?): SystemEventDraft {
        val chosen = RepeatRule.of(repeatRule)
        return SystemEventDraft(
            title = title.trim(),
            startDate = LocalDate.ofEpochDay(epochDay),
            endDate = LocalDate.ofEpochDay(endEpochDay ?: epochDay),
            startMinute = startMinuteOfDay,
            endMinute = endMinuteOfDay,
            location = location?.trim()?.ifEmpty { null },
            description = memo?.ifBlank { null },
            // 반복을 바꾸지 않았으면 횟수·요일 같은 원래 조건을 유지한다.
            rrule = if (chosen == repeatOf(originalRRule)) originalRRule else chosen?.toRRule(),
            reminderMinutes = reminderMinutes,
        )
    }

    fun savePersonalEvent(event: PersonalEvent) {
        viewModelScope.launch {
            if (event.id == 0L) repository.addPersonalEvent(event) else repository.updatePersonalEvent(event)
            app.eventReminders.rescheduleAll()
        }
    }

    fun deletePersonalEvent(id: Long) {
        viewModelScope.launch {
            repository.deletePersonalEvent(id)
            app.eventReminders.rescheduleAll()
        }
    }

    private val futureAssignments: StateFlow<List<ShiftAssignment>> =
        revision.map { LocalDate.now() }
            .flatMapLatest { today ->
                repository.observeAssignments(
                    today.minusDays(1),
                    today.plusDays(AlarmPlanner.HORIZON_DAYS.toLong()),
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Próximas alarmas que sonarán, ordenadas por hora. */
    val upcomingAlarms: StateFlow<List<AlarmEvent>> =
        combine(shiftTypes, futureAssignments, revision) { shifts, assignments, _ ->
            if (shifts.isEmpty() || assignments.isEmpty()) {
                emptyList()
            } else {
                AlarmPlanner.buildPlan(
                    assignments = assignments,
                    shifts = shifts.associateBy { it.id },
                    from = LocalDate.now(),
                    now = LocalDateTime.now(),
                    allow = coordinator::allows,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            // Primer arranque: materializa los patrones y programa las alarmas existentes.
            coordinator.rescheduleAll()
            revision.value++
        }
    }

    // ------------------------------------------------------------ Navegación

    fun setViewMode(mode: CalendarViewMode) {
        app.settings.viewMode = mode
        _viewMode.value = mode
    }

    fun moveWeek(weeks: Long) {
        val newStart = _weekStart.value.plusWeeks(weeks)
        _weekStart.value = newStart
        // Mantiene el mes en sintonía con la semana visible (usando el día central de la semana).
        _month.value = YearMonth.from(newStart.plusDays(3))
    }

    fun moveMonth(months: Long) {
        val newMonth = _month.value.plusMonths(months)
        _month.value = newMonth
        _weekStart.value = weekStartOf(newMonth.atDay(1))
    }

    fun moveYear(years: Long) = moveMonth(years * 12)

    /** 연간 보기에서 고른 달을 월간 보기로 연다. */
    fun openMonth(month: YearMonth) {
        _month.value = month
        _weekStart.value = weekStartOf(month.atDay(1))
        setViewMode(CalendarViewMode.MONTH)
    }

    fun goToToday() {
        val today = LocalDate.now()
        _weekStart.value = weekStartOf(today)
        _month.value = YearMonth.from(today)
    }

    // ------------------------------------------------------- 프리셋·공휴일·내보내기

    val presets: StateFlow<List<ShiftPreset>> = app.presets.asStateFlow()

    private val _presetStatus = MutableStateFlow(PresetStatus())
    val presetStatus: StateFlow<PresetStatus> = _presetStatus.asStateFlow()

    private val _presetSyncedAt = MutableStateFlow(app.settings.presetSyncedAt)
    val presetSyncedAt: StateFlow<Long?> = _presetSyncedAt.asStateFlow()

    fun syncPresets() = runPresetTask {
        val count = app.presetRepository.sync()
        val now = System.currentTimeMillis()
        app.settings.presetSyncedAt = now
        _presetSyncedAt.value = now
        app.getString(R.string.preset_sync_done, count)
    }

    fun importPresets(uri: Uri) = runPresetTask {
        val count = try {
            val stream = app.contentResolver.openInputStream(uri)
                ?: throw PresetException(PresetException.Reason.READ)
            stream.use { app.presetRepository.import(it) }
        } catch (e: PresetException) {
            throw e
        } catch (e: Exception) {
            throw PresetException(PresetException.Reason.READ, cause = e)
        }
        app.getString(R.string.preset_import_done, count)
    }

    fun resetRemotePresets() = runPresetTask {
        app.presetRepository.resetRemote()
        app.settings.presetSyncedAt = null
        _presetSyncedAt.value = null
        app.getString(R.string.preset_reset_done)
    }

    fun clearPresetStatus() {
        if (!_presetStatus.value.busy) _presetStatus.value = PresetStatus()
    }

    /** 한 번에 하나만 실행하고, 끝나면 목록을 다시 읽은 뒤 결과 문구를 남긴다. */
    private fun runPresetTask(task: () -> String) {
        if (_presetStatus.value.busy) return
        _presetStatus.value = PresetStatus(busy = true)
        viewModelScope.launch {
            _presetStatus.value = try {
                val (message, merged) = withContext(Dispatchers.IO) { task() to app.presetRepository.presets() }
                app.presets.value = merged
                PresetStatus(message = message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PresetStatus(message = presetError(e), isError = true)
            }
        }
    }

    private fun presetError(error: Exception): String {
        val failure = error as? PresetException
        return when (failure?.reason) {
            PresetException.Reason.NETWORK -> app.getString(R.string.preset_error_network)
            PresetException.Reason.TIMEOUT -> app.getString(R.string.preset_error_timeout)
            PresetException.Reason.HTTP -> app.getString(R.string.preset_error_http, failure.httpCode)
            PresetException.Reason.TOO_LARGE -> app.getString(R.string.preset_error_too_large)
            PresetException.Reason.INVALID -> app.getString(R.string.preset_error_invalid)
            PresetException.Reason.STORAGE -> app.getString(R.string.preset_error_storage)
            PresetException.Reason.READ -> app.getString(R.string.preset_error_read)
            null -> app.getString(R.string.preset_error_unknown)
        }
    }

    fun appliedPreset() = app.settings.appliedPreset

    fun holidayName(date: LocalDate): String? = app.holidays.holidayName(date)

    fun alarmAllowed(shift: ShiftType, date: LocalDate): Boolean = coordinator.allows(shift, date)

    private val _alarmPolicy = MutableStateFlow(app.settings.alarmPolicy)
    val alarmPolicy: StateFlow<AlarmPolicy> = _alarmPolicy.asStateFlow()

    fun setAlarmPolicy(policy: AlarmPolicy) {
        app.settings.alarmPolicy = policy
        _alarmPolicy.value = policy
        viewModelScope.launch {
            coordinator.rescheduleAll()
            revision.value++
        }
    }

    fun applyPreset(preset: ShiftPreset, team: String, referenceDate: LocalDate, enableAlarms: Boolean, years: Int) {
        viewModelScope.launch {
            val from = LocalDate.now().withDayOfMonth(1)
            repository.applyPreset(preset, team, referenceDate, from, enableAlarms, exceptionTypes(), years)
            app.settings.appliedPreset = AppliedPreset(preset.id, team, referenceDate, years)
            coordinator.rescheduleAll()
            revision.value++
            _messages.emit(app.getString(R.string.preset_applied))
        }
    }

    /** 붓으로 칠하는 예외 근무(특근·연차·유급휴무). */
    private fun exceptionTypes(): List<ShiftType> = listOf(
        exceptionType(ShiftCategory.SPECIAL, 8 * 60, 17 * 60, 0xFFDC2626.toInt(), alarm = true),
        exceptionType(ShiftCategory.ANNUAL_LEAVE, 0, 0, 0xFF0EA5E9.toInt(), alarm = false),
        exceptionType(ShiftCategory.PAID_LEAVE, 0, 0, 0xFF14B8A6.toInt(), alarm = false),
    )

    private fun exceptionType(category: ShiftCategory, start: Int, end: Int, color: Int, alarm: Boolean) =
        ShiftType(
            name = app.getString(category.labelRes),
            startMinuteOfDay = start,
            endMinuteOfDay = end,
            colorArgb = color,
            alarmEnabled = alarm,
            alarmOffsetMinutes = 60,
            category = category.name,
            presetKey = "common:${category.name}",
        )

    fun paintShift(date: LocalDate, shiftTypeId: Long) {
        viewModelScope.launch {
            repository.paintShift(date, shiftTypeId, presetShiftOn(date))
            coordinator.rescheduleAll()
            revision.value++
        }
    }

    /** 적용한 프리셋대로라면 [date]에 들어갈 근무 유형. */
    private suspend fun presetShiftOn(date: LocalDate): ShiftType? {
        val applied = app.settings.appliedPreset ?: return null
        val preset = app.presets.value.firstOrNull { it.id == applied.presetId } ?: return null
        val from = LocalDate.now().withDayOfMonth(1)
        if (date.isBefore(from) || !date.isBefore(from.plusYears(applied.years.toLong()))) return null
        val key = "${preset.id}:${preset.codeOn(date, applied.team, applied.referenceDate)}"
        return repository.shiftTypes().firstOrNull { it.presetKey == key }
    }

    /** [from]~[to]의 근무를 내보내기용 목록으로 만든다. */
    private suspend fun shiftEvents(from: LocalDate, to: LocalDate): List<IcsEvent> {
        repository.materializePatterns(from, to)
        val types = repository.shiftTypes().associateBy { it.id }
        return repository.assignmentsBetween(from, to).mapNotNull { assignment ->
            val shift = types[assignment.shiftTypeId] ?: return@mapNotNull null
            IcsEvent(
                uid = "${assignment.epochDay}-${assignment.shiftTypeId}-${assignment.id}@sequence.sooma.com",
                summary = shift.name,
                date = LocalDate.ofEpochDay(assignment.epochDay),
                startMinute = if (shift.isRest) null else AlarmPlanner.effectiveStartMinute(shift, assignment),
                endMinute = if (shift.isRest) null else AlarmPlanner.effectiveEndMinute(shift, assignment),
                description = assignment.note,
            )
        }
    }

    /** 이번 달 1일부터 1년 치 근무를 .ics 문자열로 만든다. 일정이 없으면 `null`. */
    private suspend fun buildIcs(): String? {
        val from = LocalDate.now().withDayOfMonth(1)
        val events = shiftEvents(from, from.plusYears(1).minusDays(1))
        if (events.isEmpty()) return null
        return IcsExporter.build(events, ZoneId.systemDefault(), Instant.now())
    }

    /** [context]는 공유 시트를 띄울 Activity 컨텍스트. */
    fun exportIcs(context: Context) {
        viewModelScope.launch {
            runCatching {
                val content = buildIcs()
                if (content == null) {
                    _messages.emit(app.getString(R.string.export_ics_empty))
                } else {
                    IcsShare.share(context, content, "sequence.ics", app.getString(R.string.export_ics))
                }
            }.onFailure { _messages.emit(app.getString(R.string.export_failed)) }
        }
    }

    // ---------------------------------------------------------------- Turnos

    suspend fun loadShift(id: Long): ShiftType? = repository.shiftType(id)

    suspend fun loadRepeatDays(shiftId: Long): Set<Int> =
        repository.patternsForShift(shiftId).map { it.dayOfWeek }.toSet()

    fun saveShiftType(shiftType: ShiftType, repeatDays: Set<Int>, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.saveShiftType(shiftType, repeatDays)
            coordinator.rescheduleAll()
            revision.value++
            onSaved(id)
        }
    }

    fun deleteShiftType(shiftTypeId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteShiftType(shiftTypeId)
            coordinator.rescheduleAll()
            revision.value++
            onDeleted()
        }
    }

    // ----------------------------------------------------------- Asignaciones

    fun assignShift(date: LocalDate, shiftTypeId: Long, repeatWeekly: Boolean) {
        viewModelScope.launch {
            repository.assignShift(date, shiftTypeId, repeatWeekly)
            coordinator.rescheduleAll()
            revision.value++
        }
    }

    fun updateAssignment(assignment: ShiftAssignment) {
        viewModelScope.launch {
            repository.updateAssignment(assignment)
            coordinator.rescheduleAll()
            revision.value++
        }
    }

    fun removeAssignment(assignment: ShiftAssignment, removePattern: Boolean = false) {
        viewModelScope.launch {
            repository.removeAssignmentAndPattern(assignment, removePattern)
            coordinator.rescheduleAll()
            revision.value++
            _messages.emit(app.getString(R.string.assignment_removed))
        }
    }

    // ---------------------------------------------------------------- Alarmas

    fun testAlarm(shiftType: ShiftType) {
        coordinator.testAlarm(shiftType)
        viewModelScope.launch {
            _messages.emit(app.getString(R.string.editor_test_alarm_done))
        }
    }

    fun rescheduleAlarms() {
        viewModelScope.launch {
            val count = coordinator.rescheduleAll()
            revision.value++
            _messages.emit(app.getString(R.string.settings_reschedule_done, count))
        }
    }

    fun canScheduleExactAlarms(): Boolean = coordinator.canScheduleExactAlarms()

    // ------------------------------------------------------------------ Datos

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
            app.eventReminders.rescheduleAll()
            app.settings.appliedPreset = null
            coordinator.rescheduleAll()
            revision.value++
            _messages.emit(app.getString(R.string.settings_cleared))
        }
    }
}
