package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * The animation arithmetic written out plainly and separately, as the reference the shared expressions ([MotionExpr]) are checked against. It is the code the engine used before there
 * was one definition; it lives only here now.
 */
object MotionOracle {
    fun ease(name: String, u: Float): Float = when (name) {
        "in" -> u * u; "in3" -> u * u * u; "out" -> 1f - (1f - u) * (1f - u); "inout" -> u * u * (3f - 2f * u); else -> u
    }

    private fun frac(v: Float): Float = v - floor(v)

    /** A track's value for copy [i] of [n] when the animation has reached [t] (0 to 1). */
    fun value(tr: AnimTrack, t: Float, i: Int, n: Int, defaultCycles: Float = 1f / n): Float {
        val cycles = tr.cycles ?: defaultCycles
        val pt = frac(t * cycles + tr.phase + i.toFloat() / n)
        val u = if (tr.bounce) 1f - abs(2f * pt - 1f) else pt
        return tr.from + (tr.to - tr.from) * ease(tr.ease, u)
    }

    /** Copy [i] of an animation at loop time [t], as a layer. */
    fun frame(l0: Layer, s: AnimSpec, loopT: Float, i: Int): Layer {
        val t = s.clock(loopT)
        var dx = s.stepX * i + s.jitterX * Anim.noise(s.seed, i, 0)
        var dy = s.stepY * i + s.jitterY * Anim.noise(s.seed, i, 1)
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

    /** A layer with a named motion at [t]. */
    fun named(l: Layer.Shape, t: Float): Layer.Shape {
        val m = l.motion
        val name = m.substringBefore(':').substringBefore('@')
        val k = m.substringAfter(':', "").substringBefore('@').toFloatOrNull() ?: 1f
        val o = m.substringAfter('@', "").toFloatOrNull() ?: 0f
        val ph = t + o
        val w = sin(2 * PI * ph).toFloat()
        fun wrap(v: Float) = ((v + 0.2f) % 1.4f + 1.4f) % 1.4f - 0.2f
        val at = { x: Float, y: Float -> l.copy(x = x, y = y) }
        return when (name) {
            "bob" -> at(l.x, l.y + w * 0.025f * k)
            "sway" -> l.copy(rotate = l.rotate + w * 8f * k)
            "swim" -> at(wrap(l.x - k * ph), l.y + sin(2 * PI * ph * 2).toFloat() * 0.012f)
            "swimr" -> at(wrap(l.x + k * ph), l.y + sin(2 * PI * ph * 2).toFloat() * 0.012f)
            "rise" -> at(l.x + sin(2 * PI * ph * 2).toFloat() * 0.015f, wrap(l.y - k * ph))
            "fall" -> at(l.x + sin(2 * PI * ph * 2).toFloat() * 0.02f, wrap(l.y + k * ph))
            "pulse" -> l.copy(w = l.w * (1f + 0.09f * w * k), h = l.h * (1f + 0.09f * w * k))
            "twinkle" -> l.copy(alpha = l.alpha * (0.35f + 0.65f * (0.5f + 0.5f * w)))
            else -> l
        }
    }
}
