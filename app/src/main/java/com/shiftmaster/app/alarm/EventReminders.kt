package com.shiftmaster.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.shiftmaster.app.R
import com.shiftmaster.app.calendar.nextReminder
import com.shiftmaster.app.data.AppSettings
import com.shiftmaster.app.data.PersonalEvent
import com.shiftmaster.app.data.ShiftRepository
import com.shiftmaster.app.shiftMaster
import com.shiftmaster.app.ui.MainActivity
import com.shiftmaster.app.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime

private const val EXTRA_EVENT_ID = "event_id"
private const val EXTRA_TRIGGER_AT = "trigger_at"
private const val CHANNEL = "event_reminders"

/** 개인 일정 알림. 일정마다 다음 한 번만 예약하고, 울릴 때 그다음 것을 예약한다. */
class EventReminderScheduler(
    private val context: Context,
    private val repository: ShiftRepository,
    private val settings: AppSettings,
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val mutex = Mutex()

    suspend fun rescheduleAll() = mutex.withLock {
        settings.reminderEventIds.forEach(::cancel)
        val now = LocalDateTime.now()
        val plan = repository.eventsWithReminder().mapNotNull { event -> nextReminder(event, now)?.let { event to it } }
        settings.reminderEventIds = plan.map { it.first.id }.toSet()
        plan.forEach { (event, at) -> schedule(event, at) }
    }

    private fun schedule(event: PersonalEvent, at: LocalDateTime) {
        val millis = TimeUtils.toEpochMillis(at)
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            intent(event.id).putExtra(EXTRA_TRIGGER_AT, millis),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, operation)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, operation)
        }
    }

    private fun cancel(id: Long) {
        PendingIntent.getBroadcast(context, 0, intent(id), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            ?.let {
                alarmManager.cancel(it)
                it.cancel()
            }
    }

    private fun intent(id: Long) = Intent(context, EventReminderReceiver::class.java)
        .setData(Uri.parse("sequence://event/$id"))
        .putExtra(EXTRA_EVENT_ID, id)
}

class EventReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.shiftMaster
        val id = intent.getLongExtra(EXTRA_EVENT_ID, 0L)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.personalEvent(id)?.takeIf { it.reminderMinutes != null }?.let { notify(context, it, intent) }
                app.eventReminders.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }

    private fun notify(context: Context, event: PersonalEvent, intent: Intent) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.reminder_channel))
                .build(),
        )
        // 울린 시각에 "몇 분 전"을 더하면 해당 회차의 시작 시각이다.
        val start = intent.getLongExtra(EXTRA_TRIGGER_AT, System.currentTimeMillis()) +
            (event.reminderMinutes ?: 0) * 60_000L
        val style = if (event.startMinuteOfDay == null) java.text.DateFormat.getDateInstance() else
            java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(event.title)
            .setContentText(listOfNotNull(style.format(java.util.Date(start)), event.location).joinToString(" · "))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify("event", event.id.toInt(), notification) }
    }
}
