package com.rrrrobert.watchbattery

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

/** Called by the system whenever the watch writes a new /battery DataItem. */
class WatchDataService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        var changed = false
        for (event in events) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == Protocol.PATH_BATTERY) {
                val map = DataMapItem.fromDataItem(event.dataItem).dataMap
                Prefs.saveState(
                    this,
                    map.getInt(Protocol.KEY_PERCENT),
                    map.getBoolean(Protocol.KEY_CHARGING),
                    map.getLong(Protocol.KEY_TIME),
                )
                changed = true
            }
        }
        if (changed) BatteryWidgetProvider.updateAll(this)
    }
}
