package com.shiftmaster.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShiftDao {

    // ---------------------------------------------------------------- Turnos

    @Query("SELECT * FROM shift_types ORDER BY startMinuteOfDay, name")
    fun observeShiftTypes(): Flow<List<ShiftType>>

    @Query("SELECT * FROM shift_types ORDER BY startMinuteOfDay, name")
    suspend fun getShiftTypes(): List<ShiftType>

    @Query("SELECT * FROM shift_types WHERE id = :id")
    suspend fun getShiftType(id: Long): ShiftType?

    @Query("SELECT * FROM shift_types WHERE id = :id")
    fun observeShiftType(id: Long): Flow<ShiftType?>

    @Insert
    suspend fun insertShiftType(shiftType: ShiftType): Long

    @Update
    suspend fun updateShiftType(shiftType: ShiftType)

    @Delete
    suspend fun deleteShiftType(shiftType: ShiftType)

    @Query("DELETE FROM shift_types")
    suspend fun deleteAllShiftTypes()

    // ----------------------------------------------------------- Asignaciones

    @Query("SELECT * FROM shift_assignments WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, id")
    fun observeAssignmentsBetween(from: Long, to: Long): Flow<List<ShiftAssignment>>

    @Query("SELECT * FROM shift_assignments WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, id")
    suspend fun getAssignmentsBetween(from: Long, to: Long): List<ShiftAssignment>

    @Query("SELECT * FROM shift_assignments WHERE shiftTypeId = :shiftTypeId AND epochDay = :epochDay LIMIT 1")
    suspend fun findAssignment(shiftTypeId: Long, epochDay: Long): ShiftAssignment?

    @Query("SELECT * FROM shift_assignments WHERE patternId = :patternId AND epochDay = :epochDay LIMIT 1")
    suspend fun findPatternAssignment(patternId: Long, epochDay: Long): ShiftAssignment?

    @Insert
    suspend fun insertAssignment(assignment: ShiftAssignment): Long

    @Insert
    suspend fun insertAssignments(assignments: List<ShiftAssignment>)

    @Update
    suspend fun updateAssignment(assignment: ShiftAssignment)

    @Query("DELETE FROM shift_assignments WHERE id = :id")
    suspend fun deleteAssignmentById(id: Long)

    @Query("DELETE FROM shift_assignments WHERE id IN (:ids)")
    suspend fun deleteAssignmentsByIds(ids: List<Long>)

    @Query("DELETE FROM shift_assignments")
    suspend fun deleteAllAssignments()

    @Query("SELECT COUNT(*) FROM shift_assignments WHERE epochDay >= :from")
    suspend fun countFutureAssignments(from: Long): Int

    /** Asignaciones de un patrón, posteriores a [from] y sin personalizar. */
    @Query("SELECT * FROM shift_assignments WHERE patternId = :patternId AND customized = 0 AND epochDay >= :from")
    suspend fun getGeneratedAssignments(patternId: Long, from: Long): List<ShiftAssignment>

    // --------------------------------------------------------------- 프리셋

    @Query("DELETE FROM shift_assignments WHERE fromPreset = 1 AND customized = 0 AND epochDay >= :from")
    suspend fun deleteUntouchedPresetAssignments(from: Long)

    @Query("SELECT * FROM shift_assignments WHERE epochDay = :epochDay")
    suspend fun getAssignmentsOn(epochDay: Long): List<ShiftAssignment>

    @Query("SELECT COUNT(*) FROM shift_assignments WHERE shiftTypeId = :shiftTypeId")
    suspend fun countAssignmentsOfType(shiftTypeId: Long): Int

    // --------------------------------------------------------------- Patrones

    @Query("SELECT * FROM weekly_patterns")
    fun observePatterns(): Flow<List<WeeklyPattern>>

    @Query("SELECT * FROM weekly_patterns")
    suspend fun getPatterns(): List<WeeklyPattern>

    @Query("SELECT * FROM weekly_patterns WHERE shiftTypeId = :shiftTypeId")
    suspend fun getPatternsForShift(shiftTypeId: Long): List<WeeklyPattern>

    @Query("SELECT * FROM weekly_patterns WHERE id = :id")
    suspend fun getPattern(id: Long): WeeklyPattern?

    @Insert
    suspend fun insertPattern(pattern: WeeklyPattern): Long

    @Query("DELETE FROM weekly_patterns WHERE id = :id")
    suspend fun deletePatternById(id: Long)

    @Query("DELETE FROM weekly_patterns WHERE shiftTypeId = :shiftTypeId AND dayOfWeek = :dayOfWeek")
    suspend fun deletePatternForDay(shiftTypeId: Long, dayOfWeek: Int)

    @Query("DELETE FROM weekly_patterns")
    suspend fun deleteAllPatterns()
}
