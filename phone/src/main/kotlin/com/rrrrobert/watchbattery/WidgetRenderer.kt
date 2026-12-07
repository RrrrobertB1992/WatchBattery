package com.rrrrobert.watchbattery

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import kotlin.math.max

enum class Device { WATCH, PHONE, HEADSET }

/**
 * Draws the widget: one gauge per enabled device (watch, phone), side by side in a wide widget or stacked
 * in a tall one. Each gauge is either a ring (open at the bottom, device icon in the middle) or a solid
 * device icon that fills from the bottom, with the percentage underneath and a bolt while charging.
 * Each gauge's geometry is relative to the shorter side of its cell, so any widget size looks the same.
 */
object WidgetRenderer {
    private val BOLT = Color.parseColor("#69F0AE")
    private val BOLT_DARK = Color.parseColor("#00A152")
    private val DARK_FG = Color.parseColor("#1B1B1F")

    private const val RING_START = 135f   // bottom-left
    private const val RING_SWEEP = 270f   // clockwise over the top to bottom-right

    /**
     * Renders a transparent bitmap of the given size; the widget background is a separate layer.
     * With [showAll] (the preview in the app) all three devices are drawn, and the ones switched off are faded.
     */
    fun render(context: Context, width: Int, height: Int, showAll: Boolean = false): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)

        data class Item(val device: Device, val state: WatchState?, val off: Boolean)
        val items = if (showAll) {
            listOf(
                Item(Device.WATCH, Prefs.state(context), !Prefs.showWatch(context)),
                Item(Device.PHONE, PhoneBattery.read(context), !Prefs.showPhone(context)),
                Item(Device.HEADSET, HeadphoneBattery.read(context), !Prefs.showHeadset(context)),
            )
        } else {
            buildList {
                if (Prefs.showWatch(context)) add(Item(Device.WATCH, Prefs.state(context), false))
                if (Prefs.showPhone(context)) add(Item(Device.PHONE, PhoneBattery.read(context), false))
                if (Prefs.showHeadset(context)) add(Item(Device.HEADSET, HeadphoneBattery.read(context), false))
            }.ifEmpty { listOf(Item(Device.WATCH, Prefs.state(context), false)) }
        }

        val w = width.toFloat()
        val h = height.toFloat()
        val n = items.size
        val stacked = n > 1 && h > w
        val cellW = if (n > 1 && !stacked) w / n else w
        val cellH = if (stacked) h / n else h
        val fill = Prefs.style(context) == "fill"
        items.forEachIndexed { i, (device, state, off) ->
            val x = if (stacked) 0f else cellW * i
            val y = if (stacked) cellH * i else 0f
            val saved = if (off) c.saveLayerAlpha(x, y, x + cellW, y + cellH, 90) else c.save()
            c.translate(x, y)
            if (fill) drawFill(c, context, device, state, cellW, cellH) else drawRing(c, context, device, state, cellW, cellH)
            c.restoreToCount(saved)
        }
        return bitmap
    }

    /** Colors and dimming shared by both styles. */
    private class Look(context: Context, state: WatchState?) {
        val dim: Float
        val darkText = Prefs.bgAlpha(context) < 40 && !isNightMode(context)
        val fg = if (darkText) DARK_FG else Color.WHITE
        init {
            val staleAfterMs = max(Prefs.intervalMinutes(context) * 3, 60) * 60_000L
            val stale = state == null || System.currentTimeMillis() - state.time > staleAfterMs
            dim = if (stale) 0.5f else 1f
        }
        fun a(color: Int) = Color.argb((Color.alpha(color) * dim).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun drawRing(c: Canvas, context: Context, device: Device, state: WatchState?, w: Float, h: Float) {
        val look = Look(context, state)
        val s = minOf(w, h)
        val cx = w / 2f
        val oy = (h - s) / 2f
        val darkText = look.darkText
        fun a(color: Int) = look.a(color)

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
                // With "icon uses the gauge color" on, the ring is one flat color to match the icon.
                if (Prefs.iconMatchesRing(context)) color = a(base) else this.shader = shader
            }
            c.drawArc(oval, RING_START, RING_SWEEP * state.percent / 100f, false, progress)
        }

        val iconColor = if (state != null && Prefs.iconMatchesRing(context)) levelColor(context, state.percent) else look.fg
        when (device) {
            Device.WATCH -> drawWatch(c, cx, ringCy, s, a(iconColor))
            Device.PHONE -> drawPhone(c, cx, ringCy, s, a(iconColor))
            Device.HEADSET -> drawBluetoothIcon(c, cx, ringCy, s, a(iconColor), Prefs.btIcon(context))
        }
        if (state?.charging == true) drawBolt(c, cx, ringCy, s * 0.10f, s * 0.19f, a(if (darkText) BOLT_DARK else BOLT))

        drawLabel(c, state, cx, oy + s * 0.94f, s, look)
    }

    private fun drawFill(c: Canvas, context: Context, device: Device, state: WatchState?, w: Float, h: Float) {
        val look = Look(context, state)
        val s = minOf(w, h)
        val cx = w / 2f
        val oy = (h - s) / 2f
        fun a(color: Int) = look.a(color)

        // Solid device silhouette (overlapping shapes form one outline).
        val cy = oy + s * 0.37f
        val shape = Path()
        val top: Float
        val bottom: Float
        if (device == Device.HEADSET && Prefs.btIcon(context) == "headphones") {
            // Headband arc with an ear cup at each end.
            val r = s * 0.25f
            val bandW = s * 0.07f
            val cupW = s * 0.13f
            top = cy - r - bandW / 2
            bottom = cy + s * 0.27f
            val arc = Path().apply { addArc(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f) }
            val band = Path()
            Paint().apply { style = Paint.Style.STROKE; strokeWidth = bandW }.getFillPath(arc, band)
            shape.addPath(band)
            val cr = s * 0.04f
            shape.addRoundRect(RectF(cx - r - cupW / 2, cy - s * 0.03f, cx - r + cupW / 2, bottom), cr, cr, Path.Direction.CW)
            shape.addRoundRect(RectF(cx + r - cupW / 2, cy - s * 0.03f, cx + r + cupW / 2, bottom), cr, cr, Path.Direction.CW)
        } else if (device == Device.HEADSET) {
            val path = btShape(Prefs.btIcon(context), cx, cy, s * 0.62f, holes = false)
            val b = RectF()
            path.computeBounds(b, true)
            top = b.top
            bottom = b.bottom
            shape.addPath(path)
        } else if (device == Device.WATCH) {
            val bodyR = s * 0.20f
            val strapW = s * 0.22f
            val strapH = s * 0.13f
            top = cy - bodyR - strapH
            bottom = cy + bodyR + strapH
            val r = s * 0.03f
            shape.addCircle(cx, cy, bodyR, Path.Direction.CW)
            shape.addRoundRect(RectF(cx - strapW / 2, top, cx + strapW / 2, cy - bodyR + s * 0.04f), r, r, Path.Direction.CW)
            shape.addRoundRect(RectF(cx - strapW / 2, cy + bodyR - s * 0.04f, cx + strapW / 2, bottom), r, r, Path.Direction.CW)
        } else {
            top = cy - s * 0.33f
            bottom = cy + s * 0.33f
            val pw = s * 0.31f
            shape.addRoundRect(RectF(cx - pw / 2, top, cx + pw / 2, bottom), s * 0.06f, s * 0.06f, Path.Direction.CW)
            // Speaker slot, cut out so it shows the widget background.
            val slot = Path().apply {
                val sw = s * 0.10f
                val sh = s * 0.025f
                addRoundRect(RectF(cx - sw / 2, top + s * 0.05f, cx + sw / 2, top + s * 0.05f + sh), sh / 2, sh / 2, Path.Direction.CW)
            }
            shape.op(slot, Path.Op.DIFFERENCE)
        }

        val percent = state?.percent ?: 0
        val fillTop = bottom - (bottom - top) * percent / 100f
        c.save()
        c.clipPath(shape)
        c.drawRect(cx - s, top, cx + s, bottom, Paint().apply { color = a(look.fg) })
        if (state != null && percent > 0) {
            val base = levelColor(context, percent)
            val light = blend(base, Color.WHITE, 0.35f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (Prefs.iconMatchesRing(context)) p.color = a(base)
            else p.shader = LinearGradient(0f, fillTop, 0f, bottom, a(light), a(base), Shader.TileMode.CLAMP)
            c.drawRect(cx - s, fillTop, cx + s, bottom + 1f, p)
        }
        c.restore()

        // Speaker cones, drawn dark so they read on both the white and the colored part.
        if (device == Device.HEADSET && Prefs.btIcon(context) == "speaker") {
            val k = s * 0.62f
            val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a(DARK_FG) }
            c.drawCircle(cx, cy + 0.14f * k, 0.2f * k, dark)
            c.drawCircle(cx, cy - 0.26f * k, 0.09f * k, dark)
        }

        // Dark so it reads on both the white and the colored part.
        if (state?.charging == true) drawBolt(c, cx, cy, s * 0.13f, s * 0.25f, a(DARK_FG))

        drawLabel(c, state, cx, oy + s * 0.94f, s, look)
    }

    private fun drawLabel(c: Canvas, state: WatchState?, cx: Float, baseline: Float, s: Float, look: Look) {
        val label = state?.let { "${it.percent}%" } ?: "--"
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = if (label.length >= 4) s * 0.21f else s * 0.25f
            color = look.a(look.fg)
            setShadowLayer(s * 0.02f, 0f, s * 0.01f, if (look.darkText) Color.argb(90, 255, 255, 255) else Color.argb(120, 0, 0, 0))
        }
        c.drawText(label, cx, baseline, text)
    }

    private fun isNightMode(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun levelColor(context: Context, percent: Int) = when {
        percent <= Prefs.lowThreshold(context) -> Prefs.colorLow(context)
        percent <= Prefs.midThreshold(context) -> Prefs.colorMid(context)
        else -> Prefs.colorHigh(context)
    }

    private fun blend(c1: Int, c2: Int, t: Float): Int {
        fun mix(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
        return Color.rgb(
            mix(Color.red(c1), Color.red(c2)),
            mix(Color.green(c1), Color.green(c2)),
            mix(Color.blue(c1), Color.blue(c2)),
        )
    }

    /** Round watch: a thick ring for the body with a strap above and below. The inside stays hollow. */
    private fun drawWatch(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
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

    /** Phone: a rounded outline with a small speaker slot at the top. The inside stays hollow. */
    private fun drawPhone(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        val stroke = s * 0.045f
        val halfW = s * 0.095f
        val halfH = s * 0.17f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = stroke
        }
        c.drawRoundRect(RectF(x - halfW, y - halfH, x + halfW, y + halfH), s * 0.05f, s * 0.05f, p)
        p.style = Paint.Style.FILL
        val slotW = s * 0.06f
        val slotH = s * 0.018f
        val slotY = y - halfH + s * 0.05f
        c.drawRoundRect(RectF(x - slotW / 2, slotY, x + slotW / 2, slotY + slotH), slotH / 2, slotH / 2, p)
    }

    /** Ring style: headphones as an open outline, the other Bluetooth icons as small solid silhouettes. */
    internal fun drawBluetoothIcon(c: Canvas, x: Float, y: Float, s: Float, color: Int, kind: String) {
        if (kind == "headphones") {
            drawHeadphones(c, x, y, s, color)
            return
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        c.drawPath(btShape(kind, x, y, s * 0.34f), p)
    }

    /** Solid silhouettes drawn in a unit box (-0.5..0.5) scaled by [k] around ([cx], [cy]). */
    private fun btShape(kind: String, cx: Float, cy: Float, k: Float, holes: Boolean = true): Path {
        fun X(u: Float) = cx + u * k
        fun Y(v: Float) = cy + v * k
        val p = Path()
        when (kind) {
            "speaker" -> {
                p.addRoundRect(RectF(X(-0.34f), Y(-0.5f), X(0.34f), Y(0.5f)), 0.12f * k, 0.12f * k, Path.Direction.CW)
                if (holes) {
                    val cut = Path().apply {
                        addCircle(X(0f), Y(0.14f), 0.2f * k, Path.Direction.CW)
                        addCircle(X(0f), Y(-0.26f), 0.09f * k, Path.Direction.CW)
                    }
                    p.op(cut, Path.Op.DIFFERENCE)
                }
            }
            "earbuds" -> for (sx in listOf(-1f, 1f)) {
                p.addCircle(X(sx * 0.27f), Y(-0.2f), 0.2f * k, Path.Direction.CW)
                p.addRoundRect(RectF(X(sx * 0.29f - 0.07f), Y(-0.2f), X(sx * 0.29f + 0.07f), Y(0.5f)), 0.05f * k, 0.05f * k, Path.Direction.CW)
            }
            "controller" -> {
                val o = -0.035f
                p.addRoundRect(RectF(X(-0.5f), Y(-0.27f + o), X(0.5f), Y(0.13f + o)), 0.2f * k, 0.2f * k, Path.Direction.CW)
                p.addRoundRect(RectF(X(-0.5f), Y(-0.05f + o), X(-0.2f), Y(0.34f + o)), 0.13f * k, 0.13f * k, Path.Direction.CW)
                p.addRoundRect(RectF(X(0.2f), Y(-0.05f + o), X(0.5f), Y(0.34f + o)), 0.13f * k, 0.13f * k, Path.Direction.CW)
                val cut = Path().apply {
                    addRoundRect(RectF(X(-0.36f), Y(-0.115f + o), X(-0.18f), Y(-0.055f + o)), 0.02f * k, 0.02f * k, Path.Direction.CW)
                    addRoundRect(RectF(X(-0.30f), Y(-0.175f + o), X(-0.24f), Y(0.005f + o)), 0.02f * k, 0.02f * k, Path.Direction.CW)
                    addCircle(X(0.20f), Y(-0.085f + o), 0.05f * k, Path.Direction.CW)
                    addCircle(X(0.32f), Y(-0.145f + o), 0.05f * k, Path.Direction.CW)
                }
                p.op(cut, Path.Op.DIFFERENCE)
            }
            else -> { // the Bluetooth symbol
                val line = Path().apply {
                    moveTo(X(-0.3f), Y(-0.2f)); lineTo(X(0.3f), Y(0.2f)); lineTo(X(0f), Y(0.5f))
                    lineTo(X(0f), Y(-0.5f)); lineTo(X(0.3f), Y(-0.2f)); lineTo(X(-0.3f), Y(0.2f))
                }
                Paint().apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 0.13f * k
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                }.getFillPath(line, p)
            }
        }
        return p
    }

    /** Headphones: a headband arc with an ear cup at each end. The inside stays open. */
    private fun drawHeadphones(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        val r = s * 0.115f
        val cy = y + s * 0.02f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = s * 0.042f
        }
        c.drawArc(RectF(x - r, cy - r, x + r, cy + r), 180f, 180f, false, p)
        p.style = Paint.Style.FILL
        val cupW = s * 0.065f
        val cupH = s * 0.13f
        val cr = s * 0.02f
        c.drawRoundRect(RectF(x - r - cupW / 2, cy - s * 0.015f, x - r + cupW / 2, cy + cupH), cr, cr, p)
        c.drawRoundRect(RectF(x + r - cupW / 2, cy - s * 0.015f, x + r + cupW / 2, cy + cupH), cr, cr, p)
    }

    private fun drawBolt(c: Canvas, x: Float, y: Float, bw: Float, bh: Float, color: Int) {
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
