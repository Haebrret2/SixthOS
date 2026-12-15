package com.sixthos.app

import com.sixthos.app.alarm.AlarmReconciler
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.data.*
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class AlarmReconcilerTest {
    private val initial = AppState(lastActiveDate = "2026-12-14", examsInitializedV31 = true)
    private fun at(time: String) = LocalDateTime.parse("2026-12-14T$time")
    private fun check(time: String, state: AppState = initial) = AlarmReconciler.reconcile(state, at(time))

    @Test fun coldStartAndForegroundTickClaimStartAndEndOnce() {
        val start = check("05:30")
        assertEquals("w2", start.alert?.taskId)
        assertEquals(10, start.alert?.durationSec)
        assertEquals("w2", start.state.activeTimer?.taskId)
        assertNull(check("05:30:01", start.state).alert)
        val end = check("07:00", start.state)
        assertTrue(end.alert!!.label.contains("انتهى"))
        assertNull(end.state.activeTimer)
        assertNull(check("07:00:01", end.state).alert)
        assertEquals(TaskStatus.EXPIRED, end.state.tasks["w2"]?.status)
    }

    @Test fun lateBootDoesNotRingYesterdaysOrStaleAlarmsAndNeverRingsEarly() {
        assertNull(check("05:29:59").alert)
        assertNull(check("12:16").alert)
        assertNull(check("16:30", check("05:30").state).alert)
        val old = Snooze("old", "original", "old", TimeFormat.toEpochMs(at("09:20")), Ringtone.NAP_SIREN, AlarmCategory.NAP)
        val result = check("12:20", initial.copy(snoozes = listOf(old)))
        assertTrue(result.state.snoozes.isEmpty())
        assertNull(result.alert)
    }

    @Test fun disabledSettingAlsoMutesTheEnd() {
        val muted = initial.copy(blockAlarmOverrides = mapOf("w2" to AlarmSetting(enabled = false)))
        val start = check("05:30", muted)
        assertNull(start.alert)
        assertNull(check("07:00", start.state).alert)
    }

    @Test fun pomodoroTransitionFiresOnceAndNotWhenPaused() {
        val start = StateEngine.setTimerMode(check("05:30").state, TimerMode.POMODORO, TimeFormat.toEpochMs(at("05:30")))
        val rest = check("06:20", start)
        assertEquals(PomoPhase.REST, rest.state.activeTimer?.pomoPhase)
        assertNotNull(rest.alert)
        assertNull(check("06:20", rest.state).alert)
        assertNotNull(check("06:30", rest.state).alert)
        val paused = StateEngine.togglePauseTimer(start, TimeFormat.toEpochMs(at("06:00")))
        assertNull(check("06:20", paused).alert)
    }

    @Test fun simultaneousCustomAndTaskHaveOneRingAndTwoLabels() {
        val custom = CustomAlarm("custom","05:30","تذكير", days = setOf(1))
        val result = check("05:30", initial.copy(customAlarms = listOf(custom)))
        assertEquals("custom", result.alert?.id)
        assertTrue(result.alert!!.subtitle.contains("الدراسية"))
        assertEquals(2, result.state.firedKeys.size)
        assertNull(check("05:30:02", result.state).alert)
    }

    @Test fun weeklyCustomAlarmsSurviveWhenStationsAreDisabled() {
        val settings = (Seed.WEEKEND_TASKS + Seed.WORKDAY_TASKS).map { it.id } + listOf("nap_w","nap_h")
        val state = initial.copy(
            blockAlarmOverrides = settings.associateWith { AlarmSetting(enabled = false) },
            customAlarms = listOf(CustomAlarm("weekly", "05:00", "test", days = setOf(1))),
        )
        val next = AlarmScheduler.upcomingOccurrences(state, at("11:00")).first()
        assertEquals(TimeFormat.toEpochMs(at("05:00").plusDays(7)), next.triggerAtMs)
    }
}
