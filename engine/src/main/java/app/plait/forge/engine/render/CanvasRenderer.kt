package app.plait.forge.engine.render

import android.graphics.*
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*

/** Draws a template onto a canvas. One path serves the gallery, the editor and widgets, so they cannot disagree. */
object CanvasRenderer {
    /** [nativeClocks]: leave the clock layers out because a widget shows them with TextClock. */
    fun render(t: Template, vars: Map<String, String>, w: Int, h: Int, nativeClocks: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.bg }
        val r = t.radius * minOf(w, h)
        c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), r, r, p)
        for (l in t.layers) {
            p.reset(); p.isAntiAlias = true
            when (l) {
                is Layer.Text -> text(c, p, interpolate(l.text, vars), l.x, l.y, l.size, l.color, l.align, l.bold, w, h)
                is Layer.Clock -> if (!nativeClocks) text(c, p, Vars.clockText(l.format), l.x, l.y, l.size, l.color, l.align, l.bold, w, h)
                is Layer.Rect -> {
                    p.color = l.color
                    val rr = l.radius * minOf(l.w * w, l.h * h)
                    c.drawRoundRect(l.x * w, l.y * h, (l.x + l.w) * w, (l.y + l.h) * h, rr, rr, p)
                }
                is Layer.Ring -> ring(c, p, l, vars, w, h)
            }
        }
        return bmp
    }

    private fun text(c: Canvas, p: Paint, s: String, x: Float, y: Float, size: Float, color: Int, align: Align, bold: Boolean, w: Int, h: Int) {
        p.color = color
        p.textSize = size * h
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        p.textAlign = when (align) { Align.LEFT -> Paint.Align.LEFT; Align.RIGHT -> Paint.Align.RIGHT; Align.CENTER -> Paint.Align.CENTER }
        val fm = p.fontMetrics
        c.drawText(s, x * w, y * h - (fm.ascent + fm.descent) / 2, p) // y is the vertical centre of the text
    }

    private fun ring(c: Canvas, p: Paint, l: Layer.Ring, vars: Map<String, String>, w: Int, h: Int) {
        val d = minOf(l.w * w, l.h * h)
        val sw = l.stroke * d
        val cx = l.x * w; val cy = l.y * h
        p.color = l.color; p.style = Paint.Style.STROKE; p.strokeWidth = sw; p.strokeCap = Paint.Cap.ROUND
        val box = RectF(cx - d / 2 + sw / 2, cy - d / 2 + sw / 2, cx + d / 2 - sw / 2, cy + d / 2 - sw / 2)
        p.alpha = 50; c.drawArc(box, 0f, 360f, false, p); p.alpha = 255
        val pct = (vars[l.value]?.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
        c.drawArc(box, -90f, 360f * pct / 100f, false, p)
    }
}
