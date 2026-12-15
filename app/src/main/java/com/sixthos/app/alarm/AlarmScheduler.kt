package com.sixthos.app.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.sixthos.app.MainActivity
import com.sixthos.app.data.AlarmCategory
import com.sixthos.app.data.AlarmOccurrence
import com.sixthos.app.data.AlarmSetting
import com.sixthos.app.data.AlarmStyle
import com.sixthos.app.data.AppState
import com.sixthos.app.data.Repository
import com.sixthos.app.data.Ringtone
import com.sixthos.app.data.Snooze
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.data.TaskDef
import com.sixthos.app.data.TaskStatus
import com.sixthos.app.data.TemplateOverride
import com.sixthos.app.domain.DayPlanner
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.time.NetworkClock
import java.time.LocalDateTime
import kotlin.random.Random

@Immutable
data class ReadinessStatus(
    val overlayOk: Boolean,
    val notificationsOk: Boolean,
    val exactAlarmsOk: Boolean,
    val fullScreenIntentOk: Boolean,
    val batteryUnrestrictedOk: Boolean,
    val alarmVolumePercent: Int,
) {
    val volumeOk: Boolean
        get() = alarmVolumePercent >= MIN_ALARM_VOLUME_PERCENT

    val allReady: Boolean
        get() = overlayOk &&
            notificationsOk &&
            exactAlarmsOk &&
            fullScreenIntentOk &&
            batteryUnrestrictedOk &&
            volumeOk

    companion object {
        const val MIN_ALARM_VOLUME_PERCENT = 40
    }
}

@Immutable
data class ArithmeticPuzzle(
    val expression: String,
    val answer: Int,
)

object AlarmScheduler {
    const val ACTION_ALARM = "com.sixthos.app.ACTION_ALARM"
    const val ACTION_TIMER_END = "com.sixthos.app.ACTION_TIMER_END"
    const val ACTION_QUICK_DONE = "com.sixthos.app.ACTION_QUICK_DONE"
    const val ACTION_QUICK_SKIP = "com.sixthos.app.ACTION_QUICK_SKIP"

    const val NAP_WORKDAY_ID = "nap_w"
    const val NAP_WEEKEND_ID = "nap_h"
    const val NAP_WORKDAY_MIN = 815 // 13:35 (25m before 14:00 afternoon study block)
    const val NAP_WEEKEND_MIN = 815 // 13:35

    fun defaultSettingForTask(task: TaskDef): AlarmSetting {
        if (task.id == "w2" || task.id == "h2") {
            return AlarmSetting(
                enabled = true,
                style = AlarmStyle.FULL,
                ringtone = Ringtone.DAWN_RADAR,
                puzzle = false,
            )
        }
        val ringtone = when (task.category) {
            TaskCategory.WORKOUT -> Ringtone.WORKOUT_PULSE
            TaskCategory.NAP -> Ringtone.NAP_SIREN
            else -> Ringtone.TASK_STRIKE
        }
        return AlarmSetting(
            enabled = true,
            style = AlarmStyle.FULL,
            ringtone = ringtone,
            puzzle = false,
        )
    }

    fun defaultNapSetting(): AlarmSetting = AlarmSetting(
        enabled = true,
        style = AlarmStyle.FULL,
        ringtone = Ringtone.NAP_SIREN,
        puzzle = false,
    )

    fun generatePuzzle(): ArithmeticPuzzle {
        val rng = Random(NetworkClock.nowMillis())
        val a = rng.nextInt(11, 20)
        val b = rng.nextInt(3, 10)
        val c = rng.nextInt(10, 41)
        return ArithmeticPuzzle(
            expression = "($a × $b) + $c = ?",
            answer = (a * b) + c,
        )
    }

