package app.plait.forge.engine.theme

import android.content.Context
import android.content.res.Configuration
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.inks
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Material You ("Monet") colours: five tonal families (three accents, two neutrals), each 13 steps from white to black,
 * either the ones Android derived from the wallpaper or ones made here from a seed colour the person picked.
 * Everything that wants to follow the theme (the app, every widget, an imported design) asks this one class.
 */
class Tones(private val fam: List<IntArray>) {
    /** [family] 0..4 = accent1, accent2, accent3, neutral1, neutral2; [tone] 0 (black) .. 100 (white), blended between the 13 steps. */
    fun at(family: Int, tone: Float): Int {
        val t = tone.coerceIn(0f, 100f)
        val f = fam[family]
        // steps run white to black: index 0 is tone 100, index 12 is tone 0 (step 1000)
        val toneAt = TONES
        var i = 0
        while (i < toneAt.size - 2 && t < toneAt[i + 1]) i++
        val hi = toneAt[i]; val lo = toneAt[i + 1]
        val k = ((hi - t) / (hi - lo)).coerceIn(0f, 1f)
        return mixOklab(f[i], f[i + 1], k)
    }

    fun step(family: Int, index: Int) = fam[family][index]

    companion object {
        /** The tone each of the 13 system steps stands for: 0->100, 10->99, 50->95, 100->90 ... 1000->0. */
        val TONES = floatArrayOf(100f, 99f, 95f, 90f, 80f, 70f, 60f, 50f, 40f, 30f, 20f, 10f, 0f)
    }
}

object Monet {
    const val WALLPAPER = "monet"
    const val SEED_PREFIX = "seed:"
    const val A1 = 0; const val A2 = 1; const val A3 = 2; const val N1 = 3; const val N2 = 4

    private val SYSTEM_IDS: List<IntArray> = listOf(
        intArrayOf(android.R.color.system_accent1_0, android.R.color.system_accent1_10, android.R.color.system_accent1_50, android.R.color.system_accent1_100, android.R.color.system_accent1_200, android.R.color.system_accent1_300, android.R.color.system_accent1_400, android.R.color.system_accent1_500, android.R.color.system_accent1_600, android.R.color.system_accent1_700, android.R.color.system_accent1_800, android.R.color.system_accent1_900, android.R.color.system_accent1_1000),   // accent1
        intArrayOf(android.R.color.system_accent2_0, android.R.color.system_accent2_10, android.R.color.system_accent2_50, android.R.color.system_accent2_100, android.R.color.system_accent2_200, android.R.color.system_accent2_300, android.R.color.system_accent2_400, android.R.color.system_accent2_500, android.R.color.system_accent2_600, android.R.color.system_accent2_700, android.R.color.system_accent2_800, android.R.color.system_accent2_900, android.R.color.system_accent2_1000),   // accent2
        intArrayOf(android.R.color.system_accent3_0, android.R.color.system_accent3_10, android.R.color.system_accent3_50, android.R.color.system_accent3_100, android.R.color.system_accent3_200, android.R.color.system_accent3_300, android.R.color.system_accent3_400, android.R.color.system_accent3_500, android.R.color.system_accent3_600, android.R.color.system_accent3_700, android.R.color.system_accent3_800, android.R.color.system_accent3_900, android.R.color.system_accent3_1000),   // accent3
        intArrayOf(android.R.color.system_neutral1_0, android.R.color.system_neutral1_10, android.R.color.system_neutral1_50, android.R.color.system_neutral1_100, android.R.color.system_neutral1_200, android.R.color.system_neutral1_300, android.R.color.system_neutral1_400, android.R.color.system_neutral1_500, android.R.color.system_neutral1_600, android.R.color.system_neutral1_700, android.R.color.system_neutral1_800, android.R.color.system_neutral1_900, android.R.color.system_neutral1_1000),   // neutral1
        intArrayOf(android.R.color.system_neutral2_0, android.R.color.system_neutral2_10, android.R.color.system_neutral2_50, android.R.color.system_neutral2_100, android.R.color.system_neutral2_200, android.R.color.system_neutral2_300, android.R.color.system_neutral2_400, android.R.color.system_neutral2_500, android.R.color.system_neutral2_600, android.R.color.system_neutral2_700, android.R.color.system_neutral2_800, android.R.color.system_neutral2_900, android.R.color.system_neutral2_1000),   // neutral2
    )

