package app.plait.forge.engine.icons

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils
import app.plait.forge.engine.render.Assets
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.spec.ShapeKind

/** What lies behind the glyph of an icon. */
enum class Bg(val label: String) { NONE("None"), FLAT("Flat"), JELLY("Jelly"), GLASS("Glass"), GRADIENT("Gradient"), PATTERN("Pattern") }

/** How the glyph itself is painted on top. */
enum class Finish(val label: String) { JELLY("Jelly"), FLAT("Solid"), PALE("Pale"), ORIGINAL("Original colours") }

/**
 * The two halves of an icon, chosen separately: a background and a glyph finish. [pattern] is a picture for the Pattern background
 * (`asset:wallpapers/forge_*.jpg` or a photo file). Any glyph (any icon set, an emoji, an app's own) can be set on any background.
 */
data class IconRecipe(val bg: Bg = Bg.JELLY, val finish: Finish = Finish.JELLY, val pattern: String = "", val emoji: Boolean = false)

object IconRecipes {
    /** Draws one icon: [glyph] is a catalogue id (`phosphor-fill:heart`, `emoji:red-heart`); with none, the app [pkg]'s own glyph is used. */
    fun render(ctx: Context, style: IconMaker.Style, glyph: String?, pkg: String?, size: Int, pick: Int = 0): Bitmap {
        val r = style.recipe
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        // one colour per icon (the set's, or the icon's own): the palette's extra tones come out muddy on flat tiles
        val accent = (style.jelly.firstOrNull() ?: style.boldTile) or -0x1000000
        // colourful glyphs (emoji, an app's own icon) need a pale tile to read on; the accent then becomes its rim
        val soft = r.finish == Finish.ORIGINAL && (r.bg == Bg.FLAT || r.bg == Bg.JELLY || r.bg == Bg.GRADIENT)
        val base = if (soft) ColorUtils.blendARGB(accent, Color.WHITE, .72f) else accent
        val second = shiftHue(base, 38f)
        val rect = RectF(size * .04f, size * .04f, size * .96f, size * .96f)
        val shape = CanvasRenderer.shapePath(style.shape, rect, size * .26f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var behind = ColorUtils.calculateLuminance(base).toFloat()
        var bg = r.bg
        if (bg == Bg.PATTERN) {
            val img = r.pattern.takeIf { it.isNotBlank() }?.let { Assets.photo(it, size, ctx) }
            if (img == null) bg = Bg.FLAT else {
                c.save(); c.clipPath(shape)
                val s = maxOf(rect.width() / img.width, rect.height() / img.height); val dw = img.width * s; val dh = img.height * s
                c.drawBitmap(img, null, RectF(rect.centerX() - dw / 2, rect.centerY() - dh / 2, rect.centerX() + dw / 2, rect.centerY() + dh / 2), Paint(Paint.FILTER_BITMAP_FLAG))
                c.restore()
                behind = averageLuminance(img)
                p.style = Paint.Style.STROKE; p.strokeWidth = size * .02f; p.color = 0xCCFFFFFF.toInt(); c.drawPath(shape, p)
            }
        }
        when (bg) {
            Bg.NONE, Bg.PATTERN -> {}
            Bg.FLAT -> { p.color = base; c.drawPath(shape, p) }
            Bg.JELLY -> Jelly.draw(ctx, c, "", size / 2f, size / 2f, size.toFloat(), base, JellyStyle(false, Backdrop.JELLY, style.shape))
            Bg.GLASS -> {
                p.color = ColorUtils.setAlphaComponent(base, 120); c.drawPath(shape, p)
                p.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), intArrayOf(0x88FFFFFF.toInt(), 0x00FFFFFF, 0x44FFFFFF), null, Shader.TileMode.CLAMP); c.drawPath(shape, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = size * .02f; p.color = 0xCCFFFFFF.toInt(); c.drawPath(shape, p)
                behind = .3f // a tinted glass tile reads dark enough for light glyphs on any wallpaper
            }
            Bg.GRADIENT -> { p.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), base, second, Shader.TileMode.CLAMP); c.drawPath(shape, p); p.shader = null; behind = ColorUtils.calculateLuminance(ColorUtils.blendARGB(base, second, .5f)).toFloat() }
        }
        if (soft) { p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeWidth = size * .035f; p.color = accent; c.drawPath(shape, p) }
        val tiled = bg != Bg.NONE
        val box = size * style.scale * if (!tiled) .86f else if (style.shape == ShapeKind.HEART) .42f else .58f
        glyph(ctx, c, style, r.finish, glyph, pkg, size / 2f, size / 2f + if (style.shape == ShapeKind.HEART && tiled) size * -.02f else 0f, box, base, behind, tiled)
        return bmp
    }

    private fun glyph(ctx: Context, c: Canvas, style: IconMaker.Style, finish: Finish, id0: String?, pkg: String?, cx: Float, cy: Float, box: Float, base: Int, behind: Float, tiled: Boolean) {
        var id = id0; var mask: Bitmap? = null; var app: Drawable? = null
        if (id == null && pkg != null) {
            app = runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull()
            val themed = app?.let { IconMaker.hasThemedLayer(it) } == true
            if (themed) mask = IconMaker.glyph(app!!, Color.WHITE, box.toInt().coerceAtLeast(32))
            else {
                val label = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("")
                id = GlyphGuess.guess(pkg, label)?.let { g -> if (style.recipe.emoji) GlyphGuess.emoji(g) ?: g else g }
                if (id == null) mask = app?.let { IconMaker.glyph(it, Color.WHITE, box.toInt().coerceAtLeast(32)) }
            }
        }
        val emoji = id?.startsWith("emoji:") == true
        val ownArt = finish == Finish.ORIGINAL && id0 == null && app != null
        val dark = behind > .5f
        val ink = if (dark) ColorUtils.blendARGB(base, Color.BLACK, .72f) else Color.WHITE
        when {
            emoji -> Icons.draw(ctx, c, id!!, cx, cy, box * 1.05f, -1)
            ownArt -> {
                // the app's own coloured icon, as the launcher would show it
                app!!.setBounds((cx - box / 2).toInt(), (cy - box / 2).toInt(), (cx + box / 2).toInt(), (cy + box / 2).toInt()); app.draw(c)
            }
            finish == Finish.JELLY -> Jelly.draw(ctx, c, id ?: "", cx, cy, box, base, JellyStyle(true, Backdrop.NONE, style.shape, pale = tiled && !dark), glyphMask = mask)
            else -> {
                // pale is nearly white, which would vanish on a light background: there it takes a deeper shade of the colour
                val colour = if (finish == Finish.PALE) (if (behind > .6f) ColorUtils.blendARGB(base, Color.BLACK, .25f) else ColorUtils.blendARGB(Color.WHITE, base, .12f)) else ink
                if (mask != null) c.drawBitmap(mask, null, RectF(cx - box / 2, cy - box / 2, cx + box / 2, cy + box / 2), Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(colour, PorterDuff.Mode.SRC_IN) })
                else if (id != null) Icons.draw(ctx, c, id, cx, cy, box, colour)
            }
        }
        mask?.recycle()
    }

    private fun shiftHue(c: Int, deg: Float): Int { val h = FloatArray(3); Color.colorToHSV(c, h); h[0] = (h[0] + deg) % 360f; h[2] = (h[2] + .08f).coerceAtMost(1f); return Color.HSVToColor(h) }

    private fun averageLuminance(b: Bitmap): Float {
        val s = Bitmap.createScaledBitmap(b, 8, 8, true); var sum = 0.0
        for (y in 0 until 8) for (x in 0 until 8) sum += ColorUtils.calculateLuminance(s.getPixel(x, y))
        s.recycle(); return (sum / 64).toFloat()
    }
}
