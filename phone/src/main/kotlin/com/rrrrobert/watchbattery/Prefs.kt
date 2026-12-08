package com.rrrrobert.watchbattery

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

data class WatchState(val percent: Int, val charging: Boolean, val time: Long)

/** The watch's per-app battery estimate (mAh) since its last charge. */
class AppUsage(val names: List<String>, val mah: List<Float>, val capacity: Float, val drain: Float, val time: Long)

object Prefs {
    fun usage(c: Context): AppUsage? {
        val raw = sp(c).getString("usageJson", null) ?: return null
        return try {
            val o = org.json.JSONObject(raw)
            val n = o.getJSONArray("n"); val m = o.getJSONArray("m")
            AppUsage(
                (0 until n.length()).map { n.getString(it) },
                (0 until m.length()).map { m.getDouble(it).toFloat() },
                o.getDouble("cap").toFloat(), o.getDouble("drain").toFloat(), o.getLong("t"),
            )
        } catch (e: Exception) { null }
    }

    fun saveUsage(c: Context, u: AppUsage) {
        val o = org.json.JSONObject()
            .put("n", org.json.JSONArray(u.names)).put("m", org.json.JSONArray(u.mah.map { it.toDouble() }))
            .put("cap", u.capacity.toDouble()).put("drain", u.drain.toDouble()).put("t", u.time)
        sp(c).edit().putString("usageJson", o.toString()).apply()
    }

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
        History.record(c, "watch", WatchState(percent, charging, time))
    }

    fun intervalMinutes(c: Context): Int = sp(c).getInt(K_INTERVAL, 15).coerceAtLeast(15)
    fun setIntervalMinutes(c: Context, m: Int) = sp(c).edit().putInt(K_INTERVAL, m).apply()

    /** Widget background opacity, 0..100. */
    fun bgAlpha(c: Context): Int = sp(c).getInt(K_BG, 75)
    fun setBgAlpha(c: Context, a: Int) = sp(c).edit().putInt(K_BG, a).apply()

    // Level thresholds: at or below [midThreshold] the "medium" colour is used, at or below [lowThreshold] the "low" one.
    fun midThreshold(c: Context): Int = sp(c).getInt("mid", 40)
    fun lowThreshold(c: Context): Int = sp(c).getInt("low", 15)
    fun setMidThreshold(c: Context, v: Int) = sp(c).edit().putInt("mid", v).apply()
    fun setLowThreshold(c: Context, v: Int) = sp(c).edit().putInt("low", v).apply()

    fun colorHigh(c: Context): Int = sp(c).getInt("colHigh", Color.parseColor("#00C853"))
    fun colorMid(c: Context): Int = sp(c).getInt("colMid", Color.parseColor("#FFB300"))
    fun colorLow(c: Context): Int = sp(c).getInt("colLow", Color.parseColor("#F44336"))
    fun setColorHigh(c: Context, v: Int) = sp(c).edit().putInt("colHigh", v).apply()
    fun setColorMid(c: Context, v: Int) = sp(c).edit().putInt("colMid", v).apply()
    fun setColorLow(c: Context, v: Int) = sp(c).edit().putInt("colLow", v).apply()
    fun resetColors(c: Context) = sp(c).edit().remove("colHigh").remove("colMid").remove("colLow").apply()

    /** When true the watch icon is drawn in the ring's current color instead of white. */
    fun iconMatchesRing(c: Context): Boolean = sp(c).getBoolean("iconMatch", false)
    fun setIconMatchesRing(c: Context, v: Boolean) = sp(c).edit().putBoolean("iconMatch", v).apply()

    // Which batteries the widget shows, and in what style.
    fun showWatch(c: Context): Boolean = sp(c).getBoolean("showWatch", true)
    fun showPhone(c: Context): Boolean = sp(c).getBoolean("showPhone", false)
    fun setShowWatch(c: Context, v: Boolean) = sp(c).edit().putBoolean("showWatch", v).apply()
    fun setShowPhone(c: Context, v: Boolean) = sp(c).edit().putBoolean("showPhone", v).apply()

    /** Optional always-running service that makes charging and Bluetooth changes instant. */
    fun liveUpdates(c: Context): Boolean = sp(c).getBoolean("liveUpdates", false)
    fun setLiveUpdates(c: Context, v: Boolean) = sp(c).edit().putBoolean("liveUpdates", v).apply()

    fun showHeadset(c: Context): Boolean = sp(c).getBoolean("showHeadset", false)
    fun setShowHeadset(c: Context, v: Boolean) = sp(c).edit().putBoolean("showHeadset", v).apply()
    fun headsetAddress(c: Context): String? = sp(c).getString("headsetAddress", null)
    fun headsetName(c: Context): String? = sp(c).getString("headsetName", null)
    fun setHeadset(c: Context, address: String, name: String) =
        sp(c).edit().putString("headsetAddress", address).putString("headsetName", name).apply()

    /** For troubleshooting: the last Bluetooth connection event the app was woken for. */
    fun setLastBluetoothEvent(c: Context, name: String) =
        sp(c).edit().putString("lastBtEvent", name).putLong("lastBtEventTime", System.currentTimeMillis()).apply()
    fun lastBluetoothEvent(c: Context): String? {
        val name = sp(c).getString("lastBtEvent", null) ?: return null
        val t = sp(c).getLong("lastBtEventTime", 0L)
        return "$name at " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(t))
    }

    /** Icon for the Bluetooth gauge: "headphones", "speaker", "earbuds", "controller" or "generic". */
    fun btIcon(c: Context): String {
        val v = sp(c).getString("btIcon", "headphones") ?: "headphones"
        return if (v == "car") "headphones" else v   // the car icon was removed
    }
    fun setBtIcon(c: Context, v: String) = sp(c).edit().putString("btIcon", v).apply()

    /** "ring" or "fill". */
    fun style(c: Context): String = sp(c).getString("style", "ring") ?: "ring"
    fun setStyle(c: Context, v: String) = sp(c).edit().putString("style", v).apply()

    /** Size of the widget preview at the top of the app: "full", "small" or "hidden". */
    fun previewSize(c: Context): String = sp(c).getString("previewSize", "full") ?: "full"
    fun setPreviewSize(c: Context, v: String) = sp(c).edit().putString("previewSize", v).apply()
}
