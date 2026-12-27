package app.plait.forge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.util.UUID

/** Photos the person picked, copied into the app so nothing depends on the picker's URI staying valid. */
object Photos {
    private fun dir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }

    /** Copy [uri] to a downsized JPEG (long side at most 1600 px) and return its path; null if it cannot be read. */
    fun import(ctx: Context, uri: Uri): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!
        val out = File(dir(ctx), UUID.randomUUID().toString().take(10) + ".jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        out.path
    }.getOrNull()

    /**
     * A GIF becomes [frames] still pictures (evenly spaced through the loop, long side at most 480 px, transparency kept), returned as their paths joined with `|`;
     * a widget loops them. Null if [uri] is not an animated GIF.
     */
    fun importGif(ctx: Context, uri: Uri, frames: Int = 8): String? = runCatching {
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        if (bytes.size < 6 || String(bytes, 0, 3) != "GIF") return null
        @Suppress("DEPRECATION") val mv = android.graphics.Movie.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val dur = mv.duration()
        if (dur <= 0 || mv.width() <= 0) return null
        val scale = minOf(1f, 480f / maxOf(mv.width(), mv.height()))
        val id = UUID.randomUUID().toString().take(8)
        (0 until frames).map { i ->
            mv.setTime((i.toLong() * dur / frames).toInt())
            val bmp = Bitmap.createBitmap((mv.width() * scale).toInt().coerceAtLeast(1), (mv.height() * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp); c.scale(scale, scale); mv.draw(c, 0f, 0f)
            val f = File(dir(ctx), "gif_${id}_$i.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }; f.path
        }.joinToString("|")
    }.getOrNull()

    /** Save a downloaded photo (bytes of any image format) as a downsized JPEG in [folder] and return its path; null if it is not a readable image. */
    fun saveBytes(ctx: Context, bytes: ByteArray, folder: String = "photos"): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })!!
        val dir = (if (folder == "photos") dir(ctx) else File(ctx.cacheDir, folder).apply { mkdirs() })
        val out = File(dir, UUID.randomUUID().toString().take(10) + ".jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        out.path
    }.getOrNull()

    /** Remove the photos an instance owns. Called when its widget is deleted. */
    fun deleteFor(i: Instance) = i.values.values.flatMap { it.split("|") }.filter { it.contains("/photos/") || it.contains("/sounds/") }.forEach { File(it).delete() }
}