    /** The tones Android made from the wallpaper (the phone's own Material You palette). */
    fun system(ctx: Context): Tones = Tones(SYSTEM_IDS.map { row -> IntArray(row.size) { ctx.getColor(row[it]) } })

    fun isDark(ctx: Context) = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** Tones for a [colorway] id: [WALLPAPER] (the system's) or `seed:#rrggbb`; null for an ordinary named colourway. */
    fun tonesFor(ctx: Context, colorway: String?): Tones? = when {
        colorway == WALLPAPER -> system(ctx)
        colorway != null && colorway.startsWith(SEED_PREFIX) -> parseSeed(colorway)?.let { fromSeed(it) }
        else -> null
    }

    fun seedId(argb: Int) = SEED_PREFIX + "#%06x".format(argb and 0xFFFFFF)

    fun parseSeed(id: String): Int? = id.removePrefix(SEED_PREFIX).removePrefix("#").toIntOrNull(16)?.let { it or (0xFF shl 24) }

    /** Five families from one colour: its hue at a lively strength, a quiet cousin, a hue 60 degrees round, and two near-greys with a hint of it. */
    fun fromSeed(seed: Int): Tones {
        val lch = toOklch(seed)
        val hue = lch[2]
        val chroma = lch[1].coerceAtMost(0.14f)
        val specs = listOf(hue to chroma, hue to chroma * 0.35f, (hue + 60f) % 360f to chroma * 0.6f, hue to min(chroma, 0.012f), hue to min(chroma, 0.024f))
        return Tones(specs.map { (h, c) -> IntArray(13) { i -> oklch(toneToL(Tones.TONES[i]), c, h) } })
    }

    /** The six roles every library design uses, filled from the tones for a light or dark phone. */
    fun roles(t: Tones, dark: Boolean): Map<String, Int> = if (!dark) mapOf(
        "bg1" to t.at(A1, 95f), "bg2" to t.at(A1, 84f), "ink" to t.at(A1, 22f), "accent" to t.at(A1, 48f),
        "card" to t.at(N1, 98f), "oncard" to t.at(N1, 14f),
    ) else mapOf(
        "bg1" to t.at(A1, 24f), "bg2" to t.at(A1, 12f), "ink" to t.at(A1, 90f), "accent" to t.at(A1, 72f),
        "card" to t.at(N1, 22f), "oncard" to t.at(N1, 92f),
    )

    /** [tpl] in Monet colours. A design with the six standard roles gets them; a design made of arbitrary colours is recoloured by [Recolor]. */
    fun apply(tpl: Template, t: Tones, dark: Boolean): Template =
        if (tpl.recolor == "auto") tpl.copy(palette = Recolor.palette(tpl, t))
        else tpl.copy(palette = tpl.palette + roles(t, dark))

    /** The tones and mode for [colorway] right now, or null when it is an ordinary colourway. */
    fun resolve(ctx: Context, tpl: Template, colorway: String?): Template? =
        tonesFor(ctx, colorway)?.let { apply(tpl, it, isDark(ctx)) }
}

/**
 * Recolours a design made of arbitrary colours (an imported KWGT widget) into Monet, keeping what made it work:
 * how light each colour is, so text stays readable on whatever it sat on, and which colours were the same hue.
 * Greys go to the neutral tones; the most used hue goes to accent 1, the next to accent 3, then accent 2.
 */
object Recolor {
    /** Chroma under which a colour counts as grey. */
    private const val GREY = 0.035f

