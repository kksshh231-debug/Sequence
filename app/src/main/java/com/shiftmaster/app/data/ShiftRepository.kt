package com.shiftmaster.app.data

import com.shiftmaster.app.shift.ShiftCategory
import com.shiftmaster.app.shift.ShiftPreset
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Única fuente de verdad de los datos de turnos.
 *
 * Se encarga de persistir la configuración, de generar las asignaciones derivadas de los
 * patrones semanales y de limpiar las ocurrencias que dejan de ser válidas.
 */
class ShiftRepository(
    private val dao: ShiftDao,
    private val events: PersonalEventDao,
    private val transaction: suspend (suspend () -> Unit) -> Unit,
) {

    // ------------------------------------------------------------- Consultas

    fun observeShiftTypes(): Flow<List<ShiftType>> = dao.observeShiftTypes()

    fun observePatterns(): Flow<List<WeeklyPattern>> = dao.observePatterns()

    fun observeShiftType(id: Long): Flow<ShiftType?> = dao.observeShiftType(id)

    fun observeAssignments(from: LocalDate, to: LocalDate): Flow<List<ShiftAssignment>> =
        dao.observeAssignmentsBetween(from.toEpochDay(), to.toEpochDay())

    suspend fun shiftTypes(): List<ShiftType> = dao.getShiftTypes()

    suspend fun shiftType(id: Long): ShiftType? = dao.getShiftType(id)

    suspend fun assignmentsBetween(from: LocalDate, to: LocalDate): List<ShiftAssignment> =
        dao.getAssignmentsBetween(from.toEpochDay(), to.toEpochDay())

    suspend fun patternsForShift(shiftTypeId: Long): List<WeeklyPattern> =
        dao.getPatternsForShift(shiftTypeId)

    // ------------------------------------------------------------- 개인 일정

    fun observePersonalEvents(from: LocalDate, to: LocalDate): Flow<List<PersonalEvent>> =
        events.observeBetween(from.toEpochDay(), to.toEpochDay())

    suspend fun personalEvents(from: LocalDate, to: LocalDate): List<PersonalEvent> =
        events.getBetween(from.toEpochDay(), to.toEpochDay())

    suspend fun allPersonalEvents(): List<PersonalEvent> = events.getAll()

    suspend fun eventsWithReminder(): List<PersonalEvent> = events.getWithReminder()

    suspend fun personalEvent(id: Long): PersonalEvent? = events.getById(id)

    suspend fun addPersonalEvent(event: PersonalEvent): Long = events.insert(cleaned(event))

    suspend fun updatePersonalEvent(event: PersonalEvent) = events.update(cleaned(event))

    suspend fun deletePersonalEvent(id: Long) = events.deleteById(id)

    private fun cleaned(event: PersonalEvent): PersonalEvent {
        require(event.title.isNotBlank()) { "title is blank" }
        return event.copy(
            title = event.title.trim(),
            memo = event.memo?.trim()?.ifEmpty { null },
            location = event.location?.trim()?.ifEmpty { null },
            endEpochDay = event.endEpochDay?.takeIf { it > event.epochDay },
        )
    }

    // ---------------------------------------------------------------- Turnos

    /**
     * Crea o actualiza un tipo de turno. [repeatDays] contiene los días de la semana
     * (1 = lunes … 7 = domingo) en los que el turno se repite semanalmente.
     */
    suspend fun saveShiftType(shiftType: ShiftType, repeatDays: Set<Int>): Long {
        val id = if (shiftType.id == 0L) {
            dao.insertShiftType(shiftType)
        } else {
            dao.updateShiftType(shiftType)
            shiftType.id
        }
        syncPatterns(id, repeatDays)
        return id
    }

    suspend fun deleteShiftType(id: Long) {
        dao.getShiftType(id)?.let { dao.deleteShiftType(it) }
    }

    /**
     * Ajusta los patrones semanales del turno para que coincidan exactamente con [repeatDays].
     * Los patrones nuevos se anclan al lunes de la semana actual.
     */
    private suspend fun syncPatterns(shiftTypeId: Long, repeatDays: Set<Int>) {
        val anchor = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val existing = dao.getPatternsForShift(shiftTypeId)
        existing.filter { it.dayOfWeek !in repeatDays }.forEach { dao.deletePatternById(it.id) }
        val present = existing.map { it.dayOfWeek }.toSet()
        repeatDays.filter { it !in present }.forEach { day ->
            dao.insertPattern(
                WeeklyPattern(
                    shiftTypeId = shiftTypeId,
                    dayOfWeek = day,
                    anchorEpochDay = anchor,
                ),
            )
        }
    }

    // ----------------------------------------------------------- Asignaciones

    /**
     * Asigna [shiftTypeId] al día [date]. Si [repeatWeekly] es `true` se crea además el patrón
     * semanal correspondiente al día de la semana de [date].
     */
    suspend fun assignShift(date: LocalDate, shiftTypeId: Long, repeatWeekly: Boolean): Long {
        if (repeatWeekly) {
            val dayOfWeek = date.dayOfWeek.value
            val alreadyRepeating = dao.getPatternsForShift(shiftTypeId).any { it.dayOfWeek == dayOfWeek }
            if (!alreadyRepeating) {
                dao.insertPattern(
                    WeeklyPattern(
                        shiftTypeId = shiftTypeId,
                        dayOfWeek = dayOfWeek,
                        anchorEpochDay = date.toEpochDay(),
                    ),
                )
            }
        }
        val day = dao.getAssignmentsOn(date.toEpochDay())
        clearConflicts(day, shiftTypeId)
        val existing = day.firstOrNull { it.shiftTypeId == shiftTypeId }
        if (existing != null) {
            dao.updateAssignment(existing.copy(alarmsMuted = false, customized = true))
            return existing.id
        }
        return dao.insertAssignment(
            ShiftAssignment(shiftTypeId = shiftTypeId, epochDay = date.toEpochDay(), customized = true),
        )
    }

    /** 휴무·연차를 넣으면 그날의 근무를, 근무를 넣으면 그날의 휴무 표시를 지운다. */
    private suspend fun clearConflicts(day: List<ShiftAssignment>, shiftTypeId: Long) {
        val incoming = dao.getShiftType(shiftTypeId) ?: return
        day.filter { it.shiftTypeId != shiftTypeId }.forEach { other ->
            val otherRest = dao.getShiftType(other.shiftTypeId)?.isRest == true
            if (incoming.isRest || otherRest) dao.deleteAssignmentById(other.id)
        }
    }

    // ----------------------------------------------------------------- 색칠

    /**
     * 붓으로 하루를 칠한다. 그날 일정을 [shiftTypeId] 하나로 바꾼다. 같은 근무를 다시 누르면
     * 지우며, 직접 칠했던 것이라면 [presetShift]가 알려 주는 원래 근무를 되살린다.
     */
    suspend fun paintShift(date: LocalDate, shiftTypeId: Long, presetShift: ShiftType?) = transaction {
        val epochDay = date.toEpochDay()
        val day = dao.getAssignmentsOn(epochDay)
        val same = day.singleOrNull()?.takeIf { it.shiftTypeId == shiftTypeId }
        day.forEach { dao.deleteAssignmentById(it.id) }
        if (same == null) {
            dao.insertAssignment(
                ShiftAssignment(shiftTypeId = shiftTypeId, epochDay = epochDay, customized = true),
            )
        } else if (!same.fromPreset && presetShift != null) {
            dao.insertAssignment(
                ShiftAssignment(shiftTypeId = presetShift.id, epochDay = epochDay, fromPreset = true),
            )
        }
    }

    // --------------------------------------------------------------- 프리셋

    /**
     * [preset]으로 [from]부터 [years]년 치 일정을 만든다. 직접 넣거나 고친 날짜는 그대로 둔다.
     * 연차·특근·유급휴무 붓도 함께 준비한다.
     */
    suspend fun applyPreset(
        preset: ShiftPreset,
        team: String,
        referenceDate: LocalDate,
        from: LocalDate,
        enableAlarms: Boolean,
        exceptionTypes: List<ShiftType>,
        years: Int = 1,
    ) = transaction {
        val typesByCode = preset.sequence.distinct().associateWith { code ->
            ensureType(presetType(preset, code, enableAlarms), syncAlarm = true)
        }
        exceptionTypes.forEach { ensureType(it, syncAlarm = false) }

        dao.deleteUntouchedPresetAssignments(from.toEpochDay())
        val to = from.plusYears(years.toLong()).minusDays(1)
        val keep = dao.getAssignmentsBetween(from.toEpochDay(), to.toEpochDay())
            .filter { it.isException }
            .map { it.epochDay }
            .toSet()
        dao.insertAssignments(
            preset.generate(team, referenceDate, from, to)
                .filter { (date, _) -> date.toEpochDay() !in keep }
                .map { (date, code) ->
                    ShiftAssignment(
                        shiftTypeId = typesByCode.getValue(code),
                        epochDay = date.toEpochDay(),
                        fromPreset = true,
                    )
                },
        )
        removeUnusedPresetTypes(preset.id)
    }

    private fun presetType(preset: ShiftPreset, code: String, enableAlarms: Boolean): ShiftType {
        val category = ShiftCategory.fromCode(code)
        val times = preset.defaultTimes[code]
        return ShiftType(
            name = preset.labels[code] ?: code,
            startMinuteOfDay = times?.startMinute ?: 0,
            endMinuteOfDay = times?.endMinute ?: 0,
            colorArgb = parseColor(preset.colorHex[code]),
            alarmEnabled = enableAlarms && !category.isRest,
            alarmOffsetMinutes = 60,
            category = category.name,
            presetKey = "${preset.id}:$code",
        )
    }

    private fun parseColor(hex: String?): Int =
        (0xFF000000L or (hex?.removePrefix("#")?.toLong(16) ?: 0x64748BL)).toInt()

    /** 같은 [ShiftType.presetKey]가 있으면 사용자가 고친 값을 유지한 채 재사용한다. */
    private suspend fun ensureType(type: ShiftType, syncAlarm: Boolean): Long {
        val existing = dao.getShiftTypes().firstOrNull { it.presetKey == type.presetKey }
            ?: return dao.insertShiftType(type)
        if (syncAlarm) dao.updateShiftType(existing.copy(alarmEnabled = type.alarmEnabled))
        return existing.id
    }

    /** 다른 프리셋이 남긴, 더 이상 아무 날에도 쓰이지 않는 근무 유형을 지운다. */
    private suspend fun removeUnusedPresetTypes(currentPresetId: String) {
        dao.getShiftTypes()
            .filter { type ->
                val key = type.presetKey ?: return@filter false
                !key.startsWith("$currentPresetId:") && !key.startsWith("common:")
            }
            .filter { dao.countAssignmentsOfType(it.id) == 0 && dao.getPatternsForShift(it.id).isEmpty() }
            .forEach { dao.deleteShiftType(it) }
    }

    suspend fun updateAssignment(assignment: ShiftAssignment) = dao.updateAssignment(assignment)

    suspend fun removeAssignment(assignment: ShiftAssignment) = dao.deleteAssignmentById(assignment.id)

    /** Elimina la ocurrencia y, si el usuario lo pide, también el patrón que la genera. */
    suspend fun removeAssignmentAndPattern(assignment: ShiftAssignment, removePattern: Boolean) {
        if (removePattern) {
            assignment.patternId?.let { dao.deletePatternById(it) }
        }
        dao.deleteAssignmentById(assignment.id)
    }

    /** Elimina todas las ocurrencias de un patrón que el usuario no haya personalizado. */
    suspend fun removePatternOccurrences(patternId: Long, from: LocalDate) {
        val generated = dao.getGeneratedAssignments(patternId, from.toEpochDay())
        if (generated.isNotEmpty()) dao.deleteAssignmentsByIds(generated.map { it.id })
        dao.deletePatternById(patternId)
    }

    suspend fun clearAllData() {
        events.deleteAll()
        dao.deleteAllAssignments()
        dao.deleteAllPatterns()
        dao.deleteAllShiftTypes()
    }

    // -------------------------------------------------------- Patrones

    /**
     * Materializa los patrones semanales en asignaciones concretas entre [from] y [to].
     *
     * - Crea las ocurrencias que falten.
     * - Elimina las ocurrencias generadas que ya no corresponden a ningún patrón
     *   (patrón borrado o día desactivado), respetando siempre las personalizadas por el usuario.
     */
    suspend fun materializePatterns(from: LocalDate, to: LocalDate) {
        val patterns = dao.getPatterns().filter { it.enabled }
        val existing = dao.getAssignmentsBetween(from.toEpochDay(), to.toEpochDay())

        val knownPatternDays = existing
            .mapNotNull { assignment -> assignment.patternId?.let { it to assignment.epochDay } }
            .toMutableSet()
        val knownShiftDays = existing
            .map { it.shiftTypeId to it.epochDay }
            .toMutableSet()

        // 직접 칠한 예외(연차 등)가 있는 날에는 반복 근무를 다시 채우지 않는다.
        val exceptionDays = existing
            .filter { it.customized && it.patternId == null }
            .map { it.epochDay }
            .toSet()

        val toInsert = mutableListOf<ShiftAssignment>()
        patterns.forEach { pattern ->
            var date = pattern.anchorEpochDay.let { LocalDate.ofEpochDay(it) }
            if (date.isBefore(from)) date = from
            while (!date.isAfter(to)) {
                val epochDay = date.toEpochDay()
                val key = pattern.id to epochDay
                val shiftKey = pattern.shiftTypeId to epochDay
                if (pattern.matches(date) && epochDay !in exceptionDays && key !in knownPatternDays && shiftKey !in knownShiftDays) {
                    toInsert += ShiftAssignment(
                        shiftTypeId = pattern.shiftTypeId,
                        epochDay = epochDay,
                        patternId = pattern.id,
                    )
                    knownPatternDays += key
                    knownShiftDays += shiftKey
                }
                date = date.plusDays(1)
            }
        }
        if (toInsert.isNotEmpty()) dao.insertAssignments(toInsert)

        val stale = existing.filter { assignment ->
            val patternId = assignment.patternId ?: return@filter false
            if (assignment.customized) return@filter false
            val pattern = patterns.firstOrNull { it.id == patternId }
            pattern == null || !pattern.matches(LocalDate.ofEpochDay(assignment.epochDay))
        }
        if (stale.isNotEmpty()) dao.deleteAssignmentsByIds(stale.map { it.id })
    }
}
