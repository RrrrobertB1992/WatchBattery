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
            intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED ||
            intent.action == HEADSET_STATE || intent.action == A2DP_STATE
        if (bluetooth) {
            if (!Prefs.showHeadset(context)) return
            BatteryWidgetProvider.updateAll(context)
            // A headset needs a moment after connecting before it reports its battery.
            Scheduler.refreshSoon(context)
        } else if (Prefs.showPhone(context)) {
            BatteryWidgetProvider.updateAll(context)
        }
    }

    private companion object {
        const val HEADSET_STATE = "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED"
        const val A2DP_STATE = "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED"
    }
}
