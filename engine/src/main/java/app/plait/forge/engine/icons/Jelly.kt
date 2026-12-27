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
    fun draw(ctx: Context, c: Canvas, glyph: String, cx: Float, cy: Float, box: Float, color: Int, shape: ShapeKind = ShapeKind.RECT, alpha: Float = 1f, weight: Float = 1f, glyphMask: Bitmap? = null) {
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

    /** A square bitmap of a jelly icon, for a pinned shortcut or a preview. */
    fun bitmap(ctx: Context, glyph: String, color: Int, size: Int = 288, shape: ShapeKind = ShapeKind.RECT): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        draw(ctx, Canvas(b), glyph, size / 2f, size / 2f, size.toFloat(), color, shape)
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