    fun checkReadiness(context: Context): ReadinessStatus {
        val overlayOk = Settings.canDrawOverlays(context)

        val notificationsOk = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAlarmsOk = if (Build.VERSION.SDK_INT >= 31) {
            am.canScheduleExactAlarms()
        } else {
            true
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val fullScreenIntentOk = if (Build.VERSION.SDK_INT >= 34) {
            nm.canUseFullScreenIntent()
        } else {
            true
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryUnrestrictedOk = pm.isIgnoringBatteryOptimizations(context.packageName)

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val vol = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        val volumePercent = ((vol * 100.0) / maxVol).toInt().coerceIn(0, 100)

        return ReadinessStatus(
            overlayOk = overlayOk,
            notificationsOk = notificationsOk,
            exactAlarmsOk = exactAlarmsOk,
            fullScreenIntentOk = fullScreenIntentOk,
            batteryUnrestrictedOk = batteryUnrestrictedOk,
            alarmVolumePercent = volumePercent,
        )
    }

    fun computeOccurrences(state: AppState, now: LocalDateTime, todayOnly: Boolean = false): List<AlarmOccurrence> {
        val today = now.toLocalDate()
        val firedSet = state.firedKeys.toHashSet()
        val result = mutableListOf<AlarmOccurrence>()

        // Look past a completely free tomorrow so the next school morning can still wake the app.
        for (dayOffset in 0L..(if (todayOnly) 0L else 7L)) {
            if (dayOffset > 1 && result.any { it.triggerAtMs >= TimeFormat.toEpochMs(today.plusDays(1).atStartOfDay()) }) break
            val date = today.plusDays(dayOffset)
            val dateStr = date.toString()
            val isToday = dayOffset == 0L
            val projected = if (isToday) state else DayPlanner.project(state, date)
            val template = StateEngine.resolveTemplate(date, projected.templateOverride)
            val tasks = StateEngine.scheduledTasks(projected, date, if (isToday) TimeFormat.minOfDay(now) else 0)
            for (task in tasks) {
                if (isToday) {
                    val status = state.tasks[task.id]?.status ?: TaskStatus.PENDING
                    if (status == TaskStatus.DONE || status == TaskStatus.ACTIVE || status == TaskStatus.SKIPPED || status == TaskStatus.EXPIRED) {
                        continue
                    }
                }
                val setting = state.blockAlarmOverrides[task.id] ?: defaultSettingForTask(task)
                if (!setting.enabled) continue

                val startMin = if (isToday) {
                    StateEngine.effectiveTimes(task, tasks, state.alarmShift).first
                } else {
                    task.startMin
                }
                val key = "${dateStr}_${task.id}_${TimeFormat.formatMinOfDay(startMin)}"
                if (key in firedSet) continue

                val triggerMs = TimeFormat.toEpochMs(date.atTime(startMin / 60, startMin % 60))
                val category = when {
                    task.id == "w2" || task.id == "h2" -> AlarmCategory.DAWN
                    task.category == TaskCategory.STUDY -> AlarmCategory.STUDY
                    task.category == TaskCategory.NAP -> AlarmCategory.NAP
                    task.category == TaskCategory.WORKOUT -> AlarmCategory.WORKOUT
                    task.category == TaskCategory.READING -> AlarmCategory.READING
                    task.category == TaskCategory.CYBER -> AlarmCategory.CYBER
                    else -> AlarmCategory.CUSTOM
                }
                result.add(
                    AlarmOccurrence(
                        id = task.id,
                        key = key,
                        triggerAtMs = triggerMs,
                        label = task.title,
                        category = category,
                        ringtone = setting.ringtone,
                        style = setting.style,
                        puzzle = setting.puzzle,
                        taskId = task.id,
                        durationSec = 10,
                        subtitle = "حان وقت المهمة الآن — ينطفئ المنبه تلقائياً بعد ١٠ ثوانٍ",
                    ),
                )
            }

            // Dedicated Nap wakeup alarm
            val napId = if (template == TemplateOverride.WEEKEND) NAP_WEEKEND_ID else NAP_WORKDAY_ID
            val afterNapTaskId = if (template == TemplateOverride.WEEKEND) "h6" else "w6"
            val napSetting = state.blockAlarmOverrides[napId] ?: defaultNapSetting()
            val napTaskStatus = if (isToday) state.tasks[afterNapTaskId]?.status else null
            val effNapMin = if (template == TemplateOverride.WEEKEND) NAP_WEEKEND_MIN else NAP_WORKDAY_MIN
            val napStillRelevant = projected.todayPlan?.silenceNap != true && (
                tasks.any { it.id == afterNapTaskId && StateEngine.effectiveTimes(it, tasks, state.alarmShift).first > effNapMin } &&
                    napTaskStatus != TaskStatus.DONE &&
                    napTaskStatus != TaskStatus.ACTIVE &&
                    napTaskStatus != TaskStatus.SKIPPED &&
                    napTaskStatus != TaskStatus.EXPIRED
                )
            if (napSetting.enabled && napStillRelevant) {
                val key = "${dateStr}_${napId}_${TimeFormat.formatMinOfDay(effNapMin)}"
                if (key !in firedSet) {
                    val triggerMs = TimeFormat.toEpochMs(date.atTime(effNapMin / 60, effNapMin % 60))
                    result.add(
                        AlarmOccurrence(
                            id = napId,
                            key = key,
                            triggerAtMs = triggerMs,
                            label = "انتهاء القيلولة — الاستيقاظ الحاسم",
                            category = AlarmCategory.NAP,
                            ringtone = napSetting.ringtone,
                            style = napSetting.style,
                            puzzle = napSetting.puzzle,
                            taskId = afterNapTaskId,
                            durationSec = 10,
                            subtitle = "الانتقال للكتلة التالية الآن",
                        ),
                    )
                }
            }

        }

        // A weekly custom alarm may be the only enabled alarm.
        for (offset in 0L..(if (todayOnly) 0L else 7L)) {
            val date = today.plusDays(offset)
            val dateStr = date.toString()
            val isoDay = date.dayOfWeek.value
            for (custom in state.customAlarms) {
                if (!custom.enabled || isoDay !in custom.days) continue
                val mins = TimeFormat.parseHhMm(custom.hhmm) ?: continue
                val key = "${dateStr}_${custom.id}_${TimeFormat.formatMinOfDay(mins)}"
                if (key in firedSet) continue
                val triggerMs = TimeFormat.toEpochMs(date.atTime(mins / 60, mins % 60))
                result.add(
                    AlarmOccurrence(
                        id = custom.id,
                        key = key,
                        triggerAtMs = triggerMs,
                        label = custom.label.ifBlank { "منبه مخصص" },
                        category = custom.category,
                        ringtone = custom.ringtone,
                        style = AlarmStyle.FULL,
                        puzzle = custom.puzzle,
                        taskId = null,
                        isSnooze = false,
                        isCustom = true,
                        durationSec = 10,
                        subtitle = "منبه مخصص — ينطفئ تلقائياً بعد ١٠ ثوانٍ",
                    ),
                )
            }
        }

        // Snoozes & over-screen test alarms
        for (snooze in state.snoozes) {
            val dt = TimeFormat.fromEpochMs(snooze.fireAtMs)
            val key = "${dt.toLocalDate()}_snooze_${snooze.id}_${TimeFormat.formatClock(dt)}"
            if (key in firedSet) continue
            result.add(
                AlarmOccurrence(
                    id = snooze.id,
                    key = key,
                    triggerAtMs = snooze.fireAtMs,
                    label = snooze.label,
                    category = snooze.category,
                    ringtone = snooze.ringtone,
                    style = AlarmStyle.FULL,
                    puzzle = snooze.puzzle,
                    taskId = snooze.taskId,
                    isSnooze = true,
                    isCustom = false,
                    durationSec = 10,
                    subtitle = if (snooze.originalAlarmId == "test") "اختبار تنبيه لعشر ثوانٍ" else "انتهت الغفوة",
                ),
            )
        }

        return result.sortedBy { it.triggerAtMs }
    }

    fun upcomingOccurrences(state: AppState, now: LocalDateTime): List<AlarmOccurrence> {
        val nowMs = TimeFormat.toEpochMs(now)
        return computeOccurrences(state, now).filter { it.triggerAtMs > nowMs }
    }

    /** UI projection only. Do not queue a timer twice, or mutate the live state when previewing it. */
    fun nextAlert(state: AppState, now: LocalDateTime): AlarmOccurrence? {
        val upcoming = upcomingOccurrences(state, now).firstOrNull()
        val timer = state.activeTimer ?: return upcoming
        if (timer.pausedAtMs != null || state.blockAlarmOverrides[timer.taskId]?.enabled == false) return upcoming
        val target = timer.nextBoundaryMs
        if (target <= TimeFormat.toEpochMs(now) || (upcoming != null && upcoming.triggerAtMs < target)) return upcoming
        // Use the same priority when a custom reminder and a timer are simultaneous.
        val preview = AlarmReconciler.reconcile(state, TimeFormat.fromEpochMs(target)).alert ?: return upcoming
        return if (preview.id == "timer_${timer.taskId}" && target == timer.blockEndMs) {
            preview.copy(label = preview.label.replaceFirst("انتهى وقت ", "نهاية "))
        } else preview
    }

    @Synchronized
    fun syncAndScheduleAll(context: Context, deliver: Boolean = true): Boolean {
        val appCtx = context.applicationContext
        val now = NetworkClock.nowDateTime()
        var alert: AlarmOccurrence? = null
        Repository.update { state ->
            val result = AlarmReconciler.reconcile(state, now)
            alert = result.alert
            result.state
        }
        val event = alert?.takeIf { deliver }
        val ringing = event != null && event.style == AlarmStyle.FULL && RingService.start(appCtx, event)
        if (event != null && !ringing) {
            NotificationHelper.postTaskAlert(appCtx, event.label, event.subtitle.ifBlank { event.categoryLabel })
        }
        rescheduleAlarms(appCtx)
        rescheduleTimerAlert(appCtx)
        return ringing
    }

    private fun schedule(am: AlarmManager, target: Long, show: PendingIntent, pending: PendingIntent) {
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            try {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(target, show), pending)
                return
            } catch (_: SecurityException) {
                // Permission can be revoked between check and scheduling.
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pending)
    }

    fun rescheduleAlarms(context: Context) {
        val appCtx = context.applicationContext
        val now = NetworkClock.nowDateTime()
        val state = Repository.state.value
        val next = upcomingOccurrences(state, now).firstOrNull()

        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(appCtx, AlarmReceiver::class.java)
            .setAction(ACTION_ALARM)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val pi = PendingIntent.getBroadcast(
            appCtx,
            1000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)

        if (next == null) return
        val wallTriggerMs = NetworkClock.toDeviceWallMillis(next.triggerAtMs)
            .coerceAtLeast(System.currentTimeMillis() + 500L)
        val showIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPi = PendingIntent.getActivity(
            appCtx,
            1001,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        schedule(am, wallTriggerMs, showPi, pi)
    }

    fun rescheduleTimerAlert(context: Context) {
        val appCtx = context.applicationContext
        val state = Repository.state.value
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(appCtx, AlarmReceiver::class.java)
            .setAction(ACTION_TIMER_END)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val pi = PendingIntent.getBroadcast(
            appCtx,
            2000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)

        val rawTimer = state.activeTimer
        if (rawTimer == null) {
            NotificationHelper.cancelOngoingTimer(appCtx)
            return
        }

        val nowMs = NetworkClock.nowMillis()
        val timer = rawTimer
        val now = TimeFormat.fromEpochMs(nowMs)
        val task = StateEngine.todayTasks(state, now.toLocalDate(), TimeFormat.minOfDay(now))
            .firstOrNull { it.id == timer.taskId }
        val taskTitle = task?.title ?: "المهمة الحالية"

        val targetMs = timer.nextBoundaryMs

        val isPaused = timer.pausedAtMs != null
        val remainingText = TimeFormat.formatCountdown(targetMs - (timer.pausedAtMs ?: nowMs))
        val wallTargetMs = NetworkClock.toDeviceWallMillis(targetMs)
            .coerceAtLeast(System.currentTimeMillis() + 500L)
        NotificationHelper.showOngoingTimer(
            appCtx, taskTitle, wallTargetMs, isPaused, remainingText, timer,
            task?.requiresPaperCheck == true && state.tasks[timer.taskId]?.paperChecked != true,
        )

        // Even a muted timer must expire and remove its ongoing notification.
        if (isPaused || state.blockAlarmOverrides[timer.taskId]?.enabled == false) {
            val cleanupMs = if (isPaused) StateEngine.timerDeadline(state, timer) else targetMs
            if (cleanupMs > nowMs) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, NetworkClock.toDeviceWallMillis(cleanupMs), pi)
            }
        } else if (targetMs > nowMs) {
            val showIntent = Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val showPi = PendingIntent.getActivity(
                appCtx,
                2001,
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            schedule(am, wallTargetMs, showPi, pi)
        }
    }

    fun scheduleLockScreenTestAlarm(context: Context, delaySeconds: Int = 5) {
        val fireAtMs = NetworkClock.nowMillis() + delaySeconds * 1000L
        val testSnooze = Snooze(
            id = "test_${NetworkClock.nowMillis()}",
            originalAlarmId = "test",
            label = "اختبار منبه الـ ١٠ ثوانٍ فوق الشاشة",
            fireAtMs = fireAtMs,
            ringtone = Ringtone.TASK_STRIKE,
            category = AlarmCategory.STUDY,
            taskId = null,
            puzzle = false,
        )
        Repository.update { s -> s.copy(snoozes = s.snoozes + testSnooze) }
        rescheduleAlarms(context)
    }
}
