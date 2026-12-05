package com.rrrrobert.watchbattery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Redraws the widget when the phone is plugged in or unplugged, so the bolt follows right away. */
class PhonePowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs.showPhone(context)) BatteryWidgetProvider.updateAll(context)
    }
}
