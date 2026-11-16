package com.orbit.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val CHANNEL_TIMER = "orbit_timer"
const val CHANNEL_FOCUS_HIGH = "orbit_focus_high"
const val NOTIF_ID_TIMER = 4201
const val NOTIF_ID_DONE = 4202
const val ACTION_START = "com.orbit.app.TIMER_START"
const val ACTION_PAUSE = "com.orbit.app.TIMER_PAUSE"
const val ACTION_STOP = "com.orbit.app.TIMER_STOP"
const val ACTION_TIMER_END = "com.orbit.app.TIMER_END"
const val EXTRA_ENDS_AT = "ends_at"
const val EXTRA_PHASE = "phase"
const val EXTRA_TOTAL = "total_seconds"
const val EXTRA_NAME = "notification_name"
const val TIMER_PREFS = "orbit_timer"
const val KEY_PENDING_PHASE = "pending_phase"

/** Shared live state between the UI and the service. */
object FocusTimer {
    val running = mutableStateOf(false)
    /** epoch millis the current block ends at; 0 when idle/paused */
    val endsAt = mutableStateOf(0L)
    /** seconds remaining when paused (resume point) */
    val pausedRemaining = mutableStateOf(0)
    val phase = mutableStateOf("focus")
    val totalSeconds = mutableStateOf(0)
}

fun ensureTimerChannels(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (nm.getNotificationChannel(CHANNEL_TIMER) == null) {
        nm.createNotificationChannel(
            android.app.NotificationChannel(CHANNEL_TIMER, "Focus timer", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Ongoing countdown while a focus session runs"
            }
        )
    }
    if (nm.getNotificationChannel(CHANNEL_FOCUS_HIGH) == null) {
        nm.createNotificationChannel(
            android.app.NotificationChannel(CHANNEL_FOCUS_HIGH, "Focus alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Loud chime when a focus or break block ends"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 120, 300)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null)
            }
        )
    }
}

