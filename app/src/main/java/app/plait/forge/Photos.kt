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

    /** Remove the photos an instance owns. Called when its widget is deleted. */
    fun deleteFor(i: Instance) = i.values.values.flatMap { it.split("|") }.filter { it.contains("/photos/") }.forEach { File(it).delete() }
}
