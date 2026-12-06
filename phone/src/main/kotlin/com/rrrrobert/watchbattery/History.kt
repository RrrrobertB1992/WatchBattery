package com.rrrrobert.watchbattery

import android.content.Context
import java.io.File

/**
 * A small log of battery readings per device ("watch", "phone", "headset"), kept for a week
 * in the app's private files. A reading is stored when the level or charging state changes,
 * or when 15 minutes have passed.
 */
object History {
    data class Sample(val t: Long, val percent: Int, val charging: Boolean)

    private const val KEEP_MS = 7L * 24 * 3600 * 1000
    private const val MIN_GAP_MS = 15L * 60 * 1000
    private const val MAX_BYTES = 80_000L
    private val last = HashMap<String, Sample?>()

    private fun file(c: Context, device: String) = File(c.filesDir, "history_$device.csv")

    private fun parse(line: String): Sample? {
        val p = line.split(',')
        if (p.size < 3) return null
        return try { Sample(p[0].toLong(), p[1].toInt(), p[2] == "1") } catch (e: Exception) { null }
    }

    @Synchronized
    fun record(c: Context, device: String, s: WatchState) {
        val f = file(c, device)
        val prev = if (last.containsKey(device)) last[device] else
            (if (f.exists()) f.readLines().lastOrNull()?.let(::parse) else null).also { last[device] = it }
        if (prev != null) {
            if (s.time <= prev.t) return
            if (s.percent == prev.percent && s.charging == prev.charging && s.time - prev.t < MIN_GAP_MS) return
        }
        val sample = Sample(s.time, s.percent, s.charging)
        f.appendText("${sample.t},${sample.percent},${if (sample.charging) 1 else 0}\n")
        last[device] = sample
        if (f.length() > MAX_BYTES) prune(f)
    }

    private fun prune(f: File) {
        val cutoff = System.currentTimeMillis() - KEEP_MS
        val keep = f.readLines().mapNotNull(::parse).filter { it.t >= cutoff }
        f.writeText(keep.joinToString("") { "${it.t},${it.percent},${if (it.charging) 1 else 0}\n" })
    }

    @Synchronized
    fun load(c: Context, device: String, since: Long = System.currentTimeMillis() - KEEP_MS): List<Sample> {
        val f = file(c, device)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull(::parse).filter { it.t >= since }.sortedBy { it.t }
    }

    /**
     * Average discharge in percent per hour between [from] and [to], counting only time when the
     * device was not charging. Null when there is not enough data (under half an hour).
     */
    fun drainRate(samples: List<Sample>, from: Long, to: Long): Double? {
        val s = samples.filter { it.t in from..to }
        var drop = 0
        var ms = 0L
        for (i in 1 until s.size) {
            val a = s[i - 1]
            val b = s[i]
            val gap = b.t - a.t
            if (a.charging || b.charging || gap > 6L * 3600 * 1000) continue
            drop += maxOf(0, a.percent - b.percent)
            ms += gap
        }
        if (ms < 30L * 60 * 1000) return null
        return drop / (ms / 3_600_000.0)
    }

    /** The most recent reading while charging, or just after the last jump up in level; null if none in the log. */
    fun lastCharge(samples: List<Sample>): Sample? {
        for (i in samples.indices.reversed()) {
            if (samples[i].charging) return samples[i]
            if (i > 0 && samples[i].percent - samples[i - 1].percent >= 2) return samples[i]
        }
        return null
    }

    fun lastChargeTime(samples: List<Sample>): Long? = lastCharge(samples)?.t

    /** How fast the current charge is going in percent per hour, from the readings since it began. Null if too little data. */
    fun chargeRate(samples: List<Sample>): Double? {
        if (samples.lastOrNull()?.charging != true) return null
        var i = samples.size - 1
        while (i > 0 && samples[i - 1].charging) i--
        val first = samples[i]
        val last = samples.last()
        val ms = last.t - first.t
        val gain = last.percent - first.percent
        if (ms < 10L * 60 * 1000 || gain < 2) return null
        return gain / (ms / 3_600_000.0)
    }

    /** The level at [t]: interpolated between neighbours, or null if there is no reading near it. */
    fun levelAt(samples: List<Sample>, t: Long): Pair<Int, Boolean>? {
        var before: Sample? = null
        var after: Sample? = null
        for (s in samples) {
            if (s.t <= t) before = s else { after = s; break }
        }
        if (before == null) return null
        if (after != null && after.t - before.t <= 2L * 3600 * 1000) {
            val f = (t - before.t).toDouble() / (after.t - before.t)
            val v = before.percent + (after.percent - before.percent) * f
            return Pair(Math.round(v).toInt(), if (f < 0.5) before.charging else after.charging)
        }
        if (t - before.t <= 20L * 60 * 1000) return Pair(before.percent, before.charging)
        return null
    }
}
