package com.finvault.app.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.finvault.app.FinVaultApp
import com.finvault.app.R
import com.finvault.app.util.Format

/** Runs daily, checks which obligations are due soon, and raises local notifications. */
class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!ReminderScheduler.remindersEnabled(applicationContext)) return Result.success()

        val app = applicationContext as FinVaultApp
        val statuses = app.repository.obligationStatuses()

        val due = statuses.filter { s ->
            !s.paidThisMonth && (s.overdue || s.daysUntilDue in 0..s.obligation.reminderDaysBefore)
        }
        if (due.isEmpty()) return Result.success()

        if (!canPostNotifications()) return Result.success()

        ReminderScheduler.ensureChannel(applicationContext)
        val manager = NotificationManagerCompat.from(applicationContext)

        due.forEach { s ->
            val o = s.obligation
            val whenText = when {
                s.overdue -> "was due on day ${o.dueDayOfMonth} — overdue"
                s.daysUntilDue == 0 -> "is due today"
                s.daysUntilDue == 1 -> "is due tomorrow"
                else -> "is due in ${s.daysUntilDue} days"
            }
            val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${o.name} ${Format.money(o.amount)}")
                .setContentText("Your ${o.kind.lowercase()} payment $whenText.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            manager.notify(o.id.toInt(), notification)
        }
        return Result.success()
    }

    private fun canPostNotifications(): Boolean =
        ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
}
