package com.singhsec.forgebill.payments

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
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.singhsec.forgebill.MainActivity
import com.singhsec.forgebill.R
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.PaymentSecurity
import com.singhsec.forgebill.data.HammerBillDatabase
import com.singhsec.forgebill.data.PaymentCredentialStore
import com.singhsec.forgebill.data.SettingsStore
import com.singhsec.forgebill.widget.OutstandingWidget
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

data class SyncRunSummary(
    val appliedCount: Int,
    val alertCount: Int,
    val ackedCount: Int,
    val appliedMessages: List<String> = emptyList(),
)

/**
 * Pulls verified Stripe payment events from the thin relay, reconciles them
 * atomically into Room, updates the home widget, and notifies the user locally.
 */
class PaymentSyncWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settingsStore = SettingsStore(applicationContext)
        val settings = settingsStore.settings.first()
        if (!settings.stripeConnected ||
            !PaymentSecurity.isValidRelayBaseUrl(settings.paymentRelayUrl)
        ) {
            return Result.success()
        }
        val db = HammerBillDatabase.get(applicationContext)
        val client = PaymentRelayClient(PaymentCredentialStore(applicationContext))
        return try {
            val summary = syncOnce(db, client, settings.paymentRelayUrl)
            settingsStore.update(settings.copy(lastPaymentSyncMs = System.currentTimeMillis()))
            if (summary.appliedCount > 0) {
                try { OutstandingWidget().updateAll(applicationContext) } catch (_: Exception) { }
                notifyUser(
                    id = 1101,
                    title = if (summary.appliedCount == 1) "Online payment received"
                    else "${summary.appliedCount} online payments received",
                    text = summary.appliedMessages.joinToString("\n").ifBlank {
                        "HammerBill marked paid invoice(s) automatically."
                    },
                )
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun notifyUser(id: Int, title: String, text: String) {
        val ctx = applicationContext
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = ctx.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Online payment updates", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val intent = PendingIntent.getActivity(
            ctx,
            id,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, notification)
    }

    companion object {
        private const val CHANNEL = "payment_sync"
        private const val PERIODIC_WORK = "hammerbill-payment-sync-periodic"
        private const val IMMEDIATE_WORK = "hammerbill-payment-sync-now"

        suspend fun syncOnce(
            db: HammerBillDatabase,
            client: PaymentRelayClient,
            relayBaseUrl: String,
        ): SyncRunSummary {
            val events = client.fetchSyncEvents(relayBaseUrl)
            if (events.isEmpty()) return SyncRunSummary(0, 0, 0)
            val ackIds = mutableListOf<String>()
            val appliedMessages = mutableListOf<String>()
            var applied = 0
            var alerts = 0
            for (ev in events) {
                when (val outcome = PaymentReconciler.reconcile(db, ev)) {
                    is ReconcileOutcome.AppliedPayment -> {
                        applied++
                        ackIds += ev.eventId
                        appliedMessages += "${outcome.docNumber}: ${Money.format(outcome.amountCents, outcome.currency)} (${outcome.newStatus})"
                    }
                    is ReconcileOutcome.AlertRecorded -> {
                        alerts++
                        ackIds += ev.eventId
                    }
                    ReconcileOutcome.ExpiredLink, ReconcileOutcome.Duplicate -> {
                        ackIds += ev.eventId
                    }
                    is ReconcileOutcome.Rejected -> {
                        // Do not ack events for missing/invalid docs silently unless known invalid
                        // format; ack invalid payloads so poison pills don't wedge the queue.
                        if (outcome.reason.startsWith("Invalid") ||
                            outcome.reason.startsWith("Non-invoice") ||
                            outcome.reason.startsWith("Unknown")
                        ) {
                            ackIds += ev.eventId
                        }
                    }
                }
            }
            if (ackIds.isNotEmpty()) {
                client.ackSyncEvents(relayBaseUrl, ackIds)
            }
            return SyncRunSummary(applied, alerts, ackIds.size, appliedMessages)
        }

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<PaymentSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }

        fun triggerImmediate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<PaymentSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK,
                ExistingWorkPolicy.REPLACE,
                req,
            )
        }
    }
}