private fun timerNotification(context: Context, remainingSec: Int, phase: String): android.app.Notification {
    val mm = remainingSec / 60
    val ss = remainingSec % 60
    val label = if (phase == "focus") "Focus block running" else "Break running"
    val tapIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val tap = PendingIntent.getActivity(context, 77, tapIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return NotificationCompat.Builder(context, CHANNEL_TIMER)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(label)
        .setContentText(String.format(java.util.Locale.getDefault(), "%02d:%02d remaining", mm, ss))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(tap)
        .setSound(null)
        .setVibrate(null)
        .build()
}

private fun completionNotification(context: Context, phase: String): android.app.Notification {
    val tapIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val tap = PendingIntent.getActivity(context, 78, tapIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val text = if (phase == "focus") "Focus block complete. Breathe, stretch, water." else "Break over. Ready when you are."
    return NotificationCompat.Builder(context, CHANNEL_FOCUS_HIGH)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("Orbit")
        .setContentText(text)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
        .setVibrate(longArrayOf(0, 300, 120, 300))
        .setContentIntent(tap)
        .setAutoCancel(true)
        .build()
}

private fun ringOnce(context: Context) {
    try {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        RingtoneManager.getRingtone(context, uri)?.play()
    } catch (_: Exception) { /* silent path still posts the notification */ }
}

class TimerService : Service() {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var pendingPhase = "focus"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureTimerChannels(this)
        when (intent?.action) {
            ACTION_START -> {
                val endsAt = intent.getLongExtra(EXTRA_ENDS_AT, 0L)
                if (endsAt <= 0L) return START_NOT_STICKY
                val total = intent.getIntExtra(EXTRA_TOTAL, 0)
                pendingPhase = intent.getStringExtra(EXTRA_PHASE) ?: "focus"
                FocusTimer.running.value = true
                FocusTimer.endsAt.value = endsAt
                FocusTimer.phase.value = pendingPhase
                FocusTimer.totalSeconds.value = total
                FocusTimer.pausedRemaining.value = 0
                markTimerPending(this, pendingPhase)
                scheduleTimerEnd(this, endsAt, pendingPhase)
                startForeground(NOTIF_ID_TIMER, timerNotification(this, remainingSecFrom(endsAt), pendingPhase))
                scope.launch {
                    while (FocusTimer.running.value) {
                        val left = remainingSecFrom(endsAt)
                        if (left <= 0) {
                            fireCompletion()
                            return@launch
                        }
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIF_ID_TIMER, timerNotification(this@TimerService, left, pendingPhase))
                        delay(1000)
                    }
                }
                return START_STICKY
            }
            ACTION_PAUSE -> {
                FocusTimer.pausedRemaining.value = remainingSecFrom(FocusTimer.endsAt.value)
                FocusTimer.running.value = false
                FocusTimer.endsAt.value = 0L
                cancelTimerAlarm(this)
                clearTimerPending(this)
                scope.coroutineContext.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                FocusTimer.running.value = false
                FocusTimer.endsAt.value = 0L
                cancelTimerAlarm(this)
                clearTimerPending(this)
                scope.coroutineContext.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun fireCompletion() {
        val phase = pendingPhase
        // service and alarm can both reach here — only one of them gets to notify
        if (!claimTimerPending(this)) {
            scope.coroutineContext.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_DONE, completionNotification(this, phase))
        ringOnce(this)
        Orbit.init(this) // service can outlive the Activity; Orbit must be loaded to persist
        if (phase == "focus") Orbit.logSession(Orbit.settings.value.focusMinutes)
        cancelTimerAlarm(this)
        FocusTimer.running.value = false
        FocusTimer.endsAt.value = 0L
        FocusTimer.pausedRemaining.value = 0
        scope.coroutineContext.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.coroutineContext.cancel()
    }
}

fun remainingSecFrom(endsAtMillis: Long): Int =
    (((endsAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)).toInt()

fun startTimerService(context: Context, phase: String, totalSeconds: Int) {
    ensureTimerChannels(context)
    val intent = Intent(context, TimerService::class.java).apply {
        action = ACTION_START
        putExtra(EXTRA_ENDS_AT, System.currentTimeMillis() + totalSeconds * 1000L)
        putExtra(EXTRA_PHASE, phase)
        putExtra(EXTRA_TOTAL, totalSeconds)
    }
    try {
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
    } catch (e: SecurityException) {
        FocusTimer.running.value = false
        FocusTimer.endsAt.value = 0L
        FocusTimer.pausedRemaining.value = totalSeconds
        android.widget.Toast.makeText(context, "Could not start the timer (${e.message ?: "permission denied"})", android.widget.Toast.LENGTH_LONG).show()
    }
}

fun pauseTimerService(context: Context) {
    context.startService(Intent(context, TimerService::class.java).apply { action = ACTION_PAUSE })
}

fun stopTimerService(context: Context) {
    context.startService(Intent(context, TimerService::class.java).apply { action = ACTION_STOP })
}

/** Alarm fallback: if the process dies mid-session, this still fires the bell. */
fun scheduleTimerEnd(context: Context, endsAt: Long, phase: String) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, TimerEndReceiver::class.java).apply {
        action = ACTION_TIMER_END
        putExtra(EXTRA_PHASE, phase)
    }
    val pi = PendingIntent.getBroadcast(context, 4242, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    @Suppress("MissingPermission")
    runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi) }
        .onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pi) }
}

fun cancelTimerAlarm(context: Context) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, TimerEndReceiver::class.java).apply { action = ACTION_TIMER_END }
    val pi = PendingIntent.getBroadcast(context, 4242, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    am.cancel(pi)
}

private fun prefs(context: Context) = context.getSharedPreferences(TIMER_PREFS, Context.MODE_PRIVATE)

private fun markTimerPending(context: Context, phase: String) = prefs(context).edit().putString(KEY_PENDING_PHASE, phase).apply()
private fun clearTimerPending(context: Context) = prefs(context).edit().remove(KEY_PENDING_PHASE).apply()

/** Claim the pending session exactly once — whoever claims rings the bell and logs it. */
fun claimTimerPending(context: Context): Boolean {
    val p = prefs(context)
    if (p.getString(KEY_PENDING_PHASE, null) == null) return false
    p.edit().remove(KEY_PENDING_PHASE).apply()
    return true
}

class TimerEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ensureTimerChannels(context)
        // if the service already rang the bell (claimed the pending session), skip the duplicate
        if (!claimTimerPending(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val phase = intent.getStringExtra(EXTRA_PHASE) ?: "focus"
        nm.notify(NOTIF_ID_DONE, completionNotification(context, phase))
        ringOnce(context)
        if (phase == "focus") {
            Orbit.init(context)
            Orbit.logSession(Orbit.settings.value.focusMinutes)
        }
        FocusTimer.running.value = false
        FocusTimer.endsAt.value = 0L
        FocusTimer.pausedRemaining.value = 0
    }
}
