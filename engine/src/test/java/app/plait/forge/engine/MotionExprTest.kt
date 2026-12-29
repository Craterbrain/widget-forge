package app.plait.forge.engine

import androidx.compose.remote.core.operations.utilities.AnimatedFloatExpression
import app.plait.forge.engine.render.Motion
import app.plait.forge.engine.spec.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** The launcher-side expressions must give the numbers the frame renderer gives. They are evaluated here with the document library's own evaluator. */
class MotionExprTest {
    private fun eval(e: Ex) = AnimatedFloatExpression().eval(e.array())
    private fun c(v: Float) = Ex.c(v)
    private val taus = (0..40).map { it / 40f }.filter { it < 1f }
    private fun shipped(id: String) = TemplateJson.parse(id, File("../content/src/main/assets/templates/$id.json").readText()).template!!

    @Test fun theOperatorsDoWhatTheyAreCalled() {
        assertEquals(-1f, eval(c(2f) - c(3f)), 1e-6f); assertEquals(4f, eval(c(2f) / c(0.5f)), 1e-6f)
        assertEquals(.75f, eval(c(2.75f).fract()), 1e-6f); assertEquals(2f, eval(c(2.75f).floor()), 1e-6f)
        assertEquals(3f, eval(c(-3f).abs()), 1e-6f); assertEquals(2f, eval(c(2f).min(c(5f))), 1e-6f); assertEquals(5f, eval(c(2f).max(c(5f))), 1e-6f)
        assertEquals(1f, eval(c((Math.PI / 2).toFloat()).sin()), 1e-6f)
        assertEquals(.3f, eval(c(1.3f).fract()), 1e-5f); assertEquals(0f, eval(c(3f).fract()), 1e-6f)
        assertEquals(1f, eval(c(7f).clamp01()), 1e-6f); assertEquals(0f, eval(c(-7f).clamp01()), 1e-6f); assertEquals(.4f, eval(c(.4f).clamp01()), 1e-6f)
    }

    @Test fun everyEaseModeCyclesAndPhaseMatchTheFrameMath() {
        for (ease in Anim.EASES) for (bounce in listOf(false, true)) for (cycles in listOf(null, 1f, 2f, 0.25f)) for (phase in listOf(0f, .3f)) for (i in listOf(0, 3)) {
            val tr = AnimTrack("dy", -0.4f, 1.3f, ease, bounce, cycles, phase)
            for (t in taus) {
                val want = MotionOracle.value(tr, t, i, 5, .2f)
                assertEquals("$ease bounce=$bounce cycles=$cycles phase=$phase copy=$i t=$t", want, eval(MotionExpr.track(tr, c(t), i, 5, .2f)), 2e-5f)
            }
        }
    }

    @Test fun thePauseHoldsTheLastPictureOfThePlayingPart() {
        for (t in taus) {
            val want = AnimSpec(pause = .6f, tracks = emptyList()).clock(t).coerceAtMost(1f)
            val got = eval(MotionExpr.clock(c(t), .6f))
            if (t < .4f) assertEquals(want, got, 1e-5f) else assertEquals(1f, got, 1e-6f)
        }
    }

    /** The move of copy [i] against what [Anim.expand] gives, relative to the layer's own place. */
    private fun assertMoveMatches(l: Layer.Shape, label: String) {
        val s = l.anim!!
        for (t in taus) {
            for (i in 0 until s.repeat) {
                val m = MotionExpr.move(s, c(t), i); val f = MotionOracle.frame(l, s, t, i) as Layer.Shape
                // at a pause the frame renderer rests exactly at the start; the launcher holds the end of the playing part, which looks the same (that is what a closed loop means)
                val resting = s.pause > 0f && t >= 1f - s.pause
                if (resting) continue
                val tag = "$label copy $i t=$t"
                assertEquals("$tag dx", f.x - l.x, eval(m.dx), 3e-5f); assertEquals("$tag dy", f.y - l.y, eval(m.dy), 3e-5f)
                assertEquals("$tag rotate", f.rotate - l.rotate, eval(m.rotate), 1e-3f)
                assertEquals("$tag w", f.w / l.w, eval(m.sx), 2e-4f); assertEquals("$tag h", f.h / l.h, eval(m.sy), 2e-4f)
                assertEquals("$tag alpha", f.alpha / l.alpha, eval(m.alpha), 2e-5f)
            }
        }
    }