    fun palette(tpl: Template, tones: Tones): Map<String, Int> {
        val use = HashMap<String, Int>()
        (tpl.bg.inks() + tpl.layers.flatMap { it.inks() }).forEach { use.merge(it, 1, Int::plus) }
        val originals = tpl.palette // role -> original colour (kept in the template's own palette)
        // group chromatic colours by hue, most used first
        data class C(val role: String, val argb: Int, val lch: FloatArray)
        val all = originals.map { (role, argb) -> C(role, argb, toOklch(argb)) }
        val chromatic = all.filter { it.lch[1] >= GREY }
        val groups = mutableListOf<MutableList<C>>()
        for (c in chromatic.sortedByDescending { use["@" + it.role] ?: 0 }) {
            val g = groups.firstOrNull { grp -> hueDistance(grp.first().lch[2], c.lch[2]) < 30f }
            if (g != null) g += c else groups += mutableListOf(c)
        }
        val familyOf = HashMap<String, Int>()
        val order = intArrayOf(Monet.A1, Monet.A3, Monet.A2)
        groups.forEachIndexed { i, g -> g.forEach { familyOf[it.role] = order[min(i, order.size - 1)] } }
        return all.associate { c ->
            val tone = lToTone(c.lch[0])
            val family = if (c.lch[1] < GREY) Monet.N1 else familyOf[c.role] ?: Monet.A1
            val target = tones.at(family, tone)
            c.role to ((c.argb and 0xFF000000.toInt()) or (target and 0x00FFFFFF)) // keep the original transparency
        }
    }

    private fun hueDistance(a: Float, b: Float): Float { val d = abs(a - b) % 360f; return min(d, 360f - d) }
}

// ---- colour maths (OKLab / OKLCH, Bjorn Ottosson), no library needed ----

private fun toLinear(c: Float) = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
private fun fromLinear(c: Float): Float { val x = c.coerceIn(0f, 1f); return if (x <= 0.0031308f) x * 12.92f else 1.055f * x.pow(1f / 2.4f) - 0.055f }

/** ARGB -> [L, a, b] in OKLab. */
internal fun toOklab(argb: Int): FloatArray {
    val r = toLinear(((argb shr 16) and 255) / 255f); val g = toLinear(((argb shr 8) and 255) / 255f); val b = toLinear((argb and 255) / 255f)
    val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
    val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
    val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
    return floatArrayOf(
        0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s,
        1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s,
        0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s,
    )
}

internal fun toOklch(argb: Int): FloatArray {
    val lab = toOklab(argb)
    val h = Math.toDegrees(atan2(lab[2].toDouble(), lab[1].toDouble())).toFloat().let { if (it < 0) it + 360f else it }
    return floatArrayOf(lab[0], hypot(lab[1], lab[2]), h)
}

private fun fromOklab(L: Float, a: Float, b: Float): FloatArray {
    val l = (L + 0.3963377774f * a + 0.2158037573f * b).let { it * it * it }
    val m = (L - 0.1055613458f * a - 0.0638541728f * b).let { it * it * it }
    val s = (L - 0.0894841775f * a - 1.2914855480f * b).let { it * it * it }
    return floatArrayOf(
        4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s,
        -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s,
        -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s,
    )
}

private fun inGamut(rgb: FloatArray) = rgb.all { it >= -0.0005f && it <= 1.0005f }

/** OKLCH -> opaque ARGB, lowering the chroma until the colour fits on a screen. */
internal fun oklch(L: Float, C: Float, hDeg: Float): Int {
    val h = Math.toRadians(hDeg.toDouble())
    var c = C
    var rgb = fromOklab(L, (c * cos(h)).toFloat(), (c * sin(h)).toFloat())
    var n = 0
    while (!inGamut(rgb) && n++ < 40) { c *= 0.92f; rgb = fromOklab(L, (c * cos(h)).toFloat(), (c * sin(h)).toFloat()) }
    fun ch(v: Float) = (fromLinear(v) * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(rgb[0]) shl 16) or (ch(rgb[1]) shl 8) or ch(rgb[2])
}

/** Material "tone" (CIE L*) to OKLab lightness; and back. */
internal fun toneToL(tone: Float): Float = if (tone > 8f) (tone + 16f) / 116f else cbrt(tone / 903.3f)
internal fun lToTone(L: Float): Float = if (L > 0.1f) (L * 116f - 16f).coerceIn(0f, 100f) else (L * L * L * 903.3f).coerceIn(0f, 100f)

internal fun mixOklab(a: Int, b: Int, k: Float): Int {
    val x = toOklab(a); val y = toOklab(b)
    val L = x[0] + (y[0] - x[0]) * k; val A = x[1] + (y[1] - x[1]) * k; val B = x[2] + (y[2] - x[2]) * k
    val h = Math.toDegrees(atan2(B.toDouble(), A.toDouble())).toFloat()
    return oklch(L, hypot(A, B), h)
}
