package com.rrrrobert.watchbattery

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/** Phone -> watch "please send your battery now". Runs on a background thread. */
class BatteryRequestService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == Protocol.PATH_REQUEST) {
            BatteryPusher.push(applicationContext, usageMinGapMs = 10 * 60 * 1000L)
            WearScheduler.ensurePeriodic(applicationContext)
        }
    }
}
