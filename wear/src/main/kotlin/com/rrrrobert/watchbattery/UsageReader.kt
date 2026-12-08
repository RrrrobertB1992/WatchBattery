package com.rrrrobert.watchbattery

import android.content.Context
import android.content.pm.PackageManager

/**
 * Reads the watch's own per-app battery estimate from `dumpsys batterystats --usage`.
 * Needs DUMP and PACKAGE_USAGE_STATS, which Android only grants through adb:
 *   adb shell pm grant com.rrrrobert.watchbattery android.permission.DUMP
 *   adb shell pm grant com.rrrrobert.watchbattery android.permission.PACKAGE_USAGE_STATS
 * Without them this returns null and nothing else in the app is affected.
 */
object UsageReader {
    class Usage(val names: List<String>, val mah: List<Float>, val capacity: Float, val drain: Float)

    private const val MAX_APPS = 12

    fun read(context: Context): Usage? {
        fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        if (!has("android.permission.DUMP") || !has("android.permission.PACKAGE_USAGE_STATS")) return null
        return try {
            val proc = ProcessBuilder("dumpsys", "batterystats", "--usage").redirectErrorStream(true).start()
            val text = proc.inputStream.bufferedReader().use { it.readText() }
            proc.waitFor()
            parse(context, text)
        } catch (e: Exception) {
            null
        }
    }

    private val capacityRe = Regex("""Capacity:\s*([0-9.]+).*?actual drain:\s*([0-9.]+)""")
    private val uidRe = Regex("""^ {4}UID (\S+?):\s*([0-9.]+)""")

    private fun parse(context: Context, text: String): Usage? {
        var capacity = 0f
        var drain = 0f
        val rows = ArrayList<Pair<Int, Float>>()
        for (line in text.lineSequence()) {
            if (capacity == 0f) {
                capacityRe.find(line)?.let {
                    capacity = it.groupValues[1].toFloatOrNull() ?: 0f
                    drain = it.groupValues[2].toFloatOrNull() ?: 0f
                }
            }
            val m = uidRe.find(line) ?: continue
            val uid = parseUid(m.groupValues[1]) ?: continue
            val mah = m.groupValues[2].toFloatOrNull() ?: continue
            if (mah > 0f) rows.add(uid to mah)
        }
        if (capacity <= 0f || rows.isEmpty()) return null
        val top = rows.sortedByDescending { it.second }.take(MAX_APPS)
        return Usage(top.map { label(context, it.first) }, top.map { it.second }, capacity, drain)
    }

    /** "u0a174" -> 10174, "1000" -> 1000. Secondary users ("u10a174") are ignored. */
    private fun parseUid(s: String): Int? {
        s.toIntOrNull()?.let { return it }
        val m = Regex("""u0a(\d+)""").matchEntire(s) ?: return null
        return 10000 + (m.groupValues[1].toIntOrNull() ?: return null)
    }

    private fun label(context: Context, uid: Int): String {
        when (uid) {
            0 -> return "Android kernel"
            1000 -> return "Android system"
            2000 -> return "Shell (adb)"
        }
        val pm = context.packageManager
        val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: return "System service ($uid)"
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }
}
