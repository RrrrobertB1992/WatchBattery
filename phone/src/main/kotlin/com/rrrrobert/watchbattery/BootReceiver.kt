package com.rrrrobert.watchbattery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restarts the live-update service after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        LiveUpdateService.sync(context)
        BatteryWidgetProvider.updateAll(context)
    }
}
