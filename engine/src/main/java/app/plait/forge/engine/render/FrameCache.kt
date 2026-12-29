package app.plait.forge.engine.render

import android.graphics.Bitmap
import android.util.LruCache
import app.plait.forge.engine.data.DataSources
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.TemplateJson
import java.security.MessageDigest

/**
 * Animated designs are drawn as a set of frames the launcher loops by itself. Drawing them is cheap, but handing 10 MB of pictures to the launcher on every update is not,
 * and for most updates nothing that shows has changed. So: the frame set for a design is built once and kept ([frames]), and [signature] says whether what a widget
 * shows has changed at all, so the caller can skip sending the same widget again.
 */
internal object FrameCache {
    private val sets = object : LruCache<String, List<Bitmap>>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: List<Bitmap>) = value.distinct().sumOf { it.byteCount } // equal frames are one picture
    }

    /** The frames for [key], built by [build] the first time. A cached set is shared, never changed and never recycled. */
    fun frames(key: String, build: () -> List<Bitmap>): List<Bitmap> = synchronized(sets) { sets.get(key) } ?: build().also { synchronized(sets) { sets.put(key, it) } }

    fun clear() = synchronized(sets) { sets.evictAll() }

    /**
     * A fingerprint of everything that decides how a widget looks and what its taps do: the design (with its colors), the sizes, the values of the variables it names,
     * the pictures it uses (and when they changed), the date, and the minute if a clock is drawn into the picture. Equal fingerprints mean equal widgets.
     */
    fun signature(t: Template, input: RenderInput, sizes: List<android.util.SizeF>): String = signatureFor(t, input, sizes.map { it.width to it.height })

    /** The same from plain width and height pairs (dp), which needs no Android classes. */
    fun signatureFor(t: Template, input: RenderInput, sizes: List<Pair<Float, Float>>): String {
        val md = MessageDigest.getInstance("SHA-1")
        fun add(s: String) { md.update(s.toByteArray()); md.update(0) }
        add(TemplateJson.toJson(t)); add(t.dir.orEmpty())
        sizes.forEach { add("${it.first}x${it.second}") }
        DataSources.variablesUsed(t).sorted().forEach { add(it + "=" + input.vars[it]) }
        t.params.forEach { add(it.id + "=" + input.vars[it.id]) }
        add("anim=" + t.animatingNow(input.vars))
        input.photos.toSortedMap().forEach { (k, v) -> add("$k=$v@" + runCatching { java.io.File(v).lastModified() }.getOrDefault(0L)) }
        val now = input.now
        // a slideshow shows another photo as time passes
        t.layers.filterIsInstance<app.plait.forge.engine.spec.Layer.Image>().filter { it.cycleMin > 0 }.forEach { add("slide ${it.param}=" + now.timeInMillis / (it.cycleMin * 60_000L)) }
        add("day=" + now.get(java.util.Calendar.YEAR) + "/" + now.get(java.util.Calendar.DAY_OF_YEAR))
        if (t.ticksEveryMinute) add("minute=" + now.get(java.util.Calendar.HOUR_OF_DAY) + ":" + now.get(java.util.Calendar.MINUTE))
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
