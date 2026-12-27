package app.plait.forge.engine.render

import android.graphics.*
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A 3D colour lookup table (a `.cube` file, the format colourists and photo apps share). */
class Lut(val size: Int, private val data: FloatArray) {
    /** The colour [c] (ARGB) looked up in the table, blended trilinearly; alpha is kept. */
    fun map(c: Int): Int {
        val r = ((c shr 16) and 255) / 255f * (size - 1); val g = ((c shr 8) and 255) / 255f * (size - 1); val b = (c and 255) / 255f * (size - 1)
        val r0 = r.toInt().coerceAtMost(size - 2); val g0 = g.toInt().coerceAtMost(size - 2); val b0 = b.toInt().coerceAtMost(size - 2)
        val fr = r - r0; val fg = g - g0; val fb = b - b0
        var oR = 0f; var oG = 0f; var oB = 0f
        for (dr in 0..1) for (dg in 0..1) for (db in 0..1) {
            val w = (if (dr == 1) fr else 1 - fr) * (if (dg == 1) fg else 1 - fg) * (if (db == 1) fb else 1 - fb)
            if (w == 0f) continue
            val i = ((b0 + db) * size * size + (g0 + dg) * size + (r0 + dr)) * 3 // .cube lists red fastest
            oR += data[i] * w; oG += data[i + 1] * w; oB += data[i + 2] * w
        }
        return (c and 0xFF000000.toInt()) or ((oR * 255f + .5f).toInt().coerceIn(0, 255) shl 16) or ((oG * 255f + .5f).toInt().coerceIn(0, 255) shl 8) or (oB * 255f + .5f).toInt().coerceIn(0, 255)
    }

    companion object {
        /** Reads an Adobe/Resolve `.cube` 3D table; null for a 1D table, a broken file, or a size over 65. */
        fun parse(text: String): Lut? {
            var size = 0; val v = ArrayList<Float>()
            var dom0 = 0f; var dom1 = 1f
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                when {
                    line.startsWith("LUT_3D_SIZE") -> size = line.substringAfter("LUT_3D_SIZE").trim().toIntOrNull() ?: return null
                    line.startsWith("LUT_1D_SIZE") -> return null
                    line.startsWith("DOMAIN_MIN") -> dom0 = line.split(Regex("\\s+")).getOrNull(1)?.toFloatOrNull() ?: 0f
                    line.startsWith("DOMAIN_MAX") -> dom1 = line.split(Regex("\\s+")).getOrNull(1)?.toFloatOrNull() ?: 1f
                    line[0].isLetter() -> {}
                    else -> { val p = line.split(Regex("\\s+")); if (p.size >= 3) { for (i in 0..2) v += p[i].toFloatOrNull() ?: return null } }
                }
            }
            if (size < 2 || size > 65 || v.size != size * size * size * 3) return null
            val span = (dom1 - dom0).takeIf { it > 0f } ?: 1f
            return Lut(size, FloatArray(v.size) { ((v[it] - dom0) / span).coerceIn(0f, 1f) })
        }
    }
}

/**
 * Photo looks: colour matrices with an optional soft glow, vignette and grain, the way camera apps do it. The look is blended with the original by [strength],
 * so every look can be turned down. Imported `.cube` tables are applied the same way.
 */
object PhotoFilters {
    class Look(val id: String, val label: String)
    val LOOKS = listOf(
        Look("original", "Original"), Look("rosy", "Rosy"), Look("vintage", "Vintage"), Look("film", "Film"), Look("warm", "Warm"), Look("cool", "Cool"),
        Look("fade", "Fade"), Look("dreamy", "Dreamy"), Look("y2k", "Y2K"), Look("sunset", "Sunset"), Look("mono", "Mono"), Look("noir", "Noir"),
    )

    private fun cm(vararg v: Float) = ColorMatrix(v)
    private fun sat(s: Float) = ColorMatrix().apply { setSaturation(s) }
    private fun contrast(c: Float, b: Float = 0f): ColorMatrix { val t = (1f - c) / 2f * 255f + b; return cm(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f) }
    private fun tint(r: Float, g: Float, b: Float, add: Float = 0f) = cm(r, 0f, 0f, 0f, add, 0f, g, 0f, 0f, add, 0f, 0f, b, 0f, add, 0f, 0f, 0f, 1f, 0f)
    private fun then(vararg m: ColorMatrix) = ColorMatrix().also { out -> m.forEach { out.postConcat(it) } }