    @Test fun theFrameRenderersLayersAreTheOraclesToo() {
        // Anim.expand and Motion.apply now evaluate the shared expressions; they must still give what the plain arithmetic gives
        for (id in listOf("retro_grid", "ripples", "shine_clock")) shipped(id).layers.filter { it.anim != null }.forEach { l ->
            for (t in taus) { val got = Anim.expand(l, t); for (i in got.indices) assertEquals("$id copy $i t=$t", MotionOracle.frame(l, l.anim!!, t, i), got[i]) }
        }
        for (m in listOf("bob", "sway:2", "swim:2@0.25", "rise", "fall:1", "pulse:2@0.3", "twinkle")) {
            val l = Layer.Shape(ShapeKind.RECT, .6f, .3f, .2f, .1f, 0f, Fill.Solid("@a"), rotate = 5f, motion = m)
            for (t in taus) { val a = Motion.apply(l, t) as Layer.Shape; val b = MotionOracle.named(l, t); assertEquals("$m t=$t x", b.x, a.x, 3e-5f); assertEquals("$m y", b.y, a.y, 3e-5f); assertEquals("$m rot", b.rotate, a.rotate, 1e-3f); assertEquals("$m w", b.w, a.w, 1e-4f); assertEquals("$m a", b.alpha, a.alpha, 1e-4f) }
        }
    }

    @Test fun theShippedAnimationsGiveTheSameNumbersAsTheirFrames() {
        for (id in listOf("retro_grid", "ripples", "shine_clock")) shipped(id).layers.filter { it.anim != null }.forEach { assertMoveMatches(it as Layer.Shape, id) }
    }

    @Test fun stepAndJitterCopiesAreTheSameToo() {
        val l = Layer.Shape(ShapeKind.ELLIPSE, .5f, .5f, .2f, .2f, 0f, Fill.Solid("@a"), rotate = 15f, alpha = .8f, anim = Anim.parse(JSONObject(
            """{"repeat":6,"step":{"x":0.03,"y":-0.02,"rotate":12},"jitter":{"x":0.3,"y":0.2,"seed":9},"tracks":[{"p":"scale","from":0.2,"to":1.4,"ease":"out"},{"p":"alpha","from":1,"to":0},{"p":"rotate","from":0,"to":90,"mode":"bounce"},{"p":"sx","from":1,"to":2}]}""")))
        assertMoveMatches(l, "scattered")
    }

    @Test fun everyNamedMotionGivesTheSameNumbersAsMotionApply() {
        for (m in listOf("bob", "bob:2", "sway:1.5", "swim", "swim:2@0.25", "swimr:1", "rise", "rise:2@0.5", "fall:1", "pulse", "pulse:2.5@0.3", "twinkle")) {
            val l = Layer.Shape(ShapeKind.RECT, .6f, .3f, .2f, .1f, 0f, Fill.Solid("@a"), rotate = 5f, motion = m)
            for (t in taus) {
                val f = MotionOracle.named(l, t)
                val mv = MotionExpr.named(NamedMotion.parse(m)!!, c(t), l.x, l.y)!!
                val tag = "$m t=$t"
                assertEquals("$tag dx", f.x - l.x, eval(mv.dx), 3e-5f); assertEquals("$tag dy", f.y - l.y, eval(mv.dy), 3e-5f)
                assertEquals("$tag rotate", f.rotate - l.rotate, eval(mv.rotate), 1e-3f)
                assertEquals("$tag size", f.w / l.w, eval(mv.sx), 1e-4f); assertEquals("$tag alpha", f.alpha / l.alpha, eval(mv.alpha), 1e-4f)
            }
        }
        assertNull(MotionExpr.named(NamedMotion.parse("spin")!!, c(0f), 0f, 0f)); assertNull(MotionExpr.named(NamedMotion.parse("frames")!!, c(0f), 0f, 0f))
    }
}
