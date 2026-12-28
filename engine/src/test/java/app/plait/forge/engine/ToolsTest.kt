package app.plait.forge.engine

import app.plait.forge.engine.data.*
import app.plait.forge.engine.icons.TapActions
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ToolsTest {
    private fun tapped(tap: String, text: String = "x") = Template("t", "t", "Tools", WidgetSize.SMALL, Fill.Solid("#fff"), 0f, listOf(Layer.Text(text, .5f, .5f, .1f, "#000", tap = tap)))

    @Test fun countsGoUpAndDownButNeverBelowZero() {
        assertEquals(3, WidgetState.next(2, WidgetState.Op.Add(1)))
        assertEquals(0, WidgetState.next(0, WidgetState.Op.Add(-1)))
        assertEquals(1, WidgetState.next(0, WidgetState.Op.Toggle)); assertEquals(0, WidgetState.next(1, WidgetState.Op.Toggle))
        assertEquals(0, WidgetState.next(7, WidgetState.Op.Reset))
    }

    @Test fun opsAreParsedStrictly() {
        assertEquals(WidgetState.Op.Add(1), WidgetState.parseOp("+1")); assertEquals(WidgetState.Op.Add(-5), WidgetState.parseOp("-5"))
        assertNull(WidgetState.parseOp("1")); assertNull(WidgetState.parseOp("+x")); assertNull(WidgetState.parseOp("drop"))
    }

    @Test fun aDailyCountStartsOverTheNextDay() {
        val mon = LocalDate.of(2026, 12, 28); val tue = mon.plusDays(1)
        val cell = "5|day|" + WidgetState.periodKey("day", mon)
        assertEquals(5, WidgetState.read(cell, mon)); assertEquals(0, WidgetState.read(cell, tue))
        // a weekly tick lasts the ISO week
        val wk = "1|week|" + WidgetState.periodKey("week", mon)
        assertEquals(1, WidgetState.read(wk, mon.plusDays(5))); assertEquals(0, WidgetState.read(wk, mon.plusDays(7)))
        assertEquals(4, WidgetState.read("4||", tue)) // no period: forever
        assertEquals(0, WidgetState.read(null, mon)); assertEquals(0, WidgetState.read("junk", mon))
    }

    @Test fun tapSpecsAreCheckedBeforeTheyRun() {
        assertTrue(TapActions.valid("state:water:+1:{_id}:day")); assertTrue(TapActions.valid("state:d3:toggle:42:week")); assertTrue(TapActions.valid("state:count:reset:7"))
        assertFalse(TapActions.valid("state:water:+1")); assertFalse(TapActions.valid("state:water:rm:7")); assertFalse(TapActions.valid("state:wa ter:+1:7")); assertFalse(TapActions.valid("state:water:+1:7:month"))
        assertTrue(TapActions.valid("sys:torch")); assertTrue(TapActions.valid("sys:dnd")); assertFalse(TapActions.valid("sys:reboot")); assertFalse(TapActions.valid("sys:"))
    }

    @Test fun aSwitchThatNeedsAPermissionAsksForIt() {
        assertEquals(setOf(Need.DND), Need.of(tapped("sys:dnd")))
        assertEquals(setOf(Need.BRIGHTNESS), Need.of(tapped("sys:brightness")))
        assertEquals(setOf(Need.DND), Need.of(tapped("", "{dnd_state}")))
        assertEquals(setOf(Need.USAGE), Need.of(tapped("", "{screen_time}")))
        // the flashlight, the ringer, the counts and the phone's own vitals need nothing
        assertEquals(emptySet<Need>(), Need.of(tapped("sys:torch", "{torch_state} {ringer_state} {storage_pct} {ram_free} {uptime} {net} {next_alarm} {s_water} {s_water_pct}")))
        assertEquals(emptySet<Need>(), Need.of(tapped("state:water:+1:{_id}:day")))
    }

    @Test fun vitalsAreReadable() {
        assertEquals("2d 5h", PhoneVitals.uptime((2 * 1440 + 5 * 60 + 9) * 60_000L)); assertEquals("45m", PhoneVitals.uptime(45 * 60_000L)); assertEquals("1h 5m", PhoneVitals.duration(65 * 60_000L))
        assertEquals("1.5 GB", PhoneVitals.gb(3L shl 29)); assertEquals("128 GB", PhoneVitals.gb(128L shl 30))
    }

    @Test fun everyToolsDesignTapsOnlyWhatIsValidAndAsksForWhatItUses() {
        val lib = java.io.File("src/main/assets/templates").listFiles { f -> f.name.startsWith("tool_") }!!
        assertTrue(lib.size >= 10)
        lib.forEach { f ->
            val t = TemplateJson.parse(f.name, f.readText()).template!!
            t.layers.filter { it.tap.isNotEmpty() }.forEach { l -> assertTrue("${f.name}: ${l.tap}", TapActions.valid(l.tap.replace("{_id}", "1"))) }
            assertEquals(f.name, "Tools", t.category)
        }
        fun need(id: String) = Need.of(TemplateJson.parse(id, java.io.File("src/main/assets/templates/$id.json").readText()).template!!)
        assertEquals(setOf(Need.DND), need("tool_dnd")); assertEquals(setOf(Need.USAGE), need("tool_screen"))
        assertEquals(setOf(Need.DND, Need.BRIGHTNESS), need("tool_switches")); assertEquals(emptySet<Need>(), need("tool_water"))
    }
}
