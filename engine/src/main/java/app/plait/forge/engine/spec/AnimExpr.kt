package app.plait.forge.engine.spec

import androidx.compose.remote.core.operations.utilities.AnimatedFloatExpression as F
import kotlin.math.PI

/**
 * A float expression in reverse Polish form, the way a Remote Compose document wants it (`a b MUL`). Built with ordinary operators so the animation math below reads like
 * the Kotlin it mirrors ([Anim.value], `Motion.apply`). A token is a number, a reference to another value in the document, or an operator.
 */
internal class Ex(val tokens: List<Float>) {
    private fun bin(o: Ex, op: Float) = Ex(tokens + o.tokens + op)
    operator fun plus(o: Ex) = bin(o, F.ADD)
    operator fun minus(o: Ex) = bin(o, F.SUB)
    operator fun times(o: Ex) = bin(o, F.MUL)
    operator fun div(o: Ex) = bin(o, F.DIV)
    operator fun plus(v: Float) = this + c(v)
    operator fun minus(v: Float) = this - c(v)
    operator fun times(v: Float) = this * c(v)
    operator fun div(v: Float) = this / c(v)
    fun min(o: Ex) = bin(o, F.MIN)
    fun max(o: Ex) = bin(o, F.MAX)
    fun abs() = Ex(tokens + F.ABS)
    fun floor() = Ex(tokens + F.FLOOR)
    fun sin() = Ex(tokens + F.SIN)
    /** The part after the point, for a value that is not negative (x mod 1). */
    fun fract() = bin(c(1f), F.MOD)
    fun clamp01() = this.max(c(0f)).min(c(1f))
    fun array() = tokens.toFloatArray()

    /** The number this expression stands for, worked out with the document library's own evaluator (the launcher uses the same one, so the two cannot disagree). */
    fun value(): Float = if (tokens.size == 1) tokens[0] else evaluator.get()!!.eval(array())

    companion object {
        private val evaluator = ThreadLocal.withInitial { F() }
        fun c(v: Float) = Ex(listOf(v))
        const val TWO_PI = (2 * PI).toFloat()
    }
}

/** What an animated layer does at one moment, as expressions: how far it moves (canvas fractions), turns (degrees), its size factors and its opacity factor. */
internal class Move(val dx: Ex, val dy: Ex, val rotate: Ex, val scale: Ex, val sx: Ex, val sy: Ex, val alpha: Ex) {
    /** As plain numbers, for drawing a frame. */
    fun eval() = Moved(dx.value(), dy.value(), rotate.value(), scale.value(), sx.value(), sy.value(), alpha.value())
}

/** [scale] resizes anything evenly (text and icons only ever take this); [sx] and [sy] are the width and height factors of a shape or picture, the scale included. */
internal class Moved(val dx: Float, val dy: Float, val rotate: Float, val scale: Float, val sx: Float, val sy: Float, val alpha: Float)

/**
 * What to do with an intermediate result as an expression is built. The document library caps one expression at [MAX_TOKENS] tokens, and an easing that uses its input three times
 * on top of a bounce passes that, so every step that could grow is *bound*: for the launcher document a bound value becomes an expression of its own that later ones refer to; for a
 * frame it is simply worked out ([EVAL]). The same construction serves both, so they cannot disagree.
 */
internal fun interface Bind {
    fun of(e: Ex): Ex

    companion object {
        /** The most tokens one document expression may have. */
        const val MAX_TOKENS = 32
        /** Work it out now: a frame wants numbers. */
        val EVAL = Bind { Ex.c(it.value()) }
    }
}

/** The animation model ([AnimSpec], the named motions) as expressions over the loop's clock: the same numbers whether a frame computes them or the launcher does. */
internal object MotionExpr {
    private fun c(v: Float) = Ex.c(v)

    fun ease(name: String, u: Ex): Ex = when (name) {
        "in" -> u * u
        "in3" -> u * u * u
        "out" -> c(1f) - (c(1f) - u) * (c(1f) - u)
        "inout" -> u * u * (c(3f) - c(2f) * u)
        else -> u
    }

