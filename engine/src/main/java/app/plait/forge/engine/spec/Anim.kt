package app.plait.forge.engine.spec

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.floor

/** One property moving over a loop. See [Anim]. */
data class AnimTrack(
    val p: String, val from: Float, val to: Float, val ease: String = "linear",
    /** Go to [to] and smoothly back (always closes), instead of jumping from [to] back to [from]. */
    val bounce: Boolean = false,
    /** Cycles per loop; null means the default that closes the loop (see [AnimSpec.defaultCycles]). */
    val cycles: Float? = null, val phase: Float = 0f,
)

/** The animation of one layer: tracks over a loop, staggered copies and a rest. Typed and comparable (equal specs give equal pictures). See [Anim]. */
data class AnimSpec(
    val repeat: Int = 1,
    val stepX: Float = 0f, val stepY: Float = 0f, val stepRotate: Float = 0f,
    val jitterX: Float = 0f, val jitterY: Float = 0f, val seed: Int = 0,
    val tracks: List<AnimTrack> = emptyList(),
    val pause: Float = 0f,
) {
    /** Copies that sit in different places (step, jitter) each keep their own place, so each completes whole cycles; identical copies share the work, a 1/[repeat] share each. */
    val varied: Boolean get() = stepX != 0f || stepY != 0f || stepRotate != 0f || jitterX != 0f || jitterY != 0f
    val defaultCycles: Float get() = if (varied) 1f else 1f / repeat

    /** The time the animation itself has reached at loop time [t]: it plays over the first part of the loop and rests (in its starting pose) for the last [pause] of it. */
    fun clock(t: Float): Float = if (pause <= 0f) t else if (t < 1f - pause) t / (1f - pause) else 0f
}

/**
 * Animation as a few building blocks, not a list of effects. A layer's `anim` says how its properties move over one loop of the widget's frames,
 * and how many staggered copies of it there are:
 *
 * ```
 * "anim": {
 *   "repeat": 8,                                  // copies of this layer, each a share of a cycle behind the last (default 1)
 *   "step":   {"x": 0.02, "y": 0, "rotate": 10},  // each copy is moved this much more than the one before (optional)
 *   "jitter": {"x": 0.3, "y": 0.2, "seed": 7},    // each copy is scattered by up to this much, the same way every time (optional)
 *   "tracks": [ {"p": "dy", "from": 0, "to": 0.48, "ease": "in"}, {"p": "alpha", "from": 0.2, "to": 1} ],
 *   "pause":  0.5                                 // share of the loop it rests at the end (0 to 0.9, optional)
 * }
 * ```
 *
 * A track moves one property from `from` to `to` over a cycle. `p` is one of: `dx`, `dy` (added to the layer's position, canvas fractions),
 * `rotate` (degrees added), `scale` (multiplies its size), `sx`, `sy` (multiply a shape's or picture's width or height), `alpha` (multiplies its opacity).
 * `ease` shapes the cycle: `linear` (default), `in` (slow then fast: things coming toward you), `in3` (more so), `out` (fast then slow), `inout` (smooth).
 * `mode` is `loop` (from `from` to `to`, then straight back to `from`) or `bounce` (to `to` and smoothly back, always seamless). `cycles` is how many cycles fit one
 * loop of the frames (default 1/repeat for identical copies, which makes a staggered set loop with no seam; 1 when step or jitter make the copies differ); `phase` (0 to 1) starts it part-way.
 *
 * `pause` is the share of the whole loop the animation rests at the end, in its starting pose, before it plays again: a shine that sweeps
 * every few seconds, a bell that rings and waits. The loop is a fixed number of frames, so a pause is frames that do not change (they cost nothing extra to store).
 *
 * Pure data and math: no Android, so it is tested on the JVM, and an AI reply or an imported design can be checked against it ([check], [problem]).
 * The model is [AnimSpec]; the JSON above is read by [parse] and written by [toJson].
 */
object Anim {
    const val MAX_REPEAT = 24
    const val MAX_TRACKS = 6
    const val MAX_PAUSE = 0.9f
    /** Copies drawn for a whole design are capped (a frame is drawn on a phone 12 to 60 times). */
    const val MAX_COPIES = 120

    val PROPS = setOf("dx", "dy", "rotate", "scale", "sx", "sy", "alpha")
    val EASES = setOf("linear", "in", "in3", "out", "inout")
    private val MODES = setOf("loop", "bounce")
    private val SHAPES = setOf("rect", "ellipse", "triangle", "rtriangle", "heart", "scallop", "arch", "hexagon", "image")

    // ---- reading and writing ----

