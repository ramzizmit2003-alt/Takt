package com.nexohub.takt.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nexohub.takt.data.UpdateCheckWorker

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val act = intent.action
        if (act == Intent.ACTION_BOOT_COMPLETED || act == Intent.ACTION_MY_PACKAGE_REPLACED) {
            TaskReminderScheduler.rescheduleAll(context)
            UpdateCheckWorker.schedule(context)
        }
    }
}
