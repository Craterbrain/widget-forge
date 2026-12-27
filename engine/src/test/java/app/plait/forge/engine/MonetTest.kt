package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import app.plait.forge.engine.theme.*
import org.junit.Assert.*
import org.junit.Test

class MonetTest {
    @Test fun greyRootsKeepBothPalettesNeutral() {
        for (root in listOf(0xff000000.toInt(), 0xff808080.toInt(), 0xffffffff.toInt())) {
            val tones = Monet.fromSeed(root)
            for (dark in listOf(false, true)) {
                val roles = Monet.roles(tones, dark)
                assertTrue(roles.values.all { chroma(it) < .005f })
                assertTrue(kotlin.math.abs(lightness(roles.getValue("ink")) - lightness(roles.getValue("bg1"))) > .5f)
            }
        }
    }

    private fun lightness(argb: Int) = toOklab(argb)[0]
    private fun chroma(argb: Int) = toOklch(argb)[1]
    private val pink = Monet.fromSeed(0xFFE0508A.toInt())

    @Test fun tonesGoFromWhiteToBlack() {
        for (f in 0..4) {
            assertTrue(lightness(pink.at(f, 100f)) > 0.97f)
            assertTrue(lightness(pink.at(f, 0f)) < 0.08f)
            var last = 2f
            for (t in 100 downTo 0 step 10) { val l = lightness(pink.at(f, t.toFloat())); assertTrue("family $f tone $t", l < last); last = l }
        }
    }

    @Test fun seedHueSurvivesInAccentOneAndNotInNeutrals() {
        val seedHue = toOklch(0xFFE0508A.toInt())[2]
        val a1 = toOklch(pink.at(0, 50f)); val n1 = pink.at(3, 50f)
        assertEquals(seedHue, a1[2], 12f)
        assertTrue(a1[1] > 0.06f)
        assertTrue(chroma(n1) < 0.03f)
    }

    @Test fun differentSeedsMakeDifferentPalettes() {
        val green = Monet.fromSeed(0xFF3A9E5B.toInt())
        assertNotEquals(pink.at(0, 50f), green.at(0, 50f))
    }

    @Test fun seedIdsRoundTrip() {
        assertEquals(0xFFE0508A.toInt(), Monet.parseSeed(Monet.seedId(0xFFE0508A.toInt())))
        assertNull(Monet.parseSeed("seed:zzz"))
    }

    @Test fun lightRolesAreLightAndDarkRolesAreDark() {
        val l = Monet.roles(pink, false); val d = Monet.roles(pink, true)
        assertTrue(lightness(l.getValue("bg1")) > 0.85f); assertTrue(lightness(d.getValue("bg1")) < 0.4f)
        // text must stay readable on its background in both modes
        assertTrue(lightness(l.getValue("bg1")) - lightness(l.getValue("ink")) > 0.5f)
        assertTrue(lightness(d.getValue("ink")) - lightness(d.getValue("bg1")) > 0.5f)
        assertTrue(lightness(l.getValue("card")) - lightness(l.getValue("oncard")) > 0.6f)
        assertTrue(lightness(d.getValue("oncard")) - lightness(d.getValue("card")) > 0.5f)
    }

    @Test fun standardRoleDesignsTakeTheRoles() {
        val t = TemplateJson.parse("t", """{"name":"x","palette":{"bg1":"#fff","bg2":"#eee","ink":"#000","accent":"#f00","card":"#fff","oncard":"#000"},"layers":[{"type":"rect","fill":"@accent"}]}""").template!!
        val m = Monet.apply(t, pink, false)
        assertEquals(Monet.roles(pink, false).getValue("accent"), m.color("@accent"))
    }

    private fun imported(vararg colors: String): Template {
        val palette = colors.withIndex().associate { (i, c) -> "c${i + 1}" to TemplateJson.parseColor(c)!! }
        val layers = colors.indices.map { Layer.Shape(ShapeKind.RECT, .5f, .5f, .5f, .5f, 0f, Fill.Solid("@c${it + 1}")) }
        return Template("t", "t", "Mine", WidgetSize.SMALL, Fill.Solid("#00000000"), 0f, layers, palette, recolor = "auto")
    }

    @Test fun autoRecolorKeepsLightnessSoReadabilityIsKept() {
        val t = imported("#ffffff", "#101010", "#e0306a")
        val p = Recolor.palette(t, pink)
        // white stays near white, black near black, the pink stays mid-tone, and all of them are Monet's now
        assertTrue(lightness(p.getValue("c1")) > 0.9f)
        assertTrue(lightness(p.getValue("c2")) < 0.3f)
        assertEquals(lightness(t.palette.getValue("c3")), lightness(p.getValue("c3")), 0.12f)
        assertTrue("white became a tinted neutral, not pure white", p.getValue("c1") != 0xFFFFFFFF.toInt() || chroma(p.getValue("c1")) < 0.02f)
        assertTrue(chroma(p.getValue("c3")) > 0.05f)
    }

    @Test fun autoRecolorMapsTheSameHueTogetherAndKeepsAlpha() {
        val t = imported("#e0306a", "#80f0508a", "#2060e0")
        val p = Recolor.palette(t, pink)
        val h1 = toOklch(p.getValue("c1"))[2]; val h2 = toOklch(p.getValue("c2"))[2]; val h3 = toOklch(p.getValue("c3"))[2]
        assertEquals(h1, h2, 6f)                    // two pinks share a family
        assertTrue(Math.abs(h1 - h3) > 20f)         // the blue got another one
        assertEquals(0x80, p.getValue("c2") ushr 24) // transparency kept
    }

    @Test fun differentWallpapersGiveDifferentRecolours() {
        val t = imported("#e0306a")
        assertNotEquals(Recolor.palette(t, pink).getValue("c1"), Recolor.palette(t, Monet.fromSeed(0xFF3A9E5B.toInt())).getValue("c1"))
    }
}
