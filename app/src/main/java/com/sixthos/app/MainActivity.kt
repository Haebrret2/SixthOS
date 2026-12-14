package com.sixthos.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.alarm.NotificationHelper
import com.sixthos.app.data.Repository
import com.sixthos.app.time.NetworkClock
import com.sixthos.app.ui.AppRoot
import com.sixthos.app.ui.theme.SixthTheme

class MainActivity : ComponentActivity() {
    private val openTodaySignal = mutableIntStateOf(0)

    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            AlarmScheduler.syncAndScheduleAll(applicationContext)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        NetworkClock.init(applicationContext)
        Repository.init(applicationContext)
        NotificationHelper.ensureChannels(applicationContext)

        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        handleIntent(intent)

        setContent {
            SixthTheme {
                AppRoot(openTodaySignal = openTodaySignal.intValue)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent != null) {
            val startTaskId = intent.getStringExtra("startTaskId")
            val openToday = intent.getBooleanExtra("openToday", false)
            if (openToday || !startTaskId.isNullOrBlank()) {
                openTodaySignal.intValue += 1
            }
        }
        AlarmScheduler.syncAndScheduleAll(applicationContext)
    }
}
