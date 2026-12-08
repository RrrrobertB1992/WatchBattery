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
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == Protocol.PATH_USAGE) {
                val map = DataMapItem.fromDataItem(event.dataItem).dataMap
                val names = map.getStringArray(Protocol.KEY_USAGE_NAMES)
                val mah = map.getFloatArray(Protocol.KEY_USAGE_MAH)
                if (names != null && mah != null && names.size == mah.size) {
                    Prefs.saveUsage(this, AppUsage(
                        names.toList(), mah.toList(),
                        map.getFloat(Protocol.KEY_USAGE_CAPACITY), map.getFloat(Protocol.KEY_USAGE_DRAIN),
                        map.getLong(Protocol.KEY_USAGE_TIME),
                    ))
                }
            }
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
