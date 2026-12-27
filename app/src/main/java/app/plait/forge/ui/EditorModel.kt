package app.plait.forge.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.render.Assets
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.spec.*
import kotlin.math.cos
import kotlin.math.sin

val ShapeKind.label: String get() = when (this) {
    ShapeKind.RECT -> "Shape"; ShapeKind.ELLIPSE -> "Circle"; ShapeKind.HEART -> "Heart"; ShapeKind.ARCH -> "Arch"; ShapeKind.SCALLOP -> "Flower"
    ShapeKind.TRIANGLE -> "Triangle"; ShapeKind.RTRIANGLE -> "Corner"; ShapeKind.HEXAGON -> "Hexagon"; ShapeKind.ARC -> "Arc"; ShapeKind.SLICE -> "Slice"
}

/** Edits to a layer that every kind supports the same way (a clock ignores rotation, a ring too). */
fun Layer.moved(dx: Float, dy: Float): Layer = at((x + dx).coerceIn(-0.2f, 1.2f), (y + dy).coerceIn(-0.2f, 1.2f))

fun Layer.scaled(z: Float): Layer = when (this) {
    is Layer.Text -> copy(size = (size * z).coerceIn(0.02f, 1.2f))
    is Layer.Clock -> copy(size = (size * z).coerceIn(0.02f, 1.2f))
    is Layer.Shape -> copy(w = (w * z).coerceIn(0.02f, 2f), h = (h * z).coerceIn(0.02f, 2f))
    is Layer.Ring -> copy(w = (w * z).coerceIn(0.05f, 2f), h = (h * z).coerceIn(0.05f, 2f))
    is Layer.Calendar -> copy(w = (w * z).coerceIn(0.1f, 2f), h = (h * z).coerceIn(0.1f, 2f))
    is Layer.Icon -> copy(size = (size * z).coerceIn(0.04f, 1.2f))
    is Layer.Ticks -> copy(size = (size * z).coerceIn(0.1f, 1.5f))
    is Layer.Image -> copy(w = (w * z).coerceIn(0.05f, 2f), h = (h * z).coerceIn(0.05f, 2f))
}

fun Layer.rotatedBy(deg: Float): Layer = when (this) {
    is Layer.Text -> copy(rotate = norm(rotate + deg))
    is Layer.Shape -> copy(rotate = norm(rotate + deg))
    is Layer.Icon -> copy(rotate = norm(rotate + deg))
    is Layer.Image -> copy(rotate = norm(rotate + deg))
    else -> this
}

private fun norm(d: Float): Float { var r = d % 360f; if (r > 180f) r -= 360f; if (r < -180f) r += 360f; return r }

val Layer.title: String
    get() = when (this) {
        is Layer.Text -> "Text: " + text.replace("\n", " ").take(18)
        is Layer.Clock -> "Time: $format"
        is Layer.Shape -> kind.label + if (spin.isNotEmpty()) " ($spin hand)" else ""
        is Layer.Ticks -> "Ticks"
        is Layer.Ring -> "Ring"
        is Layer.Calendar -> "Calendar"
        is Layer.Icon -> "Icon: " + icon.substringAfter(':').replace('_', ' ').replace('-', ' ').take(18) + if (tap.isNotEmpty()) " ↗" else ""
        is Layer.Image -> "Photo"
    }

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

private fun boxOf(x: Float, y: Float, bw: Float, bh: Float, w: Int, h: Int) =
    RectF((x - bw / 2) * w, (y - bh / 2) * h, (x + bw / 2) * w, (y + bh / 2) * h)

private fun textBox(ctx: Context, t: Template, s: String, font: String, size: Float, x: Float, y: Float, align: Align, w: Int, h: Int): RectF {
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

/** Is the point ([px], [py]) on [l]? The layer's own rotation is undone first; [slop] px of margin make thin things tappable. */
fun hit(ctx: Context, t: Template, l: Layer, vars: Map<String, String>, w: Int, h: Int, px: Float, py: Float, slop: Float): Boolean {
    val b = layerBounds(ctx, t, l, vars, w, h)
    var x = px; var y = py
    if (l.rotate != 0f) {
        val a = Math.toRadians(-l.rotate.toDouble()); val cx = l.x * w; val cy = l.y * h
        val dx = px - cx; val dy = py - cy
        x = cx + (dx * cos(a) - dy * sin(a)).toFloat(); y = cy + (dx * sin(a) + dy * cos(a)).toFloat()
    }
    return RectF(b).apply { inset(-slop, -slop) }.contains(x, y)
}

/** Next unused parameter id like `photo2`. */
fun nextParamId(t: Template, base: String): String {
    var n = 1
    while (t.params.any { it.id == "$base$n" }) n++
    return "$base$n"
}

val STICKERS = "🎀 🌸 🌷 🌺 🦋 ✨ 💖 💗 🩷 🤍 🍓 🍒 🍑 🧁 🍭 🌈 ☁️ 🌙 ⭐ 🫧 🧸 🪩 💿 🎧 📷 💌 🕊️ 🪽 🦄 🐰 🐻 🌼 🍀 🔮 💫 🎠 🪞 🫶 💅 🎶".split(" ")

val DATE_PRESETS = listOf("h:mm", "EEE, MMM d", "EEEE", "MMMM", "MMM", "d", "MMMM d", "EEE d MMM", "yyyy", "h:mm a")
