package com.rrrrobert.watchbattery

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import kotlin.math.max

/**
 * Draws the widget: a 270 degree ring (open at the bottom) filled with a gradient,
 * a round watch icon in the middle (with a bolt inside it while charging),
 * and the percentage underneath.
 * All geometry is relative to [s], the shorter side, so any widget size looks the same.
 */
object WidgetRenderer {
    internal val BOLT = Color.parseColor("#69F0AE")
    internal val BOLT_DARK = Color.parseColor("#00A152")
    internal val DARK_FG = Color.parseColor("#1B1B1F")

    private const val RING_START = 135f   // bottom-left
    private const val RING_SWEEP = 270f   // clockwise over the top to bottom-right

    /** Renders a transparent square bitmap; the widget background is a separate layer. */
    fun render(context: Context, state: WatchState?, size: Int): Bitmap {
        val w = size
        val h = size
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val s = minOf(w, h).toFloat()
        val cx = w / 2f
        val oy = (h - s) / 2f

        val staleAfterMs = max(Prefs.intervalMinutes(context) * 3, 60) * 60_000L
        val stale = state == null || System.currentTimeMillis() - state.time > staleAfterMs
        val dim = if (stale) 0.5f else 1f
        // Automatic contrast: on a mostly transparent background the widget sits on the wallpaper, so
        // use dark text in the system light theme and white in dark theme. A solid plate is always dark.
        val darkText = Prefs.bgAlpha(context) < 40 && !isNightMode(context)
        val fg = if (darkText) DARK_FG else Color.WHITE
        fun a(color: Int) = Color.argb((Color.alpha(color) * dim).toInt(), Color.red(color), Color.green(color), Color.blue(color))

        // Ring
        val ringCy = oy + s * 0.40f
        val stroke = s * 0.09f
        val radius = s * 0.30f
        val oval = RectF(cx - radius, ringCy - radius, cx + radius, ringCy + radius)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = a(if (darkText) Color.argb(60, 0, 0, 0) else Color.argb(70, 255, 255, 255))
        }
        c.drawArc(oval, RING_START, RING_SWEEP, false, track)

        if (state != null && state.percent > 0) {
            val base = levelColor(context, state.percent)
            val light = blend(base, Color.WHITE, 0.35f)
            // Gradient runs along the ring: light at the start, full colour at the end.
            // The unused part of the circle goes back to light, so the start cap has no visible seam.
            val shader = SweepGradient(
                cx, ringCy,
                intArrayOf(a(light), a(base), a(light), a(light)),
                floatArrayOf(0f, 0.75f, 0.97f, 1f),
            )
            val m = Matrix()
            m.postRotate(RING_START, cx, ringCy)
            shader.setLocalMatrix(m)
            val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                // With "icon uses the ring color" on, the ring is one flat color to match the icon.
                if (Prefs.iconMatchesRing(context)) color = a(base) else this.shader = shader
            }
            c.drawArc(oval, RING_START, RING_SWEEP * state.percent / 100f, false, progress)
        }

        // Watch icon in the middle of the ring
        val iconColor = if (state != null && Prefs.iconMatchesRing(context)) levelColor(context, state.percent) else fg
        drawWatch(c, cx, ringCy, s, a(iconColor))
        if (state?.charging == true) drawBolt(c, cx, ringCy, s * 0.10f, s * 0.19f, a(if (darkText) BOLT_DARK else BOLT))

        // Percentage below the ring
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

    internal fun isNightMode(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    internal fun levelColor(context: Context, percent: Int) = when {
        percent <= Prefs.lowThreshold(context) -> Prefs.colorLow(context)
        percent <= Prefs.midThreshold(context) -> Prefs.colorMid(context)
        else -> Prefs.colorHigh(context)
    }

    internal fun blend(c1: Int, c2: Int, t: Float): Int {
        fun mix(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
        return Color.rgb(
            mix(Color.red(c1), Color.red(c2)),
            mix(Color.green(c1), Color.green(c2)),
            mix(Color.blue(c1), Color.blue(c2)),
        )
    }

    /** Round watch: a thick ring for the body with a strap above and below. The inside stays hollow. */
    internal fun drawWatch(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        val bodyStroke = s * 0.052f
        val bodyR = s * 0.15f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = bodyStroke
        }
        c.drawCircle(x, y, bodyR, p)
        p.style = Paint.Style.FILL
        val strapW = s * 0.125f
        val strapH = s * 0.075f
        val r = s * 0.018f
        c.drawRoundRect(RectF(x - strapW / 2, y - bodyR - strapH, x + strapW / 2, y - bodyR), r, r, p)
        c.drawRoundRect(RectF(x - strapW / 2, y + bodyR, x + strapW / 2, y + bodyR + strapH), r, r, p)
    }

    internal fun drawBolt(c: Canvas, x: Float, y: Float, bw: Float, bh: Float, color: Int) {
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
