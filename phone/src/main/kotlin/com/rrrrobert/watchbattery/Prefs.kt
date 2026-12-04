package com.rrrrobert.watchbattery

import android.content.Context
import android.content.SharedPreferences

data class WatchState(val percent: Int, val charging: Boolean, val time: Long)

object Prefs {
    private const val NAME = "watchbattery"
    private const val K_PERCENT = "percent"
    private const val K_CHARGING = "charging"
    private const val K_TIME = "time"
    private const val K_INTERVAL = "interval"
    private const val K_BG = "bgAlpha"

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun state(c: Context): WatchState? {
        val s = sp(c)
        val p = s.getInt(K_PERCENT, -1)
        if (p < 0) return null
        return WatchState(p, s.getBoolean(K_CHARGING, false), s.getLong(K_TIME, 0L))
    }

    /** Ignores readings older than the one already stored. */
    @Synchronized
    fun saveState(c: Context, percent: Int, charging: Boolean, time: Long) {
        val old = state(c)
        if (old != null && time < old.time) return
        sp(c).edit().putInt(K_PERCENT, percent).putBoolean(K_CHARGING, charging).putLong(K_TIME, time).apply()
    }

    fun intervalMinutes(c: Context): Int = sp(c).getInt(K_INTERVAL, 15).coerceAtLeast(15)
    fun setIntervalMinutes(c: Context, m: Int) = sp(c).edit().putInt(K_INTERVAL, m).apply()

    /** Widget background opacity, 0..100. */
    fun bgAlpha(c: Context): Int = sp(c).getInt(K_BG, 55)
    fun setBgAlpha(c: Context, a: Int) = sp(c).edit().putInt(K_BG, a).apply()
}
