package app.plait.forge.engine.render

import app.plait.forge.engine.spec.Layer
import kotlin.math.PI
import kotlin.math.sin

/**
 * Looping movement for animated widgets. [apply] returns the layer as it should look at [t] (0 up to, not including, 1, the position in the loop).
 * A motion is `name`, `name:amount` or `name:amount@offset` (offset 0..1 moves the layer along the loop):
 * `bob` up and down, `sway` rock side to side, `swim` / `swimr` cross the widget leftwards / rightwards [amount] times per loop (a whole number so it joins up),
 * `rise` / `fall` the same upwards / downwards with a little drift, `pulse` grow and shrink, `twinkle` fade in and out, `spin` turn [amount] times.
 */
object Motion {
    /** The picture(s) a layer is at [t]: one for a named motion or none, several for an `anim` with copies (see [app.plait.forge.engine.spec.Anim]). */
    fun expand(l: Layer, t: Float): List<Layer> = if (app.plait.forge.engine.spec.Anim.isAnim(l.motion)) app.plait.forge.engine.spec.Anim.expand(l, t) else listOf(apply(l, t))

    fun apply(l: Layer, t: Float): Layer {
        val m = l.motion
        if (m.isEmpty()) return l
        val name = m.substringBefore(':').substringBefore('@')
        val k = m.substringAfter(':', "").substringBefore('@').toFloatOrNull() ?: 1f
        val o = m.substringAfter('@', "").toFloatOrNull() ?: 0f
        val ph = t + o
        val w = Math.sin((2 * PI * ph)).toFloat()
        fun wrap(v: Float) = ((v + 0.2f) % 1.4f + 1.4f) % 1.4f - 0.2f
        return when (name) {
            "bob" -> l.at(l.x, l.y + w * 0.025f * k)
            "sway" -> rotated(l, l.rotate + w * 8f * k)
            "swim" -> l.at(wrap(l.x - k * ph), l.y + sin(2 * PI * ph * 2).toFloat() * 0.012f)
            "swimr" -> l.at(wrap(l.x + k * ph), l.y + sin(2 * PI * ph * 2).toFloat() * 0.012f)
            "rise" -> l.at(l.x + sin(2 * PI * ph * 2).toFloat() * 0.015f, wrap(l.y - k * ph))
            "fall" -> l.at(l.x + sin(2 * PI * ph * 2).toFloat() * 0.02f, wrap(l.y + k * ph))
            "pulse" -> scaled(l, 1f + 0.09f * w * k)
            "twinkle" -> faded(l, 0.35f + 0.65f * (0.5f + 0.5f * w))
            "spin" -> rotated(l, l.rotate + 360f * k * ph)
            else -> l
        }
    }

    private fun rotated(l: Layer, deg: Float): Layer = when (l) {
        is Layer.Text -> l.copy(rotate = deg); is Layer.Shape -> l.copy(rotate = deg); is Layer.Icon -> l.copy(rotate = deg); is Layer.Image -> l.copy(rotate = deg)
        else -> l
    }

    private fun faded(l: Layer, f: Float): Layer = when (l) {
        is Layer.Text -> l.copy(alpha = l.alpha * f); is Layer.Shape -> l.copy(alpha = l.alpha * f); is Layer.Icon -> l.copy(alpha = l.alpha * f); is Layer.Image -> l.copy(alpha = l.alpha * f)
        else -> l
    }

    private fun scaled(l: Layer, z: Float): Layer = when (l) {
        is Layer.Text -> l.copy(size = l.size * z); is Layer.Shape -> l.copy(w = l.w * z, h = l.h * z); is Layer.Icon -> l.copy(size = l.size * z); is Layer.Image -> l.copy(w = l.w * z, h = l.h * z)
        else -> l
    }
}
