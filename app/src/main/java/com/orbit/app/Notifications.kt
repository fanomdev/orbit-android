package com.orbit.app

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

const val CHANNEL_REMINDERS = "orbit_reminders"
const val CHANNEL_FOCUS = "orbit_focus"
const val ACTION_REMINDER = "com.orbit.app.REMINDER"
const val EXTRA_TITLE = "title"

fun ensureChannels(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (nm.getNotificationChannel(CHANNEL_REMINDERS) == null) {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Task and goal reminders"
            }
        )
    }
    if (nm.getNotificationChannel(CHANNEL_FOCUS) == null) {
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FOCUS, "Focus", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Pomodoro session completion"
            }
        )
    }
}

fun postReminder(context: Context, title: String, channel: String = CHANNEL_REMINDERS) {
    ensureChannels(context)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val pi = PendingIntent.getActivity(context, title.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val n = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("Orbit")
        .setContentText(title)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build()
    nm.notify(title.hashCode(), n)
}

/** Schedule a reminder at local 09:00 on the task's due day (skips past alarms and done tasks). */
fun scheduleReminder(context: Context, task: Task) {
    val due = task.due ?: return
    if (task.done) return
    val fire = Calendar.getInstance().apply {
        timeInMillis = due
        set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
    }.timeInMillis
    if (fire <= System.currentTimeMillis()) return

    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ReminderReceiver::class.java).apply {
        action = ACTION_REMINDER
        putExtra(EXTRA_TITLE, task.title)
        putExtra("id", task.id)
    }
    val pi = PendingIntent.getBroadcast(
        context, task.id.hashCode(), intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    @SuppressLint("ScheduleExactAlarm")
    runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire, pi) }
        .onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire, pi) }
}

fun cancelReminder(context: Context, taskId: String) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ReminderReceiver::class.java).apply { action = ACTION_REMINDER }
    val pi = PendingIntent.getBroadcast(
        context, taskId.hashCode(), intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    am.cancel(pi)
}

fun rescheduleAllReminders(context: Context) {
    Orbit.tasks.forEach { scheduleReminder(context, it) }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Reminder"
        val id = intent.getStringExtra("id")
        // done tasks stay silent
        if (id != null && Orbit.tasks.any { it.id == id && it.done }) return
        postReminder(context, title, CHANNEL_REMINDERS)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Orbit.init(context)
        rescheduleAllReminders(context)
    }
}
