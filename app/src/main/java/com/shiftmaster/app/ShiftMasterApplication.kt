package com.shiftmaster.app

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import com.shiftmaster.app.alarm.AlarmCoordinator
import com.shiftmaster.app.alarm.AlarmNotifications
import com.shiftmaster.app.alarm.AlarmRescheduleWorker
import com.shiftmaster.app.alarm.AlarmScheduler
import com.shiftmaster.app.data.AppSettings
import com.shiftmaster.app.data.ShiftDatabase
import com.shiftmaster.app.data.ShiftRepository
import com.shiftmaster.app.holiday.HolidayProvider
import com.shiftmaster.app.holiday.JsonHolidayProvider
import com.shiftmaster.app.shift.PresetCatalog
import com.shiftmaster.app.shift.ShiftPreset

/**
 * Punto de composición de dependencias de la aplicación (inyección manual, sin frameworks).
 */
class ShiftMasterApplication : Application() {

    val database: ShiftDatabase by lazy { ShiftDatabase.get(this) }

    val repository: ShiftRepository by lazy {
        ShiftRepository(database.shiftDao()) { block -> database.withTransaction { block() } }
    }

    val settings: AppSettings by lazy { AppSettings(this) }

    val holidays: HolidayProvider by lazy {
        JsonHolidayProvider(
            assets.open(JsonHolidayProvider.ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() },
        )
    }

    val presets: List<ShiftPreset> by lazy { PresetCatalog.load(this) }

    val alarmScheduler: AlarmScheduler by lazy { AlarmScheduler(this) }

    val alarmCoordinator: AlarmCoordinator by lazy {
        AlarmCoordinator(this, repository, alarmScheduler, settings, holidays)
    }

    override fun onCreate() {
        super.onCreate()
        AlarmNotifications.createChannels(this)
        AlarmRescheduleWorker.enqueuePeriodic(this)
        // Reprograma al abrir la app: cubre también el caso de que el usuario haya cambiado
        // la hora del sistema o haya restaurado una copia de seguridad.
        AlarmRescheduleWorker.enqueueNow(this)
    }
}

/** Acceso rápido al grafo de dependencias desde cualquier `Context`. */
val Context.shiftMaster: ShiftMasterApplication
    get() = applicationContext as ShiftMasterApplication
