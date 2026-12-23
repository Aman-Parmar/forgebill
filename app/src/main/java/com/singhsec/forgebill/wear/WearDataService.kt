package com.singhsec.forgebill.wear

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.singhsec.forgebill.data.HammerBillDatabase
import com.singhsec.forgebill.data.SettingsStore
import com.singhsec.forgebill.data.TimeEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Watch -> phone timer commands over the Data Layer. Commands:
 * start (clientId, clientName, job), pause, resume, stop.
 */
class WearDataService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            if (event.dataItem.uri.path != WearSync.PATH_TIMER) continue
            val map = DataMapItem.fromDataItem(event.dataItem).dataMap
            val command = map.getString("command") ?: continue
            CoroutineScope(Dispatchers.IO).launch { handle(command, map) }
        }
    }

    private suspend fun handle(command: String, map: com.google.android.gms.wearable.DataMap) {
        val dao = HammerBillDatabase.get(this).dao()
        val now = System.currentTimeMillis()
        when (command) {
            "start" -> {
                // Watch timer is Pro; pause/resume/stop always allowed so an
                // open timer is never stranded if Pro lapses mid-job.
                val isPro = getSharedPreferences("hammerbill_billing", MODE_PRIVATE)
                    .getBoolean("is_pro", false)
                if (isPro && dao.openTimeEntry() == null) {
                    val settings = SettingsStore(this).settings.first()
                    dao.insertTime(TimeEntry(
                        clientId = map.getLong("clientId"),
                        clientName = map.getString("clientName") ?: "",
                        jobLabel = map.getString("job") ?: "",
                        startMs = now, runningSinceMs = now,
                        rateCents = settings.hourlyRateCents))
                }
            }
            "pause" -> dao.openTimeEntry()?.let {
                dao.updateTime(it.copy(
                    accumulatedSeconds = it.elapsedSeconds(now), runningSinceMs = 0))
            }
            "resume" -> dao.openTimeEntry()?.let {
                dao.updateTime(it.copy(runningSinceMs = now))
            }
            "stop" -> dao.openTimeEntry()?.let {
                dao.updateTime(it.copy(endMs = now,
                    accumulatedSeconds = it.elapsedSeconds(now), runningSinceMs = 0))
            }
        }
    }
}
