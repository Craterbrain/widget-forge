package app.plait.forge.engine.icons

import android.content.Context
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.spec.ShapeKind

/**
 * Makes a replacement icon for an installed app, for a pinned home-screen shortcut (this is the "icon pack" that works on every launcher).
 *
 * Looks: [Look.ORIGINAL] the app's own icon clipped to the shape; [Look.GLYPH] its glyph as one colour on a tile, taken from the app's themed (monochrome)
 * layer when it has one, else from the silhouette of its foreground; [Look.BOLD] the same glyph in the tile's contrast colour on a strong tile.
 */
object IconMaker {
    enum class Look(val label: String) { ORIGINAL("Original"), GLYPH("Glyph"), BOLD("Bold"), JELLY("Jelly") }

    class Style(val shape: ShapeKind, val look: Look, val tile: Int, val glyph: Int, val boldTile: Int, val boldGlyph: Int, val jelly: List<Int> = listOf(boldTile))

    val SHAPES = listOf(ShapeKind.RECT to "Rounded", ShapeKind.ELLIPSE to "Circle", ShapeKind.SCALLOP to "Flower", ShapeKind.HEXAGON to "Hexagon", ShapeKind.HEART to "Heart", ShapeKind.ARCH to "Arch")

    fun render(ctx: Context, pkg: String, style: Style, size: Int = 288): Bitmap? {
        val d = runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull() ?: return null
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val box = RectF(size * 0.04f, size * 0.04f, size * 0.96f, size * 0.96f)
        val shape = CanvasRenderer.shapePath(style.shape, box, size * 0.26f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style.look) {
            Look.ORIGINAL -> {
                c.save(); c.clipPath(shape)
                // an adaptive icon is drawn larger than its window, so fill the box to avoid a ring of tile colour
                p.color = style.tile; c.drawPath(shape, p)
                draw(d, c, size * 0.04f, size * 0.04f, size * 0.96f, size * 0.96f, 1.18f)
                c.restore()
            }
            Look.JELLY -> {
                // each app gets one of the palette's colours, always the same one
                val color = style.jelly[(pkg.hashCode() and 0x7fffffff) % style.jelly.size]
                val mask = glyph(d, Color.WHITE, (size * 0.5f).toInt())?.let { Bitmap.createScaledBitmap(it, (size * 0.75f).toInt(), (size * 0.75f).toInt(), true) }
                if (mask != null) Jelly.draw(ctx, c, "", size / 2f, size / 2f, size.toFloat(), color, style.shape, glyphMask = mask)
                else { // no glyph to lift out: the app's own icon on a jelly tile, smaller
                    Jelly.drawTile(ctx, c, "", size / 2f, size / 2f, size.toFloat(), color, style.shape)
                    c.save(); c.clipPath(CanvasRenderer.shapePath(style.shape, RectF(size * 0.28f, size * 0.28f, size * 0.72f, size * 0.72f), size * 0.12f)); draw(d, c, size * 0.28f, size * 0.28f, size * 0.72f, size * 0.72f, 1f); c.restore()
                }
            }
            Look.GLYPH, Look.BOLD -> {
                val bold = style.look == Look.BOLD
                p.color = if (bold) style.boldTile else style.tile; c.drawPath(shape, p)
                val glyph = glyph(d, if (bold) style.boldGlyph else style.glyph, (size * 0.56f).toInt())
                if (glyph != null) c.drawBitmap(glyph, (size - glyph.width) / 2f, (size - glyph.height) / 2f, null)
                else { // an icon with no glyph to lift out: the original, smaller, on the tile
                    c.save(); c.clipPath(shape); draw(d, c, size * 0.2f, size * 0.2f, size * 0.8f, size * 0.8f, 1f); c.restore()
                }
            }
        }
        return bmp
    }

    private fun draw(d: Drawable, c: Canvas, l: Float, t: Float, r: Float, b: Float, grow: Float) {
        val cx = (l + r) / 2; val cy = (t + b) / 2; val hw = (r - l) / 2 * grow; val hh = (b - t) / 2 * grow
        d.setBounds((cx - hw).toInt(), (cy - hh).toInt(), (cx + hw).toInt(), (cy + hh).toInt()); d.draw(c)
    }

    /** The app's glyph as a single colour: its themed monochrome layer, or the shape of its adaptive foreground. Null if it has neither. */
    fun glyph(d: Drawable, color: Int, px: Int): Bitmap? {
        if (d !is AdaptiveIconDrawable) return null
        val layer = d.monochrome ?: d.foreground ?: return null
        // an adaptive layer is 108 dp with the visible window in the middle 72 dp, so draw it larger than the target and crop to that window
        val full = (px * 108f / 72f).toInt()
        val src = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888)
        layer.setBounds(0, 0, full, full); layer.draw(Canvas(src))
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val m = (full - px) / 2
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) }
        Canvas(out).drawBitmap(src, Rect(m, m, m + px, m + px), Rect(0, 0, px, px), p)
        src.recycle()
        // a layer with nothing visible, or one that is a solid block, is no glyph
        val a = IntArray(px * px); out.getPixels(a, 0, px, 0, 0, px, px)
        val opaque = a.count { it ushr 24 > 40 }
        return if (opaque < px * px * 0.02 || opaque > px * px * 0.9) null else out
    }
}
