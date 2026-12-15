package com.sixthos.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.sixthos.app.data.Repository
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.time.NetworkClock

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        // Hold a bridge wake-lock so XOS cannot re-freeze the CPU before RingService takes over.
        acquireBridgeLock(appCtx)
        var launchedRingService = false

        try {
            NetworkClock.init(appCtx)
            Repository.init(appCtx)
            NotificationHelper.ensureChannels(appCtx)

            launchedRingService = when (intent.action) {
                AlarmScheduler.ACTION_ALARM, AlarmScheduler.ACTION_TIMER_END ->
                    AlarmScheduler.syncAndScheduleAll(appCtx)
                AlarmScheduler.ACTION_QUICK_DONE, AlarmScheduler.ACTION_QUICK_SKIP -> {
                    handleQuickAction(appCtx, intent)
                    false
                }
                else -> false
            }
            goAsync()?.let { result -> Repository.flushAsync { result.finish() } }
        } finally {
            // When RingService was launched it releases the bridge lock itself right after
            // acquiring its own locks (the 8s timeout is only a safety net).
            if (!launchedRingService) releaseBridgeLock()
        }
    }

    private fun handleQuickAction(context: Context, intent: Intent) {
        val now = NetworkClock.nowDateTime()
        Repository.update { state ->
            val timer = state.activeTimer ?: return@update state
            if (intent.dataString != NotificationHelper.timerUri(timer) ||
                (timer.pausedAtMs == null && NetworkClock.nowMillis() >= timer.blockEndMs)) return@update state
            if (intent.action == AlarmScheduler.ACTION_QUICK_DONE) {
                StateEngine.completeAndAdvance(state, timer.taskId, now).state
            } else {
                StateEngine.skipAndAdvance(state, timer.taskId, now).state
            }
        }
        AlarmScheduler.syncAndScheduleAll(context)
    }

    companion object {
        @Volatile
        private var bridgeWakeLock: PowerManager.WakeLock? = null

        @Synchronized
        fun acquireBridgeLock(context: Context, timeoutMs: Long = 8_000L) {
            runCatching {
                val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
                val lock = bridgeWakeLock ?: pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "SixthOS::ReceiverBridgeLock",
                ).apply { setReferenceCounted(false) }
                bridgeWakeLock = lock
                lock.acquire(timeoutMs)
            }
        }

        @Synchronized
        fun releaseBridgeLock() {
            runCatching { bridgeWakeLock?.let { if (it.isHeld) it.release() } }
        }
    }
}
