package app.plait.forge.engine.render

import app.plait.forge.engine.spec.Anim
import app.plait.forge.engine.spec.AnimLimits
import app.plait.forge.engine.spec.Template

/**
 * What an animated design does: [frames] in a loop of [loopSeconds], made of [pictures] different pictures (frames that look the same share one), ending with [restSeconds] at rest.
 * [smooth] says it plays as a document the launcher animates at the screen's frame rate (Android 16 and later); otherwise it steps through the pictures, and [crossFades]
 * is the fast stepping with a short cross-fade (above 12 frames) as against slow steps. The loop is [loopSeconds] long either way. [clockOnTop] means that, as frames, a clock is drawn
 * over them and sent alone each minute.
 * [problems] lists what would make it jump or not fit, in sentences; the same per-layer findings come with a design when it is read (`Parsed.problems`).
 */
class AnimationInfo(val frames: Int, val pictures: Int, val loopSeconds: Float, val restSeconds: Float, val crossFades: Boolean, val clockOnTop: Boolean, val problems: List<String>, val smooth: Boolean = false) {
    internal fun withSmooth(on: Boolean) = AnimationInfo(frames, pictures, loopSeconds, restSeconds, crossFades, clockOnTop, problems, on)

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
