package com.rrrrobert.watchbattery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max

/**
 * Draws the fill widget: a solid watch silhouette that fills from the bottom with the level color
 * (the unfilled top stays white), a bolt in the middle while charging, and the percentage underneath.
 * Geometry is relative to the shorter side [s], like the ring widget.
 */
object FillRenderer {
    fun render(context: Context, state: WatchState?, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val s = minOf(width, height).toFloat()
        val cx = width / 2f
        val oy = (height - s) / 2f

        val staleAfterMs = max(Prefs.intervalMinutes(context) * 3, 60) * 60_000L
        val stale = state == null || System.currentTimeMillis() - state.time > staleAfterMs
        val dim = if (stale) 0.5f else 1f
        val darkText = Prefs.bgAlpha(context) < 40 && !WidgetRenderer.isNightMode(context)
        val fg = if (darkText) WidgetRenderer.DARK_FG else Color.WHITE
        fun a(color: Int) = Color.argb((Color.alpha(color) * dim).toInt(), Color.red(color), Color.green(color), Color.blue(color))

        // Watch silhouette: round body with a strap above and below (overlapping shapes form one outline).
        val cy = oy + s * 0.37f
        val bodyR = s * 0.20f
        val strapW = s * 0.22f
        val strapH = s * 0.13f
        val top = cy - bodyR - strapH
        val bottom = cy + bodyR + strapH
        val r = s * 0.03f
        val shape = Path().apply {
            addCircle(cx, cy, bodyR, Path.Direction.CW)
            addRoundRect(RectF(cx - strapW / 2, top, cx + strapW / 2, cy - bodyR + s * 0.04f), r, r, Path.Direction.CW)
            addRoundRect(RectF(cx - strapW / 2, cy + bodyR - s * 0.04f, cx + strapW / 2, bottom), r, r, Path.Direction.CW)
        }

        val percent = state?.percent ?: 0
        val fillTop = bottom - (bottom - top) * percent / 100f
        c.save()
        c.clipPath(shape)
        c.drawRect(cx - s, top, cx + s, bottom, Paint().apply { color = a(fg) })
        if (state != null && percent > 0) {
            val base = WidgetRenderer.levelColor(context, percent)
            val light = WidgetRenderer.blend(base, Color.WHITE, 0.35f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (Prefs.iconMatchesRing(context)) p.color = a(base)
            else p.shader = LinearGradient(0f, fillTop, 0f, bottom, a(light), a(base), Shader.TileMode.CLAMP)
            c.drawRect(cx - s, fillTop, cx + s, bottom + 1f, p)
        }
        c.restore()

        // Bolt in the middle; dark so it reads on both the white and the colored part.
        if (state?.charging == true) {
            WidgetRenderer.drawBolt(c, cx, cy, s * 0.13f, s * 0.25f, a(WidgetRenderer.DARK_FG))
        }

        // Percentage below
        val label = state?.let { "${it.percent}%" } ?: "--"
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = if (label.length >= 4) s * 0.21f else s * 0.25f
            color = a(fg)
            setShadowLayer(s * 0.02f, 0f, s * 0.01f, if (darkText) Color.argb(90, 255, 255, 255) else Color.argb(120, 0, 0, 0))
        }
        c.drawText(label, cx, oy + s * 0.94f, text)
        return bitmap
    }
}
