package com.singhsec.forgebill.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.singhsec.forgebill.MainActivity
import com.singhsec.forgebill.R
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.HammerBillDatabase
import com.singhsec.forgebill.data.SettingsStore
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Local reminders to the USER only (overdue invoices, recurring invoices due
 * to issue). HammerBill never sends anything to clients automatically.
 */
class ReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext).settings.first()
        if (!settings.remindersEnabled) return Result.success()
        val dao = HammerBillDatabase.get(applicationContext).dao()
        val today = todayEpochDay()
        val docs = dao.openInvoices()
        val lines = dao.lines().first()
        val payments = dao.payments().first()
        val profile = dao.profileOnce()
        val currency = profile?.currency ?: "USD"

        val overdue = docs.filter { it.effectiveStatus(lines, payments, today) == DocStatus.OVERDUE }
        if (overdue.isNotEmpty()) {
            val total = overdue.filter { it.currency == currency }
                .sumOf { it.balanceCents(lines, payments).coerceAtLeast(0) }
            notify(
                1001, "Invoices overdue",
                "${overdue.size} invoice(s) overdue · ${Money.format(total, currency)} outstanding. " +
                    "Open HammerBill to follow up."
            )
        }
        val dueSoon = docs.filter {
            it.dueEpochDay in today..(today + settings.reminderDaysBeforeDue) &&
                it.effectiveStatus(lines, payments, today) in
                    setOf(DocStatus.SENT, DocStatus.PARTIAL) &&
                it.balanceCents(lines, payments) > 0
        }
        if (dueSoon.isNotEmpty()) {
            notify(1002, "Invoices due soon",
                "${dueSoon.size} invoice(s) due within ${settings.reminderDaysBeforeDue} days.")
        }
        val recurring = dao.dueRecurring(today)
        if (recurring.isNotEmpty()) {
            notify(1003, "Recurring invoice to issue",
                "${recurring.first().label} is due to issue" +
                    if (recurring.size > 1) " (+${recurring.size - 1} more)." else ".")
        }
        return Result.success()
    }

    private fun notify(id: Int, title: String, text: String) {
        val ctx = applicationContext
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Invoice reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val intent = PendingIntent.getActivity(
            ctx, id,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent).setAutoCancel(true).build()
        NotificationManagerCompat.from(ctx).notify(id, notification)
    }

    companion object {
        private const val CHANNEL = "reminders"
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(2, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "hammerbill-reminders", ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
