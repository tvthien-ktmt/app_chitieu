package com.example.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.logic.dateToIso
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class ReminderSettings(
    val enabled: Boolean = false,
    val hour: Int = 21,
    val minute: Int = 0,
)

/**
 * Only exception allowed to use SharedPreferences in Ví Nhỏ:
 * stores strictly reminder toggle, time, and lastEntryDate (no amounts or notes).
 */
object ReminderManager {
    private const val PREFS_NAME = "vi_nho_reminder_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_HOUR = "hour"
    private const val KEY_MINUTE = "minute"
    private const val KEY_LAST_ENTRY_DATE = "lastEntryDate"

    private const val CHANNEL_ID = "vi_nho_daily_reminder"
    private const val NOTIFICATION_ID = 7001
    private const val REQUEST_CODE = 7001

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readSettings(context: Context): ReminderSettings {
        val p = prefs(context)
        return ReminderSettings(
            enabled = p.getBoolean(KEY_ENABLED, false),
            hour = p.getInt(KEY_HOUR, 21).coerceIn(0, 23),
            minute = p.getInt(KEY_MINUTE, 0).coerceIn(0, 59),
        )
    }

    fun markEntryToday(context: Context, today: LocalDate = LocalDate.now()) {
        prefs(context).edit()
            .putString(KEY_LAST_ENTRY_DATE, dateToIso(today))
            .apply()
    }

    fun getLastEntryDate(context: Context): String =
        prefs(context).getString(KEY_LAST_ENTRY_DATE, "").orEmpty()

    fun setEnabled(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putInt(KEY_HOUR, safeHour)
            .putInt(KEY_MINUTE, safeMinute)
            .apply()
        if (enabled) {
            scheduleNext(context, safeHour, safeMinute, forceTomorrow = false)
        } else {
            cancel(context)
        }
    }

    fun updateTime(context: Context, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val current = readSettings(context)
        prefs(context).edit()
            .putInt(KEY_HOUR, safeHour)
            .putInt(KEY_MINUTE, safeMinute)
            .apply()
        if (current.enabled) {
            scheduleNext(context, safeHour, safeMinute, forceTomorrow = false)
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(buildAlarmPendingIntent(appContext))
    }

    fun disableAndCancel(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, false)
            .apply()
        cancel(context)
    }

    fun scheduleNext(
        context: Context,
        hour: Int,
        minute: Int,
        forceTomorrow: Boolean,
    ) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        if (forceTomorrow || !target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val triggerMillis = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerMillis,
            buildAlarmPendingIntent(appContext),
        )
    }

    fun rescheduleIfEnabled(context: Context, forceTomorrow: Boolean = false) {
        val settings = readSettings(context)
        if (settings.enabled) {
            scheduleNext(context, settings.hour, settings.minute, forceTomorrow = forceTomorrow)
        }
    }

    fun showReminderIfNeeded(context: Context) {
        val settings = readSettings(context)
        if (!settings.enabled) return

        val todayIso = dateToIso(LocalDate.now())
        if (getLastEntryDate(context) == todayIso) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wallet)
            .setContentTitle("Ví Nhỏ")
            .setContentText("Hôm nay bạn chưa ghi chi tiêu")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nhắc ghi chi tiêu",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Nhắc bạn ghi chép thu chi mỗi tối"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        ReminderManager.showReminderIfNeeded(context)
        // Always reschedule for the next day if still enabled.
        ReminderManager.rescheduleIfEnabled(context, forceTomorrow = true)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderManager.rescheduleIfEnabled(context, forceTomorrow = false)
        }
    }
}
