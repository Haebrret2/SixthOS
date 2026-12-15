package com.sixthos.app

import com.sixthos.app.alarm.AlarmReconciler
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.data.*
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.StudyHistory
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.time.NetworkClock
import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class BoundaryTest {
    private val day = LocalDate.of(2026, 12, 14)
    private val base = AppState(lastActiveDate = day.toString(), examsInitializedV31 = true)
    private fun at(hhmm: String) = LocalDateTime.parse("${day}T$hhmm")
    private fun ms(hhmm: String) = TimeFormat.toEpochMs(at(hhmm))
    private fun atTime(hhmm: String, input: AppState = base) = StateEngine.syncWithClock(input, at(hhmm)).state

    @Test fun exactLastMinuteOfRescueAndOneSecondTooLate() {
        val late = atTime("20:45")
        val start = StateEngine.reblockFromNow(late, at("20:45"))
        assertEquals(ms("21:30"), start.activeTimer?.blockEndMs)
        assertEquals(late, StateEngine.reblockFromNow(late, at("20:45:01")))
        assertEquals(start, StateEngine.extendActiveTimer(start))
        assertEquals(start, StateEngine.reblockFromNow(start, at("20:48")))
        assertNull(atTime("21:30", start).activeTimer)
    }

    @Test fun pauseAndSparkNeverPushThroughSchoolOrMoveSchoolItself() {
        val paused = StateEngine.togglePauseTimer(atTime("06:20"), ms("06:20"))
        val resumed = StateEngine.togglePauseTimer(paused, ms("07:22"))
        assertEquals(ms("07:35"), resumed.activeTimer?.blockEndMs)
        assertEquals(resumed, StateEngine.extendActiveTimer(resumed))
        val spark = StateEngine.setTimerMode(resumed, TimerMode.MICRO_15, ms("07:24"))
        assertEquals(ms("07:35"), spark.activeTimer?.blockEndMs)
        val school = atTime("07:35", spark)
        assertEquals("w4", school.activeTimer?.taskId)
        assertEquals(school, StateEngine.togglePauseTimer(school, ms("08:20")))
        assertEquals(school, StateEngine.setTimerMode(school, TimerMode.MICRO_15, ms("08:20")))
        assertEquals(school, StateEngine.extendActiveTimer(school))
    }

    @Test fun changingModesRetainsTheExtensionWithoutGrantingArbitraryExtraTime() {
        val first = StateEngine.extendActiveTimer(atTime("14:10"))
        assertEquals(ms("15:25"), first.activeTimer?.blockEndMs)
        val spark = StateEngine.setTimerMode(first, TimerMode.MICRO_15, ms("14:35"))
        assertEquals(ms("14:50"), spark.activeTimer?.blockEndMs)
        assertEquals(spark, StateEngine.reblockFromNow(spark, at("14:36")))
        val pomo = StateEngine.setTimerMode(spark, TimerMode.POMODORO, ms("14:40"))
        assertEquals(ms("15:25"), pomo.activeTimer?.blockEndMs)
        assertEquals(ms("15:25"), pomo.activeTimer?.pomoPhaseEndMs)
        val block = StateEngine.setTimerMode(pomo, TimerMode.BLOCK, ms("15:18"))
        assertEquals(ms("15:25"), block.activeTimer?.blockEndMs)
    }

    @Test fun pastStudyCannotBeRestartedByAStaleSheetOrLinkedAfterGoal() {
        val late = atTime("17:30")
        assertEquals(late, StateEngine.startTask(late, "w2", at("17:30"), false))
        val done = StateEngine.completeAndAdvance(late, "w10", at("18:10")).state
        assertNull(StateEngine.assignLectureToStudyBlock(done, "math_1", day, 1090).second)
        assertEquals(done, StudyHistory.report(done, at("18:11"), day, "w10", false))
        assertEquals(done, StudyHistory.report(done, at("18:11"), day.minusDays(7), "w2", true, true))
        assertEquals(done, StudyHistory.report(done, at("18:11"), day.plusDays(1), "w2", true, true))
    }

    @Test fun snoozeCrossesMidnightWithoutAssigningStudyToYesterdayOrRingingTwice() {
        val fireAt = day.plusDays(1).atTime(0, 2)
        val snooze = Snooze(id = "snz", originalAlarmId = "custom", label = "غفوة",
            fireAtMs = TimeFormat.toEpochMs(fireAt), ringtone = Ringtone.FOCUS_BELL,
            category = AlarmCategory.CUSTOM, taskId = null, puzzle = false)
        val before = base.copy(snoozes = listOf(snooze))
        val result = AlarmReconciler.reconcile(before, fireAt)
        assertEquals("غفوة", result.alert?.label)
        assertTrue(result.state.snoozes.isEmpty())
        assertNull(AlarmReconciler.reconcile(result.state, fireAt.plusSeconds(5)).alert)
        assertFalse(result.state.history.single().hasStudyResult)
    }

    @Test fun noNapWakeupAfterAnEarlierAfternoonBlock() {
        val early = base.copy(tasks = mapOf("w6" to TaskProgress(plannedStartMin = 13 * 60)))
        val alarms = AlarmScheduler.computeOccurrences(early, at("12:50"), true)
        assertFalse(alarms.any { it.category == AlarmCategory.NAP })
        assertTrue(alarms.any { it.taskId == "w6" && it.triggerAtMs == ms("13:00") })
    }

    @Test fun invalidTimeRepliesNeverBecomeClockSamples() {
        val epoch = 1_800_000_000L
        val packet = ByteBuffer.allocate(48).apply {
            put(0, 0x24)
            put(1, 2)
            putInt(40, (epoch + 2_208_988_800L).toInt())
            putInt(44, Int.MIN_VALUE)
        }.array()
        assertEquals(epoch * 1000L + 500L, NetworkClock.serverTransmitTime(packet, 48))
        assertNull(NetworkClock.serverTransmitTime(packet, 47))
        assertNull(NetworkClock.serverTransmitTime(packet.copyOf(12), 48))
        for (flags in listOf(0x23, 0xe4)) {
            assertNull(NetworkClock.serverTransmitTime(packet.clone().apply { this[0] = flags.toByte() }, 48))
        }
        for (stratum in listOf(0, 16)) {
            assertNull(NetworkClock.serverTransmitTime(packet.clone().apply { this[1] = stratum.toByte() }, 48))
        }
    }

    @Test fun unrelatedVersionMetadataIsNotABackup() {
        assertNull(Repository.decodeStateOrNull("""{"version":1,"name":"some other app"}"""))
    }

    @Test fun alarmCardShowsNextTimerOrPhaseAndCannotClaimItEarly() {
        val active = atTime("15:10")
        val preview = AlarmScheduler.nextAlert(active, at("15:10"))!!
        assertEquals(ms("15:15"), preview.triggerAtMs)
        assertTrue(preview.label.startsWith("نهاية"))
        assertFalse(preview.key in active.firedKeys)
        val actual = AlarmReconciler.reconcile(active, at("15:15"))
        assertEquals(preview.key, actual.alert?.key)
        val pomo = StateEngine.setTimerMode(atTime("14:00"), TimerMode.POMODORO, ms("14:00"))
        assertEquals(ms("14:50"), AlarmScheduler.nextAlert(pomo, at("14:00"))?.triggerAtMs)
        val paused = StateEngine.togglePauseTimer(pomo, ms("14:20"))
        assertEquals(ms("16:00"), AlarmScheduler.nextAlert(paused, at("14:20"))?.triggerAtMs)
    }
}
