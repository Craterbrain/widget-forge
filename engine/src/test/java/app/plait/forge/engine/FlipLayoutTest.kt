package app.plait.forge.engine

import app.plait.forge.engine.spec.AnimLimits
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** The launcher loops an animation with a ViewFlipper; its fade has to fit inside one flip or the moving frames never get to show. */
class FlipLayoutTest {
    private val res = File("src/main/res")
    private fun attr(xml: String, name: String) = Regex("""android:$name="([^"]*)"""").find(xml)?.groupValues?.get(1)

    @Test fun theFastLoopsFadesAreNoLongerThanOneFlip() {
        val layout = File(res, "layout/forge_widget_spin.xml").readText()
        val interval = attr(layout.substringAfter("forge_flip"), "flipInterval")!!.toInt()
        for (name in listOf("inAnimation", "outAnimation")) {
            val ref = attr(layout, name)!!
            assertTrue("$name must be the app's own animation, not the system's 400 ms fade ($ref)", ref.startsWith("@anim/forge_"))
            val duration = attr(File(res, "anim/" + ref.removePrefix("@anim/") + ".xml").readText(), "duration")!!.toInt()
            assertTrue("$ref lasts $duration ms but a flip is $interval ms", duration <= interval)
        }
    }

    @Test fun theLayoutsFlipAtTheIntervalsTheCodeAssumes() {
        // the loop's timing (and what the AI prompt says about it) comes from AnimLimits; the layouts must agree
        assertEquals(AnimLimits.FAST_INTERVAL_MS, attr(File(res, "layout/forge_widget_spin.xml").readText().substringAfter("forge_flip"), "flipInterval")!!.toInt())
        assertEquals(AnimLimits.SLOW_INTERVAL_MS, attr(File(res, "layout/forge_widget.xml").readText().substringAfter("forge_flip"), "flipInterval")!!.toInt())
    }

    @Test fun theOldFrameStaysOpaqueWhileTheNewOneFadesIn() {
        // fading both would dip: the frames are opaque, so the wallpaper would show through in between
        val out = File(res, "anim/forge_fade_out.xml").readText()
        assertEquals("1", attr(out, "fromAlpha")); assertEquals("1", attr(out, "toAlpha"))
        val inn = File(res, "anim/forge_fade_in.xml").readText()
        assertEquals("0", attr(inn, "fromAlpha")); assertEquals("1", attr(inn, "toAlpha"))
    }

    @Test fun bothLayoutsHaveTheOverlayAndTheSameFlipper() {
        for (f in listOf("forge_widget.xml", "forge_widget_spin.xml")) {
            val x = File(res, "layout/$f").readText()
            assertTrue(f, x.contains("@+id/forge_overlay") && x.contains("@+id/forge_flip") && x.indexOf("forge_flip") < x.indexOf("forge_overlay"))
        }
    }
}
