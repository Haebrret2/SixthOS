package com.sixthos.app

import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.data.*
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class BreakPolicyTest {
    private val day = LocalDate.of(2026, 12, 14)
    private val now = day.atTime(12, 5)
    private val school = StateEngine.syncWithClock(AppState(keepScheduledBreaks = true), now).state

    @Test fun earlySchoolFinishKeepsTheAfternoonFreeAndTheAlarmAtFourteen() {
        val finished = StateEngine.completeAndAdvance(school, "w4", now).state
        assertNull(finished.activeTimer)
        assertNull(finished.alarmShift)
        val alert = AlarmScheduler.upcomingOccurrences(finished, now).first { it.id == "w6" }
        assertEquals(TimeFormat.toEpochMs(day.atTime(14, 0)), alert.triggerAtMs)
        assertNull(StateEngine.syncWithClock(finished, day.atTime(13, 59)).state.activeTimer)
        assertEquals("w6", StateEngine.syncWithClock(finished, day.atTime(14, 0)).state.activeTimer?.taskId)
        assertEquals("w6", StateEngine.startTask(finished, "w6", day.atTime(13, 5), false).activeTimer?.taskId)
        assertTrue(StateEngine.rolloverIfNeeded(finished, day.plusDays(1)).keepScheduledBreaks)
    }

    @Test fun oldBackupStillUsesImmediateAdvance() {
        val legacy = Repository.decodeStateOrNull("""{"lastActiveDate":"$day","tasks":{}}""")!!
        assertFalse(legacy.keepScheduledBreaks)
        val active = StateEngine.syncWithClock(legacy, now).state
        assertEquals("w6", StateEngine.completeAndAdvance(active, "w4", now).state.activeTimer?.taskId)
    }

    @Test fun skipFromNotificationSurvivesReloadAndCanUndoWithoutMovingTheNextAlarm() {
        val skipped = StateEngine.skipAndAdvance(school, "w4", now).state
        assertNull(skipped.activeTimer)
        val restored = Repository.decodeStateOrNull(Repository.encodeState(skipped))!!
        assertTrue(StateEngine.canUndoLastSkip(restored))
        assertEquals(school, StateEngine.undoLastSkip(restored, now))
        assertFalse(StateEngine.canUndoLastSkip(StateEngine.syncWithClock(restored, day.atTime(14, 5)).state))
    }

    @Test fun undoCannotEraseNewLectureOrChangedTimer() {
        val skipped = StateEngine.skipAndAdvance(school.copy(keepScheduledBreaks = false), "w4", now).state
        assertTrue(StateEngine.canUndoLastSkip(skipped))
        val linked = StateEngine.assignLectureToStudyBlock(skipped, "math_1", day, 725).first
        val paused = StateEngine.togglePauseTimer(skipped, TimeFormat.toEpochMs(now))
        for (changed in listOf(linked, paused)) {
            assertFalse(StateEngine.canUndoLastSkip(changed))
            assertEquals(changed, StateEngine.undoLastSkip(changed, now))
        }
    }
}
