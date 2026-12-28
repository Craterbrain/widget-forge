package app.plait.forge.engine.spec

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.floor

/**
 * Animation as a few building blocks, not a list of effects. A layer's `anim` says how its properties move over one loop of the widget's frames,
 * and how many staggered copies of it there are:
 *
 * ```
 * "anim": {
 *   "repeat": 8,                                  // copies of this layer, each a share of a cycle behind the last (default 1)
 *   "step":   {"x": 0.02, "y": 0, "rotate": 10},  // each copy is moved this much more than the one before (optional)
 *   "jitter": {"x": 0.3, "y": 0.2, "seed": 7},    // each copy is scattered by up to this much, the same way every time (optional)
 *   "tracks": [ {"p": "dy", "from": 0, "to": 0.48, "ease": "in"}, {"p": "alpha", "from": 0.2, "to": 1} ]
 * }
 * ```
 *
 * A track moves one property from `from` to `to` over a cycle. `p` is one of: `dx`, `dy` (added to the layer's position, canvas fractions),
 * `rotate` (degrees added), `scale` (multiplies its size), `sx`, `sy` (multiply a shape's or picture's width or height), `alpha` (multiplies its opacity).
 * `ease` shapes the cycle: `linear` (default), `in` (slow then fast: things coming toward you), `in3` (more so), `out` (fast then slow), `inout` (smooth).
 * `mode` is `loop` (from to `to`, then straight back to `from`) or `bounce` (to `to` and smoothly back, always seamless). `cycles` is how many cycles fit one
 * loop of the frames (default 1/repeat for identical copies, which makes a staggered set loop with no seam; 1 when step or jitter make the copies differ); `phase` (0 to 1) starts it part-way.
 *
 * `pause` (0 to 0.9, default 0) is the share of the whole loop the animation rests at the end, in its starting pose, before it plays again: a shine that sweeps
 * every few seconds, a bell that rings and waits. The loop is a fixed number of frames, so a pause is frames that do not change (they cost nothing extra to store).
 *
 * Pure data and math: no Android, so it is tested on the JVM and an AI reply can be checked against it ([check]).
 */
object Anim {
    /** The layer's `motion` string carries an animation as `anim:` followed by this JSON, so every layer type that can move keeps one field. */
    const val PREFIX = "anim:"
    const val MAX_REPEAT = 24
    const val MAX_TRACKS = 6
    const val MAX_PAUSE = 0.9f
    /** Copies drawn for a whole design are capped (a frame is drawn on a phone, 12 to 24 times). */
    const val MAX_COPIES = 120

    val PROPS = setOf("dx", "dy", "rotate", "scale", "sx", "sy", "alpha")
    val EASES = setOf("linear", "in", "in3", "out", "inout")
    private val MODES = setOf("loop", "bounce")

    class Track(val p: String, val from: Float, val to: Float, val ease: String, val bounce: Boolean, val cycles: Float?, val phase: Float)
    class Spec(val repeat: Int, val step: FloatArray, val jitter: FloatArray, val seed: Int, val tracks: List<Track>, val pause: Float = 0f) {
        /** The time the animation itself has reached at loop time [t]: it plays over the first part of the loop and rests (in its starting pose) for the last [pause] of it. */
        fun clock(t: Float): Float = if (pause <= 0f) t else if (t < 1f - pause) t / (1f - pause) else 0f

        /** Copies that sit in different places (step, jitter) each keep their own place, so each completes whole cycles; identical copies share the work, a 1/repeat share each. */
        val varied: Boolean get() = step.any { it != 0f } || jitter.any { it != 0f }
        val defaultCycles: Float get() = if (varied) 1f else 1f / repeat
    }

