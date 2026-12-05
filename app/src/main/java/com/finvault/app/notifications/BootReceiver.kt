package com.finvault.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-establishes the daily reminder check after the phone reboots. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.schedule(context.applicationContext)
        }
    }
}
