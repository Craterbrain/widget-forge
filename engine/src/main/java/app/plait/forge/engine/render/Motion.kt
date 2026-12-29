package app.plait.forge.engine.render

import app.plait.forge.engine.spec.Anim
import app.plait.forge.engine.spec.Ex
import app.plait.forge.engine.spec.MotionExpr
import app.plait.forge.engine.spec.Moved
import app.plait.forge.engine.spec.NamedMotion
import app.plait.forge.engine.spec.AnimLimits
import app.plait.forge.engine.spec.Layer
import app.plait.forge.engine.spec.Template

/**
 * Looping movement for animated widgets. [apply] returns the layer as it should look at [t] (0 up to, not including, 1, the position in the loop).
 * A motion is `name`, `name:amount` or `name:amount@offset` (offset 0..1 moves the layer along the loop):
 * `bob` up and down, `sway` rock side to side, `swim` / `swimr` cross the widget leftwards / rightwards [amount] times per loop (a whole number so it joins up),
 * `rise` / `fall` the same upwards / downwards with a little drift, `pulse` grow and shrink, `twinkle` fade in and out, `spin` turn [amount] times.
 */
object Motion {
    /**
     * Every layer of a design as it is at [t], copies included, in drawing order. The total is capped so a frame stays cheap to draw.
     */
    fun expandAll(layers: List<Layer>, t: Float): List<Layer> {
        var budget = Anim.MAX_COPIES
        return layers.flatMap { l0 -> expand(l0, t).let { if (it.size > 1) it.take(maxOf(1, budget)).also { c -> budget -= c.size } else it } }
    }

    /** The picture(s) a layer is at [t]: one for a named motion or none, several for an `anim` with copies. */
    fun expand(l: Layer, t: Float): List<Layer> = if (l.anim != null) Anim.expand(l, t) else listOf(apply(l, t))

    /** Some things are drawn differently from one phase to the next without the layer changing: a picture that steps through a sequence of photos (`frames`). */
    fun dependsOnPhase(l: Layer): Boolean = l is Layer.Image && l.motion == "frames"

    /** Which picture each of [n] frames is: frames that look the same (a pause) share one. [count] is how many different pictures there are. */
    class FrameGroups(val of: IntArray, val count: Int, /** The first frame of each picture. */ val first: IntArray)

    /**
     * The loop as it will play: how many frames, and which of them share a picture. The design's own count within limits; a design with more different pictures than fit plays
     * fewer frames (a shorter loop) rather than smaller pictures.
     */
    fun loop(t: Template): Pair<Int, FrameGroups> {
        val still = t.withoutOverlay()
        var n = t.animFrames.coerceIn(2, AnimLimits.MAX_FRAMES)
        var groups = frameGroups(still, n)
        if (groups.count > AnimLimits.MAX_PICTURES) { n = n.coerceAtMost(AnimLimits.MAX_PICTURES); groups = frameGroups(still, n) }
        return n to groups
    }

    fun frameGroups(t: Template, n: Int): FrameGroups {
        // equal lists of layers draw equal pictures, unless something is drawn by the phase itself: then every frame is its own
        val everyDifferent = t.layers.any(::dependsOnPhase)
        val seen = HashMap<List<Layer>, Int>(); val of = IntArray(n); val first = ArrayList<Int>()
        for (i in 0 until n) of[i] = if (everyDifferent) { first += i; i } else seen.getOrPut(expandAll(t.layers, i / n.toFloat())) { first += i; first.size - 1 }
        return FrameGroups(of, first.size, first.toIntArray())
    }

    /** A layer with a named motion, as it is at [t]; unchanged if it has none. */
    fun apply(l: Layer, t: Float): Layer {
        val m = NamedMotion.parse(l.motion) ?: return l
        if (m.name == "spin") return Anim.moved(l, Moved(0f, 0f, 360f * m.amount * (t + m.offset), 1f, 1f, 1f, 1f))
        val move = MotionExpr.named(m, Ex.c(t), l.x, l.y) ?: return l
        return Anim.moved(l, move.eval())
    }
}
