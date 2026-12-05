package com.rrrrobert.watchbattery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/** The phone's own battery, read locally (no watch involved). */
object PhoneBattery {
    fun read(context: Context): WatchState? {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return WatchState(level * 100 / scale, status == BatteryManager.BATTERY_STATUS_CHARGING, System.currentTimeMillis())
    }
}
