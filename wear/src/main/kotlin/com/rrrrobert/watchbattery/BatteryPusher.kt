package com.rrrrobert.watchbattery

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

object BatteryPusher {
    private const val PREFS = "usage"
    private const val K_LAST_USAGE = "lastUsage"

    /**
     * Blocking. Call from a background thread / Worker. Returns the reading that was sent, or null.
     * The per-app usage list is sent along only if the last one is older than [usageMinGapMs],
     * so the (slightly heavy) dump runs about once an hour, not on every push.
     */
    fun push(context: Context, usageMinGapMs: Long = TimeUnit.MINUTES.toMillis(55)): BatteryReader.Reading? {
        val reading = BatteryReader.read(context) ?: return null
        val request = PutDataMapRequest.create(Protocol.PATH_BATTERY)
        request.dataMap.putInt(Protocol.KEY_PERCENT, reading.percent)
        request.dataMap.putBoolean(Protocol.KEY_CHARGING, reading.charging)
        request.dataMap.putLong(Protocol.KEY_TIME, System.currentTimeMillis())
        val put = request.asPutDataRequest().setUrgent()
        return try {
            Tasks.await(Wearable.getDataClient(context).putDataItem(put), 15, TimeUnit.SECONDS)
            pushUsage(context, usageMinGapMs)
            reading
        } catch (e: Exception) {
            null
        }
    }

    private fun pushUsage(context: Context, minGapMs: Long) {
        try {
            val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - sp.getLong(K_LAST_USAGE, 0L) < minGapMs) return
            val usage = UsageReader.read(context) ?: return
            val request = PutDataMapRequest.create(Protocol.PATH_USAGE)
            request.dataMap.putStringArray(Protocol.KEY_USAGE_NAMES, usage.names.toTypedArray())
            request.dataMap.putFloatArray(Protocol.KEY_USAGE_MAH, usage.mah.toFloatArray())
            request.dataMap.putFloat(Protocol.KEY_USAGE_CAPACITY, usage.capacity)
            request.dataMap.putFloat(Protocol.KEY_USAGE_DRAIN, usage.drain)
            request.dataMap.putLong(Protocol.KEY_USAGE_TIME, now)
            Tasks.await(Wearable.getDataClient(context).putDataItem(request.asPutDataRequest()), 15, TimeUnit.SECONDS)
            sp.edit().putLong(K_LAST_USAGE, now).apply()
        } catch (e: Exception) {
            // Usage is a bonus; never let it break the battery push.
        }
    }
}
