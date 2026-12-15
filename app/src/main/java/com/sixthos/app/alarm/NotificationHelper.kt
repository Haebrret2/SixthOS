package com.sixthos.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sixthos.app.data.ActiveTimer
import androidx.core.app.NotificationCompat
import com.sixthos.app.MainActivity
import com.sixthos.app.R

object NotificationHelper {
    const val CHANNEL_ALARMS_RING = "alarms_ring_v3"
    const val CHANNEL_TASK_ALERTS = "task_alerts"
    const val CHANNEL_TIMER_ONGOING = "timer_ongoing"

    const val NOTIFICATION_ID_RING = 1001
    const val NOTIFICATION_ID_TIMER = 1002

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ringChannel = NotificationChannel(
            CHANNEL_ALARMS_RING,
            "منبه المهام فوق الشاشة (١٠ ثوانٍ)",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "تنبيه قوي لمدة 10 ثوانٍ عند بداية ونهاية كل مهمة فوق التطبيقات وشاشة القفل"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_TASK_ALERTS,
            "تنبيهات المهام",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "إشعارات الانتقال بين المهام"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val timerChannel = NotificationChannel(
            CHANNEL_TIMER_ONGOING,
            "المهمة الحالية (مباشر)",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "يعرض المهمة الحالية والعد التنازلي أثناء استخدامك لتطبيقات أخرى"
            setSound(null, null)
            enableVibration(false)
        }

        nm.createNotificationChannel(ringChannel)
        nm.createNotificationChannel(alertsChannel)
        nm.createNotificationChannel(timerChannel)
    }

    internal fun timerUri(timer: ActiveTimer): String =
        "sixthos://timer/${Uri.encode(timer.taskId)}/${timer.startedAtMs}"

    fun showOngoingTimer(
        context: Context,
        title: String,
        targetEndMs: Long,
        paused: Boolean,
        pausedRemainingText: String,
        timer: ActiveTimer,
        needsPaper: Boolean,
    ) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("openToday", true)
        }
        val openPi = PendingIntent.getActivity(
            context,
            4001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val donePi = PendingIntent.getBroadcast(
            context,
            4002,
            Intent(context, AlarmReceiver::class.java).setData(Uri.parse(timerUri(timer))).setAction(AlarmScheduler.ACTION_QUICK_DONE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val skipPi = PendingIntent.getBroadcast(
            context,
            4003,
            Intent(context, AlarmReceiver::class.java).setData(Uri.parse(timerUri(timer))).setAction(AlarmScheduler.ACTION_QUICK_SKIP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_TIMER_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_sixth)
            .setContentTitle(title)
            .setContentIntent(openPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, if (needsPaper) "تأكيد الحلّ" else "أنجزت ✓", if (needsPaper) openPi else donePi)
            .addAction(0, "تخطّي", skipPi)

        if (paused) {
            builder.setContentText("متوقف مؤقتاً · $pausedRemainingText")
        } else {
            builder
                .setContentText("المهمة جارية الآن — تنتقل تلقائياً عند انتهاء الوقت")
                .setWhen(targetEndMs)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.areNotificationsEnabled()) nm.notify(NOTIFICATION_ID_TIMER, builder.build())
    }

    fun cancelOngoingTimer(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_TIMER)
    }

    fun postTaskAlert(context: Context, title: String, body: String) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("openToday", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            (System.currentTimeMillis() % 100_000L).toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_TASK_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_sixth)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.areNotificationsEnabled()) nm.notify((500 + (System.currentTimeMillis() % 500)).toInt(), notification)
    }
}
