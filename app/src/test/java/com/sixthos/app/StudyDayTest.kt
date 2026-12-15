package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class StudyDayTest {
    private val day = LocalDate.of(2026, 12, 14)
    private fun at(time: String): LocalDateTime = LocalDateTime.parse("${day}T$time")
    private val initial = AppState(lastActiveDate = day.toString(), examsInitializedV31 = true)
    private fun sync(time: String, state: AppState = initial) = StateEngine.syncWithClock(state, at(time)).state
    private fun complete(s: AppState, time: String) =
        StateEngine.completeAndAdvance(s, s.activeTimer!!.taskId, at(time), true).state

    @Test fun noInteractionDoesNotStartTheWorkoutDuringBreakOrClaimStudy() {
        val before = sync("14:00")
        assertEquals("w6", before.activeTimer?.taskId)
        val end = sync("15:15", before)
        assertNull(end.activeTimer)
        assertEquals(TaskStatus.EXPIRED, end.tasks["w6"]?.status)
        assertEquals(0, end.focusXp)
        assertTrue(end.curriculum.isEmpty())
        val stage = StateEngine.resolveStage(end, at("15:15")) as StageState.UpcomingFirstTask
        assertEquals("w10", stage.task.id)
        assertEquals(TimeFormat.toEpochMs(at("17:30")), stage.startEpochMs)
        assertEquals(end, sync("15:15", end))
    }

    @Test fun passiveExpiryDoesNotConsumeFreeTime() {
        val s = initial.copy(dayTier = DayTier.TIER_A)
        val end = sync("15:30", sync("14:00", s))
        assertNull(end.activeTimer)
        assertNull(end.tasks["w8"])
        assertEquals("w8", sync("16:00", end).activeTimer?.taskId)
    }

    @Test fun lateOpenAndMinuteByMinuteVisitsAgreeAcrossBothTemplates() {
        for (template in listOf(TemplateOverride.WEEKEND, TemplateOverride.WORKDAY)) {
            val base = initial.copy(templateOverride = template)
            var warm = base
            repeat(24 * 60) { minute ->
                val now = day.atStartOfDay().plusMinutes(minute.toLong())
                warm = StateEngine.syncWithClock(warm, now).state
                val cold = StateEngine.syncWithClock(base, now).state
                val label = "$template $now"
                assertEquals(label, cold.activeTimer?.taskId, warm.activeTimer?.taskId)
                assertEquals(label, cold.activeTimer?.blockEndMs, warm.activeTimer?.blockEndMs)
                assertEquals(label, 0, warm.focusXp)
                assertEquals(label, cold.tasks.filterKeys { it in listOf("w2","w6","w10","h2","h4","h6") }.mapValues { it.value.status },
                    warm.tasks.filterKeys { it in listOf("w2","w6","w10","h2","h4","h6") }.mapValues { it.value.status })
            }
        }
    }

    @Test fun pendingLectureDoesNotBlockAutomaticDowngrade() {
        val state = initial.copy(tasks = mapOf("w2" to TaskProgress(linkedLectureId = "math_1")))
        assertEquals(DayTier.TIER_B, StateEngine.resolveEffectiveTier(state, day, 420))
        assertEquals(DayTier.TIER_C, StateEngine.resolveEffectiveTier(state, day, 915))
    }

    @Test fun manualBLeavesNoThirdStudyTimerAfterTwoCompletions() {
        val start = sync("06:00", initial.copy(dayTier = DayTier.TIER_B))
        val first = complete(start, "06:30")
        val second = complete(sync("14:00", first), "14:45")
        assertFalse(StateEngine.scheduledTasks(second, day, 885).any { it.id == "w10" })
        assertNull(sync("17:31", second).activeTimer)
        assertEquals(100, StudyHistory.snapshot(second, day, 885).ratePercent)
        val record = StateEngine.rolloverIfNeeded(second, day.plusDays(1)).history.single()
        assertEquals(100, record.ratePercent)
        assertEquals(2, record.studyGoal)
        assertEquals(2, record.studyDone)
    }

    @Test fun finishingAutoCDoesNotRaiseGoalOrRestartTask() {
        val result = complete(sync("17:30"), "18:12")
        assertNull(result.activeTimer)
        assertEquals(DayTier.TIER_C, StateEngine.resolveEffectiveTier(result, day, 1092))
        assertTrue(StateEngine.resolveStage(result, at("18:12")) is StageState.DayFinished)
        assertEquals(100, StudyHistory.snapshot(result, day, 1092).ratePercent)
        assertEquals(result, StateEngine.reblockFromNow(result, at("18:13")))
    }

    @Test fun morningCDoesNotCancelSchool() {
        val done = complete(sync("05:30", initial.copy(dayTier = DayTier.TIER_C)), "06:10")
        assertTrue(StateEngine.resolveStage(done, at("06:11")) is StageState.WaitingFixedTask)
        assertEquals("w4", sync("07:35", done).activeTimer?.taskId)
        assertNull(sync("14:00", done).activeTimer)
    }

    @Test fun laterReportRequiresPaperAndCannotDisturbLiveTimerOrDoubleAward() {
        val before = sync("08:00", initial.copy(tasks = mapOf("w2" to TaskProgress(linkedLectureId = "math_1"))))
        fun log(state: AppState, done: Boolean, paper: Boolean = true) =
            StudyHistory.report(state, at("08:00"), day, "w2", done, paper)
        assertEquals(before, log(before, true, false))
        val updated = log(before, true)
        assertEquals(60, updated.focusXp)
        assertEquals(before.activeTimer, updated.activeTimer)
        assertEquals(before.curriculum, updated.curriculum)
        assertEquals(0, updated.bonusMinutesToday)
        assertEquals(updated, log(updated, true))
        assertEquals(before, log(updated, false))
        assertEquals(before, StudyHistory.report(before, at("08:00"), day, "w6", true, true))
    }

    @Test fun historyShowsGapsAndCanCorrectYesterdayWithoutAffectingToday() {
        val future = day.plusDays(3)
        val now = future.atTime(14, 30)
        val s = StateEngine.syncWithClock(initial, now).state
        assertEquals(3, s.history.size)
        assertTrue(s.history.none { it.hasStudyResult })
        assertEquals(listOf(3,3,3,3), s.streak.pillarStreaks)
        val yesterday = future.minusDays(1)
        val report = StudyHistory.report(s, now, yesterday, "w6", true, true)
        assertEquals(1, report.history.last().studyDone)
        assertEquals(s.focusXp + 60, report.focusXp)
        assertEquals(s.focusXpToday, report.focusXpToday)
        assertEquals(s.tasks, report.tasks)
        assertEquals(s.activeTimer, report.activeTimer)
        assertEquals(s, StudyHistory.report(report, now, yesterday, "w6", false))
        assertEquals(s, StateEngine.rolloverIfNeeded(s, future))
        assertEquals(s, StateEngine.rolloverIfNeeded(s, yesterday))
    }

    @Test fun skipThenUndoRestoresPauseRemainingTimeAndPreviousShift() {
        val active = sync("14:30", initial.copy(dayTier = DayTier.TIER_A))
        val paused = StateEngine.togglePauseTimer(active, TimeFormat.toEpochMs(at("14:34")))
        val skipped = StateEngine.skipAndAdvance(paused, "w6", at("14:35")).state
        assertEquals("w8", skipped.activeTimer?.taskId)
        assertEquals(paused, StateEngine.undoLastSkip(skipped, at("14:36")))
    }

    @Test fun inactivePauseCannotSwallowSchool() {
        val paused = StateEngine.togglePauseTimer(sync("06:00"), TimeFormat.toEpochMs(at("06:00")))
        assertEquals("w4", sync("07:35", paused).activeTimer?.taskId)
    }

    @Test fun repeatCompleteIsIdempotentAndCannotBypassPaper() {
        val s = sync("05:40")
        assertEquals(CompleteResult.NEEDS_PAPER, StateEngine.completeAndAdvance(s, "w2", at("06:00")).result)
        val done = complete(s, "06:00")
        assertEquals(done, StateEngine.completeAndAdvance(done, "w2", at("06:01"), true).state)
        assertEquals(done, StateEngine.startTask(done, "w2", at("06:02"), true))
        assertEquals(60, done.focusXp)
    }

    @Test fun actualExamDateWinsAndReviewCannotBeLinkedOrCountedAsLecture() {
        val exam = MonthExam("a","2026-12-15","غداً","اختبار")
        val s = initial.copy(monthExams = listOf(exam.copy(id="b",date="2026-12-21"),exam),
            tasks = mapOf("w2" to TaskProgress(linkedLectureId="math_1")))
        assertEquals(exam, StateEngine.nextUpcomingExam(s, day))
        val start = sync("06:00", s)
        assertNull(StateEngine.assignLectureToStudyBlock(start, "phys_1", day).second)
        val out = StateEngine.completeAndAdvance(start.copy(examPeriodMode = false), "w2", at("06:20"))
        assertEquals(CompleteResult.OK, out.result)
        assertNull(out.linkedLectureId)
        assertTrue(out.state.curriculum.isEmpty())
    }

    @Test fun replanHonorsSchoolSleepAndDeliberateSkip() {
        val school = sync("10:00")
        assertEquals(school, StateEngine.reblockFromNow(school, at("10:00")))
        val late = sync("21:00")
        assertEquals(late, StateEngine.reblockFromNow(late, at("21:00")))
        val before = sync("19:10").copy(tasks = mapOf("w2" to TaskProgress(TaskStatus.SKIPPED)))
        val rescue = StateEngine.reblockFromNow(before, at("19:10"))
        assertEquals(TaskStatus.SKIPPED, rescue.tasks["w2"]?.status)
        assertEquals(TimeFormat.toEpochMs(at("19:55")), rescue.activeTimer?.blockEndMs)
    }

    @Test fun undoRelapseRestoresIndependentAndOverallStreaks() {
        val s = initial.copy(streak = StreakState(current = 4, pillarStreaks = listOf(9,5,4,8)))
        val both = StateEngine.relapsePillar(StateEngine.relapsePillar(s, 0), 2)
        val one = StateEngine.undoRelapsePillar(both, 0)
        assertEquals(listOf(9,5,0,8), one.streak.pillarStreaks)
        assertEquals(0, one.streak.current)
        assertEquals(s, StateEngine.undoRelapsePillar(one, 2))
        assertEquals(listOf(10,6,0,9), StateEngine.rolloverIfNeeded(one, day.plusDays(1)).streak.pillarStreaks)
    }

    @Test fun legacyJsonAndNewRecordsRoundTripAndForeignBackupsAreRejected() {
        val raw = """{"version":1,"tasks":{"w2":{"status":"DONE"}},"history":[{"date":"2026-12-11","doneCount":2,"totalCount":6,"ratePercent":33,"bonusMinutes":0}],"future":"ignored"}"""
        val legacy = Repository.decodeStateOrNull(raw)!!
        assertNull(legacy.history.single().studyGoal)
        assertEquals(TaskStatus.DONE, legacy.tasks["w2"]?.status)
        assertNull(Repository.decodeStateOrNull("""{"other":123}"""))
        val s = StateEngine.rolloverIfNeeded(initial, day.plusDays(2))
        assertEquals(s, Repository.decodeStateOrNull(Repository.encodeState(s)))
    }
}
