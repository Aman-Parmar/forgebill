package com.singhsec.forgebill.wear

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
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService

class TileService : Material3TileService() {
    override suspend fun MaterialScope.tileResponse(
        requestParams: RequestBuilders.TileRequest
    ): TileBuilders.Tile {
        return TileBuilders.Tile.Builder()
            .setTileTimeline(
                androidx.wear.protolayout.TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        androidx.wear.protolayout.TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(primaryLayout(mainSlot = {
                                text("HammerBill".layoutString)
                            }))
                            .build()
                    ).build()
            )
            .setFreshnessIntervalMillis(15 * 60 * 1000)
            .build()
    }
}

private val String.layoutString: LayoutString get() = LayoutString(this)

class OutstandingComplicationService : SuspendingComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? = when (type) {
        ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
            PlainComplicationText.Builder("$0").build(),
            PlainComplicationText.Builder("Outstanding").build()
        ).build()
        ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
            PlainComplicationText.Builder("Outstanding $0").build(),
            PlainComplicationText.Builder("Outstanding").build()
        ).build()
        else -> null
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        getPreviewData(request.complicationType)
}

class WearDataService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) { }
}
