package com.shiftmaster.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Asignación concreta de un turno a una fecha del calendario.
 *
 * Las asignaciones pueden crearse a mano (día individual) o generarse a partir de un
 * [WeeklyPattern] (repetición semanal). Cuando el usuario modifica una asignación generada
 * se marca [customized] = true para que el regenerador de patrones no la sobrescriba.
 */
@Entity(
    tableName = "shift_assignments",
    foreignKeys = [
        ForeignKey(
            entity = ShiftType::class,
            parentColumns = ["id"],
            childColumns = ["shiftTypeId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [
        Index("epochDay"),
        Index("shiftTypeId"),
        Index(value = ["shiftTypeId", "epochDay"]),
    ],
)
data class ShiftAssignment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val shiftTypeId: Long,
    /** Día del calendario expresado como [java.time.LocalDate.toEpochDay]. */
    val epochDay: Long,
    /** Patrón semanal del que proviene, o `null` si fue creada manualmente. */
    val patternId: Long? = null,
    /** `true` si el usuario personalizó esta ocurrencia (impide regenerarla). */
    val customized: Boolean = false,
    /** Hora de inicio propia de este día (minutos desde medianoche). */
    val customStartMinuteOfDay: Int? = null,
    /** Hora de fin propia de este día (minutos desde medianoche). */
    val customEndMinuteOfDay: Int? = null,
    /** Aviso previo propio de este día (minutos antes del inicio). */
    val alarmOffsetMinutesOverride: Int? = null,
    /** Silencia la alarma únicamente en esta ocurrencia. */
    val alarmsMuted: Boolean = false,
    val note: String? = null,
    /** 교대 프리셋이 자동 생성한 일정. 프리셋을 다시 적용하면 손대지 않은 것만 교체된다. */
    @ColumnInfo(defaultValue = "0") val fromPreset: Boolean = false,
) {
    /** 사용자가 직접 넣거나 고친 일정. 자동 생성이 덮어쓰지 않는다. */
    val isException: Boolean get() = customized || (!fromPreset && patternId == null)
}
