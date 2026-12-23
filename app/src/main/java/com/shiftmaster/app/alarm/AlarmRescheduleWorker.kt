package com.shiftmaster.app.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.shiftmaster.app.ShiftMasterApplication
import java.util.concurrent.TimeUnit

/**
 * Mantiene la ventana de alarmas programadas siempre cubierta.
 *
 * Se ejecuta una vez al día (y tras cada reinicio o cambio de hora) para extender el horizonte de
 * asignaciones y reprogramar las alarmas aunque el usuario no abra la aplicación en semanas.
 */
class AlarmRescheduleWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val application = applicationContext as? ShiftMasterApplication ?: return Result.failure()
        return runCatching {
            application.eventReminders.rescheduleAll()
            val count = application.alarmCoordinator.rescheduleAll()
            Result.success(workDataOf(KEY_SCHEDULED_COUNT to count))
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val ONE_TIME_WORK = "shiftmaster_alarm_reschedule_now"
        private const val PERIODIC_WORK = "shiftmaster_alarm_reschedule_periodic"

        /** Reprogramación inmediata (arranque de la app, reinicio del dispositivo, cambio de hora). */
        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<AlarmRescheduleWorker>()
                .addTag(PERIODIC_WORK)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(ONE_TIME_WORK, ExistingWorkPolicy.REPLACE, request)
        }

        /** Reprogramación diaria de mantenimiento. */
        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<AlarmRescheduleWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(12, TimeUnit.HOURS)
                .addTag(PERIODIC_WORK)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        const val KEY_SCHEDULED_COUNT = "scheduled_count"
    }
}
