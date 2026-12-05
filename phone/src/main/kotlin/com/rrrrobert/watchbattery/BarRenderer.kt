package com.rrrrobert.watchbattery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max

/**
 * Draws the bar widget: watch icon on the left (bolt inside while charging), a rounded bar that fills
 * with the battery level, and the percentage on the right. Uses the same colors, thresholds, contrast
 * and flat/gradient settings as the ring. Geometry is relative to the height [h]; the bitmap is 2:1.
 */
object BarRenderer {
    fun render(context: Context, state: WatchState?, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()

        val staleAfterMs = max(Prefs.intervalMinutes(context) * 3, 60) * 60_000L
        val stale = state == null || System.currentTimeMillis() - state.time > staleAfterMs
        val dim = if (stale) 0.5f else 1f
        val darkText = Prefs.bgAlpha(context) < 40 && !WidgetRenderer.isNightMode(context)
        val fg = if (darkText) WidgetRenderer.DARK_FG else Color.WHITE
        fun a(color: Int) = Color.argb((Color.alpha(color) * dim).toInt(), Color.red(color), Color.green(color), Color.blue(color))

        val cy = h / 2f
        val flat = Prefs.iconMatchesRing(context)

        // Watch icon, left
        val iconX = w * 0.12f
        val iconS = h * 1.0f
        val iconColor = if (state != null && flat) WidgetRenderer.levelColor(context, state.percent) else fg
        WidgetRenderer.drawWatch(c, iconX, cy, iconS, a(iconColor))
        if (state?.charging == true) {
            WidgetRenderer.drawBolt(
                c, iconX, cy, iconS * 0.10f, iconS * 0.19f,
                a(if (darkText) WidgetRenderer.BOLT_DARK else WidgetRenderer.BOLT),
            )
        }

        // Bar
        val barL = w * 0.25f
        val barR = w * 0.68f
        val barH = h * 0.34f
        val rect = RectF(barL, cy - barH / 2, barR, cy + barH / 2)
        val radius = barH / 2
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = a(if (darkText) Color.argb(60, 0, 0, 0) else Color.argb(70, 255, 255, 255))
        }
        c.drawRoundRect(rect, radius, radius, track)

        if (state != null && state.percent > 0) {
            val base = WidgetRenderer.levelColor(context, state.percent)
            val light = WidgetRenderer.blend(base, Color.WHITE, 0.35f)
            // Keep the filled end round even at very low levels.
            val fillR = max(barL + (barR - barL) * state.percent / 100f, barL + barH)
            val fill = RectF(barL, rect.top, fillR, rect.bottom)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (flat) p.color = a(base)
            else p.shader = LinearGradient(barL, 0f, fillR, 0f, a(light), a(base), Shader.TileMode.CLAMP)
            c.drawRoundRect(fill, radius, radius, p)
        }

        // Percentage, right
        val label = state?.let { "${it.percent}%" } ?: "--"
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = if (label.length >= 4) h * 0.20f else h * 0.24f
            color = a(fg)
            setShadowLayer(h * 0.02f, 0f, h * 0.01f, if (darkText) Color.argb(90, 255, 255, 255) else Color.argb(120, 0, 0, 0))
        }
        val baseline = cy - (text.ascent() + text.descent()) / 2f
        c.drawText(label, w * 0.84f, baseline, text)
        return bitmap
    }
}
