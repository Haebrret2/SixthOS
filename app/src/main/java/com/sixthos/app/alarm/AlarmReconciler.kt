package com.sixthos.app.alarm

import com.sixthos.app.data.AlarmCategory
import com.sixthos.app.data.AlarmOccurrence
import com.sixthos.app.data.AlarmStyle
import com.sixthos.app.data.AppState
import com.sixthos.app.data.PomoPhase
import com.sixthos.app.data.Ringtone
import com.sixthos.app.data.TimerMode
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import java.time.LocalDateTime

/** One transition for the receiver, foreground clock and resume. The first caller claims the alert. */
internal object AlarmReconciler {
    private const val GRACE_MS = 90_000L
    data class Result(val state: AppState, val alert: AlarmOccurrence?)

    fun reconcile(input: AppState, now: LocalDateTime): Result {
        val today = now.toLocalDate()
        val ms = TimeFormat.toEpochMs(now)
        val state = StateEngine.rolloverIfNeeded(input, today)
        if (state.lastActiveDate != today.toString()) return Result(state, null)
        // Capture candidates before sync changes PENDING to ACTIVE, even on a cold start.
        val candidates = AlarmScheduler.computeOccurrences(state, now, todayOnly = true)
        val transition = StateEngine.syncWithClock(state, now)
        val synced = transition.state
        val due = candidates.filter { it.triggerAtMs in (ms - GRACE_MS)..ms }
        val starts = due.filter {
            it.isCustom || it.isSnooze || it.category == AlarmCategory.NAP ||
                it.taskId == synced.activeTimer?.taskId
        }
        val timer = state.activeTimer
        val ended = transition.expiredTask
        val entered = transition.enteredTask
        val phase = synced.activeTimer
        val setting = timer?.let { state.blockAlarmOverrides[it.taskId] }
        val timerAlert = if (timer == null || timer.pausedAtMs != null || setting?.enabled == false) null else {
            val isEnd = ended != null && timer.blockEndMs in (ms - GRACE_MS)..ms
            val isPhase = timer.mode == TimerMode.POMODORO && phase?.taskId == timer.taskId &&
                timer.pomoPhaseEndMs in (ms - GRACE_MS)..ms && phase.pomoPhaseEndMs != timer.pomoPhaseEndMs
            val label = when {
                isEnd -> "انتهى وقت ${ended?.title}"
                isPhase && phase?.pomoPhase == PomoPhase.REST -> "وقت الاستراحة"
                isPhase -> "نعود للتركيز"
                else -> null
            }
            if (label == null) null else {
                val target = if (isEnd) timer.blockEndMs else timer.pomoPhaseEndMs
                val key = "${today}_timer_${timer.taskId}_$target"
                AlarmOccurrence(
                    id = "timer_${timer.taskId}", key = key, triggerAtMs = target,
                    label = label, category = AlarmCategory.STUDY,
                    ringtone = Ringtone.TASK_STRIKE, style = setting?.style ?: AlarmStyle.FULL,
                    taskId = if (isEnd) entered?.id else timer.taskId,
                    subtitle = when {
                        entered != null -> "الآن ${entered.title}"
                        isEnd -> "يمكنك تسجيل ما أنجزته عند عودتك"
                        else -> "مؤقت التركيز"
                    },
                ).takeUnless { it.key in state.firedKeys }
            }
        }
        // A single sound for simultaneous boundaries. Keep custom reminders visible.
        val events = starts + listOfNotNull(timerAlert)
        val priority = events.lastOrNull { it.isCustom || it.isSnooze } ?: starts.lastOrNull() ?: timerAlert
        val alert = priority?.copy(
            subtitle = if (events.size > 1) events.filterNot { it === priority }.joinToString(" · ") { it.label }
                else priority.subtitle,
            style = if (events.any { it.style == AlarmStyle.FULL }) AlarmStyle.FULL else AlarmStyle.NOTIFY,
        )
        val keys = due.map { it.key } + listOfNotNull(timerAlert?.key)
        val result = synced.copy(
            firedKeys = (synced.firedKeys + keys).distinct().takeLast(120),
            snoozes = synced.snoozes.filter { it.fireAtMs > ms },
        )
        return Result(result, alert)
    }
}
