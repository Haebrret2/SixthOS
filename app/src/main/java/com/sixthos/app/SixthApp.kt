package com.sixthos.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.alarm.NotificationHelper
import com.sixthos.app.data.Repository
import com.sixthos.app.time.NetworkClock

class SixthApp : Application() {

    private val clockSanityReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            NetworkClock.syncAsync(force = false)
            AlarmScheduler.syncAndScheduleAll(applicationContext)
        }
    }

    override fun onCreate() {
        super.onCreate()
        NetworkClock.init(this)
        Repository.init(this)
        NotificationHelper.ensureChannels(this)
        NetworkClock.setOnDriftAdjustedListener {
            AlarmScheduler.syncAndScheduleAll(applicationContext)
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                clockSanityReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        // Let the entry component reconcile first. A cold alarm must see the pre-sync timer.
    }
}
