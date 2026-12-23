package com.shiftmaster.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shiftmaster.app.R
import com.shiftmaster.app.ShiftMasterApplication
import com.shiftmaster.app.alarm.AlarmPolicy
import com.shiftmaster.app.data.AppliedPreset
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.export.IcsEvent
import com.shiftmaster.app.export.IcsExporter
import com.shiftmaster.app.export.IcsShare
import com.shiftmaster.app.shift.PresetException
import com.shiftmaster.app.shift.ShiftCategory
import com.shiftmaster.app.shift.ShiftPreset
import com.shiftmaster.app.ui.components.labelRes
import com.shiftmaster.app.alarm.AlarmEvent
import com.shiftmaster.app.alarm.AlarmPlanner
import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.data.WeeklyPattern
import com.shiftmaster.app.util.TimeUtils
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/** Modo de visualización del calendario: por semanas o por meses. */
enum class CalendarViewMode { WEEK, MONTH, YEAR }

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

    private val _weekStart = MutableStateFlow(TimeUtils.startOfWeek(LocalDate.now()))
    val weekStart: StateFlow<LocalDate> = _weekStart.asStateFlow()

    private val _month = MutableStateFlow(YearMonth.from(LocalDate.now()))
    val currentMonth: StateFlow<YearMonth> = _month.asStateFlow()

    private val _viewMode = MutableStateFlow(CalendarViewMode.WEEK)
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
        combine(_weekStart, _month, _viewMode, revision) { start, month, mode, _ ->
            when (mode) {
                CalendarViewMode.WEEK -> start.minusDays(1) to start.plusDays(7)
                CalendarViewMode.MONTH -> {
                    val grid = TimeUtils.monthGrid(month.atDay(1))
                    grid.first().minusDays(1) to grid.last().plusDays(1)
                }
                CalendarViewMode.YEAR -> LocalDate.of(month.year, 1, 1) to LocalDate.of(month.year, 12, 31)
            }
        }
            .flatMapLatest { (from, to) -> repository.observeAssignments(from, to) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 주·월 화면에 보이는 개인 일정. */
    val visibleEvents: StateFlow<List<PersonalEvent>> =
        combine(_weekStart, _month, _viewMode) { start, month, mode ->
            if (mode == CalendarViewMode.MONTH) {
                val grid = TimeUtils.monthGrid(month.atDay(1))
                grid.first() to grid.last()
            } else {
                start to start.plusDays(6)
            }
        }
            .flatMapLatest { (from, to) -> repository.observePersonalEvents(from, to) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun savePersonalEvent(event: PersonalEvent) {
        viewModelScope.launch {
            if (event.id == 0L) repository.addPersonalEvent(event) else repository.updatePersonalEvent(event)
        }
    }

    fun deletePersonalEvent(id: Long) {
        viewModelScope.launch { repository.deletePersonalEvent(id) }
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
        _weekStart.value = TimeUtils.startOfWeek(newMonth.atDay(1))
    }

    fun moveYear(years: Long) = moveMonth(years * 12)

    /** 연간 보기에서 고른 달을 월간 보기로 연다. */
    fun openMonth(month: YearMonth) {
        _month.value = month
        _weekStart.value = TimeUtils.startOfWeek(month.atDay(1))
        _viewMode.value = CalendarViewMode.MONTH
    }

    fun goToToday() {
        val today = LocalDate.now()
        _weekStart.value = TimeUtils.startOfWeek(today)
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

    /** 이번 달 1일부터 1년 치 근무를 .ics 문자열로 만든다. 일정이 없으면 `null`. */
    private suspend fun buildIcs(): String? {
        val from = LocalDate.now().withDayOfMonth(1)
        val to = from.plusYears(1).minusDays(1)
        repository.materializePatterns(from, to)
        val types = repository.shiftTypes().associateBy { it.id }
        val events = repository.assignmentsBetween(from, to).mapNotNull { assignment ->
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
            app.settings.appliedPreset = null
            coordinator.rescheduleAll()
            revision.value++
            _messages.emit(app.getString(R.string.settings_cleared))
        }
    }
}