    /** The `anim` object as a typed spec. Lenient: a value out of range is brought into range and an unreadable track is dropped ([check] is the strict one, for an AI reply). */
    fun parse(o: JSONObject): AnimSpec {
        val step = o.optJSONObject("step"); val jit = o.optJSONObject("jitter")
        val tracks = o.optJSONArray("tracks")
        fun num(m: JSONObject?, k: String) = (m?.optDouble(k, 0.0) ?: 0.0).toFloat().coerceIn(-10f, 10f)
        return AnimSpec(
            repeat = o.optInt("repeat", 1).coerceIn(1, MAX_REPEAT),
            stepX = num(step, "x"), stepY = num(step, "y"), stepRotate = (step?.optDouble("rotate", 0.0) ?: 0.0).toFloat().coerceIn(-360f, 360f),
            jitterX = num(jit, "x"), jitterY = num(jit, "y"), seed = jit?.optInt("seed", 0) ?: 0,
            tracks = (0 until minOf(tracks?.length() ?: 0, MAX_TRACKS)).mapNotNull { i ->
                val t = tracks!!.optJSONObject(i) ?: return@mapNotNull null
                val p = t.optString("p").takeIf { it in PROPS } ?: return@mapNotNull null
                AnimTrack(p, t.optDouble("from", 0.0).toFloat().coerceIn(-10f, 10f), t.optDouble("to", 1.0).toFloat().coerceIn(-10f, 10f),
                    t.optString("ease", "linear").takeIf { it in EASES } ?: "linear", t.optString("mode", "loop") == "bounce",
                    if (t.has("cycles")) t.optDouble("cycles", 1.0).toFloat().coerceIn(0.01f, 24f) else null, t.optDouble("phase", 0.0).toFloat().coerceIn(0f, 1f))
            },
            pause = o.optDouble("pause", 0.0).toFloat().coerceIn(0f, MAX_PAUSE),
        )
    }

    fun toJson(s: AnimSpec): JSONObject = JSONObject().apply {
        if (s.repeat != 1) put("repeat", s.repeat)
        if (s.stepX != 0f || s.stepY != 0f || s.stepRotate != 0f) put("step", JSONObject().put("x", s.stepX).put("y", s.stepY).put("rotate", s.stepRotate))
        if (s.jitterX != 0f || s.jitterY != 0f) put("jitter", JSONObject().put("x", s.jitterX).put("y", s.jitterY).put("seed", s.seed))
        put("tracks", org.json.JSONArray().also { a ->
            s.tracks.forEach { t -> a.put(JSONObject().put("p", t.p).put("from", t.from).put("to", t.to).also {
                if (t.ease != "linear") it.put("ease", t.ease); if (t.bounce) it.put("mode", "bounce"); t.cycles?.let { c -> it.put("cycles", c) }; if (t.phase != 0f) it.put("phase", t.phase) }) }
        })
        if (s.pause > 0f) put("pause", s.pause)
    }

    // ---- the math ----

    fun ease(name: String, u: Float): Float = when (name) {
        "in" -> u * u
        "in3" -> u * u * u
        "out" -> 1f - (1f - u) * (1f - u)
        "inout" -> u * u * (3f - 2f * u)
        else -> u
    }

    private fun frac(v: Float): Float = v - floor(v)

