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
    enum class Look(val label: String) { ORIGINAL("Original"), GLYPH("Glyph"), BOLD("Bold"), AURORA("Aurora"), INLAY("Inlay"), JELLY("Jelly"), CUSTOM("Custom") }

    class Style(val shape: ShapeKind, val look: Look, val tile: Int, val glyph: Int, val boldTile: Int, val boldGlyph: Int, val jelly: List<Int> = listOf(boldTile), val scale: Float = 1f, val finish: JellyStyle = JellyStyle(), val recipe: IconRecipe = IconRecipe())

    val SHAPES = listOf(ShapeKind.RECT to "Rounded", ShapeKind.ELLIPSE to "Circle", ShapeKind.SCALLOP to "Flower", ShapeKind.HEXAGON to "Hexagon", ShapeKind.HEART to "Heart", ShapeKind.ARCH to "Arch")

    fun render(ctx: Context, pkg: String, style: Style, size: Int = 288): Bitmap? {
        if (style.look == Look.CUSTOM) return IconRecipes.render(ctx, style, null, pkg, size, pkg.hashCode() and Int.MAX_VALUE)
        val d = runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull() ?: return null
        // an app with no themed (monochrome) layer would be a blob once flattened to one colour: use a clean glyph for what it is, when we can tell
        if (style.look != Look.ORIGINAL && !hasThemedLayer(d)) {
            val label = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("")
            GlyphGuess.guess(pkg, label)?.let { return renderGlyph(ctx, it, style, size, pkg.hashCode() and 0x7fffffff) }
        }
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
            Look.CUSTOM -> {}
            Look.JELLY -> {
                // each app gets one of the palette's colours, always the same one
                val color = style.jelly[(pkg.hashCode() and 0x7fffffff) % style.jelly.size]
                val mask = glyph(d, Color.WHITE, size)
                Jelly.draw(ctx, c, "", size / 2f, size / 2f, size.toFloat(), color,
                    style.finish.copy(shape = style.shape), glyphMask = mask)
                mask?.recycle()
                // Legacy apps have no separable foreground. Keep their identifying artwork.
                if (mask == null) draw(d, c, size * .29f, size * .29f, size * .71f, size * .71f, 1f)
            }
            Look.GLYPH, Look.BOLD, Look.AURORA, Look.INLAY -> {
                val bold = style.look == Look.BOLD
                drawTile(c, style, size, shape)
                c.save()
                c.clipPath(shape)
                val zoom = style.scale * when (style.shape) {
                    ShapeKind.HEART -> .73f
                    ShapeKind.RECT -> 1f
                    else -> .9f
                }
                c.scale(zoom, zoom, size / 2f, size / 2f)
                val glyph = glyph(d, if (bold) style.boldGlyph else style.glyph, (size * 0.56f).toInt())
                if (glyph != null) c.drawBitmap(glyph, (size - glyph.width) / 2f, (size - glyph.height) / 2f, null)
                else { // an icon with no glyph to lift out: the original, smaller, on the tile
                    draw(d, c, size * .24f, size * .24f, size * .76f, size * .76f, 1f)
                }
                c.restore()
            }
        }
        return bmp
    }

    /** Native, inferred and user-selected glyphs share the same tile artwork. */
    private fun drawTile(c: Canvas, style: Style, size: Int, shape: Path = CanvasRenderer.shapePath(
        style.shape, RectF(size * .04f, size * .04f, size * .96f, size * .96f), size * .26f
    )) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val bold = style.look == Look.BOLD
        p.color = if (bold) style.boldTile else style.tile
        if (style.look == Look.AURORA) {
            p.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(style.tile, style.jelly.last(), style.tile), null, Shader.TileMode.CLAMP)
        }
        c.drawPath(shape, p)
        if (style.look == Look.INLAY) {
            c.save()
            c.clipPath(shape)
            p.color = style.glyph
            p.style = Paint.Style.STROKE
            p.strokeWidth = size * .036f
            c.drawPath(shape, p)
            c.save()
            c.scale(.90f, .90f, size / 2f, size / 2f)
            p.strokeWidth = size * .012f
            c.drawPath(shape, p)
            c.restore()
            c.restore()
        }
    }

    /** A catalogue glyph the person chose for an app, on the style's tile (or as a jelly glyph), instead of lifting the app's own. */
    fun renderGlyph(ctx: Context, glyph: String, style: Style, size: Int = 288, pick: Int = 0): Bitmap {
        if (style.look == Look.CUSTOM) return IconRecipes.render(ctx, style, glyph, null, size, pick)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        if (glyph.startsWith("emoji:")) {
            // a colour emoji keeps its own colours, set on the style's tile (a jelly tile for the jelly look)
            if (style.look == Look.JELLY) Jelly.draw(ctx, c, "", size / 2f, size / 2f, size.toFloat(), style.jelly[pick % style.jelly.size],
                style.finish.copy(glossyGlyph = false, background = if (style.finish.background == Backdrop.NONE) Backdrop.JELLY else style.finish.background, shape = style.shape))
            else drawTile(c, style, size)
            Icons.draw(ctx, c, glyph, size / 2f, size / 2f, size * .62f * style.scale, -1)
            return bmp
        }
        if (style.look == Look.JELLY) { Jelly.draw(ctx, c, glyph, size / 2f, size / 2f, size.toFloat(), style.jelly[pick % style.jelly.size], style.finish.copy(shape = style.shape)); return bmp }
        val bold = style.look == Look.BOLD
        drawTile(c, style, size)
        Icons.draw(ctx, c, glyph, size / 2f, size / 2f, size * 0.52f * style.scale, if (bold) style.boldGlyph else style.glyph)
        return bmp
    }

    /** A picture the person chose, cropped to a square ([zoom] 1 and up, [dx] and [dy] -1..1 move the window) and cut to the style's shape. */
    fun renderPhoto(src: Bitmap, zoom: Float, dx: Float, dy: Float, style: Style, size: Int = 288): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val side = minOf(src.width, src.height) / zoom.coerceAtLeast(1f)
        val left = (src.width - side) / 2 + dx.coerceIn(-1f, 1f) * (src.width - side) / 2
        val top = (src.height - side) / 2 + dy.coerceIn(-1f, 1f) * (src.height - side) / 2
        c.clipPath(CanvasRenderer.shapePath(style.shape, RectF(size * 0.04f, size * 0.04f, size * 0.96f, size * 0.96f), size * 0.26f))
        c.drawBitmap(src, Rect(left.toInt(), top.toInt(), (left + side).toInt(), (top + side).toInt()), RectF(size * 0.04f, size * 0.04f, size * 0.96f, size * 0.96f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return bmp
    }

    private fun draw(d: Drawable, c: Canvas, l: Float, t: Float, r: Float, b: Float, grow: Float) {
        val cx = (l + r) / 2; val cy = (t + b) / 2; val hw = (r - l) / 2 * grow; val hh = (b - t) / 2 * grow
        d.setBounds((cx - hw).toInt(), (cy - hh).toInt(), (cx + hw).toInt(), (cy + hh).toInt()); d.draw(c)
    }

    internal fun hasThemedLayer(d: Drawable) = d is AdaptiveIconDrawable && android.os.Build.VERSION.SDK_INT >= 33 && d.monochrome != null

    /** The app's glyph as a single colour: its themed monochrome layer, or the shape of its adaptive foreground. Null if it has neither. */
    fun glyph(d: Drawable, color: Int, px: Int): Bitmap? {
        if (d !is AdaptiveIconDrawable) return null
        val layer = (if (android.os.Build.VERSION.SDK_INT >= 33) d.monochrome else null) ?: d.foreground ?: return null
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
