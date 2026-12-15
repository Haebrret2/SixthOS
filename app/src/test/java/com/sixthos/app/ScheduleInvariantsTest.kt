package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ScheduleInvariantsTest {
    private val date = LocalDate.of(2026, 12, 14)
    private val base = AppState(lastActiveDate = date.toString(), examsInitializedV31 = true)

    @Test fun everyReplanEitherLeavesTheDayAloneOrStartsOneStudyBlockAndFitsSchoolAndSleep() {
        for (template in listOf(TemplateOverride.WEEKEND, TemplateOverride.WORKDAY)) {
            for (tier in DayTier.entries) {
                for (minute in 300..1290 step 5) {
                    val now = date.atStartOfDay().plusMinutes(minute.toLong())
                    val before = StateEngine.syncWithClock(base.copy(templateOverride = template, dayTier = tier), now).state
                    val after = StateEngine.reblockFromNow(before, now)
                    if (before == after) continue
                    val description = "$template $tier at $now"
                    assertEquals(description, 1, after.tasks.values.count { it.status == TaskStatus.ACTIVE })
                    val timer = after.activeTimer!!
                    assertTrue(description, timer.blockEndMs <= TimeFormat.toEpochMs(date.atTime(21, 30)))
                    assertEquals(description, TimeFormat.toEpochMs(now), timer.startedAtMs)
                    val tasks = StateEngine.scheduledTasks(after, date, minute)
                    assertEquals(description, TaskCategory.STUDY, tasks.first { it.id == timer.taskId }.category)
                    val future = tasks.filter { it.endMin > minute &&
                        after.tasks[it.id]?.status !in setOf(TaskStatus.SKIPPED, TaskStatus.EXPIRED, TaskStatus.DONE) }
                    for ((first, second) in future.zipWithNext()) {
                        assertTrue("$description: ${first.id} ends ${first.endMin}, ${second.id} starts ${second.startMin}",
                            first.endMin <= second.startMin)
                    }
                    assertEquals(description, after.activeTimer, StateEngine.syncWithClock(after, now).state.activeTimer)
                }
            }
        }
    }

    @Test fun templateChangePreservesWorkAndDoesNotDuplicateItWhenReverted() {
        val now = date.atTime(6, 20)
        val active = StateEngine.syncWithClock(base, now).state
        val done = StateEngine.completeAndAdvance(active, "w2", now, true).state
        val holiday = StateEngine.changeTemplate(done, TemplateOverride.WEEKEND, date)
        assertEquals(TaskStatus.DONE, holiday.tasks["h2"]?.status)
        assertEquals(1, StudyHistory.snapshot(holiday, date, 380).studyDone)
        assertEquals(done, StateEngine.changeTemplate(holiday, TemplateOverride.AUTO, date))
    }

    @Test fun expiryOfSparkIsNotCompletionAndDoesNotLaunchAReplacement() {
        val now = date.atTime(14, 0)
        val start = StateEngine.syncWithClock(base, now).state
        val spark = StateEngine.setTimerMode(start, TimerMode.MICRO_15, TimeFormat.toEpochMs(now))
        val extended = StateEngine.extendActiveTimer(spark, 10)
        val timedOut = StateEngine.syncWithClock(extended, now.plusMinutes(25)).state
        assertNull(timedOut.activeTimer)
        assertEquals(TaskStatus.EXPIRED, timedOut.tasks["w6"]?.status)
        assertEquals(0, timedOut.focusXp)
    }

    @Test fun studyDoesNotMoveToCurriculumDuringExamAndEditedDateChangesNextSession() {
        val exam = MonthExam("new","2026-12-18","الجمعة","الكيمياء")
        val state = StateEngine.updateMonthExam(base, exam)
        val changed = StateEngine.updateMonthExam(state, exam.copy(date="2026-12-12"))
        assertEquals(1, changed.monthExams.count { it.id == "new" })
        assertNull(StateEngine.nextUpcomingExam(changed, date))
        assertEquals("مراجعة امتحان الكيمياء", StateEngine.todayTasks(state, date, 300).first().title)
        val closed = StateEngine.rolloverIfNeeded(state, date.plusDays(1))
        val updated = StudyHistory.report(closed, date.plusDays(1).atTime(7,45), date, "w2", true)
        assertEquals(1, updated.history.single().studyDone)
        assertTrue(updated.curriculum.isEmpty())
    }

    @Test fun choosingALighterTierWhilePausedCapsTheRemainderWithoutStartingOver() {
        val now = date.atTime(5, 42)
        val running = StateEngine.syncWithClock(base, now).state
        val paused = StateEngine.togglePauseTimer(running, TimeFormat.toEpochMs(now))
        val lighter = StateEngine.changeTier(paused, DayTier.TIER_C, now.plusMinutes(8))
        assertEquals(paused.activeTimer?.startedAtMs, lighter.activeTimer?.startedAtMs)
        assertEquals(paused.activeTimer?.pausedAtMs, lighter.activeTimer?.pausedAtMs)
        val resumed = StateEngine.togglePauseTimer(lighter, TimeFormat.toEpochMs(now.plusMinutes(10)))
        assertEquals(TimeFormat.toEpochMs(now.plusMinutes(55)), resumed.activeTimer?.blockEndMs)
        val higher = StateEngine.changeTier(resumed, DayTier.TIER_A, now.plusMinutes(11))
        assertEquals(resumed.activeTimer, higher.activeTimer)
        assertEquals(resumed, StateEngine.changeTier(resumed, DayTier.TIER_C, now.plusMinutes(11)))
    }

    @Test fun hiddenShiftAnchorStillMovesLaterStudyButNeverMovesSchool() {
        val rescue = base.copy(dayTier = DayTier.TIER_C, alarmShift = AlarmShift("w8", 30))
        val tasks = StateEngine.todayTasks(rescue, date, 1000)
        assertFalse(tasks.any { it.id == "w8" })
        val late = tasks.first { it.id == "w10" }
        assertEquals(1020, StateEngine.effectiveTimes(late, tasks, rescue.alarmShift).first)
        assertEquals(late.startMin, StateEngine.effectiveTimes(late, tasks, AlarmShift("w2", 60)).first)
    }

    @Test fun mixedActionsAcrossLongAbsencesNeverLeaveAnOrphanOrAwardPassiveStudy() {
        val random = kotlin.random.Random(340)
        repeat(60) { run ->
            val day = date.plusDays(run.toLong())
            var state = base.copy(lastActiveDate = day.toString())
            var now = day.atTime(5, 0)
            while (now < day.atTime(21, 50)) {
                val before = state
                state = StateEngine.syncWithClock(state, now).state
                val desc = "run $run at $now"
                assertEquals(desc, before.focusXp, state.focusXp)
                assertEquals(desc, before.curriculum, state.curriculum)
                val current = state.activeTimer
                assertEquals(desc, if (current == null) 0 else 1,
                    state.tasks.values.count { it.status == TaskStatus.ACTIVE })
                if (current != null) {
                    assertEquals(desc, TaskStatus.ACTIVE, state.tasks[current.taskId]?.status)
                    assertTrue(desc, StateEngine.resolveStage(state, now) is StageState.RunningTask)
                    assertTrue(desc, current.blockEndMs <= TimeFormat.toEpochMs(day.atTime(21, 30)))
                }
                val ms = TimeFormat.toEpochMs(now)
                val next = StateEngine.resolveStage(state, now) as? StageState.UpcomingFirstTask
                val taskId = current?.taskId ?: next?.task?.id
                state = when (random.nextInt(12)) {
                    0 -> StateEngine.changeTemplate(state, TemplateOverride.entries.random(random), day)
                    1 -> StateEngine.changeTier(state, DayTier.entries.random(random), now)
                    2 -> StateEngine.reblockFromNow(state, now)
                    3 -> StateEngine.togglePauseTimer(state, ms)
                    4 -> StateEngine.setTimerMode(state, TimerMode.entries.random(random), ms)
                    5 -> StateEngine.extendActiveTimer(state)
                    6 -> taskId?.let { StateEngine.skipAndAdvance(state, it, now).state } ?: state
                    7 -> StateEngine.undoLastSkip(state, now)
                    8 -> current?.let { StateEngine.completeAndAdvance(state, it.taskId, now, true).state } ?: state
                    9 -> next?.let { StateEngine.startTask(state, it.task.id, now, true) } ?: state
                    else -> state
                }
                now = now.plusMinutes(random.nextLong(1, 55))
            }
        }
    }
}
