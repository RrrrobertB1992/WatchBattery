package com.rrrrobert.watchbattery

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Battery of a paired Bluetooth headset, as the phone itself knows it (the same value Settings shows
 * under the device name). Android has no public call for this, so it is read with reflection.
 */
object HeadphoneBattery {
    private const val PERMISSION = "android.permission.BLUETOOTH_CONNECT"

    fun hasPermission(c: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun pairedDevices(c: Context): List<BluetoothDevice> {
        if (!hasPermission(c)) return emptyList()
        val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty().sortedBy { (it.name ?: it.address).lowercase() }
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    /** 0..100, or null when the headset is not connected, does not report it, or cannot be read. */
    fun level(c: Context, address: String): Int? {
        if (!hasPermission(c)) return null
        return try {
            val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
            val device = adapter.getRemoteDevice(address)
            // The phone can keep the last battery value after a disconnect, so require a live connection.
            if (!isConnected(device)) return null
            val v = BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as Int
            if (v in 0..100) v else null
        } catch (e: Exception) {
            null
        }
    }

    /** Hidden call; if it is not available, assume connected and let the battery value decide. */
    private fun isConnected(device: BluetoothDevice): Boolean = try {
        BluetoothDevice::class.java.getMethod("isConnected").invoke(device) as Boolean
    } catch (e: Exception) {
        true
    }

    fun read(c: Context): WatchState? {
        val address = Prefs.headsetAddress(c) ?: return null
        val p = level(c, address) ?: return null
        return WatchState(p, false, System.currentTimeMillis())
    }
}
