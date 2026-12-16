package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.alarm.AlarmReconciler
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.domain.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StudyCompanionTest {
    private val day = LocalDate.of(2026, 12, 16)
    private fun at(minute: Int) = day.atTime(14, 0).plusMinutes(minute.toLong())
    private fun ms(minute: Int) = TimeFormat.toEpochMs(at(minute))
    private val initial = StateEngine.syncWithClock(AppState(), at(0)).state
    private val timer = initial.activeTimer!!
    private val active = StudyCompanion.begin(initial, timer, at(2))

    @Test fun visualStartLeavesAlarmsAndResultsAloneEvenIfPhoneIsIgnored() {
        val started = active.activeTimer!!
        assertEquals(ms(7), StudyCompanion.introEnd(started, ms(5)))
        assertNull(StudyCompanion.introEnd(started, ms(7)))
        assertEquals(timer.nextBoundaryMs, started.nextBoundaryMs)
        assertEquals(initial, active.copy(activeTimer = timer))
        assertEquals(started, StateEngine.syncWithClock(active, at(8)).state.activeTimer)
        val later = StateEngine.syncWithClock(active, at(76)).state
        assertEquals(TaskStatus.EXPIRED, later.tasks["w6"]?.status)
        assertEquals(0, later.focusXp)
        assertEquals(0, StudyCompanion.week(later, at(76)).blocks)
    }

    @Test fun pauseFreezeAndExplicitModeChanges() {
        val paused = StateEngine.togglePauseTimer(active, ms(3))
        assertEquals(ms(7), StudyCompanion.introEnd(paused.activeTimer!!, ms(8)))
        val resumed = StateEngine.togglePauseTimer(paused, ms(8))
        assertEquals(ms(12), StudyCompanion.introEnd(resumed.activeTimer!!, ms(9)))
        for (mode in listOf(TimerMode.MICRO_15, TimerMode.POMODORO)) {
            val changed = StateEngine.setTimerMode(resumed, mode, ms(10))
            assertNull(changed.activeTimer!!.firstFiveEndMs)
            assertEquals(changed, StudyCompanion.begin(changed, changed.activeTimer!!, at(10)))
        }
    }

    @Test fun delayedTapAndDoubleTapDoNotRestartOrReplace() {
        assertEquals(active, StudyCompanion.begin(active, timer, at(3)))
        assertEquals(active, StudyCompanion.begin(active, active.activeTimer!!, at(10)))
        assertEquals(initial, StudyCompanion.begin(initial, timer, at(71)))
        assertEquals(initial, StudyCompanion.begin(initial, timer, at(80)))
        val school = StateEngine.syncWithClock(AppState(), at(-300)).state
        assertEquals(school, StudyCompanion.begin(school, school.activeTimer!!, at(-299)))
    }

    @Test fun oldJsonAndRestart() {
        val old = Json.decodeFromString(AppState.serializer(),
            """{"todayPlan":{"date":"$day"},"activeTimer":{"taskId":"w6","startedAtMs":1,"blockEndMs":2}}""")
        assertNull(old.activeTimer!!.firstFiveEndMs)
        assertTrue(old.todayPlan!!.firstSteps.isEmpty())
        assertTrue(old.showStudyRewards)
        assertEquals(active, Json.decodeFromString(AppState.serializer(), Json.encodeToString(AppState.serializer(), active)))
    }

    @Test fun tomorrowRemembersOnlyEnabledStudyAndNeverOverridesAnExam() {
        val tomorrow = day.plusDays(1)
        val plan = DayPlan(tomorrow.toString(), disabled = setOf("w2"), firstSteps = mapOf(
            "w2" to "x", "w4" to "y", "w6" to "  سؤال  ٣\n", "w10" to "a".repeat(99), "bad" to "z"))
        val saved = DayPlanner.saveTomorrow(initial, day, plan)
        assertEquals(setOf("w6","w10"), saved.tomorrowPlan!!.firstSteps.keys)
        assertEquals(72, saved.tomorrowPlan!!.firstSteps.getValue("w10").length)
        val next = StateEngine.syncWithClock(saved, at(1).plusDays(1)).state
        val task = Seed.WORKDAY_TASKS.first { it.id == "w6" }
        assertEquals("سؤال ٣", StudyCompanion.cue(next, tomorrow, task))
        val review = next.copy(tasks = mapOf("w6" to TaskProgress(reviewSubject = "أحياء")))
        assertNotEquals("سؤال ٣", StudyCompanion.cue(review, tomorrow, task))
        assertNotEquals("سؤال ٣", StudyCompanion.cue(next, tomorrow.plusDays(1), task))
    }

    @Test fun observationsRequireThreeDistinctDaysAndUniqueLeader() {
        fun result(i: Long, vararg minutes: Int) = DayRecord(day.minusDays(i).toString(),1,3,50,0,2,
            minutes.map { StudyBlockRecord(status = TaskStatus.DONE, completionMinute = it) })
        val data = listOf(result(1,420,440,460,1080),result(2,445,1050),result(3,410,1090),result(7,415))
        val tie = StudyCompanion.week(initial.copy(history = data), at(1))
        assertNull(tie.period)
        assertEquals(3, tie.studyDays)
        assertEquals(8, tie.blocks)
        val win = StudyCompanion.week(initial.copy(history = data + result(4,410)), at(1))
        assertEquals(StudyCompanion.Period.MORNING, win.period)
        assertNull(StudyCompanion.week(initial.copy(history = data.take(2)), at(1)).period)
    }

    @Test fun reportsAndCorrectionsRefreshTheWeekAndNeverInventTimes() {
        val end = StateEngine.syncWithClock(active, at(77)).state
        val reported = StudyHistory.report(end, at(77), day,"w6",true,true)
        val week = StudyCompanion.week(reported, at(77))
        assertEquals(1, week.blocks)
        assertEquals(1, week.returns)
        assertNull(week.days.last()!!.studyBlocks.single { it.status == TaskStatus.DONE }.completionMinute)
        val corrected = StudyHistory.report(reported, at(78), day, "w6",false)
        assertEquals(0, StudyCompanion.week(corrected,at(78)).returns)
        val live = StateEngine.completeAndAdvance(active,"w6",at(27),true).state
        val record = StudyHistory.snapshot(live,day,867)
        assertEquals(867, record.studyBlocks.single { it.status == TaskStatus.DONE }.completionMinute)
    }

    @Test fun winAppearsOnlyForConfirmedStudyAndReflectsTheRealGoal() {
        assertNull(StateEngine.completeAndAdvance(active,"w6",at(10)).win)
        val win = StateEngine.completeAndAdvance(active,"w6",at(12),true)
        assertEquals("رجعت وأنجزت أول كتلة", win.win?.title)
        assertNull(StateEngine.completeAndAdvance(win.state,"w6",at(12),true).win)
        val school = StateEngine.syncWithClock(AppState(), at(-300)).state
        assertNull(StateEngine.completeAndAdvance(school,"w4",at(-298)).win)
        val late = StateEngine.syncWithClock(AppState(),at(212)).state
        assertEquals("حقّقت هدف اليوم", StateEngine.completeAndAdvance(late,"w10",at(230)).win?.title)
        val level = StateEngine.completeAndAdvance(active.copy(focusXp=200),"w6",at(12),true).win
        assertTrue(level!!.title.contains("المستوى 2"))
    }

    @Test fun starterAndPersonalCueDoNotLeakIntoAlertOrRescheduleIt() {
        val withCue = active.copy(todayPlan = DayPlan(day.toString(), firstSteps = mapOf("w6" to "private cue")))
        assertEquals(AlarmScheduler.nextAlert(initial, at(3)), AlarmScheduler.nextAlert(withCue, at(3)))
        assertNull(AlarmReconciler.reconcile(withCue, at(7)).alert)
        val end = AlarmReconciler.reconcile(withCue, at(75))
        assertTrue(end.alert!!.label.contains("انتهى"))
        assertFalse(end.alert!!.label.contains("private cue"))
        assertNull(AlarmReconciler.reconcile(end.state, at(75).plusSeconds(1)).alert)
        assertEquals(0, end.state.focusXp)
    }

    @Test fun rewardPreferenceChangesOnlyPresentationAcrossMidnight() {
        val quiet = active.copy(showStudyRewards = false)
        val win = StateEngine.completeAndAdvance(quiet,"w6",at(24),true)
        assertEquals(CompleteResult.OK, win.result)
        assertNull(win.win)
        assertEquals(StudyHistory.STUDY_XP, win.state.focusXp)
        val next = StateEngine.syncWithClock(win.state, at(24).plusDays(1)).state
        assertFalse(next.showStudyRewards)
        assertEquals(1, StudyCompanion.week(next,at(24).plusDays(1)).blocks)
    }

    @Test fun personalCueSurvivesAnUnspecifiedSubjectButRespectsASubjectSwitch() {
        val task = Seed.WORKDAY_TASKS.single { it.id == "w6" }
        val plan = DayPlan(day.toString(),firstSteps = mapOf("w6" to "سؤال ٤"))
        val linked = LectureGuide.bind(active.copy(todayPlan = plan), active.activeTimer!!, "math_1",at(4))
        assertEquals("math_1",linked.tasks["w6"]?.linkedLectureId)
        assertEquals("سؤال ٤", StudyCompanion.cue(linked,day,task))
        val switched = linked.copy(todayPlan = plan.copy(subjects = mapOf("w6" to "ar")))
        assertNotEquals("سؤال ٤", StudyCompanion.cue(switched,day,task))
    }
}
