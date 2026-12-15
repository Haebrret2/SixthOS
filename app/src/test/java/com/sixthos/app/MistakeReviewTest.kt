package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.domain.MistakeReview
import com.sixthos.app.domain.StateEngine
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class MistakeReviewTest {
    private val day = LocalDate.of(2026, 12, 14)
    private val card = MistakeItem("a", "math", question = "س", solution = "ج", createdDate = day.toString())
    private val state = AppState(lastActiveDate = day.toString(), mistakes = listOf(card))

    @Test fun legacyCardIsAvailableAndDefaultsRoundTrip() {
        val backup = """{"lastActiveDate":"$day","mistakes":[
            {"id":"a","subjectId":"math","question":"س","solution":"ج","createdDate":"$day"}]}"""
        val old = Repository.decodeStateOrNull(backup)!!
        assertEquals(listOf(card), MistakeReview.round(old.mistakes, day))
        val rated = MistakeReview.record(old, card, day, true)
        assertEquals(rated, Repository.decodeStateOrNull(Repository.encodeState(rated)))
    }

    @Test fun roundFiltersAndLimitsByOldestDueDateWithStableTies() {
        val older = card.copy(id = "x", nextReviewDate = day.minusDays(1).toString())
        val other = card.copy(id = "b")
        val cards = listOf(
            card.copy(id = "c"), other, card.copy(id = "m", mastered = true),
            card.copy(id = "r", lastReviewDate = day.toString()),
            card.copy(id = "f", nextReviewDate = day.plusDays(1).toString()), older, card,
        )
        assertEquals(listOf(older, card, other), MistakeReview.round(cards, day))
        assertTrue(MistakeReview.due(card.copy(nextReviewDate = "invalid"), day))
    }

    @Test fun repeatedRecallSchedulesAndCapsWithoutAutomaticMastery() {
        var current = state
        var now = day
        for (interval in listOf(1L, 3L, 7L, 14L, 14L)) {
            current = MistakeReview.record(current, current.mistakes.single(), now, true)
            val rated = current.mistakes.single()
            now = now.plusDays(interval)
            assertFalse(rated.mastered)
            assertEquals(now, MistakeReview.nextDate(rated))
            assertFalse(MistakeReview.due(rated, now.minusDays(1)))
            assertTrue(MistakeReview.due(rated, now))
            current = current.copy(lastActiveDate = now.toString())
        }
        val reset = MistakeReview.record(current, current.mistakes.single(), now, false).mistakes.single()
        assertEquals(0, reset.reviewStep)
        assertEquals(now.plusDays(1), MistakeReview.nextDate(reset))
        val mastered = MistakeReview.toggleMastery(reset)
        assertFalse(MistakeReview.due(mastered, now.plusDays(14)))
        assertEquals(card, MistakeReview.toggleMastery(mastered))
    }

    @Test fun staleViewsCannotOverwriteANewDayEditedOrAlreadyRatedCards() {
        val rated = MistakeReview.record(state, card, day, true)
        for (changed in listOf(
            rated, state.copy(lastActiveDate = day.plusDays(1).toString()),
            state.copy(mistakes = emptyList()),
            state.copy(mistakes = listOf(card.copy(solution = "تعديل"))),
            state.copy(mistakes = listOf(card.copy(mastered = true))),
        )) assertSame(changed, MistakeReview.record(changed, card, day, false))
        assertSame(rated, MistakeReview.record(rated, rated.mistakes.single(), day, true))
    }

    @Test fun gradingLeavesTheActiveExamReviewTimerCurriculumAndPointsIntact() {
        val active = StateEngine.syncWithClock(state.copy(examPeriodMode = true), day.atTime(14, 25)).state
        assertNotNull(active.activeTimer)
        val result = MistakeReview.record(active, card, day, false)
        assertNotEquals(active.mistakes, result.mistakes)
        assertEquals(active, result.copy(mistakes = active.mistakes))
    }
}
