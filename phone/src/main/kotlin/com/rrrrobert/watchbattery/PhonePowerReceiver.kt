package com.rrrrobert.watchbattery

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Redraws the widget when the phone is plugged in or unplugged (so the bolt follows right away),
 * and when a Bluetooth device connects or disconnects (so the headphone gauge follows).
 * Some phones do not deliver the Bluetooth events to background apps; [HeadsetPresenceService] covers that.
 */
class PhonePowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val bluetooth = action == BluetoothDevice.ACTION_ACL_CONNECTED ||
            action == BluetoothDevice.ACTION_ACL_DISCONNECTED ||
            action == HEADSET_STATE || action == A2DP_STATE
        if (!bluetooth) {
            if (Prefs.showPhone(context)) BatteryWidgetProvider.updateAll(context)
            return
        }
        val pending = goAsync()
        HeadsetEvents.burst(context.applicationContext, action.substringAfterLast('.')) { pending.finish() }
    }

    private companion object {
        const val HEADSET_STATE = "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED"
        const val A2DP_STATE = "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED"
    }
}
