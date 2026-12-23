package com.singhsec.forgebill.wear

import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService

/** Receives watch timer state via the Wearable Data Layer (no server). */
class WearDataService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        // Wired to the repository in the feature commit.
    }
}
