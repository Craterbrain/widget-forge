package app.plait.forge.engine.render

import app.plait.forge.engine.spec.Anim
import app.plait.forge.engine.spec.AnimLimits
import app.plait.forge.engine.spec.Template

/**
 * What an animated design does: [frames] in a loop of [loopSeconds], made of [pictures] different pictures (frames that look the same share one), ending with [restSeconds] at rest.
 * [smooth] is the fast loop with a short cross-fade; otherwise it steps. [clockOnTop] means a clock is drawn over the frames and sent alone each minute.
 * [problems] lists what would make it jump or not fit, in sentences; the same per-layer findings come with a design when it is read (`Parsed.problems`).
 */
class AnimationInfo(val frames: Int, val pictures: Int, val loopSeconds: Float, val restSeconds: Float, val smooth: Boolean, val clockOnTop: Boolean, val problems: List<String>) {
    companion object {
        /** The summary for [t], or null for a design that does not move. Pure: no Android needed. */
        fun of(t: Template): AnimationInfo? {
            if (!t.animated) return null
            val (n, groups) = Motion.loop(t)
            // the rest at the end of the loop: frames that are the picture the loop starts with
            var rest = 0
            while (rest < n - 1 && groups.of[n - 1 - rest] == groups.of[0]) rest++
            val ms = AnimLimits.intervalMs(n)
            val problems = ArrayList<String>()
            t.layers.forEachIndexed { i, l -> Anim.problem(l)?.let { problems += "layer $i: $it" }; if (l.anim == null) Anim.checkNamedMotion(l.motion)?.let { problems += "layer $i: $it" } }
            val wanted = Motion.frameGroups(t.withoutOverlay(), t.animFrames.coerceIn(2, AnimLimits.MAX_FRAMES)).count
            if (wanted > AnimLimits.MAX_PICTURES) problems += "$wanted different pictures; ${AnimLimits.MAX_PICTURES} at most fit, so the loop plays $n frames instead of ${t.animFrames}."
            return AnimationInfo(n, groups.count, n * ms / 1000f, rest * ms / 1000f, ms == AnimLimits.FAST_INTERVAL_MS, t.animOverlay.isNotEmpty(), problems)
        }
    }
}
