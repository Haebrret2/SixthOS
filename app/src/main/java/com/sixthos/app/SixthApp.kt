package com.sixthos.app

import android.app.Application
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.alarm.NotificationHelper
import com.sixthos.app.data.Repository
import com.sixthos.app.time.NetworkClock

class SixthApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkClock.init(this)
        Repository.init(this)
        NotificationHelper.ensureChannels(this)
        AlarmScheduler.syncAndScheduleAll(this)
    }
}
