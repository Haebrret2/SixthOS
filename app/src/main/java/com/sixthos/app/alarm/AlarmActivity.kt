package com.sixthos.app.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sixthos.app.MainActivity
import com.sixthos.app.data.Repository
import com.sixthos.app.data.Snooze
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.time.NetworkClock
import com.sixthos.app.ui.theme.SixthTheme

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        NetworkClock.init(applicationContext)
        Repository.init(applicationContext)

        setContent {
            SixthTheme {
                val alarm by RingService.currentAlarm.collectAsStateWithLifecycle()
                val ringEndsAtElapsedMs by RingService.ringEndsAtElapsedMs.collectAsStateWithLifecycle()
                val state by Repository.state.collectAsStateWithLifecycle()

                LaunchedEffect(alarm) {
                    if (alarm == null) finish()
                }

                val occ = alarm ?: return@SixthTheme
                val canSnooze = occ.key !in state.snoozedKeys && !occ.isSnooze

                AlarmRingScreen(
                    occurrence = occ,
                    isPreview = false,
                    canSnooze = canSnooze,
                    ringEndsAtElapsedMs = ringEndsAtElapsedMs,
                    onDismissOnly = {
                        RingService.stop(applicationContext)
                        finish()
                    },
                    onDismissAndStartTask = {
                        RingService.stop(applicationContext)
                        val taskId = occ.taskId
                        if (taskId != null) {
                            Repository.update { s ->
                                StateEngine.startTask(s, taskId, NetworkClock.nowDateTime(), false)
                            }
                            AlarmScheduler.rescheduleAlarms(applicationContext)
                            AlarmScheduler.rescheduleTimerAlert(applicationContext)
                        }
                        val launch = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra("openToday", true)
                            if (taskId != null) putExtra("startTaskId", taskId)
                        }
                        startActivity(launch)
                        finish()
                    },
                    onSnooze5Min = {
                        val nowMs = NetworkClock.nowMillis()
                        val snooze = Snooze(
                            id = "snz_$nowMs",
                            originalAlarmId = occ.id,
                            label = if (occ.label.startsWith("غفوة: ")) occ.label else "غفوة: ${occ.label}",
                            fireAtMs = nowMs + 5L * 60_000L,
                            ringtone = occ.ringtone,
                            category = occ.category,
                            taskId = occ.taskId,
                            puzzle = occ.puzzle,
                        )
                        Repository.update { s ->
                            s.copy(
                                snoozes = s.snoozes + snooze,
                                snoozedKeys = (s.snoozedKeys + occ.key).distinct().takeLast(120),
                            )
                        }
                        AlarmScheduler.rescheduleAlarms(applicationContext)
                        RingService.stop(applicationContext)
                        finish()
                    },
                )
            }
        }
    }
}
