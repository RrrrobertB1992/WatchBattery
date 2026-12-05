package com.rrrrobert.watchbattery

import android.annotation.SuppressLint
import android.app.Activity
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Build

/** Sets up the system's "tell me when this device shows up" feature for the chosen headset (Android 13+). */
object HeadsetPresence {
    val supported get() = Build.VERSION.SDK_INT >= 33

    private fun manager(c: Context) = c.getSystemService(CompanionDeviceManager::class.java)

    @SuppressLint("NewApi")
    fun isAssociated(c: Context, address: String): Boolean {
        if (!supported) return false
        return try {
            manager(c)?.myAssociations.orEmpty().any { it.deviceMacAddress?.toString().equals(address, ignoreCase = true) }
        } catch (e: Exception) {
            false
        }
    }

    /** Safe to call repeatedly. */
    @Suppress("DEPRECATION")
    fun startObserving(c: Context, address: String) {
        try {
            manager(c)?.startObservingDevicePresence(address)
        } catch (e: Exception) {
        }
    }

    /** Asks the system to link the app with the headset (one confirmation dialog), then starts observing it. */
    @SuppressLint("NewApi")
    fun associate(activity: Activity, address: String, requestCode: Int, done: (Boolean) -> Unit) {
        val cdm = manager(activity)
        if (cdm == null || !supported) {
            done(false)
            return
        }
        val filter = BluetoothDeviceFilter.Builder().setAddress(address).build()
        val request = AssociationRequest.Builder().addDeviceFilter(filter).setSingleDevice(true).build()
        cdm.associate(request, activity.mainExecutor, object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) {
                activity.startIntentSenderForResult(intentSender, requestCode, null, 0, 0, 0)
            }

            override fun onAssociationCreated(associationInfo: AssociationInfo) {
                startObserving(activity, address)
                done(true)
            }

            override fun onFailure(error: CharSequence?) {
                done(false)
            }
        })
    }
}
