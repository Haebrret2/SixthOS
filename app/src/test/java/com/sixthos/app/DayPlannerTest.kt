package com.sixthos.app

import com.sixthos.app.alarm.AlarmReconciler
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DayPlannerTest {
    private val today = LocalDate.of(2026, 12, 15)
    private val day = today.plusDays(1)
    private val initial = StateEngine.syncWithClock(AppState(), today.atTime(14, 3)).state
    private val draft = DayPlan(day.toString())
    private fun save(plan: DayPlan, state: AppState = initial) = DayPlanner.saveTomorrow(state, today, plan)
    private fun open(plan: DayPlan) = StateEngine.rolloverIfNeeded(save(plan), day)
    private fun tomorrowAlerts(state: AppState) = AlarmScheduler.upcomingOccurrences(state, today.atTime(22, 0))
        .filter { TimeFormat.fromEpochMs(it.triggerAtMs).toLocalDate() == day }

    @Test fun oldJsonAndNewPlanRoundTripAndResetLeavesTodayUntouched() {
        val old = Repository.decodeStateOrNull("""{"lastActiveDate":"$today","tasks":{}}""")!!
        assertNull(old.todayPlan)
        assertNull(old.tomorrowPlan)
        val plan = draft.copy(disabled = setOf("w4", "w6"), startMinutes = mapOf("w2" to 345), subjects = mapOf("w2" to "math"))
        val edited = save(plan)
        assertEquals(initial.copy(tomorrowPlan = plan), edited)
        assertEquals(edited, Repository.decodeStateOrNull(Repository.encodeState(edited)))
        assertEquals(initial, save(draft, edited))
        assertSame(edited, DayPlanner.saveTomorrow(edited, day, plan))
        assertSame(edited, save(draft.copy(date = today.toString()), edited))
    }

    @Test fun noSchoolMeansNoAlarmNoAutoStartNoAbsenceAndNoSkip() {
        val plan = draft.copy(disabled = setOf("w4"))
        assertFalse(tomorrowAlerts(save(plan)).any { it.id == "w4" })
        val atSchool = StateEngine.syncWithClock(save(plan), day.atTime(9, 0)).state
        assertNull(atSchool.activeTimer)
        assertNull(atSchool.tasks["w4"])
        assertEquals(initial.absence, atSchool.absence)
        assertEquals(plan, atSchool.todayPlan)
        assertNull(atSchool.tomorrowPlan)
        val ordinary = StateEngine.rolloverIfNeeded(atSchool, day.plusDays(1))
        assertNull(ordinary.todayPlan)
        assertTrue(StateEngine.templateTasks(ordinary, day.plusDays(1)).any { it.id == "w4" })
    }

    @Test fun suppressedNapAndStudyNeverReturnThroughReplanningOrHistory() {
        val plan = draft.copy(disabled = setOf("w6"))
        val alerts = tomorrowAlerts(save(plan))
        assertFalse(alerts.any { it.id == "w6" || it.id == "nap_w" })
        val start = open(plan)
        assertEquals(2, StateEngine.studyGoal(start, day, 320))
        val replanned = StateEngine.reblockFromNow(start, day.atTime(12, 30))
        assertFalse(replanned.tasks.containsKey("w6"))
        assertFalse(StateEngine.todayTasks(replanned, day, 750).any { it.id == "w6" })
        val archive = StateEngine.rolloverIfNeeded(save(plan), day.plusDays(3)).history.single { it.date == day.toString() }
        assertEquals(listOf("w2","w10"), archive.studyBlocks.map { it.id })
        assertFalse(archive.hasStudyResult)
    }

    @Test fun entirelyFreeTomorrowDoesNotStopTheFollowingDawnOrPersonalAlarms() {
        val rest = draft.copy(disabled = Seed.WORKDAY_TASKS.map { it.id }.toSet())
        val saved = save(rest)
        assertTrue(tomorrowAlerts(saved).isEmpty())
        assertEquals(TimeFormat.toEpochMs(day.plusDays(1).atTime(5, 30)),
            AlarmScheduler.upcomingOccurrences(saved, today.atTime(22, 0)).first().triggerAtMs)
        val personal = CustomAlarm("mine", "09:10", "خاص", days = setOf(day.dayOfWeek.value))
        assertEquals("mine", tomorrowAlerts(saved.copy(customAlarms = listOf(personal))).single().id)
        val night = StateEngine.syncWithClock(saved, today.atTime(22, 0)).state
        assertNull((StateEngine.resolveStage(night, today.atTime(22, 0)) as StageState.DayFinished).dawnEpochMs)
        val state = StateEngine.syncWithClock(night, day.atTime(12, 0)).state
        assertNull(state.activeTimer)
        assertEquals(0, state.focusXpToday)
        assertEquals(0, StateEngine.studyGoal(state, day, 720))
        assertTrue(StateEngine.scheduledTasks(state, day, 720).isEmpty())
        assertFalse(StudyHistory.snapshot(state, day, 720).hasStudyResult)
    }

    @Test fun holidayTemplateChangesFirstStationEvenOnSchoolWednesday() {
        val plan = draft.copy(template = TemplateOverride.WEEKEND, disabled = setOf("h2"), silenceNap = true)
        val saved = save(plan)
        assertEquals("h4", tomorrowAlerts(saved).first().id)
        assertFalse(tomorrowAlerts(saved).any { it.id == "nap_h" })
        val early = StateEngine.syncWithClock(saved, day.atTime(7, 36)).state
        assertNull(early.activeTimer)
        assertEquals(TemplateOverride.WEEKEND, early.templateOverride)
        assertEquals("h4", StateEngine.syncWithClock(early, day.atTime(9, 0)).state.activeTimer?.taskId)
        val night = StateEngine.syncWithClock(saved, today.atTime(22, 0)).state
        assertEquals(TimeFormat.toEpochMs(day.atTime(9, 0)),
            (StateEngine.resolveStage(night, today.atTime(22, 0)) as StageState.DayFinished).dawnEpochMs)
    }

    @Test fun subjectAndChangedTimeAgreeAcrossPreviewReceiverAndColdOpen() {
        val plan = draft.copy(startMinutes = mapOf("w2" to 360), subjects = mapOf("w2" to "bio", "w10" to "chem"))
        val saved = save(plan)
        val first = tomorrowAlerts(saved).first()
        assertEquals(TimeFormat.toEpochMs(day.atTime(6, 0)), first.triggerAtMs)
        assertTrue(first.label.contains("الأحياء"))
        assertNull(AlarmReconciler.reconcile(saved, day.atTime(5, 30)).alert)
        val fired = AlarmReconciler.reconcile(saved, day.atTime(6, 0))
        assertEquals("w2", fired.alert?.id)
        val cold = StateEngine.syncWithClock(saved, day.atTime(6, 25)).state
        assertEquals(TimeFormat.toEpochMs(day.atTime(7, 30)), cold.activeTimer?.blockEndMs)
        val tasks = StateEngine.todayTasks(cold, day, 385)
        assertFalse(tasks.first().requiresPaperCheck)
        assertTrue(tasks.single { it.id == "w10" }.requiresPaperCheck)
        assertTrue(cold.curriculum.isEmpty())
        assertEquals(0, cold.focusXpToday)
    }

    @Test fun overlapFixedSchoolAndSleepAreProtectedAndDisabledStationsCanFreeSpace() {
        for (bad in listOf("w2" to 380, "w4" to 470, "w6" to 900, "w14" to 1241, "w8" to -10)) {
            val invalid = draft.copy(startMinutes = mapOf(bad))
            assertNotNull(DayPlanner.problem(invalid, day))
            assertSame(initial, save(invalid))
        }
        val adjusted = draft.copy(disabled = setOf("w4"), startMinutes = mapOf("w2" to 420))
        assertNull(DayPlanner.problem(adjusted, day))
        assertEquals(420, StateEngine.templateTasks(open(adjusted), day).first().startMin)
        val imported = adjusted.copy(startMinutes = mapOf("w2" to Int.MAX_VALUE))
        val safe = StateEngine.rolloverIfNeeded(initial.copy(tomorrowPlan = imported), day)
        assertEquals(330, StateEngine.templateTasks(safe, day).first().startMin)
        assertFalse(StateEngine.templateTasks(safe, day).any { it.id == "w4" })
    }

    @Test fun termTransitionRunsOnceAndKeepsUserExamDatesAndLecturePosition() {
        val review = MonthExam("custom", null, "لاحقاً", "الأحياء")
        val before = initial.copy(monthExams = listOf(review), examEveMode = true,
            curriculum = mapOf("math_1" to LectureProgress(positionMin = 18)))
        val after = StateEngine.rolloverIfNeeded(before, day)
        assertFalse(after.examPeriodMode)
        assertFalse(after.examEveMode)
        assertEquals(before.monthExams, after.monthExams)
        assertEquals(before.curriculum, after.curriculum)
        val enabled = StateEngine.rolloverIfNeeded(after.copy(examPeriodMode = true), day.plusDays(1))
        assertTrue(enabled.examPeriodMode)
        assertTrue(StateEngine.isExamPeriodActive(enabled, day.plusDays(1)))
    }
}
