package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class MidYearPlanTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val state = StateEngine.rolloverIfNeeded(AppState(), today)
    private val tomorrow = today.plusDays(1)

    @Test fun requiredChaptersHaveIndependentCountsAndKeepAllProgressAcrossRestore() {
        val full = state.copy(curriculum = mapOf(
            "math_1" to LectureProgress(positionMin = 80),
            "ar_1" to LectureProgress(done = true),
            "en_1" to LectureProgress(positionMin = 10),
        ))
        val selected = CurriculumPlan.setScope(full, setOf("math_1", "ar_1", "missing"))
        assertEquals(setOf("math_1", "ar_1"), selected.midYearLectureIds)
        assertEquals(full.curriculum, selected.curriculum)
        val summary = CurriculumPlan.metrics(selected, selected.midYearLectureIds)
        assertEquals(CurriculumPlan.Metrics(1, 2, 300, 540), summary)
        assertEquals(CurriculumPlan.metrics(full), CurriculumPlan.metrics(selected))
        val recovered = Repository.decodeStateOrNull(Repository.encodeState(selected))!!
        assertEquals(selected, recovered)
        assertEquals(full, CurriculumPlan.setScope(recovered, emptySet()))
        assertTrue(Repository.decodeStateOrNull("""{"tasks":{}}""")!!.midYearLectureIds.isEmpty())
    }

    @Test fun suggestionsRespectPlanWhileNonRequiredLecturesRemainAccessible() {
        val selected = CurriculumPlan.setScope(state.copy(curriculum = mapOf("math_3" to LectureProgress(positionMin = 70))),
            setOf("ar_1", "ar_4"))
        assertEquals("ar_1", LectureGuide.suggestion(selected, today, null)!!.lecture.id)
        assertTrue(LectureGuide.available(selected).any { it.lecture.id == "math_3" })
        val hidden = selected.copy(arabicOptionalIncluded = false)
        assertEquals(1, CurriculumPlan.metrics(hidden, hidden.midYearLectureIds).total)
        assertFalse(LectureGuide.available(hidden).any { it.lecture.id == "ar_4" })
        assertEquals(2, CurriculumPlan.metrics(selected, selected.midYearLectureIds).total)
    }

    @Test fun cancellationsChangeCapacityOnlyWhenThatDayIsIncluded() {
        val draft = DayPlan(tomorrow.toString(), disabled = setOf("w2", "w6"))
        val plan = DayPlanner.saveTomorrow(state, today, draft)
        val days = CurriculumPlan.availableDays(plan, today)!!
        for ((tier, lost) in listOf(DayTier.TIER_A to 180, DayTier.TIER_B to 75, DayTier.TIER_C to 0)) {
            assertEquals(CurriculumPlan.capacityMinutes(days, tier) - lost,
                CurriculumPlan.capacityForPlan(plan, today, days, tier))
        }
        val withReview = plan.copy(examPeriodMode = true,
            monthExams = listOf(MonthExam("later", tomorrow.toString(), "غداً", "الإنكليزية")))
        val remaining = CurriculumPlan.availableDays(withReview, today)!!
        assertEquals(days - 1, remaining)
        assertEquals(CurriculumPlan.capacityMinutes(remaining, DayTier.TIER_A),
            CurriculumPlan.capacityForPlan(withReview, today, remaining, DayTier.TIER_A))
    }
}
