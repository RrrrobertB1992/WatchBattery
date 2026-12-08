package com.rrrrobert.watchbattery

import android.content.Context
import android.content.pm.PackageManager

/**
 * Experiment: can this app read per-app battery use on this watch? Tries two routes and reports what
 * each one returned. Both need the BATTERY_STATS (and, for the second, DUMP) permission, which
 * Android only grants through adb:
 *   adb shell pm grant com.rrrrobert.watchbattery android.permission.BATTERY_STATS
 *   adb shell pm grant com.rrrrobert.watchbattery android.permission.DUMP
 *   adb shell pm grant com.rrrrobert.watchbattery android.permission.PACKAGE_USAGE_STATS
 * (dumpsys batterystats needs DUMP and PACKAGE_USAGE_STATS together.)
 */
object UsageProbe {
    fun run(context: Context): String {
        val out = StringBuilder()
        fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        out.appendLine("BATTERY_STATS: " + if (has("android.permission.BATTERY_STATS")) "granted" else "NOT granted")
        out.appendLine("DUMP: " + if (has("android.permission.DUMP")) "granted" else "NOT granted")
        out.appendLine("PACKAGE_USAGE_STATS: " + if (has("android.permission.PACKAGE_USAGE_STATS")) "granted" else "NOT granted")
        out.appendLine()
        out.appendLine("Route 2: dumpsys batterystats")
        out.appendLine(try { route2() } catch (e: Throwable) { "failed: ${e.javaClass.simpleName}: ${e.message}" })
        out.appendLine()
        out.appendLine("Route 1: BatteryStatsManager")
        out.appendLine(try { route1(context) } catch (e: Throwable) { "failed: ${e.javaClass.simpleName}: ${e.message}" })
        out.appendLine("Methods: " + try {
            Class.forName("android.os.BatteryStatsManager").methods.map { it.name }.filter { it.contains("Usage") || it.contains("Stats") }.distinct().joinToString()
        } catch (e: Throwable) { "none (${e.javaClass.simpleName})" })
        return out.toString()
    }

    private fun route1(context: Context): String {
        val svc = context.getSystemService("batterystats") ?: return "service not available"
        val stats = svc.javaClass.getMethod("getBatteryUsageStats").invoke(svc) ?: return "returned null"
        val consumers = stats.javaClass.getMethod("getUidBatteryConsumers").invoke(stats) as? List<*>
            ?: return "no per-app list"
        val pm = context.packageManager
        val rows = consumers.mapNotNull { c ->
            c ?: return@mapNotNull null
            val uid = c.javaClass.getMethod("getUid").invoke(c) as Int
            val mah = c.javaClass.getMethod("getConsumedPower").invoke(c) as Double
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull()
            val label = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg!!, 0)).toString() } catch (e: Exception) { pkg ?: "uid $uid" }
            label to mah
        }.filter { it.second > 0 }.sortedByDescending { it.second }
        if (rows.isEmpty()) return "list is empty (${consumers.size} apps, all 0)"
        val total = rows.sumOf { it.second }
        return rows.take(10).joinToString("\n") { (n, p) -> String.format("%s  %.1f%%  (%.1f mAh)", n, p / total * 100, p) }
    }

    private fun route2(): String {
        val proc = ProcessBuilder("dumpsys", "batterystats").redirectErrorStream(true).start()
        val text = proc.inputStream.bufferedReader().use { r ->
            val sb = StringBuilder()
            val buf = CharArray(8192)
            while (sb.length < 600_000) {
                val n = r.read(buf)
                if (n < 0) break
                sb.append(buf, 0, n)
            }
            sb.toString()
        }
        proc.destroy()
        if (text.isBlank()) return "no output"
        val i = text.indexOf("Estimated power use")
        if (i < 0) return "no power section. Start of output:\n" + text.take(500).replace('\n', ' ')
        return text.substring(i).lineSequence().take(22).joinToString("\n")
    }
}
