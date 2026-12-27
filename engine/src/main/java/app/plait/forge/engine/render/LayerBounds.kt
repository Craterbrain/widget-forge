package app.plait.forge.engine.render

import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*

/** Bounds of a layer on a canvas of [w] x [h] px, before its rotation. Text is measured in its own font. */
fun layerBounds(ctx: Context, t: Template, l: Layer, vars: Map<String, String>, w: Int, h: Int): RectF = when (l) {
    is Layer.Shape -> boxOf(l.x, l.y, l.w, l.h, w, h)
    is Layer.Ring -> boxOf(l.x, l.y, l.w, l.h, w, h)
    is Layer.Calendar -> boxOf(l.x, l.y, l.w, l.h, w, h)
    is Layer.Icon -> boxOf(l.x, l.y, l.size * h / w, l.size, w, h)
    is Layer.Ticks -> boxOf(l.x, l.y, l.size * h / w, l.size, w, h)
    is Layer.Image -> boxOf(l.x, l.y, l.w, l.h, w, h)
    is Layer.Text -> textBox(ctx, t, if (l.caps) interpolate(l.text, vars).uppercase() else interpolate(l.text, vars), l.font, l.size, l.x, l.y, l.align, w, h)
    is Layer.Clock -> textBox(ctx, t, Vars.clockText(ctx, l).let { if (l.caps) it.uppercase() else it }, l.font, l.size, l.x, l.y, l.align, w, h)
}

internal fun boxOf(x: Float, y: Float, bw: Float, bh: Float, w: Int, h: Int) =
    RectF((x - bw / 2) * w, (y - bh / 2) * h, (x + bw / 2) * w, (y + bh / 2) * h)

internal fun textBox(ctx: Context, t: Template, s: String, font: String, size: Float, x: Float, y: Float, align: Align, w: Int, h: Int): RectF {
    val p = Paint().apply { typeface = Assets.typeface(ctx, font, t.dir) }
    p.textSize = CanvasRenderer.fitSize(p, s, size * h, CanvasRenderer.availableWidth(x, align, w))
    val lines = s.split("\n")
    val fm = p.fontMetrics
    val lineH = (fm.descent - fm.ascent) * 0.92f
    val tw = lines.maxOf { p.measureText(it) }.coerceAtLeast(p.textSize * 0.6f)
    val th = lineH * lines.size
    val cx = x * w; val cy = y * h
    val left = when (align) { Align.LEFT -> cx; Align.RIGHT -> cx - tw; Align.CENTER -> cx - tw / 2 }
    return RectF(left, cy - th / 2, left + tw, cy + th / 2)
}

