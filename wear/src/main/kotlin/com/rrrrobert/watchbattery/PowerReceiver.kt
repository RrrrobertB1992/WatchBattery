package com.rrrrobert.watchbattery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WearScheduler.ensurePeriodic(context)
        WearScheduler.pushNow(context)
    }
}
