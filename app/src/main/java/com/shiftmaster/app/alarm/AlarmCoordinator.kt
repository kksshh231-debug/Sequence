package com.shiftmaster.app.alarm

import android.content.Context
import com.shiftmaster.app.data.AppSettings
import com.shiftmaster.app.data.ShiftRepository
import com.shiftmaster.app.data.ShiftType
import com.shiftmaster.app.holiday.HolidayProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Orquesta el ciclo de vida de las alarmas: materializa los patrones, calcula el plan y lo
 * entrega al [AlarmScheduler]. Es el único punto de entrada que usan la UI y los workers, de
 * modo que la lógica de «qué alarmas deben existir» vive en un solo lugar.
 */
class AlarmCoordinator(
    private val context: Context,
    private val repository: ShiftRepository,
    private val scheduler: AlarmScheduler,
    private val settings: AppSettings,
    private val holidays: HolidayProvider,
    private val preNotifier: PreNotifier = PreNotifier.None,
) {
    private val mutex = Mutex()

    /** 근무 태그·공휴일 설정까지 반영해 [shift]의 [date] 알람이 허용되는지. */
    fun allows(shift: ShiftType, date: LocalDate): Boolean =
        settings.alarmPolicy.allows(shift.shiftCategory, holidays.isHoliday(date))

    fun canScheduleExactAlarms(): Boolean = scheduler.canScheduleExactAlarms()

    /**
     * Regenera las asignaciones de los próximos [AlarmPlanner.HORIZON_DAYS] días y reprograma
     * todas las alarmas desde cero. Devuelve cuántas alarmas han quedado programadas.
     */
    suspend fun rescheduleAll(): Int = mutex.withLock {
        val today = LocalDate.now()
        repository.materializePatterns(today.minusDays(1), today.plusDays(AlarmPlanner.HORIZON_DAYS.toLong()))

        val assignments = repository.assignmentsBetween(
            today.minusDays(2),
            today.plusDays(AlarmPlanner.HORIZON_DAYS.toLong()),
        )
        val shifts = repository.shiftTypes().associateBy { it.id }

        // Cancelar las alarmas previamente programadas para no dejar PendingIntents huérfanos.
        // 삭제·교체된 일정의 알람도 남지 않도록 예약 기록까지 함께 취소한다.
        (settings.scheduledAlarmIds + assignments.map { it.id }).forEach(scheduler::cancel)

        val plan = AlarmPlanner.buildPlan(
            assignments = assignments,
            shifts = shifts,
            from = today,
            now = LocalDateTime.now(),
            allow = ::allows,
        )
        // 예약 도중 프로세스가 죽어도 취소할 수 있게 먼저 기록한다.
        settings.scheduledAlarmIds = plan.map { it.assignmentId }.toSet()
        plan.forEach(scheduler::schedule)
        preNotifier.replaceAll(plan)
        plan.size
    }

    /** Próximas alarmas que van a sonar, ordenadas por hora. */
    suspend fun upcoming(limit: Int = 30): List<AlarmEvent> {
        val today = LocalDate.now()
        val assignments = repository.assignmentsBetween(
            today.minusDays(1),
            today.plusDays(AlarmPlanner.HORIZON_DAYS.toLong()),
        )
        if (assignments.isEmpty()) return emptyList()
        val shifts = repository.shiftTypes().associateBy { it.id }
        return AlarmPlanner.buildPlan(
            assignments = assignments,
            shifts = shifts,
            from = today,
            now = LocalDateTime.now(),
            limit = limit,
            allow = ::allows,
        )
    }

    /** Lanza una alarma de prueba con la configuración del turno indicado. */
    fun testAlarm(shift: ShiftType, delaySeconds: Long = 3L) {
        val now = System.currentTimeMillis()
        val event = AlarmEvent(
            assignmentId = AlarmScheduler.TEST_ASSIGNMENT_ID,
            shiftTypeId = shift.id,
            shiftName = shift.name,
            date = LocalDate.now(),
            triggerAtMillis = now + delaySeconds * 1_000L,
            shiftStartMinute = shift.startMinuteOfDay,
            shiftEndMinute = shift.endMinuteOfDay,
            colorArgb = shift.colorArgb,
            soundEnabled = shift.soundEnabled,
            ringtoneUri = shift.ringtoneUri,
            vibrate = shift.vibrate,
            snoozeMinutes = shift.snoozeMinutes,
        )
        scheduler.scheduleTest(event, delaySeconds)
    }

    /** Detiene el sonido y retira la notificación de una alarma que está sonando. */
    fun stopAlarm() {
        val intent = android.content.Intent(context, AlarmService::class.java)
            .setAction(AlarmService.ACTION_STOP)
        runCatching { context.startService(intent) }
    }
}
