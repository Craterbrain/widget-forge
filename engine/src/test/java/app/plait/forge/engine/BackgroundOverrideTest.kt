package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class BackgroundOverrideTest {
    private fun load(id: String): Template = TemplateJson.parse("b:$id", File("../content/src/main/assets/templates/$id.json").readText()).template!!

    @Test fun aDarkColorTurnsTheTextLight() {
        val t = load("soft_time"); val darkInk = BackgroundOverride.luminance(t.color("@ink")) < .5
        val out = BackgroundOverride.apply(t, mapOf(BackgroundOverride.KEY to "#202024"))
        assertEquals(Fill.Solid("#202024"), out.bg)
        if (darkInk) assertTrue(BackgroundOverride.luminance(out.color("@ink")) > .8)
    }

    @Test fun aLightColorTurnsLightTextDark() {
        val t = load("cherry_date") // a dark design
        val out = BackgroundOverride.apply(t, mapOf(BackgroundOverride.KEY to "#fff6e6"))
        assertTrue(BackgroundOverride.luminance(out.color("@ink")) < .2)
    }

    @Test fun aGradientAndAPhotoAndTheTextChoice() {
        val t = load("soft_time")
        val g = BackgroundOverride.apply(t, mapOf(BackgroundOverride.KEY to "#ffd1e8,#d9c8ff@135"))
        assertTrue(g.bg is Fill.Linear); assertEquals(2, (g.bg as Fill.Linear).colors.size)
        val p = BackgroundOverride.apply(t, mapOf(BackgroundOverride.KEY to "photo", BackgroundOverride.PHOTO to "/x/y.jpg"))
        assertEquals("sys_bgphoto", (p.layers.first() as Layer.Image).param); assertTrue(p.layers.size >= 3)
        val dark = BackgroundOverride.apply(t, mapOf(BackgroundOverride.INK to "dark"))
        assertTrue(BackgroundOverride.luminance(dark.color("@ink")) < .2)
    }

    @Test fun aBigCardTakesTheColorToo() {
        val t = load("coquette_time")
        val out = BackgroundOverride.apply(t, mapOf(BackgroundOverride.KEY to "#202024"))
        val card = out.layers.filterIsInstance<Layer.Shape>().first { it.w >= .85f }
        assertEquals(Fill.Solid("#202024"), card.fill); assertTrue(BackgroundOverride.luminance(out.color("@oncard")) > .8)
    }

    @Test fun nothingChosenChangesNothing() {
        val t = load("soft_time")
        assertSame(t, BackgroundOverride.apply(t, emptyMap())); assertSame(t, BackgroundOverride.apply(t, mapOf(BackgroundOverride.PHOTO to "/x")))
        assertEquals(t.bg, BackgroundOverride.apply(t, mapOf(BackgroundOverride.KEY to "nonsense")).bg)
    }
}
