package com.rrrrobert.watchbattery

import android.annotation.TargetApi
import android.companion.AssociationInfo
import android.companion.CompanionDeviceService

/** Woken by the system when the associated headset appears or disappears, even if the app is asleep. */
@TargetApi(33)
class HeadsetPresenceService : CompanionDeviceService() {
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        HeadsetEvents.burst(applicationContext, "Headset appeared")
    }

    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        HeadsetEvents.burst(applicationContext, "Headset disappeared")
    }
}
