package com.sixthos.app

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.alarm.NotificationHelper
import com.sixthos.app.data.*
import com.sixthos.app.time.NetworkClock
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs against temporary Robolectric app directories, never a physical user's data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "ar-rIQ-w360dp-h812dp-xxhdpi")
class AndroidIntegrationTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun damagedPrimaryRecoversMirrorThenBothFilesKeepTheNewestRestore() {
        val primary = File(context.filesDir, "sixth_os_v1.json")
        val mirror = File(context.getExternalFilesDir(null), "sixth_os_auto_backup.json")
        val sample = AppState(lastActiveDate = NetworkClock.today().toString(),
            examsInitializedV31 = true, midYearStarted = true, focusXp = 810, curriculum = mapOf("math_1" to LectureProgress(positionMin = 65)))
        primary.writeText("{truncated")
        mirror.writeText(Repository.encodeState(sample))
        Repository.init(context)
        assertEquals(sample, Repository.state.value)
        assertEquals("{truncated", File(context.filesDir, "state.corrupt.json").readText())

        repeat(30) { i -> Repository.update { it.copy(focusXp = i) } }
        val restored = sample.copy(focusXp = 905)
        Repository.replaceState(restored)
        Repository.flushBlocking()
        for (file in listOf(primary, mirror)) {
            assertEquals(restored, Repository.decodeStateOrNull(file.readText()))
            assertFalse(File(file.path + ".new").exists())
        }
    }

    @Test fun paperNotificationOpensTheAppAndAnOrdinaryActionTargetsExactlyOneTimer() {
        val manager = context.getSystemService(NotificationManager::class.java)!!
        val now = System.currentTimeMillis()
        val timer = ActiveTimer("w2", now, now + 900_000)
        fun notification(timer: ActiveTimer, paper: Boolean, paused: Boolean = false): Notification {
            NotificationHelper.showOngoingTimer(context, "محطة", timer.blockEndMs, paused, "15:00", timer, paper)
            return shadowOf(manager).getNotification(NotificationHelper.NOTIFICATION_ID_TIMER)
        }
        val paper = notification(timer, true)
        assertEquals(paper.contentIntent, paper.actions.first().actionIntent)
        assertTrue(paper.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(paper.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(timer.blockEndMs, paper.`when`)
        val ordinary = notification(timer, false)
        val done = shadowOf(ordinary.actions.first().actionIntent).savedIntent
        assertEquals(AlarmScheduler.ACTION_QUICK_DONE, done.action)
        assertEquals(NotificationHelper.timerUri(timer), done.dataString)
        val restarted = timer.copy(startedAtMs = now + 5000)
        val paused = notification(restarted, false, true)
        assertFalse(paused.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertNotEquals(ordinary.actions.first().actionIntent, paused.actions.first().actionIntent)
        NotificationHelper.cancelOngoingTimer(context)
        assertNull(shadowOf(manager).getNotification(NotificationHelper.NOTIFICATION_ID_TIMER))
    }

    @Test fun mutedNotificationsCannotLeaveAnOngoingTimer() {
        val manager = context.getSystemService(NotificationManager::class.java)!!
        shadowOf(manager).setNotificationsEnabled(false)
        val now = System.currentTimeMillis()
        val timer = ActiveTimer("w6", now, now + 600_000)
        NotificationHelper.showOngoingTimer(context, "محطة", timer.blockEndMs, false, "10:00", timer, false)
        assertNull(shadowOf(manager).getNotification(NotificationHelper.NOTIFICATION_ID_TIMER))
    }
}
