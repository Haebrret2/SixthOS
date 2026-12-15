package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.domain.CurriculumPlan
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CurriculumPlanTest {
    private val day = LocalDate.of(2026, 12, 14)
    private val base = AppState(lastActiveDate = day.toString(), examsInitializedV31 = true)
    private val math = Seed.findLecture("math_1")!!.second

    @Test fun bookmarkIsAnAbsolutePositionAndDoesNotCompleteOrAward() {
        val before = CurriculumPlan.metrics(base)
        val marked = CurriculumPlan.savePosition(base, math.id, 40)
        val after = CurriculumPlan.metrics(marked)
        assertEquals(40, before.remainingVideoMin - after.remainingVideoMin)
        assertEquals(72, before.remainingWeightedMin - after.remainingWeightedMin)
        assertEquals(before.done, after.done)
        assertEquals(before.percent, after.percent)
        assertEquals(0, marked.focusXp)
        assertEquals(marked, CurriculumPlan.savePosition(marked, math.id, 40))
        val moved = CurriculumPlan.savePosition(marked, math.id, 55)
        assertEquals(55, before.remainingVideoMin - CurriculumPlan.metrics(moved).remainingVideoMin)
        assertEquals(base, CurriculumPlan.savePosition(moved, math.id, 0))
    }

    @Test fun undoCompletionRestoresBookmarkAndLegacyFilesDefaultToStart() {
        val legacy = Repository.decodeStateOrNull("""{"curriculum":{"math_1":{"done":false,"confirmed":false}}}""")!!
        assertEquals(0, CurriculumPlan.bookmark(legacy, math))
        val saved = CurriculumPlan.savePosition(legacy, math.id, 75)
        val done = StateEngine.toggleLectureDone(saved, math.id, true)
        assertEquals(0, CurriculumPlan.remaining(done, math))
        assertEquals(saved, StateEngine.toggleLectureDone(done, math.id, false))
        assertEquals(saved, Repository.decodeStateOrNull(Repository.encodeState(saved)))
        assertEquals(done, CurriculumPlan.savePosition(done, math.id, 99))
        for (n in listOf(-1, math.minutes, math.minutes + 1000)) {
            assertEquals(saved, CurriculumPlan.savePosition(saved, math.id, n))
        }
    }

    @Test fun estimateUsesOnlyWholeDaysBeforeMidYearAndExcludesMonthlyReview() {
        val deadline = Seed.MID_YEAR_EXAM_DATE
        val available = TimeFormat.daysBetween(day.plusDays(1), deadline)
        assertEquals(available, CurriculumPlan.availableDays(base, day))
        assertEquals(0, CurriculumPlan.availableDays(base, deadline.minusDays(1)))
        val exam = MonthExam("sample", "2026-12-17", "الخميس", "الفيزياء")
        val withExam = base.copy(monthExams = listOf(exam, exam.copy(id = "past", date = "2026-11-01")))
        assertEquals(available - 3, CurriculumPlan.availableDays(withExam, day))
        assertEquals(available, CurriculumPlan.availableDays(withExam.copy(examPeriodMode = false), day))
        assertNull(CurriculumPlan.availableDays(withExam.copy(monthExams = listOf(exam.copy(date = null))), day))
        assertEquals(540, CurriculumPlan.capacityMinutes(2, DayTier.TIER_A))
        assertEquals(300, CurriculumPlan.capacityMinutes(2, DayTier.TIER_B))
        assertEquals(90, CurriculumPlan.capacityMinutes(2, DayTier.TIER_C))
    }

    @Test fun enablingReviewMidSessionProtectsTheLectureAndEarlierPaperRequirement() {
        val marked = CurriculumPlan.savePosition(base, math.id, 40)
        val upcoming = MonthExam("sample", "2026-12-17", "الخميس", "الفيزياء")
        val start = StateEngine.syncWithClock(marked.copy(
            tasks = mapOf("w6" to TaskProgress(linkedLectureId = math.id))), day.atTime(14, 5)).state
        val active = StateEngine.syncWithClock(start.copy(monthExams = listOf(upcoming)), day.atTime(14, 6)).state
        assertTrue(StateEngine.todayTasks(active, day, 846).first { it.id == "w2" }.requiresPaperCheck)
        val disabled = active.copy(examPeriodMode = false)
        val out = StateEngine.completeAndAdvance(disabled, "w6", day.atTime(14, 30))
        assertNull(out.linkedLectureId)
        assertEquals(marked.curriculum, out.state.curriculum)
        assertEquals("الفيزياء", out.state.tasks["w6"]?.reviewSubject)
    }

    @Test fun hidingOptionalArabicKeepsItsBookmarkAndDoesNotAffectRemainingCoreTime() {
        val optional = Seed.SUBJECTS.first { it.id == "ar" }.lectures.first { it.optional }
        val hidden = base.copy(arabicOptionalIncluded = false)
        val saved = CurriculumPlan.savePosition(hidden, optional.id, 1)
        assertEquals(CurriculumPlan.metrics(hidden), CurriculumPlan.metrics(saved))
        assertEquals(1, CurriculumPlan.bookmark(saved.copy(arabicOptionalIncluded = true), optional))
    }
}
