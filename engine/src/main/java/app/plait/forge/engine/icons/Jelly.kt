package app.plait.forge.engine.icons

import android.content.Context
import android.graphics.*
import androidx.core.graphics.ColorUtils
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.spec.ShapeKind

/** Catalogue paths, adaptive glyphs and tile shapes all feed the same alpha-mask renderer. */
object Jelly {
    private data class TileKey(val size: Int, val color: Int, val shape: ShapeKind, val finish: Backdrop)
    private val tiles = object : android.util.LruCache<TileKey, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: TileKey, value: Bitmap) = value.byteCount
    }

    private fun tile(key: TileKey): Bitmap {
        tiles.get(key)?.let { return it }
        val n = key.size
        val mask = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val path = CanvasRenderer.shapePath(key.shape, RectF(.1f*n, .1f*n, .9f*n, .9f*n), .22f*n)
        val flat = key.finish == Backdrop.FLAT
        Canvas(mask).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (flat) lighter(key.color, .82f) else Color.WHITE
        })
        val result = if (flat) mask else blob(mask, key.shape.name, vivid(key.color))
        tiles.put(key, result)
        return result
    }

    fun draw(ctx: Context, c: Canvas, glyph: String, cx: Float, cy: Float, box: Float, color: Int,
             style: JellyStyle, alpha: Float = 1f, weight: Float = 1f, glyphMask: Bitmap? = null) {
        val n = box.toInt().coerceIn(32, 640)
        val tiled = style.background != Backdrop.NONE
        val base = color or -0x1000000
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        fun place(bitmap: Bitmap, side: Float) {
            val r = side / 2
            c.drawBitmap(bitmap, null, RectF(cx-r, cy-r, cx+r, cy+r), paint)
        }
        if (alpha < 1f) c.saveLayerAlpha(cx-box/2, cy-box/2, cx+box/2, cy+box/2, (255*alpha).toInt().coerceIn(0,255))
        try {
            if (tiled) place(tile(TileKey(n, base, style.shape, style.background)), box)
            if (glyph.isEmpty() && glyphMask == null) return
            val scale = when {
                !tiled -> 1f
                style.shape == ShapeKind.HEART -> .45f
                style.shape == ShapeKind.RECT -> .67f
                else -> .59f
            }
            val side = box * scale
            val ink = when (style.background) {
                Backdrop.NONE -> base
                Backdrop.FLAT -> shade(base, .72f)
                Backdrop.JELLY -> shade(base, .36f)
            }
            val m = (n * scale).toInt().coerceAtLeast(32)
            val raw = Bitmap.createBitmap(m, m, Bitmap.Config.ARGB_8888)
            val target = Canvas(raw)
            val tint = if (style.glossyGlyph) Color.WHITE else ink
            if (glyphMask != null) {
                val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN) }
                target.drawBitmap(glyphMask, null, RectF(.11f*m, .11f*m, .89f*m, .89f*m), p)
            } else if (!Icons.draw(ctx, target, glyph, m/2f, m/2f, .78f*m, tint, weight * if (style.glossyGlyph) 1.9f else 1f)) {
                raw.recycle()
                return
            }
            val jellyColor = if (tiled) (if (style.pale) lighter(vivid(base), .8f) else shade(vivid(base), .53f)) else vivid(base)
            val result = if (style.glossyGlyph) blob(raw, glyph, jellyColor) else raw
            place(result, side)
            result.recycle()
        } finally {
            if (alpha < 1f) c.restore()
        }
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

    private fun tinted(src: Bitmap, color: Int, dx: Float = 0f, dy: Float = 0f, into: Canvas) {
        into.drawBitmap(src, dx, dy, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        })
    }

    /** Consumes the mask. Only the returned image survives. */
    private fun blob(raw: Bitmap, glyph: String, base: Int): Bitmap {
        val n = raw.width
        val soft = blurred(raw, n * 0.03f)
        val body = thresh(soft, 0.5f); val rim = thresh(soft, 0.2f)
        val heavy = blurred(raw, n * 0.055f)
        val core = thresh(heavy, 0.9f, 10f)
        val deepBlur = blurred(raw, n * 0.12f)
        val inner = thresh(deepBlur, 0.97f, 10f)
        soft.recycle(); heavy.recycle(); deepBlur.recycle(); raw.recycle()
        val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val glow = lighter(base, 0.55f)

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

    private fun hueShift(c: Int, deg: Float): Int { val h = FloatArray(3); Color.colorToHSV(c, h); h[0] = (h[0] + deg + 360f) % 360f; return Color.HSVToColor(h) }

    /** A square bitmap of a jelly icon, for a pinned shortcut or a preview. */
    fun bitmap(ctx: Context, glyph: String, color: Int, size: Int = 288, style: JellyStyle = JellyStyle()): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        draw(ctx, Canvas(b), glyph, size / 2f, size / 2f, size.toFloat(), color, style)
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

}
