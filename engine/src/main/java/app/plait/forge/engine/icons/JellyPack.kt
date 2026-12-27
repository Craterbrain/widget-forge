package app.plait.forge.engine.icons

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A whole icon set as jelly: one PNG per glyph, zipped, so it can be shared or used in other apps. */
object JellyPack {
    fun count(ctx: Context, setId: String): Int = Icons.set(ctx, setId)?.names?.size ?: 0

    /**
     * Renders every glyph of [setId] as jelly at [size] px into [out] (a zip: `<set>/<name>.png` plus a README with the source licences).
     * [colors] are used in turn by glyph name, so one colour gives a plain set and several give a mixed one. [progress] gets (done, total);
     * return false from [keepGoing] to stop (the zip is then deleted). Returns the number written.
     */
    fun export(ctx: Context, setId: String, colors: List<Int>, size: Int, out: File, style: JellyStyle, progress: (Int, Int) -> Unit = { _, _ -> }, keepGoing: () -> Boolean = { true }): Int {
        val names = Icons.set(ctx, setId)?.names.orEmpty()
        var done = 0
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            for (name in names) {
                if (!keepGoing()) break
                val id = "$setId:$name"
                val color = colors[(name.hashCode() and 0x7fffffff) % colors.size]
                val b = Jelly.bitmap(ctx, id, color, size, style)
                z.putNextEntry(ZipEntry("$setId/$name.png"))
                b.compress(Bitmap.CompressFormat.PNG, 100, z); z.closeEntry(); b.recycle()
                progress(++done, names.size)
            }
            z.putNextEntry(ZipEntry("README.txt"))
            z.write(("Jelly versions of the \"${Icons.LABELS[setId] ?: setId}\" icon set, made with Widget Forge.\n" +
                "The glyph shapes come from the open icon set named in Widget Forge's Credits; keep its licence with any copy you share.\n").toByteArray())
            z.closeEntry()
        }
        if (!keepGoing()) out.delete()
        return done
    }
}
