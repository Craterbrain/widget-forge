package app.plait.forge.engine

import app.plait.forge.engine.render.FrameCache
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Calendar

class FrameCacheTest {
    private fun shipped(id: String) = TemplateJson.parse(id, File("../content/src/main/assets/templates/$id.json").readText()).template!!
    private fun at(h: Int, m: Int) = Calendar.getInstance().apply { set(2026, 11, 28, h, m, 0) }
    private fun sig(t: Template, vars: Map<String, String> = emptyMap(), now: Calendar = at(10, 0), size: Pair<Float, Float> = 250f to 110f, photos: Map<String, String> = emptyMap()) =
        FrameCache.signatureFor(t, RenderInput(vars, photos, now), listOf(size))

    @Test fun theClockOnAnAnimationIsItsOwnPictureSoTheFramesHoldStill() {
        val t = shipped("retro_grid")
        assertTrue(t.animated)
        assertEquals(2, t.animOverlay.size) // the time and the date, drawn into the picture, at the top of the stack
        val frames = t.withoutOverlay()
        assertTrue(frames.layers.none { it is Layer.Clock }); assertFalse(frames.ticksEveryMinute)
        // the frames are the same all day, and when the battery changes (the design does not show it)
        assertEquals(sig(frames, now = at(10, 0)), sig(frames, now = at(10, 41)))
        assertEquals(sig(frames, mapOf("battery_pct" to "80%")), sig(frames, mapOf("battery_pct" to "79%")))
        // the clock picture is a new one every minute, and sits on a see-through background
        val clock = t.overlayOnly()
        assertTrue(clock.ticksEveryMinute); assertEquals(t.animOverlay, clock.layers)
        assertNotEquals(sig(clock, now = at(10, 0)), sig(clock, now = at(10, 1)))
        assertEquals(sig(clock, now = at(10, 0)), sig(clock, now = at(10, 0)))
        // the two together are the whole design, in the same order
        assertEquals(t.layers, frames.layers + clock.layers)
    }

    @Test fun aDesignWithNoClockOnTopHasNoOverlay() {
        assertTrue(shipped("ripples").animOverlay.isEmpty())
        assertTrue(shipped("steps_ring").animOverlay.isEmpty()) // not animated
        // a clock that is not on top stays in the frames: something is drawn over it
        val t = Template("t", "t", "x", WidgetSize.MEDIUM, Fill.Solid("#000000"), 0f, listOf(Layer.Clock("h:mm", "HH:mm", .5f, .5f, .2f, "#ffffff", "fredoka"), Layer.Text("hi", .5f, .5f, .1f, "#ffffff", motion = "bob")), animFrames = 12, designAspect = 2.2f)
        assertTrue(t.animOverlay.isEmpty())
    }

    @Test fun whatShowsChangesTheFingerprint() {
        val t = shipped("retro_grid").withoutOverlay()
        val base = sig(t)
        assertNotEquals(base, sig(t, size = 300f to 110f))
        assertNotEquals(base, sig(t.copy(palette = t.palette + ("accent" to 0xFF00FF00.toInt()))))
        assertNotEquals(base, sig(t.copy(layers = t.layers.drop(1))))
        assertNotEquals(base, sig(t, now = Calendar.getInstance().apply { set(2026, 11, 29, 10, 0, 0) })) // a new day (a calendar or date text may differ)
        assertEquals(base, sig(t)) // and nothing else does
    }

    @Test fun aNamedVariableAndAPhotoChangeItAndAnUnnamedOneDoesNot() {
        val t = shipped("ripples") // names {battery_pct}
        assertNotEquals(sig(t, mapOf("battery_pct" to "80%")), sig(t, mapOf("battery_pct" to "79%")))
        assertEquals(sig(t, mapOf("temp" to "20")), sig(t, mapOf("temp" to "25")))
        val f = File.createTempFile("photo", ".jpg").apply { writeText("a") }
        val withPhoto = sig(t, photos = mapOf("photo" to f.path))
        f.setLastModified(f.lastModified() + 5000)
        assertNotEquals(withPhoto, sig(t, photos = mapOf("photo" to f.path)))
        f.delete()
    }

    @Test fun aClockDrawnIntoThePictureMakesItChangeEveryMinute() {
        val t = Template("t", "t", "x", WidgetSize.MEDIUM, Fill.Solid("#000000"), 0f, listOf(
            Layer.Clock("h:mm", "HH:mm", .5f, .5f, .2f, "#ffffff", "fredoka"), Layer.Text("hi", .5f, .5f, .1f, "#ffffff", motion = "bob")), animFrames = 12, designAspect = 2.2f)
        assertTrue(t.ticksEveryMinute)
        assertNotEquals(sig(t, now = at(10, 0)), sig(t, now = at(10, 1)))
        assertEquals(sig(t, now = at(10, 0)), sig(t, now = at(10, 0)))
    }
}
