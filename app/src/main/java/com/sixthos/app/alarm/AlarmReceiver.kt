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
        // Hold a bridge wake-lock so XOS cannot re-freeze the CPU before RingService takes over.
        acquireBridgeLock(appCtx)
        var launchedRingService = false

        try {
            NetworkClock.init(appCtx)
            Repository.init(appCtx)
            NotificationHelper.ensureChannels(appCtx)

            launchedRingService = when (intent.action) {
                AlarmScheduler.ACTION_ALARM -> handleAlarmTrigger(appCtx)
                AlarmScheduler.ACTION_TIMER_END -> handleTimerEnd(appCtx)
                AlarmScheduler.ACTION_QUICK_DONE -> {
                    handleQuickDone(appCtx)
                    false
                }
                AlarmScheduler.ACTION_QUICK_SKIP -> {
                    handleQuickSkip(appCtx)
                    false
                }
                else -> false
            }
        } finally {
            // When RingService was launched it releases the bridge lock itself right after
            // acquiring its own locks (the 8s timeout is only a safety net).
            if (!launchedRingService) releaseBridgeLock()
        }
    }

    /** @return true when RingService was started (it then owns the wake-lock handoff). */
    private fun handleAlarmTrigger(context: Context): Boolean {
        val now = NetworkClock.nowDateTime()
        val nowMs = TimeFormat.toEpochMs(now)

        // Evaluate due occurrences BEFORE syncWithClock marks the starting task ACTIVE!
        val rolled = StateEngine.rolloverIfNeeded(Repository.state.value, now.toLocalDate())
        val allBeforeSync = AlarmScheduler.computeOccurrences(rolled, now)
        val due = allBeforeSync.filter { it.triggerAtMs <= nowMs + 20_000L }

        val synced = StateEngine.syncWithClock(rolled, now).state
        var launched = false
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
            if (occ.style == AlarmStyle.NOTIFY) {
                NotificationHelper.postTaskAlert(context, occ.label, occ.subtitle.ifBlank { occ.category.labelAr })
            } else {
                RingService.start(context, occ.copy(durationSec = 10))
                launched = true
            }
        } else {
            Repository.replaceState(synced)
        }

        AlarmScheduler.rescheduleAlarms(context)
        AlarmScheduler.rescheduleTimerAlert(context)
        return launched
    }

    private fun handleTimerEnd(context: Context): Boolean {
        val now = NetworkClock.nowDateTime()
        val nowMs = TimeFormat.toEpochMs(now)
        val nowMin = TimeFormat.minOfDay(now)
        val state = Repository.state.value
        val rawTimer = state.activeTimer ?: run {
            AlarmScheduler.syncAndScheduleAll(context)
            return false
        }
        val todayTasks = StateEngine.todayTasks(state, now.toLocalDate(), nowMin)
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
            return true
        }

        // Task time ended: automatically expire the current task and swap to the next station.
        val syncOutcome = StateEngine.syncWithClock(state, now.plusSeconds(2))
        val nextTask = syncOutcome.enteredTask

        // Mark the next task's start key as fired so it doesn't double-ring a second later.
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
        return true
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

    companion object {
        @Volatile
        private var bridgeWakeLock: PowerManager.WakeLock? = null

        @Synchronized
        fun acquireBridgeLock(context: Context, timeoutMs: Long = 8_000L) {
            runCatching {
                val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
                val lock = bridgeWakeLock ?: pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "SixthOS::ReceiverBridgeLock",
                ).apply { setReferenceCounted(false) }
                bridgeWakeLock = lock
                lock.acquire(timeoutMs)
            }
        }

        @Synchronized
        fun releaseBridgeLock() {
            runCatching { bridgeWakeLock?.let { if (it.isHeld) it.release() } }
        }
    }
}
