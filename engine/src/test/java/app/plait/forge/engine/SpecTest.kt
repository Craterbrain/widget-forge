package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test

class SpecTest {
    private fun parse(json: String) = TemplateJson.parse("t", json)

    @Test fun readsAFullTemplate() {
        val p = parse("""{"schema":1,"name":"N","size":"medium","bg":"#102030","radius":0.2,"layers":[
            {"type":"clock","format":"h:mm","x":0.5,"y":0.5,"size":0.3,"bold":true},
            {"type":"ring","x":0.5,"y":0.5,"w":0.5,"h":0.5,"value":"battery","color":"#4ade80"},
            {"type":"text","text":"{battery_pct}","x":0.5,"y":0.5,"size":0.2},
            {"type":"rect","x":0,"y":0,"w":1,"h":0.3,"color":"#e5484d"}]}""")
        assertTrue(p.problems.toString(), p.problems.isEmpty())
        val t = p.template!!
        assertEquals(WidgetSize.MEDIUM, t.size)
        assertEquals(4, t.layers.size)
        assertEquals(0xFF102030.toInt(), t.bg)
        assertEquals(1, t.clocks.size)
        assertTrue(t.needsRedraw)
    }

    @Test fun clockOnlyTemplateNeverNeedsRedraw() {
        val t = parse("""{"name":"c","layers":[{"type":"clock","format":"h:mm"}]}""").template!!
        assertFalse(t.needsRedraw)
    }

    @Test fun badPartsAreReportedAndTheRestLoads() {
        val p = parse("""{"name":"x","size":"huge","layers":[{"type":"hologram"},{"type":"rect","color":"red"}]}""")
        assertNotNull(p.template)
        assertEquals(WidgetSize.SMALL, p.template!!.size)
        assertEquals(1, p.template!!.layers.size)
        assertEquals(3, p.problems.size) // size, layer type, colour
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

    @Test fun tooManyClocksIsReported() {
        val clocks = (1..5).joinToString(",") { """{"type":"clock","format":"d"}""" }
        assertTrue(parse("""{"name":"x","layers":[$clocks]}""").problems.any { it.contains("only the first") })
    }

    @Test fun derives24HourPatterns() {
        assertEquals("HH:mm", TemplateJson.derive24("h:mm a"))
        assertEquals("HH:mm", TemplateJson.derive24("h:mm"))
        assertEquals("EEE, MMM d", TemplateJson.derive24("EEE, MMM d"))
    }

    @Test fun parsesColors() {
        assertEquals(0xFFAABBCC.toInt(), TemplateJson.parseColor("#abc"))
        assertEquals(0xFF102030.toInt(), TemplateJson.parseColor("#102030"))
        assertEquals(0x80102030.toInt(), TemplateJson.parseColor("#80102030"))
        assertNull(TemplateJson.parseColor("red"))
        assertNull(TemplateJson.parseColor("#12"))
        assertNull(TemplateJson.parseColor("#zzzzzz"))
    }

    @Test fun interpolatesVariables() {
        assertEquals("73% left", interpolate("{battery}% left", mapOf("battery" to "73")))
        assertEquals("a  b", interpolate("a {nope} b", emptyMap()))
    }
}
