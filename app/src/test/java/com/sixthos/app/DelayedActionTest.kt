package com.sixthos.app

import com.sixthos.app.alarm.AlarmReconciler
import com.sixthos.app.data.*
import com.sixthos.app.domain.CompleteResult
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DelayedActionTest {
    private val day = LocalDate.of(2026, 12, 14)
    private val morning = StateEngine.syncWithClock(AppState(), day.atTime(6, 20)).state

    @Test fun crossingTheEndRejectsStaleCompletionAndSkipAndLeavesTheAlertForReconciliation() {
        val end = day.atTime(7, 0)
        assertEquals(CompleteResult.OK, StateEngine.completeAndAdvance(morning, "w2", end.minusSeconds(1), true).result)
        val delayed = StateEngine.completeAndAdvance(morning, "w2", end, true)
        assertEquals(CompleteResult.NOT_FOUND, delayed.result)
        assertSame(morning, delayed.state)
        assertSame(morning, StateEngine.skipAndAdvance(morning, "w2", end).state)
        val reconciled = AlarmReconciler.reconcile(delayed.state, end)
        assertNotNull(reconciled.alert)
        assertEquals(TaskStatus.EXPIRED, reconciled.state.tasks["w2"]?.status)
        assertEquals(0, reconciled.state.focusXp)
        assertNull(AlarmReconciler.reconcile(reconciled.state, end).alert)
    }

    @Test fun pauseIsValidAfterOriginalEndOnlyUntilSchoolStarts() {
        val paused = StateEngine.togglePauseTimer(morning, TimeFormat.toEpochMs(day.atTime(6, 25)))
        val start = day.atTime(7, 35)
        assertTrue(StateEngine.acceptsTimerAction(paused, paused.activeTimer!!, start.minusSeconds(1)))
        assertSame(paused, StateEngine.completeAndAdvance(paused, "w2", start, true).state)
        assertSame(paused, StateEngine.skipAndAdvance(paused, "w2", start).state)
        assertEquals("w4", StateEngine.syncWithClock(paused, start).state.activeTimer?.taskId)
    }

    @Test fun staleDialCannotChangeAReplacementOrARevisedTimer() {
        val timer = morning.activeTimer!!
        assertFalse(StateEngine.acceptsTimerAction(morning, timer.copy(startedAtMs = timer.startedAtMs - 1), day.atTime(6, 30)))
        assertFalse(StateEngine.acceptsTimerAction(StateEngine.extendActiveTimer(morning), timer, day.atTime(6, 30)))
        assertFalse(StateEngine.acceptsTimerAction(morning, timer, day.plusDays(1).atTime(6, 30)))
        assertTrue(StateEngine.acceptsTimerAction(morning, timer, day.atTime(6, 30)))
    }

    @Test fun upcomingSkipStaysAvailableUntilTheWindowHasPassed() {
        val now = day.atTime(12, 45)
        val waiting = StateEngine.syncWithClock(AppState(keepScheduledBreaks = true), now).state
        assertNull(waiting.activeTimer)
        assertEquals(TaskStatus.SKIPPED, StateEngine.skipAndAdvance(waiting, "w6", now).state.tasks["w6"]?.status)
        assertSame(waiting, StateEngine.skipAndAdvance(waiting, "w10", now).state)
        assertSame(waiting, StateEngine.skipAndAdvance(waiting, "w6", day.atTime(15, 15)).state)
    }
}
