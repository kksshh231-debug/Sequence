package com.shiftmaster.app.alarm

import com.shiftmaster.app.data.ShiftAssignment
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.util.TimeUtils
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Una alarma concreta que hay que programar en el sistema: turno, fecha y hora de disparo.
 */
data class AlarmEvent(
    val assignmentId: Long,
    val shiftTypeId: Long,
    val shiftName: String,
    val date: LocalDate,
    val triggerAtMillis: Long,
    val shiftStartMinute: Int,
    val shiftEndMinute: Int,
    val colorArgb: Int,
    val soundEnabled: Boolean,
    val ringtoneUri: String?,
    val vibrate: Boolean,
    val snoozeMinutes: Int,
) {
    val notificationId: Int get() = (assignmentId % 100_000L).toInt() + 1_000
    val triggerLabel: String get() = TimeUtils.formatMinuteOfDay(shiftStartMinute)
}

/**
 * Cálculo puro (sin Android) del plan de alarmas. Se usa tanto para programar las alarmas
 * reales como para mostrar la lista de «próximas alarmas» en los ajustes.
 */
object AlarmPlanner {

    /** Número de días hacia delante que se materializan y se programan. */
    const val HORIZON_DAYS = 60

    /** Límite defensivo: AlarmManager no está pensado para miles de alarmas exactas. */
    const val MAX_ALARMS = 250

    /** Hora de inicio efectiva de una ocurrencia (personalizada o la del turno). */
    fun effectiveStartMinute(shift: ShiftType, assignment: ShiftAssignment): Int =
        assignment.customStartMinuteOfDay ?: shift.startMinuteOfDay

    /** Hora de fin efectiva de una ocurrencia (personalizada o la del turno). */
    fun effectiveEndMinute(shift: ShiftType, assignment: ShiftAssignment): Int =
        assignment.customEndMinuteOfDay ?: shift.endMinuteOfDay

    /** Momento exacto en el que debe sonar la alarma de una ocurrencia. */
    fun triggerDateTime(
        date: LocalDate,
        shift: ShiftType,
        assignment: ShiftAssignment,
    ): LocalDateTime {
        val midnight = date.atStartOfDay()
        return if (shift.alarmAtFixedTime) {
            midnight.plusMinutes(shift.alarmMinuteOfDay.toLong())
        } else {
            val startMinute = effectiveStartMinute(shift, assignment)
            val offset = assignment.alarmOffsetMinutesOverride
                ?: shift.alarmOffsetMinutes
            midnight.plusMinutes(startMinute.toLong()).minusMinutes(offset.toLong())
        }
    }

    /** `true` si esta ocurrencia generará una alarma. */
    fun producesAlarm(shift: ShiftType, assignment: ShiftAssignment): Boolean =
        shift.alarmEnabled && !assignment.alarmsMuted

    /**
     * Construye el plan de alarmas ordenado por hora de disparo.
     *
     * @param assignments ocurrencias candidatas (normalmente las de los próximos [HORIZON_DAYS] días)
     * @param shifts turnos indexados por id
     * @param now momento actual; las alarmas ya pasadas se descartan
     */
    fun buildPlan(
        assignments: List<ShiftAssignment>,
        shifts: Map<Long, ShiftType>,
        from: LocalDate,
        horizonDays: Int = HORIZON_DAYS,
        now: LocalDateTime = LocalDateTime.now(),
        limit: Int = MAX_ALARMS,
        allow: (ShiftType, LocalDate) -> Boolean = { _, _ -> true },
    ): List<AlarmEvent> {
        val until = from.plusDays(horizonDays.toLong())
        val events = ArrayList<AlarmEvent>()
        assignments.forEach { assignment ->
            val shift = shifts[assignment.shiftTypeId] ?: return@forEach
            if (!producesAlarm(shift, assignment)) return@forEach
            val date = LocalDate.ofEpochDay(assignment.epochDay)
            if (date.isBefore(from) || date.isAfter(until)) return@forEach
            if (!allow(shift, date)) return@forEach
            val trigger = triggerDateTime(date, shift, assignment)
            if (!trigger.isAfter(now.plusSeconds(1))) return@forEach
            events += AlarmEvent(
                assignmentId = assignment.id,
                shiftTypeId = shift.id,
                shiftName = shift.name,
                date = date,
                triggerAtMillis = TimeUtils.toEpochMillis(trigger),
                shiftStartMinute = effectiveStartMinute(shift, assignment),
                shiftEndMinute = effectiveEndMinute(shift, assignment),
                colorArgb = shift.colorArgb,
                soundEnabled = shift.soundEnabled,
                ringtoneUri = shift.ringtoneUri,
                vibrate = shift.vibrate,
                snoozeMinutes = shift.snoozeMinutes,
            )
        }
        return events.sortedBy { it.triggerAtMillis }.take(limit)
    }
}
