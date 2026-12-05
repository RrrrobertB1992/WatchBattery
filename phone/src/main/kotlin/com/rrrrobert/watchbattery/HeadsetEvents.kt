package com.rrrrobert.watchbattery

import android.content.Context

/** Redraws the widget a few times after a headset event, since its state and battery value settle a moment later. */
object HeadsetEvents {
    fun burst(app: Context, label: String, done: () -> Unit = {}) {
        Prefs.setLastBluetoothEvent(app, label)
        if (!Prefs.showHeadset(app)) {
            done()
            return
        }
        Thread {
            try {
                BatteryWidgetProvider.updateAll(app)
                Thread.sleep(3_000)
                BatteryWidgetProvider.updateAll(app)
                Thread.sleep(6_000)
                BatteryWidgetProvider.updateAll(app)
            } catch (e: Exception) {
            } finally {
                done()
            }
        }.start()
    }
}
