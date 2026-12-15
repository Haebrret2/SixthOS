package com.sixthos.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sixthos.app.data.Repository
import com.sixthos.app.time.NetworkClock

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        NetworkClock.init(appCtx)
        Repository.init(appCtx)
        NotificationHelper.ensureChannels(appCtx)
        AlarmScheduler.syncAndScheduleAll(appCtx, deliver = intent.action != Intent.ACTION_BOOT_COMPLETED)
        goAsync()?.let { result -> Repository.flushAsync { result.finish() } }
    }
}
