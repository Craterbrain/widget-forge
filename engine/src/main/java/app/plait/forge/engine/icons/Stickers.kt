package app.plait.forge.engine.icons

import android.content.Context
import android.graphics.*
import android.util.LruCache

/**
 * The sticker look: whatever the icon is (a colour emoji, or any line or solid icon in its colour) gets a thick white die-cut edge and a soft shadow,
 * like a sticker stuck on the widget. Drawn once per icon, colour and size, then cached.
 */
object Stickers {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }

    /** The art: the icon at about 78% of the sticker's square, leaving room for the edge and the shadow. */
    private fun art(ctx: Context, icon: String, color: Int, n: Int): Bitmap? {
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val ok = if (icon.startsWith("app:")) Icons.drawApp(ctx, c, icon.drop(4), n / 2f, n / 2f, n * .78f) else Icons.draw(ctx, c, icon, n / 2f, n / 2f, n * .78f, color or -0x1000000)
        return if (ok) b else null
    }

    @Synchronized fun bitmap(ctx: Context, icon: String, color: Int, n: Int): Bitmap? {
        val key = "$icon@$color@$n"
        cache.get(key)?.let { return it }
        val art = art(ctx, icon, color, n) ?: return null
        val out = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        // shadow: the blurred silhouette, pushed down a little
        val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(n * .03f, BlurMaskFilter.Blur.NORMAL) }
        val off = IntArray(2)
        val mask = art.extractAlpha(sh, off)
        c.drawBitmap(mask, off[0].toFloat() + 0, off[1] + n * .035f, Paint().apply { this.color = 0x55000000 })
        // edge: a white copy of the silhouette stamped all the way round
        val white = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN) }
        val r = n * .035f
        for (i in 0 until 28) { val a = Math.PI * 2 * i / 28; c.drawBitmap(art, (Math.cos(a) * r).toFloat(), (Math.sin(a) * r).toFloat(), white) }
        c.drawBitmap(art, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        mask.recycle(); art.recycle()
        cache.put(key, out)
        return out
    }

    fun draw(ctx: Context, c: Canvas, icon: String, cx: Float, cy: Float, box: Float, color: Int, alpha: Float = 1f): Boolean {
        val n = box.toInt().coerceIn(48, 512)
        val b = bitmap(ctx, icon, color, n) ?: return false
        val r = box / 2
        c.drawBitmap(b, null, RectF(cx - r, cy - r, cx + r, cy + r), Paint(Paint.FILTER_BITMAP_FLAG).apply { this.alpha = (255 * alpha).toInt().coerceIn(0, 255) })
        return true
    }
}
