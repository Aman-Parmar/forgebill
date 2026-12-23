package com.singhsec.forgebill.wear

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.LayoutString
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

class TileService : Material3TileService() {
    override suspend fun MaterialScope.tileResponse(
        requestParams: RequestBuilders.TileRequest
    ): TileBuilders.Tile {
        val snapshot = WearState.load(this@TileService)
        val timerLine = when {
            snapshot.timerRunning -> "Timer running · ${snapshot.timerLabel}"
            snapshot.timerElapsedSec > 0 -> "Timer paused · ${snapshot.timerLabel}"
            else -> "Tap to start a job timer"
        }
        return TileBuilders.Tile.Builder()
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(primaryLayout(
                                        titleSlot = { text("HammerBill".layoutString) },
                                        mainSlot = {
                                            text("Outstanding ${snapshot.outstandingText}".layoutString)
                                        },
                                        bottomSlot = { text(timerLine.layoutString) },
                                    ))
                                    .build()
                            )
                            .build()
                    ).build()
            )
            .setFreshnessIntervalMillis(15 * 60 * 1000)
            .build()
    }
}

private val String.layoutString: LayoutString get() = LayoutString(this)

class OutstandingComplicationService : SuspendingComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        buildData(type, "$0")

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val snapshot = WearState.load(this)
        return buildData(request.complicationType, snapshot.outstandingText)
    }

    private fun buildData(type: ComplicationType, outstanding: String): ComplicationData? =
        when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                PlainComplicationText.Builder(outstanding).build(),
                PlainComplicationText.Builder("Outstanding").build()
            ).setTapAction(
                android.app.PendingIntent.getActivity(
                    this, 0,
                    android.content.Intent(this, MainActivity::class.java),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                        android.app.PendingIntent.FLAG_IMMUTABLE)
            ).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                PlainComplicationText.Builder("Outstanding $outstanding").build(),
                PlainComplicationText.Builder("HammerBill outstanding").build()
            ).build()
            else -> null
        }
}

/** Phone -> watch state updates over the Data Layer. */
class WearDataService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            if (event.dataItem.uri.path != "/hammerbill/state") continue
            val map = DataMapItem.fromDataItem(event.dataItem).dataMap
            val clients = (map.getStringArrayList("clients") ?: arrayListOf())
                .mapNotNull { entry ->
                    entry.substringBefore("|").toLongOrNull()
                        ?.let { it to entry.substringAfter("|") }
                }
            WearState.save(this, WearState.Snapshot(
                outstandingText = map.getString("outstandingText") ?: "$0",
                clients = clients,
                todayJobs = map.getStringArrayList("todayJobs") ?: emptyList(),
                isPro = map.getBoolean("isPro"),
                timerRunning = map.getBoolean("timerRunning"),
                timerElapsedSec = map.getLong("timerElapsedSec"),
                timerLabel = map.getString("timerLabel") ?: "",
                timerUpdatedMs = System.currentTimeMillis(),
            ))
        }
    }
}
