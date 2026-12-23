package com.singhsec.forgebill.wear

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.outstandingCents
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.Client
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.TimeEntry

/** Phone -> watch state over the Wearable Data Layer. No server involved. */
object WearSync {
    const val PATH_STATE = "/hammerbill/state"
    const val PATH_TIMER = "/hammerbill/timer"

    fun pushState(
        context: Context, docs: List<Document>, lines: List<LineItem>,
        payments: List<Payment>, clients: List<Client>, openEntry: TimeEntry?,
        currency: String, isPro: Boolean,
    ) {
        try {
            val today = todayEpochDay()
            val outstanding = outstandingCents(docs, lines, payments, today, currency)
            val request = PutDataMapRequest.create(PATH_STATE).apply {
                dataMap.putLong("outstandingCents", outstanding)
                dataMap.putString("outstandingText", Money.format(outstanding, currency))
                dataMap.putStringArrayList("clients",
                    ArrayList(clients.take(20).map { "${it.id}|${it.name}" }))
                val jobs = docs.filter { it.dueEpochDay == today || it.issueEpochDay == today }
                    .take(5).map { "${it.number} · ${it.clientName}" }
                dataMap.putStringArrayList("todayJobs", ArrayList(jobs))
                dataMap.putBoolean("isPro", isPro)
                dataMap.putLong("timerEntryId", openEntry?.id ?: 0)
                dataMap.putBoolean("timerRunning", openEntry?.isRunning == true)
                dataMap.putLong("timerElapsedSec", openEntry?.elapsedSeconds(System.currentTimeMillis()) ?: 0)
                dataMap.putString("timerLabel",
                    listOf(openEntry?.clientName ?: "", openEntry?.jobLabel ?: "")
                        .filter { it.isNotBlank() }.joinToString(" · "))
                dataMap.putLong("updatedMs", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(request)
        } catch (e: Exception) { /* watch sync is best-effort */ }
    }
}
