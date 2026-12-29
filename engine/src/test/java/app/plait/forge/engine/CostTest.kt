package app.plait.forge.engine

import app.plait.forge.engine.render.FrameCache
import app.plait.forge.engine.render.Motion
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** What an update costs in the parts that are plain Kotlin, measured, with a generous bound so a mistake that makes one of them 10 times slower fails. (A phone is several times slower than the JVM.) */
class CostTest {
    private fun shipped(id: String) = TemplateJson.parse(id, File("../content/src/main/assets/templates/$id.json").readText()).template!!
    private inline fun avgMs(runs: Int, f: () -> Unit): Double { repeat(30) { f() }; val t0 = System.nanoTime(); repeat(runs) { f() }; return (System.nanoTime() - t0) / 1e6 / runs }

    @Test fun theFingerprintOfAWidgetIsCheap() {
        val t = shipped("retro_grid"); val input = RenderInput(emptyMap())
        val ms = avgMs(300) { FrameCache.signatureFor(t, input, listOf(250f to 110f)) }
        println("signature: %.3f ms".format(ms)); assertTrue("$ms ms", ms < 5.0)
    }

    @Test fun groupingASixtyFrameLoopIsCheap() {
        val t = shipped("shine_clock").copy(animFrames = 60)
        val ms = avgMs(100) { Motion.frameGroups(t.withoutOverlay(), 60) }
        println("frame groups (60 frames): %.3f ms".format(ms)); assertTrue("$ms ms", ms < 40.0)
    }

    @Test fun checkingTheLoopOfTheBiggestAnimationIsCheap() {
        val l = shipped("retro_grid").layers.first { it.anim != null }
        val ms = avgMs(5) { assertNull(Anim.problem(l)) }
        println("loop check (9 copies): %.1f ms".format(ms)); assertTrue("$ms ms", ms < 400.0)
        val big = Layer.Shape(ShapeKind.RECT, .5f, .5f, .3f, .1f, 0f, Fill.Solid("@a"), anim = Anim.parse(org.json.JSONObject("""{"repeat":24,"tracks":[{"p":"dy","from":0,"to":0.56,"ease":"in"},{"p":"alpha","from":0,"to":1},{"p":"scale","from":0.2,"to":2},{"p":"rotate","from":0,"to":90}]}""")))
        val ms2 = avgMs(3) { Anim.problem(big) }
        println("loop check (24 copies, 4 tracks): %.1f ms".format(ms2)); assertTrue("$ms2 ms", ms2 < 1500.0)
    }

    @Test fun readingEveryShippedDesignIsFastEnoughForTheGallery() {
        val files = File("../content/src/main/assets/templates").listFiles { f -> f.name.endsWith(".json") }!!.map { it.readText() }
        val t0 = System.nanoTime(); files.forEach { TemplateJson.parse("x", it) }; val ms = (System.nanoTime() - t0) / 1e6
        println("reading ${files.size} designs: %.0f ms".format(ms)); assertTrue("$ms ms", ms < 3000.0)
    }
}
