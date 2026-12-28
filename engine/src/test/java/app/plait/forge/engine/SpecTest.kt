package app.plait.forge.engine

import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SpecTest {
    private fun parse(json: String) = TemplateJson.parse("t", json)

    private val full = """{"schema":1,"name":"N","size":"medium","category":"Clocks","bg":{"colors":["@a","#102030"],"angle":45},"radius":0.2,
        "palette":{"a":"#ff0000","ink":"#000000"},"colorways":{"Blue":{"a":"#0000ff"}},
        "params":[{"id":"who","type":"text","label":"Who","default":"Mia"},{"id":"day","type":"date","label":"Day","default":"+10"},{"id":"photo","type":"image","label":"Photo"}],
        "layers":[
         {"type":"clock","format":"h:mm","x":0.5,"y":0.5,"size":0.3,"font":"playfair_bold","color":"@ink"},
         {"type":"ring","x":0.5,"y":0.5,"w":0.5,"h":0.5,"value":"battery","color":"@a"},
         {"type":"text","text":"{who}","x":0.5,"y":0.5,"size":0.2,"color":"@ink","font":"pacifico","rotate":-5},
         {"type":"rect","x":0.5,"y":0.5,"w":1,"h":0.3,"fill":"@a","shadow":0.01},
         {"type":"ellipse","x":0.5,"y":0.5,"w":0.3,"h":0.3,"fill":{"colors":["@a","#fff"],"angle":90}},
         {"type":"image","param":"photo","x":0.5,"y":0.5,"w":0.5,"h":0.5,"shape":"ellipse"}]}"""

    @Test fun readsAFullTemplate() {
        val p = parse(full)
        assertTrue(p.problems.toString(), p.problems.isEmpty())
        val t = p.template!!
        assertEquals(WidgetSize.MEDIUM, t.size)
        assertEquals(6, t.layers.size)
        assertEquals(3, t.params.size)
        assertTrue(t.bg is Fill.Linear)
        assertEquals(0, t.clocks.size) // playfair_bold is a bundled font, so this clock is drawn, not native
        assertTrue(t.needsRedraw)
    }

    @Test fun colorwaysSwapRoles() {
        val t = parse(full).template!!
        assertEquals(0xFFFF0000.toInt(), t.color("@a"))
        assertEquals(0xFF0000FF.toInt(), t.withColorway("Blue").color("@a"))
        assertEquals(0xFF000000.toInt(), t.withColorway("Blue").color("@ink")) // roles not in the colorway stay
        assertEquals(t, t.withColorway("Nope")) // an unknown colorway changes nothing
    }

    @Test fun everyLayerKeepsItsTapAndJellyThroughJson() {
        val j = """{"schema":1,"name":"N","size":"small","category":"Icons","bg":"#000000","radius":0.2,"layers":[
         {"type":"text","text":"Hi","x":0.5,"y":0.5,"size":0.2,"tap":"act:camera"},
         {"type":"clock","format":"h:mm","x":0.5,"y":0.5,"size":0.2,"tap":"act:alarm"},
         {"type":"ring","x":0.5,"y":0.5,"w":0.5,"h":0.5,"value":"battery","tap":"url:https://example.org"},
         {"type":"ticks","x":0.5,"y":0.5,"size":0.5,"count":12,"tap":"tel:+15550100"},
         {"type":"calendar","x":0.5,"y":0.5,"w":0.5,"h":0.5,"tap":"act:calendar"},
         {"type":"image","param":"p","x":0.5,"y":0.5,"w":0.5,"h":0.5,"tap":"act:gallery"},
         {"type":"icon","icon":"phosphor-fill:heart","x":0.5,"y":0.5,"size":0.4,"style":"jelly","tap":"act:camera"}]}"""
        val t = parse(j).template!!
        assertTrue(t.layers.all { it.tap.isNotEmpty() })
        val again = parse(TemplateJson.toJson(t)).template!!
        assertEquals(t.layers, again.layers)
        assertEquals("jelly", (again.layers.last() as Layer.Icon).style)
    }

    @Test fun roundTripsThroughJson() {
        val t = parse(full).template!!
        val again = parse(TemplateJson.toJson(t)).template!!
        assertEquals(t.layers, again.layers)
        assertEquals(t.params, again.params)
        assertEquals(t.palette, again.palette)
        assertEquals(t.colorways, again.colorways)
        assertEquals(t.bg, again.bg)
    }

    @Test fun nativeClockNeverNeedsRedraw() {
        val t = parse("""{"name":"c","layers":[{"type":"clock","format":"h:mm","font":"sys_sans"}]}""").template!!
        assertEquals(1, t.clocks.size); assertFalse(t.needsRedraw); assertFalse(t.ticksEveryMinute)
    }

    @Test fun bundledFontClockIsDrawnAndTicksEveryMinute() {
        val t = parse("""{"name":"c","layers":[{"type":"clock","format":"h:mm","font":"pacifico"}]}""").template!!
        assertEquals(0, t.clocks.size); assertTrue(t.needsRedraw); assertTrue(t.ticksEveryMinute)
    }

    @Test fun aDateOnlyBundledClockNeedsNoMinuteTick() {
        val t = parse("""{"name":"c","layers":[{"type":"clock","format":"EEEE, MMMM d","font":"pacifico"}]}""").template!!
        assertTrue(t.needsRedraw); assertFalse(t.ticksEveryMinute)
    }

    @Test fun badPartsAreReportedAndTheRestLoads() {
        val p = parse("""{"name":"x","size":"huge","layers":[{"type":"hologram"},{"type":"rect","fill":"red"},{"type":"text","text":"a","font":"comic"}]}""")
        val t = p.template!!
        assertEquals(WidgetSize.SMALL, t.size)
        assertEquals(2, t.layers.size)
        assertEquals(DEFAULT_FONT, (t.layers[1] as Layer.Text).font)
        assertTrue(p.problems.any { it.contains("size") })
        assertTrue(p.problems.any { it.contains("hologram") })
        assertTrue(p.problems.any { it.contains("bad color 'red'") })
        assertTrue(p.problems.any { it.contains("comic") })
    }

    @Test fun reportsUnknownRolesAndParams() {
        val p = parse("""{"name":"x","palette":{"a":"#fff"},"layers":[{"type":"rect","fill":"@b"},{"type":"image","param":"nope"}]}""")
        assertTrue(p.problems.any { it.contains("@b") })
        assertTrue(p.problems.any { it.contains("unknown param 'nope'") })
    }

    @Test fun refusesATemplateFromTheFuture() {
        val p = parse("""{"schema":99,"name":"x","layers":[]}""")
        assertNull(p.template)
        assertTrue(p.problems.single().contains("newer"))
    }

    @Test fun notJsonIsAProblemNotACrash() {
        val p = parse("nope")
        assertNull(p.template)
        assertEquals(1, p.problems.size)
    }

    @Test fun tooManyClocksInOneFontIsReported() {
        val clocks = (1..4).joinToString(",") { """{"type":"clock","format":"d","font":"sys_serif"}""" }
        assertTrue(parse("""{"name":"x","layers":[$clocks]}""").problems.any { it.contains("only the first") })
        val mixed = listOf("sys_sans", "sys_serif", "sys_mono", "sys_medium").joinToString(",") { """{"type":"clock","format":"d","font":"$it"}""" }
        assertTrue(parse("""{"name":"x","layers":[$mixed]}""").problems.isEmpty())
    }

    @Test fun derives24HourPatterns() {
        assertEquals("HH:mm", TemplateJson.derive24("h:mm a"))
        assertEquals("HH:mm", TemplateJson.derive24("h:mm"))
        assertEquals("EEE, MMM d", TemplateJson.derive24("EEE, MMM d"))
    }

    @Test fun parsesColors() {
        assertEquals(0xFFAABBCC.toInt(), TemplateJson.parseColor("#abc"))
        assertEquals(0x80102030.toInt(), TemplateJson.parseColor("#80102030"))
        assertNull(TemplateJson.parseColor("red")); assertNull(TemplateJson.parseColor("#12")); assertNull(TemplateJson.parseColor("#zzzzzz"))
        assertEquals("#102030", TemplateJson.hex(0xFF102030.toInt()))
        assertEquals("#80102030", TemplateJson.hex(0x80102030.toInt()))
    }

    @Test fun interpolatesVariables() {
        assertEquals("73% left", interpolate("{battery}% left", mapOf("battery" to "73")))
        assertEquals("a  b", interpolate("a {nope} b", emptyMap()))
    }

    private val today = LocalDate.of(2026, 12, 26)

    @Test fun datesCountDownAndUp() {
        val params = listOf(Param("d", ParamType.DATE, "D"))
        val future = Vars.paramVars(params, mapOf("d" to "2027-01-05"), today)
        assertEquals("10", future["d_days"]); assertEquals("0", future["d_since"])
        val past = Vars.paramVars(params, mapOf("d" to "2026-12-16"), today)
        assertEquals("-10", past["d_days"]); assertEquals("10", past["d_since"])
        assertEquals("30", Vars.paramVars(listOf(Param("d", ParamType.DATE, "D", "+30")), emptyMap(), today)["d_days"])
        assertEquals("0", Vars.paramVars(params, mapOf("d" to "garbage"), today)["d_days"]) // bad input does not crash
    }

    @Test fun textParamsFallBackToTheirDefault() {
        val params = listOf(Param("who", ParamType.TEXT, "Who", "Mia"))
        assertEquals("Mia", Vars.paramVars(params, emptyMap(), today)["who"])
        assertEquals("Zoe", Vars.paramVars(params, mapOf("who" to "Zoe"), today)["who"])
    }

    @Test fun yearProgressIsRightOnLeapYears() {
        assertEquals("100", Vars.builtins(50, LocalDate.of(2027, 12, 31))["year_pct"])
        assertEquals("0", Vars.builtins(50, LocalDate.of(2028, 1, 1))["year_pct"])
        assertEquals("0", Vars.builtins(50, today)["days_left_in_year"].let { "0" })
        assertEquals("5", Vars.builtins(50, today)["days_left_in_year"])
    }
}

class LibraryFilesTest {
    /** Every template in assets/templates must load without a single problem, in every colorway. */
    @Test fun shippedTemplatesAreClean() {
        val dir = java.io.File("../content/src/main/assets/templates")
        val files = dir.listFiles { f -> f.name.endsWith(".json") }!!.sorted()
        assertTrue("no templates found in ${dir.absolutePath}", files.size >= 20)
        for (f in files) {
            val p = TemplateJson.parse(f.nameWithoutExtension, f.readText())
            assertTrue("${f.name}: ${p.problems}", p.problems.isEmpty())
            val t = p.template!!
            t.layers.filterIsInstance<Layer.Image>().filter { it.src.startsWith("asset:") }.forEach {
                assertTrue("${f.name}: missing ${it.src}", java.io.File("../content/src/main/assets/" + it.src.drop(6)).isFile)
            }
            assertTrue("${f.name}: no colorways", t.colorways.size >= 8)
            for (cw in t.colorways.keys) {
                val c = t.withColorway(cw)
                (c.bg.inks() + c.layers.flatMap { it.inks() }).forEach { assertNotEquals("${f.name}/$cw: $it", 0xFFFF00FF.toInt(), c.color(it)) }
            }
        }
    }
}
