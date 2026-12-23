package com.shiftmaster.app.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import java.time.LocalDate

/**
 * Servicio en primer plano que hace sonar la alarma.
 *
 * Se ejecuta como servicio en primer plano con el tipo `specialUse` porque en Android 14+ es la
 * única forma fiable de reproducir audio y mantener la CPU activa desde segundo plano. El
 * wakelock parcial asociado al [MediaPlayer] garantiza que el tono termina de sonar aunque el
 * dispositivo se apague justo después del disparo.
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var payload: AlarmPayload? = null
    private val overlay: AlarmOverlay = AlarmOverlay.None

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRinging()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }

            ACTION_SNOOZE -> {
                val current = payload ?: intent.let { AlarmPayload.fromIntent(it) }
                current?.let { scheduleSnooze(it) }
                stopRinging()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
        }

        val incoming = intent?.let { AlarmPayload.fromIntent(it) }
        if (incoming == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (payload != null && payload != incoming) stopRinging()
        payload = incoming
        startForegroundWithNotification(incoming)
        startRinging(incoming)
        overlay.show(incoming)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }

    // ------------------------------------------------------------- Notificación

    private fun startForegroundWithNotification(payload: AlarmPayload) {
        val notification = AlarmNotifications.buildRingingNotification(this, payload)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, payload.notificationId, notification, type)
    }

    private fun stopForegroundAndSelf() {
        payload?.let { NotificationManagerCompat.from(this).cancel(it.notificationId) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ------------------------------------------------------------------ Sonido

    private fun startRinging(payload: AlarmPayload) {
        if (payload.soundEnabled) playAlarmTone(payload)
        if (payload.vibrate) startVibration()
    }

    private fun playAlarmTone(payload: AlarmPayload) {
        val uri = payload.ringtoneUri
            ?.takeIf { it.isNotBlank() }
            ?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(this@AlarmService, uri)
                isLooping = true
                setWakeMode(this@AlarmService, PowerManager.PARTIAL_WAKE_LOCK)
                prepare()
                start()
            }
        }.onFailure {
            player?.release()
            player = null
            runCatching {
                fallbackRingtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                    audioAttributes = attributes
                    play()
                }
            }
        }
    }

    private fun startVibration() {
        val systemVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator = systemVibrator
        if (!systemVibrator.hasVibrator()) return
        // Patrón repetido indefinidamente: silencio, vibración larga, pausa.
        systemVibrator.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0L, 800L, 600L), 0),
        )
    }

    private fun stopRinging() {
        overlay.dismiss()
        runCatching {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        player = null
        runCatching { fallbackRingtone?.stop() }
        fallbackRingtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    // ----------------------------------------------------------------- Pospuesto

    private fun scheduleSnooze(payload: AlarmPayload) {
        val event = AlarmEvent(
            assignmentId = payload.assignmentId,
            shiftTypeId = payload.shiftTypeId,
            shiftName = payload.shiftName,
            date = LocalDate.now(),
            triggerAtMillis = System.currentTimeMillis() + payload.snoozeMinutes * 60_000L,
            shiftStartMinute = payload.startMinute,
            shiftEndMinute = payload.endMinute,
            colorArgb = payload.colorArgb,
            soundEnabled = payload.soundEnabled,
            ringtoneUri = payload.ringtoneUri,
            vibrate = payload.vibrate,
            snoozeMinutes = payload.snoozeMinutes,
        )
        AlarmScheduler(applicationContext).scheduleSnooze(event, payload.snoozeMinutes)
    }

    companion object {
        const val ACTION_STOP = "com.shiftmaster.app.action.STOP_ALARM"
        const val ACTION_SNOOZE = "com.shiftmaster.app.action.SNOOZE_ALARM"

        fun newIntent(context: Context, payload: AlarmPayload): Intent =
            Intent(context, AlarmService::class.java).apply {
                action = AlarmReceiver.ACTION_TRIGGER_ALARM
                payload.writeTo(this)
            }
    }
}
