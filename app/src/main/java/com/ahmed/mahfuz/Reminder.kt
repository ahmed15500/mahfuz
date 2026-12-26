package com.ahmed.mahfuz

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

// تذكير الورد اليومي والتسميع الأسبوعي — منبهات محلية وإشعارات، بلا خادم.
object Reminder {
    private fun pending(ctx: Context, id: Int, title: String, body: String): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java)
            .putExtra("id", id).putExtra("title", title).putExtra("body", body)
        return PendingIntent.getBroadcast(
            ctx, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun apply(ctx: Context, s: Prefs) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // الورد اليومي
        val wirdPi = pending(ctx, 1, "ورد اليوم", "ست دقائق حفظ ومراجعة — افتح محفوظ")
        am.cancel(wirdPi)
        if (s.wirdReminder) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, s.wirdHour)
                set(Calendar.MINUTE, s.wirdMinute)
                set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            am.setInexactRepeating(
                AlarmManager.RTC_WAKEUP, cal.timeInMillis,
                AlarmManager.INTERVAL_DAY, wirdPi
            )
        }
        // التسميع الأسبوعي: الخميس 7:45 مساءً
        val tasmeePi = pending(ctx, 2, "التسميع الأسبوعي", "بكرة التسميع — جهز مواضعك")
        am.cancel(tasmeePi)
        if (s.tasmeeReminder) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 19)
                set(Calendar.MINUTE, 45)
                set(Calendar.SECOND, 0)
                while (get(Calendar.DAY_OF_WEEK) != Calendar.THURSDAY ||
                    timeInMillis <= System.currentTimeMillis()
                ) add(Calendar.DAY_OF_YEAR, 1)
            }
            am.setInexactRepeating(
                AlarmManager.RTC_WAKEUP, cal.timeInMillis,
                AlarmManager.INTERVAL_DAY * 7, tasmeePi
            )
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Reminder.apply(ctx, SettingsStore.load(ctx))
            return
        }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("mahfuz", "محفوظ", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, "mahfuz")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(intent.getStringExtra("title") ?: "محفوظ")
            .setContentText(intent.getStringExtra("body") ?: "")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(intent.getIntExtra("id", 1), n)
    }
}
