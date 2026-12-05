package com.rrrrobert.watchbattery

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Redraws the widget when the phone is plugged in or unplugged (so the bolt follows right away),
 * and when a Bluetooth device connects or disconnects (so the headphone gauge follows).
 */
class PhonePowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val bluetooth = intent.action == BluetoothDevice.ACTION_ACL_CONNECTED ||
            intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED
        if (bluetooth) {
            if (!Prefs.showHeadset(context)) return
            BatteryWidgetProvider.updateAll(context)
            // A headset needs a moment after connecting before it reports its battery.
            Scheduler.refreshSoon(context)
        } else if (Prefs.showPhone(context)) {
            BatteryWidgetProvider.updateAll(context)
        }
    }
}