    private val cache = object : java.util.LinkedHashMap<String, Spec?>(32, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Spec?>?) = size > 64 }

    fun isAnim(motion: String) = motion.startsWith(PREFIX)

    /** The parsed `anim:` motion, or null if it is not one or is unreadable (the layer then stands still). Cached: a frame is drawn many times a second. */
    fun parse(motion: String): Spec? = if (!isAnim(motion)) null else synchronized(cache) {
        cache.getOrPut(motion) { runCatching { read(JSONObject(motion.drop(PREFIX.length))) }.getOrNull() }
    }

    private fun read(o: JSONObject): Spec {
        val step = o.optJSONObject("step"); val jit = o.optJSONObject("jitter")
        val tracks = o.optJSONArray("tracks")
        return Spec(
            o.optInt("repeat", 1).coerceIn(1, MAX_REPEAT),
            floatArrayOf(step?.optDouble("x", 0.0)?.toFloat() ?: 0f, step?.optDouble("y", 0.0)?.toFloat() ?: 0f, step?.optDouble("rotate", 0.0)?.toFloat() ?: 0f),
            floatArrayOf(jit?.optDouble("x", 0.0)?.toFloat() ?: 0f, jit?.optDouble("y", 0.0)?.toFloat() ?: 0f),
            jit?.optInt("seed", 0) ?: 0,
            (0 until minOf(tracks?.length() ?: 0, MAX_TRACKS)).mapNotNull { i ->
                val t = tracks!!.optJSONObject(i) ?: return@mapNotNull null
                val p = t.optString("p").takeIf { it in PROPS } ?: return@mapNotNull null
                Track(p, t.optDouble("from", 0.0).toFloat(), t.optDouble("to", 1.0).toFloat(), t.optString("ease", "linear").takeIf { it in EASES } ?: "linear",
                    t.optString("mode", "loop") == "bounce", if (t.has("cycles")) t.optDouble("cycles", 1.0).toFloat() else null, t.optDouble("phase", 0.0).toFloat())
            },
            o.optDouble("pause", 0.0).toFloat().coerceIn(0f, MAX_PAUSE),
        )
    }

    fun ease(name: String, u: Float): Float = when (name) {
        "in" -> u * u
        "in3" -> u * u * u
        "out" -> 1f - (1f - u) * (1f - u)
        "inout" -> u * u * (3f - 2f * u)
        else -> u
    }

    private fun frac(v: Float): Float = v - floor(v)

    /** Where a track stands at [t] (0 up to 1, the position in the loop) for copy [i] of [n]: its value. [defaultCycles] applies when the track names none. */
    fun value(tr: Track, t: Float, i: Int, n: Int, defaultCycles: Float = 1f / n): Float {
        val cycles = tr.cycles ?: defaultCycles
        val pt = frac(t * cycles + tr.phase + i.toFloat() / n)
        val u = if (tr.bounce) 1f - abs(2f * pt - 1f) else pt
        return tr.from + (tr.to - tr.from) * ease(tr.ease, u)
    }

    /** A fixed pseudo-random number in -1..1 for a copy: the same scatter every frame and every time. */
    internal fun noise(seed: Int, i: Int, k: Int): Float {
        var h = seed * 73856093 xor (i + 1) * 19349663 xor (k + 1) * 83492791
        h = h xor (h ushr 13); h *= 0x5bd1e995; h = h xor (h ushr 15)
        return ((h and 0xFFFF) / 32767.5f) - 1f
    }

    /** The layer as it is at [t], as one picture per copy. A layer with no readable animation comes back unchanged. */
    fun expand(l: Layer, t: Float): List<Layer> {
        val s = parse(l.motion) ?: return listOf(l)
        val at = s.clock(t)
        return (0 until s.repeat).map { i -> frame(l, s, at, i) }
    }

    private fun frame(l0: Layer, s: Spec, t: Float, i: Int): Layer {
        var dx = s.step[0] * i + s.jitter[0] * noise(s.seed, i, 0)
        var dy = s.step[1] * i + s.jitter[1] * noise(s.seed, i, 1)
        var rot = s.step[2] * i
        var scale = 1f; var sx = 1f; var sy = 1f; var alpha = 1f
        for (tr in s.tracks) {
            val v = value(tr, t, i, s.repeat, s.defaultCycles)
            when (tr.p) { "dx" -> dx += v; "dy" -> dy += v; "rotate" -> rot += v; "scale" -> scale *= v; "sx" -> sx *= v; "sy" -> sy *= v; "alpha" -> alpha *= v }
        }
        val a = alpha.coerceIn(0f, 1f)
        return when (l0) {
            is Layer.Text -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, size = l0.size * scale, alpha = l0.alpha * a, motion = "")
            is Layer.Icon -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, size = l0.size * scale, alpha = l0.alpha * a, motion = "")
            is Layer.Shape -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, w = l0.w * scale * sx, h = l0.h * scale * sy, alpha = l0.alpha * a, motion = "")
            is Layer.Image -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, w = l0.w * scale * sx, h = l0.h * scale * sy, alpha = l0.alpha * a, motion = "")
            else -> l0
        }
    }

    // ---- loops must close ----

    private class Look(val x: Float, val y: Float, val w: Float, val h: Float, val rot: Float, val a: Float)

    /** Where a layer shows and how, or null if it cannot be seen (fully see-through, nothing of it, or entirely off the widget). */
    private fun look(l: Layer): Look? {
        val (w, h) = when (l) { is Layer.Shape -> l.w to l.h; is Layer.Image -> l.w to l.h; is Layer.Text -> l.size * 4 to l.size; is Layer.Icon -> l.size to l.size; else -> 0f to 0f }
        if (l.alpha <= 0.01f || w <= 0.0005f || h <= 0.0005f) return null
        if (l.x + w / 2 < 0f || l.x - w / 2 > 1f || l.y + h / 2 < 0f || l.y - h / 2 > 1f) return null
        return Look(l.x, l.y, w, h, l.rotate, l.alpha)
    }

    private fun visible(l: Layer, t: Float) = expand(l, t).mapNotNull { look(it) }.sortedWith(compareBy({ it.y }, { it.x }, { it.a }))

    /**
     * Does the loop close? The picture just before the end of the loop must flow into the picture at the start: the same things in the same places.
     * A layer that is hidden at the seam (faded out, shrunk to nothing, or off the widget) may come back there; one that is showing may not jump.
     * Returns what is wrong in a sentence an AI can act on, or null. Named motions (`bob`, `swim`...) are checked by [checkNamedMotion].
     */
    fun seamless(l: Layer): String? {
        if (parse(l.motion) == null) return null
        val s = parse(l.motion)!!
        // the animation plays over the first part of the loop and then rests in its starting pose, so the seam to test is where it stops playing
        val end = visible(l, 1f - s.pause - 1e-4f); val start = visible(l, 0f)
        val same = end.size == start.size && end.zip(start).all { (e, s) ->
            Math.abs(e.x - s.x) < .01f && Math.abs(e.y - s.y) < .01f && Math.abs(e.w - s.w) < .01f * maxOf(1f, e.w) && Math.abs(e.h - s.h) < .01f * maxOf(1f, e.h) && Math.abs(e.rot - s.rot) < 1f && Math.abs(e.a - s.a) < .03f
        }
        return if (same) null else "anim: the loop does not close, so the picture would jump when it starts over. Make the end match the start: use mode bounce, or fade a looping layer in from alpha 0 and out to alpha 0 (or move it off the widget), and leave cycles unset when there are copies (the app then picks the one that closes)."
    }

    /** A named motion loops without a jump unless it travels or turns a fractional number of times in one loop. */
    fun checkNamedMotion(motion: String): String? {
        val name = motion.substringBefore(':').substringBefore('@')
        val k = motion.substringAfter(':', "").substringBefore('@').toFloatOrNull()
        if (name in setOf("swim", "swimr", "rise", "fall", "spin") && k != null && k != Math.rint(k.toDouble()).toFloat()) return "motion $name: the amount must be a whole number, or the loop would jump at its end."
        return null
    }

    /** Number of pictures a layer becomes (1 for anything without copies). */
    fun copies(l: Layer): Int = parse(l.motion)?.repeat ?: 1

    /**
     * Checks the `anim` object of an AI reply and returns what is wrong, or null. [type] is the layer's type: text and icons have no width or height of their own.
     */
    fun check(o: JSONObject, type: String): String? {
        val allowed = setOf("repeat", "step", "jitter", "tracks", "pause")
        o.keys().forEach { if (it !in allowed) return "anim: unsupported field '$it'." }
        if (o.has("repeat") && o.optInt("repeat", 0) !in 1..MAX_REPEAT) return "anim: repeat must be a whole number from 1 to $MAX_REPEAT."
        for ((name, keys) in listOf("step" to setOf("x", "y", "rotate"), "jitter" to setOf("x", "y", "seed"))) {
            val m = o.optJSONObject(name) ?: if (o.has(name)) return "anim: $name must be an object." else continue
            m.keys().forEach { if (it !in keys) return "anim: unsupported $name field '$it'." }
        }
        if (o.has("pause") && o.optDouble("pause", -1.0) !in 0.0..MAX_PAUSE.toDouble()) return "anim: pause must be between 0 and $MAX_PAUSE (a share of the whole loop)."
        val tracks = o.optJSONArray("tracks") ?: return "anim: add a tracks list."
        if (tracks.length() !in 1..MAX_TRACKS) return "anim: use 1 to $MAX_TRACKS tracks."
        val seen = HashSet<String>()
        for (i in 0 until tracks.length()) {
            val t = tracks.optJSONObject(i) ?: return "anim: track ${i + 1} must be an object."
            t.keys().forEach { if (it !in setOf("p", "from", "to", "ease", "mode", "cycles", "phase")) return "anim: unsupported track field '$it'." }
            val p = t.optString("p")
            if (p !in PROPS) return "anim: track property must be one of ${PROPS.joinToString()}."
            if ((p == "sx" || p == "sy") && type !in setOf("rect", "ellipse", "triangle", "rtriangle", "heart", "scallop", "arch", "hexagon", "image")) return "anim: $p only works on shapes."
            if (!seen.add(p)) return "anim: one track per property ($p twice)."
            if (!t.has("from") || !t.has("to")) return "anim: every track needs from and to."
            val from = t.optDouble("from", Double.NaN); val to = t.optDouble("to", Double.NaN)
            if (from.isNaN() || to.isNaN() || abs(from) > 10 || abs(to) > 10) return "anim: from and to must be numbers between -10 and 10."
            if ((p == "alpha" || p == "scale" || p == "sx" || p == "sy") && (from < 0 || to < 0)) return "anim: $p cannot be negative."
            if (t.has("ease") && t.optString("ease") !in EASES) return "anim: ease must be one of ${EASES.joinToString()}."
            if (t.has("mode") && t.optString("mode") !in MODES) return "anim: mode must be loop or bounce."
            if (t.has("cycles") && t.optDouble("cycles", 0.0) !in 0.01..24.0) return "anim: cycles must be between 0.01 and 24."
            if (t.has("phase") && t.optDouble("phase", -1.0) !in 0.0..1.0) return "anim: phase must be between 0 and 1."
        }
        return null
    }
}