    /** [Anim]'s track value for copy [i] of [n] when the animation has reached [a] (0 to 1), built from small bound steps. */
    fun track(tr: AnimTrack, a: Ex, i: Int, n: Int, defaultCycles: Float, bind: Bind = Bind.EVAL): Ex {
        val cycles = tr.cycles ?: defaultCycles
        val p = bind.of((a * cycles + (tr.phase + i.toFloat() / n)).fract())
        val u = if (tr.bounce) bind.of(c(1f) - (p * 2f - 1f).abs()) else p
        return bind.of(c(tr.from) + bind.of(ease(tr.ease, u)) * (tr.to - tr.from))
    }

    /** The time the animation has reached at loop time [tau] (0 up to 1): it plays over the first part of the loop and holds its last picture for the [pause], which is its starting pose again. */
    fun clock(tau: Ex, pause: Float, bind: Bind = Bind.EVAL): Ex = if (pause <= 0f) tau else bind.of((tau / (1f - pause)).min(c(1f)))

    /** Copy [i] of an animation at loop time [tau]. */
    fun move(s: AnimSpec, tau: Ex, i: Int, bind: Bind = Bind.EVAL): Move {
        val a = clock(tau, s.pause, bind)
        var dx = c(s.stepX * i + s.jitterX * Anim.noise(s.seed, i, 0))
        var dy = c(s.stepY * i + s.jitterY * Anim.noise(s.seed, i, 1))
        var rot = c(s.stepRotate * i)
        var scale = c(1f); var sx = c(1f); var sy = c(1f); var alpha = c(1f)
        for (tr in s.tracks) {
            val v = track(tr, a, i, s.repeat, s.defaultCycles, bind)
            when (tr.p) { "dx" -> dx = bind.of(dx + v); "dy" -> dy = bind.of(dy + v); "rotate" -> rot = bind.of(rot + v); "scale" -> scale = bind.of(scale * v); "sx" -> sx = bind.of(sx * v); "sy" -> sy = bind.of(sy * v); "alpha" -> alpha = bind.of(alpha * v) }
        }
        return Move(dx, dy, rot, scale, bind.of(scale * sx), bind.of(scale * sy), bind.of(alpha.clamp01()))
    }

    /** `v` wrapped into -0.2 to 1.2, so a thing that crosses the widget comes back in from the other side. */
    private fun wrap(v: Ex, bind: Bind): Ex { val m = bind.of(v + 0.2f); return m - (m / 1.4f).floor() * 1.4f - 0.2f }

    /**
     * A named motion as the same kind of move; null for one with no movement here (`spin` turns at the launcher's pace, see [app.plait.forge.engine.render.RemoteSpin], and `frames` steps through photos).
     * [x0] and [y0] are the layer's own position, which the swimmers and risers wrap around.
     */
    fun named(m: NamedMotion, tau: Ex, x0: Float, y0: Float, bind: Bind = Bind.EVAL): Move? {
        val k = m.amount
        val ph = bind.of(tau + m.offset)
        val w = bind.of((ph * Ex.TWO_PI).sin())
        val w2 = bind.of((ph * (2 * Ex.TWO_PI)).sin())
        val zero = c(0f); val one = c(1f)
        return when (m.name) {
            "bob" -> Move(zero, w * (0.025f * k), zero, one, one, one, one)
            "sway" -> Move(zero, zero, w * (8f * k), one, one, one, one)
            "swim" -> Move(wrap(bind.of(c(x0) - ph * k), bind) - x0, w2 * 0.012f, zero, one, one, one, one)
            "swimr" -> Move(wrap(bind.of(c(x0) + ph * k), bind) - x0, w2 * 0.012f, zero, one, one, one, one)
            "rise" -> Move(w2 * 0.015f, wrap(bind.of(c(y0) - ph * k), bind) - y0, zero, one, one, one, one)
            "fall" -> Move(w2 * 0.02f, wrap(bind.of(c(y0) + ph * k), bind) - y0, zero, one, one, one, one)
            "pulse" -> bind.of(w * (0.09f * k) + 1f).let { Move(zero, zero, zero, it, it, it, one) }
            "twinkle" -> Move(zero, zero, zero, one, one, one, (w * 0.5f + 0.5f) * 0.65f + 0.35f)
            else -> null
        }
    }
}
