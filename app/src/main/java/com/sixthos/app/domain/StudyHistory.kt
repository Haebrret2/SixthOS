package com.sixthos.app.domain

import com.sixthos.app.data.AppState
import com.sixthos.app.data.DayRecord
import com.sixthos.app.data.StudyBlockRecord
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.data.TaskStatus
import java.time.LocalDate
import java.time.LocalDateTime

/** The same denominator drives the stage, the weekly chart and midnight rollover. */
object StudyHistory {
    const val REVIEW_DAYS = 7
    const val STUDY_XP = 60

    fun snapshot(state: AppState, date: LocalDate, minute: Int, closed: Boolean = false): DayRecord {
        val tasks = StateEngine.todayTasks(state, date, minute)
        val goal = StateEngine.studyGoal(state, date, minute)
        val blocks = tasks.filter { it.category == TaskCategory.STUDY }.map { task ->
            val progress = state.tasks[task.id]
            val status = progress?.status ?: TaskStatus.PENDING
            val start = progress?.startedAtMs?.let { TimeFormat.minOfDay(TimeFormat.fromEpochMs(it)) }
                ?: StateEngine.effectiveTimes(task, tasks, state.alarmShift).first
            StudyBlockRecord(
                id = task.id,
                title = task.title,
                startMin = start,
                status = if (closed && (status == TaskStatus.ACTIVE || status == TaskStatus.PENDING)) {
                    TaskStatus.EXPIRED
                } else status,
                requiresPaper = task.requiresPaperCheck && progress?.paperChecked != true,
                confirmedAway = progress?.confirmedAway == true,
                completionMinute = progress?.completedAtMs
                    ?.takeIf { status == TaskStatus.DONE && !progress.confirmedAway }
                    ?.let(TimeFormat::fromEpochMs)?.takeIf { it.toLocalDate() == date }
                    ?.let(TimeFormat::minOfDay),
            )
        }
        return DayRecord(
            date = date.toString(),
            doneCount = tasks.count { state.tasks[it.id]?.status == TaskStatus.DONE },
            totalCount = tasks.size,
            ratePercent = percent(blocks, goal),
            bonusMinutes = state.bonusMinutesToday,
            studyGoal = goal,
            studyBlocks = blocks,
        )
    }

    private fun percent(blocks: List<StudyBlockRecord>, goal: Int): Int =
        (blocks.count { it.status == TaskStatus.DONE } * 100 / goal.coerceAtLeast(1)).coerceAtMost(100)

    /** Fill calendar gaps as unrecorded. Never infer a session from an alarm or elapsed time. */
    fun archive(state: AppState, previous: LocalDate, today: LocalDate): List<DayRecord> {
        val records = state.history.associateByTo(linkedMapOf()) { it.date }
        var date = maxOf(previous, today.minusDays(120))
        while (date < today) {
            if (date == previous || date.toString() !in records) {
                records[date.toString()] = snapshot(if (date == previous) state else DayPlanner.project(state, date), date, 1439, closed = true)
            }
            date = date.plusDays(1)
        }
        return records.values.sortedBy { it.date }.takeLast(120)
    }

    /**
     * Reversible self-report, never a live completion. No auto-start, saved-time bonus,
     * lecture updates or invented timestamps. Reject duplicate taps and stale sheets.
     */
    fun report(
        state: AppState,
        now: LocalDateTime,
        date: LocalDate,
        taskId: String,
        done: Boolean,
        paperConfirmed: Boolean = false,
    ): AppState {
        val today = now.toLocalDate()
        if (date > today || date < today.minusDays(REVIEW_DAYS - 1L) || state.lastActiveDate != today.toString()) return state
        val current = date == today
        val record = if (current) snapshot(state, today, TimeFormat.minOfDay(now))
            else state.history.firstOrNull { it.date == date.toString() } ?: return state
        val goal = record.studyGoal ?: return state
        val slot = record.studyBlocks.singleOrNull { it.id == taskId } ?: return state
        if (done) {
            if (slot.status != TaskStatus.EXPIRED || (slot.requiresPaper && !paperConfirmed)) return state
        } else if (!slot.confirmedAway || slot.status != TaskStatus.DONE) return state

        val newStatus = if (done) TaskStatus.DONE else TaskStatus.EXPIRED
        val delta = if (done) 1 else -1
        val xp = (state.focusXp + delta * STUDY_XP).coerceAtLeast(0)
        if (current) {
            val progress = state.tasks[taskId] ?: return state
            val updated = progress.copy(
                status = newStatus,
                confirmedAway = done,
                goalAtCompletion = if (done) goal else null,
            )
            return state.copy(
                tasks = state.tasks + (taskId to updated),
                focusXp = xp,
                focusXpToday = (state.focusXpToday + delta * STUDY_XP).coerceAtLeast(0),
            )
        }
        val blocks = record.studyBlocks.map {
            if (it.id == taskId) it.copy(status = newStatus, confirmedAway = done) else it
        }
        val updated = record.copy(
            studyBlocks = blocks,
            doneCount = (record.doneCount + delta).coerceIn(0, record.totalCount.coerceAtLeast(0)),
            ratePercent = percent(blocks, goal),
        )
        return state.copy(
            focusXp = xp,
            history = state.history.map { if (it.date == record.date) updated else it },
        )
    }
}
