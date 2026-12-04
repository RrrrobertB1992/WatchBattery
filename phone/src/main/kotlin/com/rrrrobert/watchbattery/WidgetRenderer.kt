package com.rrrrobert.watchbattery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.max

/**
 * Draws the widget: a semicircle gauge with the percentage inside it and a small
 * watch glyph (plus a lightning bolt while charging) underneath.
 * All geometry is relative to [s], the shorter side, so any widget size looks the same.
 */
object WidgetRenderer {
    private val GREEN = Color.parseColor("#4CAF50")
    private val AMBER = Color.parseColor("#FFB300")
    private val RED = Color.parseColor("#F44336")
    private val BOLT = Color.parseColor("#69F0AE")

    fun render(context: Context, state: WatchState?, w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val s = minOf(w, h).toFloat()
        val cx = w / 2f
        val oy = (h - s) / 2f

        // Background
        val bgAlpha = Prefs.bgAlpha(context)
        if (bgAlpha > 0) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.argb(bgAlpha * 255 / 100, 20, 20, 24)
            c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), s * 0.28f, s * 0.28f, p)
        }

        val staleAfterMs = max(Prefs.intervalMinutes(context) * 3, 60) * 60_000L
        val stale = state == null || System.currentTimeMillis() - state.time > staleAfterMs
        val dim = if (stale) 0.5f else 1f
        fun a(color: Int) = Color.argb((Color.alpha(color) * dim).toInt(), Color.red(color), Color.green(color), Color.blue(color))

        // Gauge
        val stroke = s * 0.10f
        val radius = s * 0.36f
        val cy = oy + s * 0.60f
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        arc.color = a(Color.argb(70, 255, 255, 255))
        c.drawArc(oval, 180f, 180f, false, arc)
        if (state != null) {
            val sweep = 180f * state.percent / 100f
            if (sweep > 0.5f) {
                arc.color = a(levelColor(state.percent))
                c.drawArc(oval, 180f, sweep.coerceAtLeast(1f), false, arc)
            }
        }

        // Percentage, sitting just above the gauge baseline
        val label = state?.let { "${it.percent}%" } ?: "--"
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = if (label.length >= 4) s * 0.19f else s * 0.23f
            color = a(Color.WHITE)
            setShadowLayer(s * 0.02f, 0f, s * 0.01f, Color.argb(120, 0, 0, 0))
        }
        c.drawText(label, cx, cy - s * 0.06f, text)

        // Icons below the baseline
        val iconY = oy + s * 0.77f
        val charging = state?.charging == true
        val watchX = if (charging) cx - s * 0.075f else cx
        drawWatch(c, watchX, iconY, s, a(Color.argb(230, 255, 255, 255)))
        if (charging) drawBolt(c, cx + s * 0.075f, iconY, s, a(BOLT))

        return bitmap
    }

    private fun levelColor(percent: Int) = when {
        percent <= 15 -> RED
        percent <= 40 -> AMBER
        else -> GREEN
    }

    private fun drawWatch(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = s * 0.02f
            strokeJoin = Paint.Join.ROUND
        }
        val bodyW = s * 0.10f
        val bodyH = s * 0.12f
        val body = RectF(x - bodyW / 2, y - bodyH / 2, x + bodyW / 2, y + bodyH / 2)
        c.drawRoundRect(body, s * 0.03f, s * 0.03f, p)
        val strapW = s * 0.06f
        val strapH = s * 0.035f
        p.style = Paint.Style.FILL
        c.drawRect(x - strapW / 2, body.top - strapH, x + strapW / 2, body.top - s * 0.005f, p)
        c.drawRect(x - strapW / 2, body.bottom + s * 0.005f, x + strapW / 2, body.bottom + strapH, p)
    }

    private fun drawBolt(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        val bw = s * 0.11f
        val bh = s * 0.19f
        val pts = arrayOf(
            0.62f to 0.00f, 0.12f to 0.55f, 0.45f to 0.55f,
            0.38f to 1.00f, 0.88f to 0.42f, 0.55f to 0.42f,
        )
        val path = Path()
        pts.forEachIndexed { i, (nx, ny) ->
            val px = x + (nx - 0.5f) * bw
            val py = y + (ny - 0.5f) * bh
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        c.drawPath(path, p)
    }
}
