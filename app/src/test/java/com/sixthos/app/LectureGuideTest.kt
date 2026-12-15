package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LectureGuideTest {
    private val day = LocalDate.of(2026, 12, 16)
    private val now = day.atTime(14, 24)
    private val state = StateEngine.syncWithClock(AppState(), now).state
    private val active = state.activeTimer!!

    @Test fun allSubjectsReachableWithArabicNormalizedSearch() {
        val all = LectureGuide.available(state)
        assertEquals(Seed.SUBJECTS.sumOf { it.lectures.size }, all.size)
        assertTrue(all.size > 16)
        assertEquals(setOf("isl"), LectureGuide.filter(all, null, "التربيه الاسلاميه").map { it.subject.id }.toSet())
        assertTrue(LectureGuide.filter(all, "ar", "النَّفْي").any { it.lecture.id == "ar_2" })
        assertEquals(3, LectureGuide.filter(all, "isl", "").size)
    }

    @Test fun recommendationsFavorChosenSubjectAndSavedPositionWhileKeepingProgressManual() {
        val sample = state.copy(todayPlan = DayPlan(day.toString(), subjects = mapOf("w6" to "ar")),
            curriculum = mapOf("math_1" to LectureProgress(positionMin = 23), "ar_2" to LectureProgress(positionMin = 80)))
        val pick = LectureGuide.suggestion(sample, day, "w6")!!
        assertEquals("ar_2", pick.lecture.id)
        assertEquals(131, LectureGuide.segmentEnd(sample, pick, 51))
        assertEquals(pick.lecture.minutes, LectureGuide.segmentEnd(sample, pick, 300))
        val math = LectureGuide.available(sample).first()
        assertEquals(73, LectureGuide.segmentEnd(sample, math, 90))
        val linked = LectureGuide.bind(sample, active, "math_1", now)
        assertEquals("math_1", LectureGuide.suggestion(linked, day, "w6")!!.lecture.id)
        assertEquals(sample.curriculum, linked.curriculum)
        assertEquals(sample.focusXp, linked.focusXp)
        assertEquals(sample.activeTimer, linked.activeTimer)
    }

    @Test fun cannotLinkAHiddenCompletedExpiredOrReviewLecture() {
        val hidden = state.copy(arabicOptionalIncluded = false)
        assertSame(hidden, LectureGuide.bind(hidden, active, "ar_4", now))
        val done = state.copy(curriculum = mapOf("bio_16" to LectureProgress(done = true)))
        assertSame(done, LectureGuide.bind(done, active, "bio_16", now))
        assertSame(state, LectureGuide.bind(state, active, "bio_16", day.atTime(15, 15)))
        val exam = state.copy(examPeriodMode = true, monthExams = listOf(MonthExam("x", null, "قريباً", "اللغة العربية")))
        assertSame(exam, LectureGuide.bind(exam, active, "bio_16", now))
        assertNull(LectureGuide.suggestion(exam, day, "w6"))
    }

    @Test fun movingToAScienceLectureRefreshesTheHandwritingCheck() {
        val evening = day.atTime(17, 35)
        val running = StateEngine.syncWithClock(state, evening).state
        val checked = running.copy(tasks = running.tasks + ("w10" to running.tasks.getValue("w10").copy(paperChecked = true)))
        val linked = LectureGuide.bind(checked, checked.activeTimer!!, "chem_1", evening)
        assertFalse(linked.tasks.getValue("w10").paperChecked)
        assertEquals(CompleteResult.NEEDS_PAPER, StateEngine.completeAndAdvance(linked, "w10", evening).result)
    }
}
