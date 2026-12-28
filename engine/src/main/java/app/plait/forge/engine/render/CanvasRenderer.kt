package app.plait.forge.engine.render

import android.content.Context
import android.graphics.*
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*
import java.util.Locale
import app.plait.forge.engine.icons.*

/** What a render needs besides the template: variable values and the photos the person chose. */
class RenderInput(val vars: Map<String, String>, val photos: Map<String, String> = emptyMap(), val now: java.util.Calendar = java.util.Calendar.getInstance(),
    /** Where an animated design is in its loop, 0 up to 1; a still render is frame 0. */
    val phase: Float = 0f)

/** Draws a template onto a canvas. One path serves the gallery, the editor and widgets, so they cannot disagree. */
object CanvasRenderer {
    /** [nativeClocks]: leave out the clock layers a widget shows with a native TextClock (system faces); the rest are drawn. */
    fun render(ctx: Context, t: Template, input: RenderInput, w: Int, h: Int, nativeClocks: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        draw(ctx, Canvas(bmp), t, input, w, h, nativeClocks)
        return bmp
    }

    /** The box the design occupies in a [w] x [h] canvas: the largest centered box of the design's shape. Never stretched, so a widget of another shape shows margins. */
    fun designBox(t: Template, w: Int, h: Int): RectF {
        val a = t.shapeAspect
        val bw = minOf(w.toFloat(), h * a); val bh = bw / a
        return RectF((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2)
    }

    fun draw(ctx: Context, c: Canvas, t: Template, input: RenderInput, w: Int, h: Int, nativeClocks: Boolean) {
        val b = designBox(t, w, h)
        c.save(); c.translate(b.left, b.top)
        drawDesign(ctx, c, t, input, b.width().toInt(), b.height().toInt(), nativeClocks)
        c.restore()
    }

    private fun drawDesign(ctx: Context, c: Canvas, t: Template, input: RenderInput, w: Int, h: Int, nativeClocks: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = t.radius * minOf(w, h)
        val clip = Path().apply { addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), r, r, Path.Direction.CW) }
        c.save(); c.clipPath(clip)
        p.shader = shader(t, t.bg, 0f, 0f, w.toFloat(), h.toFloat())
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        // a layer with an animation of copies is several pictures; the total is capped so a frame stays cheap to draw
        var budget = app.plait.forge.engine.spec.Anim.MAX_COPIES
        for (l0 in t.layers) for (l in Motion.expand(l0, input.phase).let { if (it.size > 1) it.take(maxOf(1, budget)).also { c -> budget -= c.size } else it }) {
            p.reset(); p.isAntiAlias = true
            c.save()
            val spin = spinAngle(l, input.now)
            if (l.rotate != 0f || spin != 0f) {
                val s = l as? Layer.Shape
                val px = if (s != null && s.pivotX >= 0f) s.pivotX * w else l.x * w; val py = if (s != null && s.pivotY >= 0f) s.pivotY * h else l.y * h
                c.rotate(l.rotate + spin, px, py)
            }
            when (l) {
                is Layer.Text -> text(ctx, c, p, t, interpolate(l.text, input.vars), l.x, l.y, l.size, l.color, l.font, l.align, l.alpha, l.shadow, w, h, null, l.caps, l.spacing, l.color2)
                is Layer.Clock -> if (!(nativeClocks && l.isNative(t))) text(ctx, c, p, t, Vars.clockText(ctx, l), l.x, l.y, l.size, l.color, l.font, l.align, l.alpha, 0f, w, h, null, l.caps, l.spacing, l.color2)
                is Layer.Shape -> shape(c, p, t, l, w, h)
                is Layer.Ring -> ring(c, p, t, l, input.vars, w, h)
                is Layer.Calendar -> calendar(ctx, c, p, t, l, w, h)
                is Layer.Icon -> icon(ctx, c, t, l, input.vars, w, h)
                is Layer.Ticks -> ticks(c, p, t, l, input.vars, w, h)
                is Layer.Image -> image(ctx, c, p, t, l, input, w, h)
            }
            c.restore()
        }
        c.restore()
    }

    fun shader(t: Template, f: Fill, l: Float, tp: Float, r: Float, b: Float): Shader = when (f) {
        is Fill.Solid -> LinearGradient(l, tp, r, b, t.color(f.color), t.color(f.color), Shader.TileMode.CLAMP)
        is Fill.Linear -> {
            val cx = (l + r) / 2; val cy = (tp + b) / 2
            val rad = Math.toRadians(f.angle.toDouble())
            // the gradient line runs across the box at the angle, long enough to touch its far corners
            val half = (Math.abs(Math.cos(rad)) * (r - l) + Math.abs(Math.sin(rad)) * (b - tp)) / 2
            val dx = (Math.cos(rad) * half).toFloat(); val dy = (Math.sin(rad) * half).toFloat()
            LinearGradient(cx - dx, cy - dy, cx + dx, cy + dy, f.colors.map { t.color(it) }.toIntArray(), null, Shader.TileMode.CLAMP)
        }
    }

    /** The size a text layer is drawn at: shrunk so [s] fits in [maxWidth] px when given. */
    fun fitSize(paint: Paint, s: String, size: Float, maxWidth: Float?): Float {
        if (maxWidth == null || s.isEmpty()) return size
        paint.textSize = size
        val widest = s.split("\n").maxOf { paint.measureText(it) }
        return if (widest <= maxWidth) size else size * maxWidth / widest
    }

    private fun text(
        ctx: Context, c: Canvas, p: Paint, t: Template, s: String, x: Float, y: Float, size: Float, color: Ink,
        font: String, align: Align, alpha: Float, shadow: Float, w: Int, h: Int, maxWidth: Float?, caps: Boolean = false, spacing: Float = 0f, color2: Ink? = null,
    ) {
        val s = if (caps) s.uppercase() else s
        p.color = t.color(color); p.alpha = (p.alpha * alpha).toInt()
        p.typeface = Assets.typeface(ctx, font, t.dir)
        p.letterSpacing = spacing
        p.textAlign = when (align) { Align.LEFT -> Paint.Align.LEFT; Align.RIGHT -> Paint.Align.RIGHT; Align.CENTER -> Paint.Align.CENTER }
        p.textSize = fitSize(p, s, size * h, maxWidth ?: availableWidth(x, align, w))
        if (shadow > 0f) p.setShadowLayer(shadow * h, 0f, shadow * h * 0.4f, 0x55000000)
        val lines = s.split("\n")
        val fm = p.fontMetrics
        val lineH = (fm.descent - fm.ascent) * 0.92f
        val top = y * h - lineH * (lines.size - 1) / 2
        if (color2 != null) { // fades from the first color at the top of the text to the second at the bottom
            val half = lineH * lines.size / 2
            p.shader = LinearGradient(0f, y * h - half, 0f, y * h + half, t.color(color), t.color(color2), Shader.TileMode.CLAMP)
        }
        lines.forEachIndexed { i, line -> c.drawText(line, x * w, top + i * lineH - (fm.ascent + fm.descent) / 2, p) }
    }

    /** How wide text anchored at [x] can be before it leaves the canvas (4% margin). */
    fun availableWidth(x: Float, align: Align, w: Int): Float {
        // keep a margin of 4% at the edge the text runs towards, so a long line stops short of the widget's edge instead of touching it
        val frac = when (align) { Align.CENTER -> 2 * minOf(x, 1 - x) - 0.08f; Align.LEFT -> 1 - x - 0.04f; Align.RIGHT -> x - 0.04f }
        return (frac.coerceAtLeast(0.05f) * w).coerceAtMost(w * 0.96f)
    }

    private fun shape(c: Canvas, p: Paint, t: Template, l: Layer.Shape, w: Int, h: Int) {
        val rect = RectF((l.x - l.w / 2) * w, (l.y - l.h / 2) * h, (l.x + l.w / 2) * w, (l.y + l.h / 2) * h)
        p.shader = shader(t, l.fill, rect.left, rect.top, rect.right, rect.bottom)
        p.alpha = (255 * l.alpha).toInt()
        if (l.shadow > 0f) p.setShadowLayer(l.shadow * h, 0f, l.shadow * h * 0.4f, 0x44000000)
        val rr = l.radius * minOf(rect.width(), rect.height())
        if (l.kind == ShapeKind.RECT) c.drawRoundRect(rect, rr, rr, p) else if (l.kind != ShapeKind.ARC) c.drawPath(shapePath(l.kind, rect, rr, l.sweep), p)
        if (l.stroke != null && l.strokeWidth > 0f) {
            val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = l.strokeWidth * minOf(w, h); color = t.color(l.stroke); alpha = (255 * l.alpha).toInt() }
            if (l.kind == ShapeKind.RECT) c.drawRoundRect(rect, rr, rr, s) else c.drawPath(shapePath(l.kind, rect, rr, l.sweep), s)
        }
    }

    /** How far a clock-driven layer has turned: an hour hand moves through the hour, a minute hand by the minute. */
    fun spinAngle(l: Layer, now: java.util.Calendar): Float {
        val spin = (l as? Layer.Shape)?.spin ?: return 0f
        val h = now.get(java.util.Calendar.HOUR); val m = now.get(java.util.Calendar.MINUTE)
        return when (spin) { "hour" -> (h + m / 60f) * 30f; "minute" -> m * 6f; else -> 0f }
    }

    private fun ticks(c: Canvas, p: Paint, t: Template, l: Layer.Ticks, vars: Map<String, String>, w: Int, h: Int) {
        val cx = l.x * w; val cy = l.y * h; val r = l.size * h / 2; val tw = l.w * h; val th = l.h * h
        val lit = if (l.value.isEmpty()) l.count else Math.round(l.count * ((vars[l.value]?.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)) / 100f)
        val col = t.color(l.color)
        for (i in 0 until l.count) {
            p.color = col; p.alpha = ((if (i < lit) 255 else 64) * l.alpha).toInt()
            c.save(); c.rotate(360f * i / l.count, cx, cy)
            val rect = RectF(cx - tw / 2, cy - r, cx + tw / 2, cy - r + th)
            if (l.round) c.drawRoundRect(rect, tw / 2, tw / 2, p) else c.drawRect(rect, p)
            c.restore()
        }
    }

    /** The outline of a shape inside [r]: a rounded box, a circle, a heart, an arch (a window) or a scalloped flower. */
    fun shapePath(kind: ShapeKind, r: RectF, radius: Float, sweep: Float = 360f): Path = Path().apply {
        val w = r.width(); val h = r.height()
        when (kind) {
            ShapeKind.RECT -> addRoundRect(r, radius, radius, Path.Direction.CW)
            ShapeKind.ELLIPSE -> addOval(r, Path.Direction.CW)
            ShapeKind.HEART -> {
                // two lobes and a point, from the usual cubic heart scaled to the box
                moveTo(r.left + w * 0.5f, r.top + h * 0.95f)
                cubicTo(r.left - w * 0.15f, r.top + h * 0.55f, r.left + w * 0.02f, r.top - h * 0.05f, r.left + w * 0.5f, r.top + h * 0.28f)
                cubicTo(r.left + w * 0.98f, r.top - h * 0.05f, r.right + w * 0.15f, r.top + h * 0.55f, r.left + w * 0.5f, r.top + h * 0.95f)
                close()
            }
            ShapeKind.ARCH -> {
                val rad = w / 2
                moveTo(r.left, r.bottom); lineTo(r.left, r.top + rad)
                arcTo(RectF(r.left, r.top, r.right, r.top + w), 180f, 180f, false)
                lineTo(r.right, r.bottom); close()
            }
            ShapeKind.TRIANGLE -> { moveTo(r.centerX(), r.top); lineTo(r.right, r.bottom); lineTo(r.left, r.bottom); close() }
            ShapeKind.RTRIANGLE -> { moveTo(r.left, r.top); lineTo(r.right, r.bottom); lineTo(r.left, r.bottom); close() }
            ShapeKind.HEXAGON -> {
                val cx = r.centerX(); val cy = r.centerY(); val rx = w / 2; val ry = h / 2
                for (i in 0 until 6) { val a = Math.toRadians(60.0 * i - 90); val x = cx + (Math.cos(a) * rx).toFloat(); val y = cy + (Math.sin(a) * ry).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }
                close()
            }
            ShapeKind.ARC -> arcTo(r, -90f, sweep.coerceIn(0f, 360f), true)
            ShapeKind.SLICE -> { moveTo(r.centerX(), r.centerY()); arcTo(r, -90f, sweep.coerceIn(0f, 360f), false); close() }
            ShapeKind.SCALLOP -> {
                // eight bumps round a circle, merged into one outline
                val n = 8; val cx = r.centerX(); val cy = r.centerY(); val rr = minOf(w, h) / 2
                val bump = rr * 0.32f; val ring = rr - bump
                addCircle(cx, cy, ring, Path.Direction.CW)
                for (i in 0 until n) {
                    val a = Math.PI * 2 * i / n
                    val b = Path().apply { addCircle(cx + (Math.cos(a) * ring).toFloat(), cy + (Math.sin(a) * ring).toFloat(), bump, Path.Direction.CW) }
                    op(b, Path.Op.UNION)
                }
            }
        }
    }

    private fun icon(ctx: Context, c: Canvas, t: Template, l: Layer.Icon, vars: Map<String, String>, w: Int, h: Int) {
        val id = interpolate(l.icon, vars)
        // a name that is a variable with nothing in it (a tick that is not ticked yet) draws nothing, not the missing-icon square
        if (id.substringAfter(':', id).isEmpty()) return
        val box = l.size * h
        val color = t.color(l.color).let { (it and 0x00FFFFFF) or ((((it ushr 24) * l.alpha).toInt()) shl 24) }
        if (l.style == "sticker" && Stickers.draw(ctx, c, id, l.x * w, l.y * h, box * 1.25f, t.color(l.color), l.alpha)) return
        val finish = JellyStyle.parse(l.style)
        if (finish.key.isNotEmpty() && !id.startsWith("app:") && !id.startsWith("emoji:")) {
            Jelly.draw(ctx, c, id, l.x * w, l.y * h, box, t.color(l.color), finish, l.alpha, l.weight)
            return
        }
        if (id.startsWith("app:")) { Icons.drawApp(ctx, c, id.drop(4), l.x * w, l.y * h, box, (255 * l.alpha).toInt()); return }
        if (!Icons.draw(ctx, c, id, l.x * w, l.y * h, box, color, l.weight)) {
            // an icon the catalog no longer has: a small outline square, so the gap is visible and findable
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = box * 0.06f; this.color = color }
            c.drawRoundRect(l.x * w - box / 3, l.y * h - box / 3, l.x * w + box / 3, l.y * h + box / 3, box * .1f, box * .1f, p)
        }
    }

    private fun calendar(ctx: Context, c: Canvas, p: Paint, t: Template, l: Layer.Calendar, w: Int, h: Int) {
        val rect = RectF((l.x - l.w / 2) * w, (l.y - l.h / 2) * h, (l.x + l.w / 2) * w, (l.y + l.h / 2) * h)
        val today = java.time.LocalDate.now()
        val first = java.time.temporal.WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val start = today.withDayOfMonth(1)
        val lead = ((start.dayOfWeek.value - first.value) + 7) % 7
        val weekRows = (lead + today.lengthOfMonth() + 6) / 7
        val lines = weekRows + if (l.weekdays) 1 else 0
        val cw = rect.width() / 7; val ch = rect.height() / lines
        val unit = minOf(cw, ch)
        p.typeface = Assets.typeface(ctx, l.font, t.dir); p.textAlign = Paint.Align.CENTER; p.textSize = unit * 0.46f
        val fm = p.fontMetrics; val base = -(fm.ascent + fm.descent) / 2
        var row = 0
        if (l.weekdays) {
            p.color = t.color(l.color); p.alpha = (110 * l.alpha).toInt()
            for (i in 0 until 7) {
                val d = first.plus(i.toLong())
                c.drawText(d.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()), rect.left + cw * (i + 0.5f), rect.top + ch * 0.5f + base, p)
            }
            row = 1
        }
        for (day in 1..today.lengthOfMonth()) {
            val idx = lead + day - 1
            val cx = rect.left + cw * (idx % 7 + 0.5f); val cy = rect.top + ch * (row + idx / 7 + 0.5f)
            if (day == today.dayOfMonth) {
                p.color = t.color(l.accent); p.alpha = (255 * l.alpha).toInt()
                c.drawCircle(cx, cy, unit * 0.46f, p)
                p.color = t.color(l.onAccent)
            } else p.color = t.color(l.color)
            p.alpha = (255 * l.alpha).toInt()
            c.drawText("$day", cx, cy + base, p)
        }
    }

    private fun ring(c: Canvas, p: Paint, t: Template, l: Layer.Ring, vars: Map<String, String>, w: Int, h: Int) {
        val d = minOf(l.w * w, l.h * h)
        val sw = l.stroke * d
        val cx = l.x * w; val cy = l.y * h
        p.color = t.color(l.color); p.style = Paint.Style.STROKE; p.strokeWidth = sw; p.strokeCap = Paint.Cap.ROUND
        val box = RectF(cx - d / 2 + sw / 2, cy - d / 2 + sw / 2, cx + d / 2 - sw / 2, cy + d / 2 - sw / 2)
        p.alpha = (45 * l.alpha).toInt(); c.drawArc(box, 0f, 360f, false, p); p.alpha = (255 * l.alpha).toInt()
        val pct = (vars[l.value]?.toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
        c.drawArc(box, -90f, 360f * pct / 100f, false, p)
    }

    private fun image(ctx: Context, c: Canvas, p: Paint, t: Template, l: Layer.Image, input: RenderInput, w: Int, h: Int) {
        val rect = RectF((l.x - l.w / 2) * w, (l.y - l.h / 2) * h, (l.x + l.w / 2) * w, (l.y + l.h / 2) * h)
        val rr = l.radius * minOf(rect.width(), rect.height())
        val path = shapePath(l.kind, rect, rr)
        if (l.shadow > 0f) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(l.shadow * h, 0f, l.shadow * h * 0.4f, 0x44000000) }
            c.drawPath(path, sp)
        }
        val file = if (l.src.startsWith("asset:")) l.src else if (l.src.isNotEmpty()) java.io.File(t.dir, l.src).path else if (l.motion == "frames") PhotoChoice.frame(input.photos[l.param], input.phase) else PhotoChoice.pick(input.photos[l.param], l.cycleMin, input.now.timeInMillis)
        if (file == null && l.param.startsWith("sys_") && l.src.isEmpty()) return // nothing playing: no cover, so whatever lies under shows
        val bmp = Assets.photo(file, maxOf(rect.width(), rect.height()).toInt().coerceAtLeast(64), ctx)
        c.save(); c.clipPath(path)
        if (bmp != null) {
            // center-crop to fill, or fit inside the box for a cut-out
            val s = if (l.fit == "contain") minOf(rect.width() / bmp.width, rect.height() / bmp.height) else maxOf(rect.width() / bmp.width, rect.height() / bmp.height)
            val dw = bmp.width * s; val dh = bmp.height * s
            val dst = RectF(rect.centerX() - dw / 2, rect.centerY() - dh / 2, rect.centerX() + dw / 2, rect.centerY() + dh / 2)
            p.alpha = (255 * l.alpha).toInt(); p.isFilterBitmap = true
            if (l.tint != null) p.colorFilter = PorterDuffColorFilter(t.color(l.tint), PorterDuff.Mode.SRC_IN)
            c.drawBitmap(bmp, null, dst, p)
        } else {
            val a = t.palette["accent"] ?: 0xFFB0B0C0.toInt(); val b = t.palette["bg2"] ?: 0xFFE0E0EA.toInt()
            p.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, (a and 0xFFFFFF) or 0xAA000000.toInt(), (b and 0xFFFFFF) or 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(rect, p)
            p.reset(); p.isAntiAlias = true; p.textAlign = Paint.Align.CENTER; p.textSize = minOf(rect.width(), rect.height()) * 0.34f
            p.color = 0xCCFFFFFF.toInt()
            c.drawText("♡", rect.centerX(), rect.centerY() + p.textSize * 0.33f, p)
        }
        c.restore()
        if (l.border != null && l.borderWidth > 0f) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = l.borderWidth * minOf(w, h); color = t.color(l.border) }
            c.drawPath(path, bp)
        }
    }
}
