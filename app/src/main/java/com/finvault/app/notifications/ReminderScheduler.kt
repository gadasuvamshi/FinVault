package com.finvault.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.finvault.app.security.SecurePrefs
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    const val CHANNEL_ID = "bill_reminders"
    private const val WORK_NAME = "finvault_daily_bill_check"
    private const val PREF_REMINDERS_ENABLED = "reminders_enabled"

    fun remindersEnabled(context: Context): Boolean =
        SecurePrefs.get(context).getBoolean(PREF_REMINDERS_ENABLED, true)

    fun setRemindersEnabled(context: Context, enabled: Boolean) {
        SecurePrefs.get(context).edit().putBoolean(PREF_REMINDERS_ENABLED, enabled).apply()
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Bill reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Upcoming rent, EMIs and loan due dates"
            }
            manager.createNotificationChannel(channel)
        }
    }

    /** Schedules a once-a-day local check for due obligations. Uses no network. */
    fun schedule(context: Context) {
        ensureChannel(context)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(2, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
