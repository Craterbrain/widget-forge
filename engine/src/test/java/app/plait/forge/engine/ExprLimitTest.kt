package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * The document library takes at most 32 tokens in one expression ("Float expression too long"), and a design that went over it silently lost its smooth playback and stepped through frames.
 * The builder binds every intermediate step; these tests run it with a binder that checks each step's size.
 */
class ExprLimitTest {
    private fun shipped(id: String) = TemplateJson.parse(id, File("../content/src/main/assets/templates/$id.json").readText()).template!!
    private fun c(v: Float) = Ex.c(v)

    /** A binder that records the largest expression it was asked to make, and keeps working with the number so the result can be compared. */
    private class Measuring : Bind {
        var biggest = 0; var count = 0
        override fun of(e: Ex): Ex { biggest = maxOf(biggest, e.tokens.size); count++; return Ex.c(e.value()) }
    }

    @Test fun theOutrunDesignFitsAndMatchesTheFrames() {
        val t = TemplateJson.parse("outrun", File("src/test/resources/outrun_forecast.json").readText()).template!!
        val taus = listOf(0f, .13f, .5f, .77f, .999f)
        for (l in t.layers.filter { it.anim != null }) {
            val s = l.anim!!
            val m = Measuring()
            for (tau in taus) for (i in 0 until s.repeat) {
                val move = MotionExpr.move(s, c(tau), i, m)
                val want = Anim.expand(l, tau)[i]
                assertEquals(want.x, l.x + move.dx.value(), 3e-5f); assertEquals(want.y, l.y + move.dy.value(), 3e-5f)
                assertEquals(want.alpha, l.alpha * move.alpha.value(), 3e-5f)
            }
            assertTrue("${l::class.simpleName} needed an expression of ${m.biggest} tokens", m.biggest <= Bind.MAX_TOKENS)
        }
    }

    @Test fun everyShippedAnimationFits() {
        File("../content/src/main/assets/templates").listFiles { f -> f.name.endsWith(".json") }!!.forEach { f ->
            val t = TemplateJson.parse(f.name, f.readText()).template ?: return@forEach
            t.layers.forEach { l ->
                val m = Measuring()
                l.anim?.let { s -> for (i in 0 until s.repeat) MotionExpr.move(s, c(.37f), i, m) }
                NamedMotion.parse(l.motion)?.let { MotionExpr.named(it, c(.37f), l.x, l.y, m) }
                assertTrue("${f.name}: an expression of ${m.biggest} tokens", m.biggest <= Bind.MAX_TOKENS)
            }
        }
    }

    @Test fun everyCombinationOfOptionsFits() {
        var worst = 0
        for (ease in Anim.EASES) for (bounce in listOf(false, true)) for (pause in listOf(0f, .5f)) for (varied in listOf(false, true)) for (cycles in listOf(null, 3f)) for (p in Anim.PROPS) {
            val tracks = listOf(AnimTrack(p, 0f, 1f, ease, bounce, cycles, .25f), AnimTrack(if (p == "alpha") "dx" else "alpha", 0f, 1f, ease, bounce))
            val s = AnimSpec(repeat = 7, stepX = if (varied) .1f else 0f, jitterX = if (varied) .2f else 0f, seed = 3, tracks = tracks, pause = pause)
            val m = Measuring(); for (i in 0 until 7) MotionExpr.move(s, c(.61f), i, m)
            worst = maxOf(worst, m.biggest)
            assertTrue("$ease bounce=$bounce pause=$pause varied=$varied cycles=$cycles $p: ${m.biggest} tokens", m.biggest <= Bind.MAX_TOKENS)
        }
        for (name in NamedMotion.NAMES) NamedMotion.parse("$name:2@0.3")?.let { nm -> val m = Measuring(); MotionExpr.named(nm, c(.4f), .6f, .3f, m); worst = maxOf(worst, m.biggest); assertTrue("$name: ${m.biggest}", m.biggest <= Bind.MAX_TOKENS) }
        println("largest expression: $worst tokens")
    }

    @Test fun withoutBindingTheOldChainWouldHaveBeenTooLong() {
        // the design that broke: a bounce with inout easing, built as one chain, is far over the cap (kept as proof the splitting is what makes it fit)
        val tr = AnimTrack("alpha", 0.12f, 0.95f, "inout", true)
        val whole = MotionExpr.track(tr, c(.3f), 0, 14, 1f, object : Bind { override fun of(e: Ex) = e }) // bind nothing: one long expression
        assertTrue("${whole.tokens.size} tokens", whole.tokens.size > Bind.MAX_TOKENS)
    }
}