    /** Where a track stands at [t] (0 up to 1, the time the animation has reached) for copy [i] of [n]: its value. [defaultCycles] applies when the track names none. */
    internal fun value(tr: AnimTrack, t: Float, i: Int, n: Int, defaultCycles: Float = 1f / n): Float {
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

    /** The layer as it is at loop time [t], one picture per copy. A layer with no animation comes back unchanged. */
    fun expand(l: Layer, t: Float): List<Layer> {
        val s = l.anim ?: return listOf(l)
        val at = s.clock(t)
        return (0 until s.repeat).map { i -> frame(l, s, at, i) }
    }

    private fun frame(l0: Layer, s: AnimSpec, t: Float, i: Int): Layer {
        var dx = s.stepX * i + s.jitterX * noise(s.seed, i, 0)
        var dy = s.stepY * i + s.jitterY * noise(s.seed, i, 1)
        var rot = s.stepRotate * i
        var scale = 1f; var sx = 1f; var sy = 1f; var alpha = 1f
        for (tr in s.tracks) {
            val v = value(tr, t, i, s.repeat, s.defaultCycles)
            when (tr.p) { "dx" -> dx += v; "dy" -> dy += v; "rotate" -> rot += v; "scale" -> scale *= v; "sx" -> sx *= v; "sy" -> sy *= v; "alpha" -> alpha *= v }
        }
        val a = alpha.coerceIn(0f, 1f)
        return when (l0) {
            is Layer.Text -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, size = l0.size * scale, alpha = l0.alpha * a, anim = null)
            is Layer.Icon -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, size = l0.size * scale, alpha = l0.alpha * a, anim = null)
            is Layer.Shape -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, w = l0.w * scale * sx, h = l0.h * scale * sy, alpha = l0.alpha * a, anim = null)
            is Layer.Image -> l0.copy(x = l0.x + dx, y = l0.y + dy, rotate = l0.rotate + rot, w = l0.w * scale * sx, h = l0.h * scale * sy, alpha = l0.alpha * a, anim = null)
            else -> l0
        }
    }

    // ---- loops must close ----

    /** How a layer looks at a moment, for comparing neighbors in time. */
    private class State(val x: Float, val y: Float, val w: Float, val h: Float, val rot: Float, val a: Float) {
        /** Is there anything to see? Not if it is see-through, is smaller than about 1% of the widget each way, or lies wholly off the widget. */
        val showing: Boolean get() = a > 0.02f && w * h > 1e-4f && x + w / 2 >= 0f && x - w / 2 <= 1f && y + h / 2 >= 0f && y - h / 2 <= 1f
    }

    private fun state(l: Layer): State = when (l) {
        is Layer.Shape -> State(l.x, l.y, l.w, l.h, l.rotate, l.alpha); is Layer.Image -> State(l.x, l.y, l.w, l.h, l.rotate, l.alpha)
        is Layer.Text -> State(l.x, l.y, l.size * 4, l.size, l.rotate, l.alpha); is Layer.Icon -> State(l.x, l.y, l.size, l.size, l.rotate, l.alpha)
        else -> State(l.x, l.y, 0f, 0f, 0f, 0f)
    }

    /** Between two moments, did copy [a] become [b] in one go? A jump matters only if something is showing on either side of it. */
    private fun jumped(a: State, b: State): Boolean {
        if (!a.showing && !b.showing) return false
        return abs(a.x - b.x) > .12f || abs(a.y - b.y) > .12f || abs(a.w - b.w) > .12f * maxOf(1f, a.w) || abs(a.h - b.h) > .12f * maxOf(1f, a.h) || abs(a.rot - b.rot) > 25f || abs(a.a - b.a) > .3f
    }

    /** Do these two look the same (the same place, size, turn and opacity, within what the eye cannot tell)? */
    private fun alike(a: State, b: State) = abs(a.x - b.x) < .02f && abs(a.y - b.y) < .02f && abs(a.w - b.w) < .02f * maxOf(1f, a.w) && abs(a.h - b.h) < .02f * maxOf(1f, a.h) && abs(a.rot - b.rot) < 2f && abs(a.a - b.a) < .05f

    /**
     * Does the loop run without a jump? Two things must hold:
     *  - within the loop, each copy moves continuously (it may leap only while it cannot be seen on either side: faded out, shrunk to nothing or off the widget). This catches a track
     *    that wraps in the middle of the loop (`cycles` above 1) while the layer shows, and copies that would trade places;
     *  - where the loop starts over (after any pause), the copies that show at the end are the copies that show at the start, as a set and in any order: staggered identical copies
     *    hand over to each other, so copy 1 at the end may look like copy 2 at the start. A copy that appears or vanishes there while showing is a jump.
     * Returns a sentence an AI can act on, or null. Named motions (`bob`, `swim`...) are checked by [checkNamedMotion].
     */
    fun problem(l: Layer): String? {
        val s = l.anim ?: return null
        val steps = 240
        val end = 1f - s.pause - 1e-4f
        val at = { k: Int -> expand(l, end * k / steps).map(::state) }
        val fix = "Make every layer's motion continuous: use mode bounce, or fade a looping layer in from alpha 0 and out to alpha 0 (or move it off the widget), and leave cycles unset when there are copies (the app then picks the setting that closes)."
        var prev = at(0)
        val first = prev
        for (k in 1..steps) {
            val next = at(k)
            prev.zip(next).forEachIndexed { i, (a, b) -> if (jumped(a, b)) return "anim: the loop does not close: copy ${i + 1} jumps ${(100 * end * k / steps).toInt()}% of the way through. $fix" }
            prev = next
        }
        // the seam: what shows at the end of the playing part against what shows at the start of the next loop
        val ending = prev.filter { it.showing }.toMutableList(); val starting = first.filter { it.showing }
        for (st in starting) { val m = ending.indexOfFirst { alike(it, st) }; if (m >= 0) ending.removeAt(m) else return "anim: the loop does not close: something that shows at the start does not at the end of the loop, so it would pop in when the loop starts over. $fix" }
        if (ending.isNotEmpty()) return "anim: the loop does not close: something shows at the end of the loop that does not at the start, so it would pop out when the loop starts over. $fix"
        return null
    }

    /** A named motion loops without a jump unless it travels or turns a fractional number of times in one loop. */
    fun checkNamedMotion(motion: String): String? {
        val name = motion.substringBefore(':').substringBefore('@')
        val k = motion.substringAfter(':', "").substringBefore('@').toFloatOrNull()
        if (name in setOf("swim", "swimr", "rise", "fall", "spin") && k != null && k != Math.rint(k.toDouble()).toFloat()) return "motion $name: the amount must be a whole number, or the loop would jump at its end."
        return null
    }

    /** Number of pictures a layer becomes (1 for anything without copies). */
    fun copies(l: Layer): Int = l.anim?.repeat ?: 1

    /** Checks the `anim` object of an AI reply and returns what is wrong, or null. [type] is the layer's type: text and icons have no width or height of their own. */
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
            if ((p == "sx" || p == "sy") && type !in SHAPES) return "anim: $p only works on shapes."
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
