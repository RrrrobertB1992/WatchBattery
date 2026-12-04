package com.rrrrobert.watchbattery

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

object BatteryPusher {
    /** Blocking. Call from a background thread / Worker. Returns the reading that was sent, or null. */
    fun push(context: Context): BatteryReader.Reading? {
        val reading = BatteryReader.read(context) ?: return null
        val request = PutDataMapRequest.create(Protocol.PATH_BATTERY)
        request.dataMap.putInt(Protocol.KEY_PERCENT, reading.percent)
        request.dataMap.putBoolean(Protocol.KEY_CHARGING, reading.charging)
        request.dataMap.putLong(Protocol.KEY_TIME, System.currentTimeMillis())
        val put = request.asPutDataRequest().setUrgent()
        return try {
            Tasks.await(Wearable.getDataClient(context).putDataItem(put), 15, TimeUnit.SECONDS)
            reading
        } catch (e: Exception) {
            null
        }
    }
}
