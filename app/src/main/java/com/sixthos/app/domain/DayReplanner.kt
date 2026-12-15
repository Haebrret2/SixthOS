package com.sixthos.app.domain

import com.sixthos.app.data.AppState
import com.sixthos.app.data.DayTier
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.data.TaskProgress
import com.sixthos.app.data.TaskStatus
import com.sixthos.app.data.TimerMode
import java.time.LocalDateTime

/** Replan only on explicit request. Keep school, sleep, previous work and intentional skips intact. */
object DayReplanner {
    const val BEDTIME = 21 * 60 + 30
    private const val BREAK = 15

    fun replan(state: AppState, now: LocalDateTime): AppState {
        val date = now.toLocalDate()
        val minute = TimeFormat.minOfDay(now)
        // A block started at 20:45:30 cannot finish by 21:30.
        val partial = if (now.second != 0 || now.nano != 0) 1 else 0
        if (minute + partial + 45 > BEDTIME) return state
        val base = StateEngine.templateTasks(state, date)
        state.activeTimer?.let { timer ->
            if (timer.pausedAtMs != null || timer.mode != TimerMode.BLOCK ||
                state.tasks[timer.taskId]?.plannedStartMin != null) return state
        }
        val school = base.firstOrNull { it.isFixedTime && state.tasks[it.id]?.status !in setOf(TaskStatus.SKIPPED, TaskStatus.DONE) }
        if (school != null && minute in school.startMin until school.endMin) return state

        val study = base.filter { it.category == TaskCategory.STUDY }
        val done = study.count { state.tasks[it.id]?.status == TaskStatus.DONE }
        val goal = StateEngine.targetStudyGoalForTier(StateEngine.resolveEffectiveTier(state, date, minute))
        if (done >= goal) return state
        val candidates = study.filter { state.tasks[it.id]?.status !in setOf(TaskStatus.DONE, TaskStatus.SKIPPED) }
        val ceiling = minOf(goal, if (minute >= 11 * 60) 2 else 3)
        for (target in ceiling downTo done + 1) {
            val count = target - done
            if (count > candidates.size) continue
            val tier = when (target) {
                1 -> DayTier.TIER_C
                2 -> DayTier.TIER_B
                else -> DayTier.TIER_A
            }
            val duration = StateEngine.studyMinutesForTier(tier)
            // Use the current/next slots first. Reuse elapsed ones only if the
            // remaining windows cannot accommodate this tier on their own.
            val selected = candidates.sortedBy { task ->
                when (state.tasks[task.id]?.status) {
                    TaskStatus.ACTIVE -> -1
                    TaskStatus.EXPIRED -> 2880 - task.startMin
                    else -> task.startMin
                }
            }.take(count).sortedBy { it.startMin }
            val updates = state.tasks.toMutableMap()
            val windows = mutableListOf<IntRange>()
            var earliest = minute
            for ((index, task) in selected.withIndex()) {
                val lastStart = BEDTIME - duration - (count - index - 1) * (duration + BREAK)
                val proposed = if (index == 0) minute else maxOf(earliest, minOf(lastStart, task.startMin))
                val end = proposed + duration + if (index == 0) partial else 0
                if (end > lastStart + duration) break
                // Don't downgrade a whole morning to C just to squeeze in a short block before school.
                if (school != null && proposed < school.endMin && end > school.startMin) return state
                windows += proposed until end
                val prev = updates[task.id] ?: TaskProgress()
                updates[task.id] = prev.copy(
                    status = TaskStatus.PENDING, plannedStartMin = proposed, startedAtMs = null,
                    reviewSubject = prev.reviewSubject.takeIf { prev.status == TaskStatus.ACTIVE },
                )
                earliest = end + BREAK
            }
            if (windows.size != count) continue

            for (task in base) {
                if (task in selected || task.isFixedTime) continue
                val prev = state.tasks[task.id] ?: TaskProgress()
                if (prev.status in setOf(TaskStatus.DONE, TaskStatus.SKIPPED, TaskStatus.EXPIRED)) continue
                if (task.category == TaskCategory.STUDY) {
                    if (task.endMin <= minute || prev.status == TaskStatus.ACTIVE) {
                        updates[task.id] = prev.copy(status = TaskStatus.EXPIRED)
                    } else if (prev.plannedStartMin != null) {
                        updates[task.id] = prev.copy(plannedStartMin = null)
                    }
                    continue
                }
                var start = task.startMin
                for (range in windows) {
                    if (start < range.last + 1 + BREAK && start + task.durationMin > range.first - BREAK) {
                        start = range.last + 1 + BREAK
                    }
                }
                if (start + task.durationMin > BEDTIME || task.endMin <= minute ||
                    windows.any { it.first < start + task.durationMin && it.last >= start }) {
                    updates[task.id] = prev.copy(status = TaskStatus.EXPIRED)
                } else {
                    updates[task.id] = prev.copy(status = TaskStatus.PENDING, plannedStartMin = start)
                    windows += start until start + task.durationMin
                }
            }
            val revised = state.copy(
                dayTier = tier, activeTimer = null, tasks = updates,
                alarmShift = null, earlyFinish = null, lastSkippedTaskId = null, skipCheckpoint = null,
            )
            return StateEngine.startTask(revised, selected.first().id, now, shiftFollowingAlarms = false)
        }
        return state
    }
}
