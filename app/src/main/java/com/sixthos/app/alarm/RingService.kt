package com.sixthos.app.alarm

import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.sixthos.app.R
import com.sixthos.app.data.AlarmOccurrence
import com.sixthos.app.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val overlay = TaskAlertOverlayWindow()
    private var timeoutJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRinging()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val raw = intent.getStringExtra(EXTRA_OCCURRENCE_JSON)
                val occ = raw?.let {
                    runCatching {
                        Repository.json.decodeFromString(AlarmOccurrence.serializer(), it)
                    }.getOrNull()
                }
                if (occ == null) {
                    stopRinging()
                    return START_NOT_STICKY
                }
                try {
                    startRinging(occ)
                } catch (_: SecurityException) {
                    fallbackToNotification(occ)
                } catch (_: IllegalStateException) {
                    // Android can disallow promotion after the process was launched.
                    fallbackToNotification(occ)
                }
                return START_NOT_STICKY
            }
            else -> {
                stopRinging()
                return START_NOT_STICKY
            }
        }
    }

    private fun fallbackToNotification(occ: AlarmOccurrence) {
        stopRinging()
        NotificationHelper.postTaskAlert(this, occ.label, occ.subtitle.ifBlank { occ.categoryLabel })
    }

    private fun startRinging(occ: AlarmOccurrence) {
        NotificationHelper.ensureChannels(this)
        val durationMs = occ.durationSec.coerceIn(1, 10) * 1000L
        _currentAlarm.value = occ
        _ringEndsAtElapsedMs.value = SystemClock.elapsedRealtime() + durationMs

        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            3001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopPi = PendingIntent.getService(
            this,
            3002,
            Intent(this, RingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ALARMS_RING)
            .setSmallIcon(R.drawable.ic_stat_sixth)
            .setContentTitle(occ.categoryLabel)
            .setContentText(occ.label)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .addAction(0, "إيقاف فوري", stopPi)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NotificationHelper.NOTIFICATION_ID_RING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID_RING, notification)
        }

        acquireWakeLock(durationMs + 5_000L)
        AlarmReceiver.releaseBridgeLock()
        SoundPlayer.startLoop(occ.ringtone)
        startVibration()

        // Show floating over-screen banner on top of ANY app (YouTube, browser, launcher) on Android 15!
        if (Settings.canDrawOverlays(this)) {
            overlay.show(
                context = this,
                occurrence = occ,
                durationMs = durationMs,
                onDismissClick = { stopRinging() },
            )
        }

        // When screen is off or locked, also trigger full-screen AlarmActivity
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive || km.isKeyguardLocked) {
            runCatching { startActivity(fullScreenIntent) }
        }

        // Strict auto-shutoff after 10 seconds (or configured durationSec)
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay((_ringEndsAtElapsedMs.value - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            stopRinging()
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SixthOS::AlarmRingLock").apply {
            setReferenceCounted(false)
            runCatching { acquire(timeoutMs) }
        }
        // Also wake screen on XOS if asleep so audio & overlay are never suppressed!
        if (!pm.isInteractive) {
            screenWakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "SixthOS::ScreenWakeLock",
            ).apply {
                setReferenceCounted(false)
                runCatching { acquire(timeoutMs) }
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        runCatching {
            screenWakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
        screenWakeLock = null
    }

    private fun startVibration() {
        runCatching {
            val pattern = longArrayOf(0, 450, 250, 450, 250)
            val vib = getVibrator()
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopVibration() {
        runCatching { getVibrator().cancel() }
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator
    } else {
        getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private fun clearRing() {
        AlarmReceiver.releaseBridgeLock()
        timeoutJob?.cancel()
        timeoutJob = null
        overlay.dismiss()
        SoundPlayer.stopAlarm()
        stopVibration()
        releaseWakeLock()
        _currentAlarm.value = null
        _ringEndsAtElapsedMs.value = 0L
    }

    private fun stopRinging() {
        clearRing()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        clearRing()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.sixthos.app.RING_START"
        const val ACTION_STOP = "com.sixthos.app.RING_STOP"
        const val EXTRA_OCCURRENCE_JSON = "occurrence_json"

        private val _currentAlarm = MutableStateFlow<AlarmOccurrence?>(null)
        val currentAlarm: StateFlow<AlarmOccurrence?> = _currentAlarm.asStateFlow()

        private val _ringEndsAtElapsedMs = MutableStateFlow(0L)
        /** Monotonic (SystemClock.elapsedRealtime) deadline so wall-clock jumps never affect the ring. */
        val ringEndsAtElapsedMs: StateFlow<Long> = _ringEndsAtElapsedMs.asStateFlow()

        fun start(context: Context, occurrence: AlarmOccurrence): Boolean {
            val json = Repository.json.encodeToString(AlarmOccurrence.serializer(), occurrence)
            val intent = Intent(context, RingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_OCCURRENCE_JSON, json)
            }
            return runCatching { context.startForegroundService(intent) != null }.getOrDefault(false)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RingService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
