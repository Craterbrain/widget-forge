package app.plait.forge.engine.icons

import android.content.Context
import android.graphics.*
import androidx.core.graphics.ColorUtils
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.spec.ShapeKind

/**
 * Jelly icons: a glossy, squishy candy tile in one colour with a glyph from the catalogue on it. Everything is derived from that one
 * colour (a Monet tone, a role in the design's palette), so a recolour or a new wallpaper changes the whole icon.
 *
 * Layers, bottom to top: soft drop shadow, body gradient (light top to deep bottom), dark inner edge for thickness, bounce light at the
 * bottom, glossy highlight on top, then the glyph with its own shadow and a brighter top half.
 */
object Jelly {
    /** Draws a jelly tile of [box] px centred at ([cx], [cy]); [glyph] is a catalogue id (`set:name`), or [glyphMask] an app's glyph as a white-on-clear bitmap; neither gives a plain tile. */
    fun drawTile(ctx: Context, c: Canvas, glyph: String, cx: Float, cy: Float, box: Float, color: Int, shape: ShapeKind = ShapeKind.RECT, alpha: Float = 1f, weight: Float = 1f, glyphMask: Bitmap? = null) {
        val a = ((color ushr 24) * alpha).toInt().coerceIn(0, 255)
        val base = vivid(color or (0xFF shl 24))
        val body = box * 0.86f // leave room for the shadow
        val half = body / 2
        val r = RectF(cx - half, cy - half - box * 0.02f, cx + half, cy + half - box * 0.02f)
        val path = CanvasRenderer.shapePath(shape, r, body * 0.36f)
        val layer = c.saveLayerAlpha(cx - box / 2, cy - box / 2, cx + box / 2, cy + box / 2, a)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        val deep = shade(base, 0.62f); val glow = lighter(base, 0.45f)
        // light passing through: a wide, soft shadow in the jelly's own colour, not grey
        p.color = ColorUtils.setAlphaComponent(deep, 120)
        p.maskFilter = BlurMaskFilter(box * 0.07f, BlurMaskFilter.Blur.NORMAL)
        c.save(); c.translate(0f, box * 0.05f); c.drawPath(path, p); c.restore()
        p.maskFilter = null

        // body: translucent, so the middle glows and the edge is the deepest, most saturated part
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(lighter(base, 0.18f), base, shade(base, 0.86f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p); p.shader = null

        c.save(); c.clipPath(path)
        // deep, saturated edge, blurred wide so there is no line, just depth
        p.style = Paint.Style.STROKE; p.strokeWidth = box * 0.2f
        p.color = ColorUtils.setAlphaComponent(deep, 175)
        p.maskFilter = BlurMaskFilter(box * 0.1f, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(path, p)
        p.style = Paint.Style.FILL; p.maskFilter = null
        // the glowing core: light scattering inside, strongest low in the body
        p.shader = RadialGradient(cx, r.top + body * 0.62f, body * 0.52f, intArrayOf(ColorUtils.setAlphaComponent(glow, 215), ColorUtils.setAlphaComponent(glow, 70), Color.TRANSPARENT), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(r, p); p.shader = null
        // a soft, wide sheen on top: blurred, low contrast
        val g = RectF(r.left + body * 0.12f, r.top + body * 0.06f, r.right - body * 0.12f, r.top + body * 0.42f)
        p.shader = LinearGradient(0f, g.top, 0f, g.bottom, ColorUtils.setAlphaComponent(Color.WHITE, 120), ColorUtils.setAlphaComponent(Color.WHITE, 0), Shader.TileMode.CLAMP)
        p.maskFilter = BlurMaskFilter(body * 0.035f, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(g, body * 0.25f, body * 0.25f, p); p.shader = null
        // one small soft glint, not a hard dot
        p.color = ColorUtils.setAlphaComponent(Color.WHITE, 190)
        p.maskFilter = BlurMaskFilter(body * 0.018f, BlurMaskFilter.Blur.NORMAL)
        c.drawOval(RectF(r.left + body * 0.2f, r.top + body * 0.1f, r.left + body * 0.34f, r.top + body * 0.16f), p)
        p.maskFilter = null
        c.restore()

        if (glyphMask != null) drawMask(c, glyphMask, cx, r.centerY() + body * 0.01f, body * 0.5f, base)
        else if (glyph.isNotEmpty()) drawGlyph(ctx, c, glyph, cx, r.centerY() + body * 0.01f, body * 0.5f, base, weight)
        c.restoreToCount(layer)
    }

    private fun drawGlyph(ctx: Context, c: Canvas, glyph: String, cx: Float, cy: Float, g: Float, base: Int, weight: Float) {
        val side = (g * 1.5f).toInt().coerceAtLeast(8)
        val mask = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        if (!Icons.draw(ctx, Canvas(mask), glyph, side / 2f, side / 2f, g, Color.WHITE, weight * 1.25f)) { mask.recycle(); return }
        drawMask(c, mask, cx, cy, g, base)
        mask.recycle()
    }

    /** [mask]'s shape, scaled to about [g] px, as the jelly glyph. */
    private fun drawMask(c: Canvas, src: Bitmap, cx: Float, cy: Float, g: Float, base: Int) {
        val side = (g * 1.5f).toInt().coerceAtLeast(8)
        val mask = if (src.width == side) src else Bitmap.createScaledBitmap(src, side, side, true)
        val left = cx - side / 2f; val top = cy - side / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // the glyph's shadow, deep and soft
        p.colorFilter = PorterDuffColorFilter(ColorUtils.setAlphaComponent(shade(base, 0.45f), 120), PorterDuff.Mode.SRC_IN)
        p.maskFilter = BlurMaskFilter(g * 0.07f, BlurMaskFilter.Blur.NORMAL)
        c.drawBitmap(mask, left, top + g * 0.05f, p)
        // the glyph: pale tint of the colour, brighter in its top half
        p.maskFilter = null
        p.colorFilter = PorterDuffColorFilter(ColorUtils.setAlphaComponent(mix(base, Color.WHITE, 0.78f), 240), PorterDuff.Mode.SRC_IN)
        c.drawBitmap(mask, left, top, p)
        // brighter towards the top, fading out smoothly
        val sl = c.saveLayer(left, top, left + side, top + side, null)
        p.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
        c.drawBitmap(mask, left, top, p)
        val fade = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, top, 0f, top + side * 0.7f, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        c.drawRect(left, top, left + side, top + side, fade)
        c.restoreToCount(sl)
        if (mask !== src) mask.recycle()
    }

    /**
     * The glyph itself as a piece of jelly (no tile): bloated and rounded like a poured sweet, a clear pale rim around a saturated body,
     * a lighter glowing core, sharp highlights along the upper-left edges, a few air bubbles and a coloured shadow. Draws into a square of [box] px at ([cx], [cy]).
     * Give a catalogue [glyph] id or a white-on-clear [glyphMask] (an app's glyph).
     */
    fun draw(ctx: Context, c: Canvas, glyph: String, cx: Float, cy: Float, box: Float, color: Int, shape: ShapeKind = ShapeKind.RECT, alpha: Float = 1f, weight: Float = 1f, glyphMask: Bitmap? = null) {
        val n = box.toInt().coerceAtLeast(16)
        val b = blob(ctx, glyph, glyphMask, vivid(color or (0xFF shl 24)), n, weight) ?: return
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { this.alpha = (alpha * 255).toInt().coerceIn(0, 255) }
        c.drawBitmap(b, null, RectF(cx - box / 2, cy - box / 2, cx + box / 2, cy + box / 2), p)
        b.recycle()
    }

    private fun thresh(src: Bitmap, cutoff: Float, k: Float = 16f): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val m = ColorMatrix(floatArrayOf(0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, k, (0.5f - k * cutoff) * 255f))
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
        return out
    }

    /** [src]'s alpha blurred by about [r] px (three box passes, near Gaussian); the result is white with that alpha. (A mask filter does nothing when drawing a bitmap.) */
    private fun blurred(src: Bitmap, r: Float): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        var a = FloatArray(w * h) { (px[it] ushr 24) / 255f }
        var t = FloatArray(w * h)
        val k = maxOf(1, (r * 0.55f).toInt())
        repeat(3) {
            for (y in 0 until h) { // horizontal
                var sum = 0f; val row = y * w
                for (x in -k..k) sum += a[row + x.coerceIn(0, w - 1)]
                for (x in 0 until w) { t[row + x] = sum / (2 * k + 1); sum += a[row + (x + k + 1).coerceAtMost(w - 1)] - a[row + (x - k).coerceAtLeast(0)] }
            }
            for (x in 0 until w) { // vertical
                var sum = 0f
                for (y in -k..k) sum += t[y.coerceIn(0, h - 1) * w + x]
                for (y in 0 until h) { a[y * w + x] = sum / (2 * k + 1); sum += t[(y + k + 1).coerceAtMost(h - 1) * w + x] - t[(y - k).coerceAtLeast(0) * w + x] }
            }
        }
        for (i in px.indices) px[i] = ((a[i] * 255f).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun tinted(src: Bitmap, color: Int, dx: Float = 0f, dy: Float = 0f, into: Canvas, mode: PorterDuff.Mode? = null) {
        into.drawBitmap(src, dx, dy, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        })
    }

    private fun blob(ctx: Context, glyph: String, glyphMask: Bitmap?, base: Int, n: Int, weight: Float): Bitmap? {
        val g = n * 0.78f
        val raw = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        if (glyphMask != null) Canvas(raw).drawBitmap(glyphMask, null, RectF((n - g) / 2, (n - g) / 2, (n + g) / 2, (n + g) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        else if (!Icons.draw(ctx, Canvas(raw), glyph, n / 2f, n / 2f, g, Color.WHITE, weight * 1.9f)) { raw.recycle(); return null }
        val wob = wobble(raw, glyph.hashCode()); raw.recycle()
        val soft = blurred(wob, n * 0.03f)
        val body = thresh(soft, 0.5f); val rim = thresh(soft, 0.2f)
        val heavy = blurred(wob, n * 0.055f)
        val core = thresh(heavy, 0.9f, 10f)
        val deepBlur = blurred(wob, n * 0.12f)
        val inner = thresh(deepBlur, 0.97f, 10f)
        soft.recycle(); heavy.recycle(); deepBlur.recycle(); wob.recycle()
        val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val deep = shade(base, 0.7f); val glow = lighter(base, 0.55f)

        // the coloured shadow it casts
        val sh = blurred(rim, n * 0.025f)
        tinted(sh, ColorUtils.setAlphaComponent(shade(base, 0.85f), 105), n * 0.025f, n * 0.04f, c); sh.recycle()
        // clear pale rim: the meniscus around the sweet
        tinted(rim, ColorUtils.setAlphaComponent(lighter(base, 0.62f), 120), 0f, 0f, c)
        // body: deep colour, a touch warmer towards the bottom
        val bodyLayer = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val bc = Canvas(bodyLayer)
        val top = hueShift(shade(base, 0.82f), -6f); val bot = hueShift(base, 14f)
        bc.drawRect(0f, 0f, n.toFloat(), n.toFloat(), Paint().apply { shader = LinearGradient(0f, n * 0.15f, 0f, n * 0.85f, top, bot, Shader.TileMode.CLAMP) })
        bc.drawBitmap(body, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        c.drawBitmap(bodyLayer, 0f, 0f, null); bodyLayer.recycle()
        // inside the saturated edge, a lighter glowing core
        val glowCore = blurred(inner, n * 0.05f)
        tinted(glowCore, ColorUtils.setAlphaComponent(glow, 235), 0f, n * 0.015f, c); glowCore.recycle()
        // sharp highlights hugging the upper-left edge of the core (and a faint one on the lower right)
        val cut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
        val spec = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val sc = Canvas(spec)
        sc.drawBitmap(core, 0f, 0f, null); sc.drawBitmap(core, n * 0.022f, n * 0.026f, cut)
        c.drawBitmap(spec, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = PorterDuffColorFilter(ColorUtils.setAlphaComponent(Color.WHITE, 240), PorterDuff.Mode.SRC_IN) })
        val spec2 = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val s2 = Canvas(spec2)
        s2.drawBitmap(core, 0f, 0f, null); s2.drawBitmap(core, -n * 0.02f, -n * 0.022f, cut)
        c.drawBitmap(spec2, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = PorterDuffColorFilter(ColorUtils.setAlphaComponent(lighter(base, 0.75f), 150), PorterDuff.Mode.SRC_IN) })
        spec.recycle(); spec2.recycle()
        // air bubbles trapped inside (same ones every time for the same icon)
        val rnd = java.util.Random((glyph.hashCode() * 31 + n).toLong()); val bp = Paint(Paint.ANTI_ALIAS_FLAG)
        var placed = 0; var tries = 0
        while (placed < 9 && tries++ < 200) {
            val x = (rnd.nextFloat() * 0.6f + 0.2f) * n; val y = (rnd.nextFloat() * 0.6f + 0.2f) * n
            if (body.getPixel(x.toInt(), y.toInt()) ushr 24 < 200) continue
            val r = n * (0.006f + rnd.nextFloat() * 0.009f)
            bp.style = Paint.Style.FILL; bp.color = ColorUtils.setAlphaComponent(Color.WHITE, 70); c.drawCircle(x, y, r, bp)
            bp.style = Paint.Style.STROKE; bp.strokeWidth = r * 0.45f; bp.color = ColorUtils.setAlphaComponent(Color.WHITE, 190); c.drawCircle(x, y, r, bp)
            placed++
        }
        body.recycle(); rim.recycle(); core.recycle(); inner.recycle()
        return out
    }

    /** A little wobble: the picture pushed about by slow waves, so the edge is slightly uneven like poured jelly. Same waves for the same icon. */
    private fun wobble(src: Bitmap, seed: Int): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val r = java.util.Random(seed.toLong())
        val amp = w * 0.011f
        val fx = 2.2f + r.nextFloat() * 1.6f; val fy = 2.2f + r.nextFloat() * 1.6f
        val p1 = r.nextFloat() * 6.28f; val p2 = r.nextFloat() * 6.28f; val p3 = r.nextFloat() * 6.28f; val p4 = r.nextFloat() * 6.28f
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val u = x / w.toFloat() * 6.2832f; val v = y / h.toFloat() * 6.2832f
            val dx = amp * (Math.sin((fx * v + p1).toDouble()) + 0.5 * Math.sin((fx * 2.3f * u + p2).toDouble())).toFloat()
            val dy = amp * (Math.sin((fy * u + p3).toDouble()) + 0.5 * Math.sin((fy * 2.1f * v + p4).toDouble())).toFloat()
            out[y * w + x] = px[(y + dy.toInt()).coerceIn(0, h - 1) * w + (x + dx.toInt()).coerceIn(0, w - 1)]
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun hueShift(c: Int, deg: Float): Int { val h = FloatArray(3); Color.colorToHSV(c, h); h[0] = (h[0] + deg + 360f) % 360f; return Color.HSVToColor(h) }

    /** A square bitmap of a jelly icon, for a pinned shortcut or a preview. */
    fun bitmap(ctx: Context, glyph: String, color: Int, size: Int = 288, shape: ShapeKind = ShapeKind.RECT, tile: Boolean = false): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (tile) drawTile(ctx, Canvas(b), glyph, size / 2f, size / 2f, size.toFloat(), color, shape) else draw(ctx, Canvas(b), glyph, size / 2f, size / 2f, size.toFloat(), color, shape)
        return b
    }

    /** Jelly is juicy: push the saturation up (greys stay grey-ish) and keep it from going dark or washed out. */
    private fun vivid(c: Int): Int {
        val hsv = FloatArray(3); Color.colorToHSV(c, hsv)
        hsv[1] = (hsv[1] * 1.9f + 0.05f).coerceAtMost(0.95f); hsv[2] = hsv[2].coerceIn(0.72f, 0.98f)
        return Color.HSVToColor(hsv)
    }

    /** Same hue, deeper and richer (not greyer): value down by [f], saturation up. */
    private fun shade(c: Int, f: Float): Int { val h = FloatArray(3); Color.colorToHSV(c, h); h[1] = (h[1] * 1.15f).coerceAtMost(1f); h[2] *= f; return Color.HSVToColor(h) }
    /** Same hue, lighter and softer: towards white by [t] but keeping some of the colour. */
    private fun lighter(c: Int, t: Float): Int { val h = FloatArray(3); Color.colorToHSV(c, h); h[1] = h[1] * (1f - t * 0.75f); h[2] = h[2] + (1f - h[2]) * t; return Color.HSVToColor(h) }

    private fun mix(a: Int, b: Int, t: Float) = ColorUtils.blendARGB(a, b, t)
}
