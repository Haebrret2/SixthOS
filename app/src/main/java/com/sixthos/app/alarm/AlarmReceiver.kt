package com.sixthos.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.sixthos.app.data.AlarmCategory
import com.sixthos.app.data.AlarmOccurrence
import com.sixthos.app.data.AlarmStyle
import com.sixthos.app.data.PomoPhase
import com.sixthos.app.data.Repository
import com.sixthos.app.data.Ringtone
import com.sixthos.app.data.TimerMode
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.time.NetworkClock

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        // Hold an immediate bridge wake-lock so XOS cannot re-freeze CPU before RingService starts!
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val bridgeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SixthOS::ReceiverBridgeLock",
        ).apply {
            setReferenceCounted(false)
            runCatching { acquire(12_000L) }
        }

        try {
            NetworkClock.init(appCtx)
            Repository.init(appCtx)
            NotificationHelper.ensureChannels(appCtx)

            when (intent.action) {
                AlarmScheduler.ACTION_ALARM -> handleAlarmTrigger(appCtx)
                AlarmScheduler.ACTION_TIMER_END -> handleTimerEnd(appCtx)
                AlarmScheduler.ACTION_QUICK_DONE -> handleQuickDone(appCtx)
                AlarmScheduler.ACTION_QUICK_SKIP -> handleQuickSkip(appCtx)
            }
        } finally {
            // Keep bridge lock alive for 1.5s if RingService was started, or let timeout/RingService take over
            if (RingService.currentAlarm.value == null) {
                runCatching { if (bridgeLock.isHeld) bridgeLock.release() }
            }
        }
    }

    private fun handleAlarmTrigger(context: Context) {
        val now = NetworkClock.nowDateTime()
        val nowMs = TimeFormat.toEpochMs(now)

        // CRITICAL FIX: Evaluate due occurrences BEFORE syncWithClock marks the starting task ACTIVE!
        val rolled = StateEngine.rolloverIfNeeded(Repository.state.value, now.toLocalDate())
        val allBeforeSync = AlarmScheduler.computeOccurrences(rolled, now)
        val due = allBeforeSync.filter { it.triggerAtMs <= nowMs + 20_000L }

        val synced = StateEngine.syncWithClock(rolled, now).state
        if (due.isNotEmpty()) {
            val dueKeys = due.map { it.key }.toSet()
            val dueSnoozeIds = due.filter { it.isSnooze }.map { it.id }.toSet()
            Repository.replaceState(
                synced.copy(
                    firedKeys = (synced.firedKeys + dueKeys).distinct().takeLast(120),
                    snoozes = synced.snoozes.filterNot { it.id in dueSnoozeIds },
                ),
            )
            val occ = due.last()
            RingService.start(context, occ.copy(durationSec = 10))
        } else {
            Repository.replaceState(synced)
        }

        AlarmScheduler.rescheduleAlarms(context)
        AlarmScheduler.rescheduleTimerAlert(context)
    }

    private fun handleTimerEnd(context: Context) {
        val now = NetworkClock.nowDateTime()
        val nowMs = TimeFormat.toEpochMs(now)
        val state = Repository.state.value
        val rawTimer = state.activeTimer ?: run {
            AlarmScheduler.syncAndScheduleAll(context)
            return
        }
        val todayTasks = StateEngine.todayTasks(state, now.toLocalDate())
        val currentTask = todayTasks.firstOrNull { it.id == rawTimer.taskId }
        val taskTitle = currentTask?.title ?: "المهمة الحالية"

        if (rawTimer.mode == TimerMode.POMODORO && nowMs + 1500L < rawTimer.blockEndMs) {
            val advanced = StateEngine.advancePomodoroIfNeeded(rawTimer, nowMs + 1500L)
            Repository.update { it.copy(activeTimer = advanced) }
            val label = if (advanced.pomoPhase == PomoPhase.REST) {
                "استراحة ١٠ دقائق — أرح عينيك"
            } else {
                "انتهت الاستراحة — عُد للتركيز (الدورة ${advanced.pomoCycle})"
            }
            val occ = AlarmOccurrence(
                id = "pomo_$nowMs",
                key = "pomo_$nowMs",
                triggerAtMs = nowMs,
                label = label,
                category = AlarmCategory.STUDY,
                ringtone = Ringtone.TASK_STRIKE,
                style = AlarmStyle.FULL,
                puzzle = false,
                taskId = rawTimer.taskId,
                durationSec = 10,
                subtitle = taskTitle,
            )
            RingService.start(context, occ)
            AlarmScheduler.rescheduleTimerAlert(context)
            return
        }

        // Task time ended! Automatically expire current task and swap to the next station!
        val syncOutcome = StateEngine.syncWithClock(state, now.plusSeconds(2))
        val nextTask = syncOutcome.enteredTask

        // Also mark nextTask's start key as fired so it doesn't double-ring 1 second later
        val nextFiredKeys = if (nextTask != null) {
            val (effS, _) = StateEngine.effectiveTimes(nextTask, todayTasks, syncOutcome.state.alarmShift)
            val k = "${now.toLocalDate()}_${nextTask.id}_${TimeFormat.formatMinOfDay(effS)}"
            (syncOutcome.state.firedKeys + k).distinct().takeLast(120)
        } else {
            syncOutcome.state.firedKeys
        }
        Repository.replaceState(syncOutcome.state.copy(firedKeys = nextFiredKeys))

        val headline = if (nextTask != null) {
            "الآن: ${nextTask.title}"
        } else {
            "أحسنت! انتهى وقت: $taskTitle"
        }
        val sub = if (nextTask != null) {
            "انتهى وقت «$taskTitle» وانتقلنا للمحطة التالية"
        } else {
            "خذ قسطاً من الراحة قبل محطتك القادمة"
        }

        val occ = AlarmOccurrence(
            id = "end_${rawTimer.taskId}_$nowMs",
            key = "end_${rawTimer.taskId}_$nowMs",
            triggerAtMs = nowMs,
            label = headline,
            category = AlarmCategory.STUDY,
            ringtone = Ringtone.TASK_STRIKE,
            style = AlarmStyle.FULL,
            puzzle = false,
            taskId = nextTask?.id,
            durationSec = 10,
            subtitle = sub,
        )
        RingService.start(context, occ)
        AlarmScheduler.rescheduleAlarms(context)
        AlarmScheduler.rescheduleTimerAlert(context)
    }

    private fun handleQuickDone(context: Context) {
        val now = NetworkClock.nowDateTime()
        val taskId = Repository.state.value.activeTimer?.taskId ?: return
        Repository.update { s ->
            StateEngine.completeAndAdvance(s, taskId, now, forceConfirmPaper = true).state
        }
        AlarmScheduler.rescheduleAlarms(context)
        AlarmScheduler.rescheduleTimerAlert(context)
    }

    private fun handleQuickSkip(context: Context) {
        val now = NetworkClock.nowDateTime()
        val taskId = Repository.state.value.activeTimer?.taskId ?: return
        Repository.update { s ->
            StateEngine.skipAndAdvance(s, taskId, now).state
        }
        AlarmScheduler.rescheduleAlarms(context)
        AlarmScheduler.rescheduleTimerAlert(context)
    }
}
