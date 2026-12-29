package app.plait.forge.engine

import app.plait.forge.engine.pack.Pack
import app.plait.forge.engine.spec.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DiagnosticsTest {
    private val assets = File("../content/src/main/assets")
    private val example = assets.resolve("ai-example.json").readText().trim()
    private fun shipped(id: String) = assets.resolve("templates/$id.json").readText()

    @Test fun aDesignThatOpensIsOkAndItsNotesAreWarnings() {
        val d = Diagnostics.design(shipped("retro_grid"))
        assertTrue(d.ok); assertNotNull(d.value); assertTrue(d.errors.isEmpty()); assertTrue(d.warnings.isEmpty()); assertNull(d.message)
        val noted = Diagnostics.design("""{"name":"x","size":"small","layers":[{"type":"text","text":"hi","font":"nope","x":0.5,"y":0.5,"size":0.2,"color":"#fff"}]}""")
        assertTrue(noted.ok); assertEquals("unknown-font", noted.warnings.single().code)
    }

    @Test fun aDesignThatCannotBeUsedHasErrorsAndNoValue() {
        for ((json, code) in listOf("not json at all" to "not-json", JSONObject(shipped("steps_ring")).put("schema", 9).toString() to "newer-app",
            JSONObject(shipped("retro_grid")).put("requires", org.json.JSONArray(listOf("teleport"))).toString() to "newer-app")) {
            val d = Diagnostics.design(json)
            assertFalse(json, d.ok); assertNull(d.value); assertEquals(code, d.errors.first().code); assertNotNull(d.message)
        }
    }

    @Test fun anAiReplyIsAnErrorWithASentenceToSendBack() {
        assertTrue(Diagnostics.reply(example) { true }.ok)
        // an icon the app lacks
        val lacking = Diagnostics.reply(JSONObject(example).put("layers", org.json.JSONArray("""[{"type":"icon","icon":"emoji:nonexistent-thing","x":0.5,"y":0.5,"size":0.2,"color":"@ink"}]""")).toString()) { false }
        assertFalse(lacking.ok); assertEquals("unknown-icon", lacking.errors.single().code); assertTrue(lacking.message!!.contains("emoji:nonexistent-thing"))
        // broken JSON, an unsupported field, and a loop that jumps, each a sentence and not an exception
        assertEquals("not-json", Diagnostics.reply("{ nope") { true }.errors.single().code)
        assertEquals("unsupported", Diagnostics.reply(JSONObject(example).put("id", "u:x").toString()) { true }.errors.single().code)
        val jump = JSONObject(example).put("layers", org.json.JSONArray("""[{"type":"rect","x":0.5,"y":0.5,"w":0.3,"h":0.1,"fill":"@ink","anim":{"tracks":[{"p":"dx","from":0,"to":0.3}]}}]""")).toString()
        assertEquals("loop-not-closed", Diagnostics.reply(jump) { true }.errors.single().code)
        // deeply nested JSON must not crash
        assertFalse(Diagnostics.reply("[".repeat(50000)) { true }.ok)
    }

    @Test fun aPackIsReadOrExplained() {
        val t = TemplateJson.parse("x", shipped("shine_clock")).template!!
        val ok = Diagnostics.pack(Pack.export(t, "me")); assertTrue(ok.ok); assertEquals("Shine", ok.value!!.template.name)
        val bad = Diagnostics.pack(byteArrayOf(1, 2, 3)); assertFalse(bad.ok); assertNull(bad.value); assertEquals("not-a-pack", bad.errors.single().code)
    }

    @Test fun everyProblemHasACodeAndUnknownOnesAreOther() {
        assertEquals("other", Problems.codeOf("something new went wrong"))
        assertEquals("loop-not-closed", Problems.codeOf("layer 3: anim: the loop does not close: copy 1 jumps"))
        assertEquals("too-many-pictures", Problems.codeOf("30 different pictures; 24 at most fit"))
        assertEquals("anim: x", Problem("anim: x").toString())
    }
}
