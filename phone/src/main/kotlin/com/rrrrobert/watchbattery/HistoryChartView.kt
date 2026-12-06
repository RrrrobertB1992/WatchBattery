package com.rrrrobert.watchbattery

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.google.android.material.color.MaterialColors
import java.util.Date

/** The last 24 hours of one device's battery as a line, with a draggable marker that snaps to 15 minutes. */
class HistoryChartView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private var samples: List<History.Sample> = emptyList()
    private var end = System.currentTimeMillis()
    private var span = 24L * 3600 * 1000
    private var step = 15L * 60 * 1000
    private var selected: Long? = null
    var onSelect: ((time: Long?, level: Pair<Int, Boolean>?) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private fun color(attr: Int, fallback: Int) = MaterialColors.getColor(this, attr, fallback)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val grid = Paint().apply { strokeWidth = 1f * d }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f * d }
    private val marker = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f * d }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    /** Shows the last [spanMs] and snaps the marker to multiples of [stepMs]. */
    fun setRange(spanMs: Long, stepMs: Long) {
        if (spanMs != span) selected = null
        span = spanMs
        step = stepMs
        invalidate()
    }

    fun setData(list: List<History.Sample>) {
        samples = list
        end = System.currentTimeMillis()
        if (selected != null && selected!! !in (end - span)..end) selected = null
        invalidate()
    }

    private val left get() = 34f * d
    private val right get() = width - 8f * d
    private val top get() = 8f * d
    private val bottom get() = height - 22f * d

    private fun x(t: Long) = left + (t - (end - span)).toFloat() / span * (right - left)
    private fun y(p: Int) = bottom - p / 100f * (bottom - top)

    override fun onDraw(c: Canvas) {
        val primary = color(androidx.appcompat.R.attr.colorPrimary, 0xFF6750A4.toInt())
        val charging = color(com.google.android.material.R.attr.colorTertiary, 0xFF00C853.toInt())
        val onSurface = color(com.google.android.material.R.attr.colorOnSurface, 0xFF000000.toInt())
        val outline = color(com.google.android.material.R.attr.colorOutlineVariant, 0x33888888)
        text.color = onSurface and 0x00FFFFFF or 0xB0000000.toInt()
        grid.color = outline

        for (p in listOf(0, 50, 100)) {
            c.drawLine(left, y(p), right, y(p), grid)
            text.textAlign = Paint.Align.RIGHT
            c.drawText("$p%", left - 6f * d, y(p) + 4f * d, text)
        }
        // Gridlines and labels: clock times for a day or less, day names for longer ranges.
        text.textAlign = Paint.Align.CENTER
        val hour = 3600_000L
        val zone = java.util.TimeZone.getDefault()
        val start = end - span
        if (span <= 24 * hour) {
            val tick = if (span <= 12 * hour) 3 * hour else 6 * hour
            val fmt = DateFormat.getTimeFormat(context)
            var t = start
            // First whole-hour tick (in local time) after the start.
            t = (((start + zone.getOffset(start)) / tick) + 1) * tick - zone.getOffset(start)
            while (t < end) {
                c.drawLine(x(t), top, x(t), bottom, grid)
                c.drawText(fmt.format(Date(t)), x(t), height - 6f * d, text)
                t += tick
            }
        } else {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = start
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
            val dayFmt = java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())
            while (cal.timeInMillis < end + 24 * hour) {
                val mid = cal.timeInMillis
                if (mid > start && mid < end) c.drawLine(x(mid), top, x(mid), bottom, grid)
                val noon = mid + 12 * hour
                if (noon > start && noon < end) c.drawText(dayFmt.format(Date(noon)), x(noon), height - 6f * d, text)
                cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
        }

        // Line and shaded area, one piece per stretch without a long gap; charging stretches use another color.
        val s = samples.filter { it.t >= end - span - 2 * hour }
        for (i in 1 until s.size) {
            val a = s[i - 1]; val b = s[i]
            if (b.t - a.t > 2 * hour) continue
            val isCharging = a.charging && b.charging
            val col = if (isCharging) charging else primary
            val path = Path().apply {
                moveTo(x(a.t), y(a.percent)); lineTo(x(b.t), y(b.percent))
            }
            val area = Path().apply {
                moveTo(x(a.t), bottom); lineTo(x(a.t), y(a.percent)); lineTo(x(b.t), y(b.percent)); lineTo(x(b.t), bottom); close()
            }
            fill.color = col and 0x00FFFFFF or 0x30000000
            c.save(); c.clipRect(left, top, right, bottom)
            c.drawPath(area, fill)
            line.color = col
            c.drawPath(path, line)
            c.restore()
        }
        if (s.size == 1) {
            dot.color = primary
            c.drawCircle(x(s[0].t), y(s[0].percent), 3f * d, dot)
        }

        selected?.let { sel ->
            marker.color = onSurface and 0x00FFFFFF or 0x99000000.toInt()
            c.drawLine(x(sel), top, x(sel), bottom, marker)
            History.levelAt(samples, sel)?.let { (p, _) ->
                dot.color = primary
                c.drawCircle(x(sel), y(p), 5f * d, dot)
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) {
            val f = ((e.x - left) / (right - left)).coerceIn(0f, 1f)
            val raw = (end - span) + (f * span).toLong()
            val off = java.util.TimeZone.getDefault().getOffset(raw)
            var t = Math.round((raw + off).toDouble() / step) * step - off
            if (t > end) t = end
            selected = t
            onSelect?.invoke(t, History.levelAt(samples, t))
            invalidate()
        }
        return true
    }
}
