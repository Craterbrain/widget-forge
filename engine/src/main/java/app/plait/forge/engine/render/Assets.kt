package app.plait.forge.engine.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.util.LruCache
import app.plait.forge.engine.spec.Fonts
import java.io.File

/** Typefaces and photos, cached. */
object Assets {
    private val faces = HashMap<String, Typeface>()

    @Synchronized fun typeface(ctx: Context, face: String, dir: String? = null): Typeface =
        faces.getOrPut(if (face.startsWith("file:")) "$dir/$face" else face) {
            if (face.startsWith("file:")) return@getOrPut runCatching { Typeface.createFromFile(File(dir, face.drop(5))) }.getOrDefault(Typeface.DEFAULT)
            if (PhoneFonts.isPhone(face)) return@getOrPut PhoneFonts.typeface(face) ?: Typeface.DEFAULT
            Fonts.systemFamily(face)?.let { Typeface.create(it, Typeface.NORMAL) }
                ?: runCatching { ctx.resources.getFont(FaceLayouts.font(face)) }.getOrDefault(Typeface.DEFAULT)
        }

    private val photos = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** A photo from [path] no larger than about [maxEdge] px on its long side; null if it is missing or broken. */
    fun photo(path: String?, maxEdge: Int, ctx: Context? = null): Bitmap? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("asset:")) return assetPhoto(ctx ?: return null, path.drop(6), maxEdge)
        val f = File(path)
        if (!f.isFile) return null
        val key = "$path@${f.lastModified()}@$maxEdge"
        photos.get(key)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        photos.put(key, bmp)
        return bmp
    }

    /** A picture that ships in the app's assets (the bundled artworks). */
    private fun assetPhoto(ctx: Context, name: String, maxEdge: Int): Bitmap? {
        val key = "asset:$name@$maxEdge"
        photos.get(key)?.let { return it }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { ctx.assets.open(name).use { BitmapFactory.decodeStream(it, null, bounds) } }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val bmp = runCatching { ctx.assets.open(name).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } }.getOrNull() ?: return null
        photos.put(key, bmp)
        return bmp
    }
}