    private fun matrix(id: String): ColorMatrix? = when (id) {
        "rosy" -> then(sat(1.1f), tint(1.08f, .96f, 1.02f, 6f), contrast(.96f, 8f))
        "vintage" -> then(sat(.75f), tint(1.1f, 1f, .82f, 8f), contrast(.92f, 6f))
        "film" -> then(sat(.9f), tint(1.02f, 1.04f, .96f, 0f), contrast(1.14f, -4f))
        "warm" -> then(sat(1.08f), tint(1.1f, 1f, .88f, 0f))
        "cool" -> then(sat(1.05f), tint(.9f, 1f, 1.12f, 0f))
        "fade" -> then(sat(.8f), contrast(.78f, 26f))
        "dreamy" -> then(sat(1.15f), contrast(.92f, 14f), tint(1.03f, 1f, 1.06f, 3f))
        "y2k" -> then(sat(1.5f), contrast(1.12f), tint(1.06f, .94f, 1.14f, 0f))
        "sunset" -> then(sat(1.2f), tint(1.16f, .96f, .84f, 4f), contrast(1.04f))
        "mono" -> then(sat(0f), contrast(.95f, 8f))
        "noir" -> then(sat(0f), contrast(1.35f, -16f))
        else -> null
    }

    /** [src] with the look [id] at [strength] 0..1. A new bitmap; [src] is untouched. */
    fun apply(src: Bitmap, id: String, strength: Float = 1f, lut: Lut? = null): Bitmap {
        val a = strength.coerceIn(0f, 1f)
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        if (id == "original" && lut == null) return out
        val w = out.width; val h = out.height
        val c = Canvas(out)
        if (lut != null) {
            val px = IntArray(w * h); out.getPixels(px, 0, w, 0, 0, w, h)
            val orig = if (a < 1f) px.copyOf() else null
            for (i in px.indices) px[i] = lut.map(px[i])
            if (orig != null) for (i in px.indices) px[i] = androidx.core.graphics.ColorUtils.blendARGB(orig[i], px[i], a)
            out.setPixels(px, 0, w, 0, 0, w, h)
            return out
        }
        val m = matrix(id)
        if (m != null) {
            val tmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(tmp).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
            c.drawBitmap(src, 0f, 0f, null)
            c.drawBitmap(tmp, 0f, 0f, Paint().apply { alpha = (a * 255).toInt() }); tmp.recycle()
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (id) {
            "dreamy" -> { // a soft glow: a blurred, brightened copy screened on top
                val s = Bitmap.createScaledBitmap(out, max(1, w / 8), max(1, h / 8), true)
                val big = Bitmap.createScaledBitmap(s, w, h, true); s.recycle()
                p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN); p.alpha = (a * 110).toInt()
                c.drawBitmap(big, 0f, 0f, p); big.recycle(); p.xfermode = null
            }
            "vintage", "film", "noir", "fade" -> vignette(c, w, h, p, a * if (id == "noir") .55f else .35f)
        }
        if (id == "vintage" || id == "film") grain(out, a * .05f)
        return out
    }

    private fun vignette(c: Canvas, w: Int, h: Int, p: Paint, amount: Float) {
        val r = sqrt((w * w + h * h).toDouble()).toFloat() / 2
        p.shader = RadialGradient(w / 2f, h / 2f, r, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb((amount * 255).toInt(), 0, 0, 0)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
    }

    private fun grain(b: Bitmap, amount: Float) {
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        val rnd = java.util.Random(7); val k = (amount * 255).toInt()
        for (i in px.indices) {
            val n = (rnd.nextInt(2 * k + 1) - k); val p = px[i]
            px[i] = (p and 0xFF000000.toInt()) or (min(255, max(0, ((p shr 16) and 255) + n)) shl 16) or (min(255, max(0, ((p shr 8) and 255) + n)) shl 8) or min(255, max(0, (p and 255) + n))
        }
        b.setPixels(px, 0, w, 0, 0, w, h)
    }
}
