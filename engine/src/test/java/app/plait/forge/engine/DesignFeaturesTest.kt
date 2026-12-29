package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class DesignFeaturesTest {
    private fun shipped(id: String) = TemplateJson.parse(id, File("../content/src/main/assets/templates/$id.json").readText()).template!!

    @Test fun aDesignSaysWhatItUses() {
        assertEquals(setOf("anim"), DesignFeatures.required(shipped("retro_grid")))
        assertEquals(setOf("anim", "anim.pause"), DesignFeatures.required(shipped("shine_clock")))
        assertEquals(setOf("tools"), DesignFeatures.required(shipped("tool_water")))
        assertEquals(setOf("tools"), DesignFeatures.required(shipped("tool_torch")))
        assertTrue(DesignFeatures.required(shipped("steps_ring")).isEmpty())
    }

    @Test fun savedDesignsListThemAndOnlyWhenThereAreAny() {
        val json = JSONObject(TemplateJson.toJson(shipped("shine_clock")))
        assertEquals(listOf("anim", "anim.pause"), DesignFeatures.listed(json))
        assertFalse(JSONObject(TemplateJson.toJson(shipped("steps_ring"))).has("requires"))
    }

    @Test fun everyFeatureADesignCanUseIsOneThisBuildKnows() {
        File("../content/src/main/assets/templates").listFiles { f -> f.name.endsWith(".json") }!!.forEach { f ->
            val t = TemplateJson.parse(f.name, f.readText()).template!!
            assertTrue(f.name, DesignFeatures.KNOWN.containsAll(DesignFeatures.required(t)))
        }
    }

    @Test fun anOlderReaderRefusesADesignThatNeedsMoreThanItKnows() {
        val json = TemplateJson.toJson(shipped("shine_clock"))
        // a build that knows animation but not pauses
        val old = TemplateJson.parse("x", json, known = setOf("anim", "tools"))
        assertNull(old.template); assertTrue(old.problems.single(), old.problems.single().contains("anim.pause") && old.problems.single().contains("newer app"))
        assertNotNull(TemplateJson.parse("x", json).template)
        // a design with no list (every design saved before this) still reads
        assertNotNull(TemplateJson.parse("x", JSONObject(json).also { it.remove("requires") }.toString()).template)
    }

    @Test fun aNewerSchemaIsStillRefused() {
        assertNull(TemplateJson.parse("x", JSONObject(TemplateJson.toJson(shipped("steps_ring"))).put("schema", SCHEMA_VERSION + 1).toString()).template)
    }

    @Test fun migrationsRunInOrderFromTheDesignsSchema() {
        val steps = mapOf<Int, (JSONObject) -> JSONObject>(
            1 to { o -> o.put("name", o.getString("name") + "+1") },
            2 to { o -> o.put("name", o.getString("name") + "+2") },
        )
        val old = JSONObject().put("schema", 1).put("name", "a")
        val up = DesignMigrations.migrate(old, 1, 3, steps)
        assertEquals("a+1+2", up.getString("name")); assertEquals(3, up.getInt("schema"))
        // a design already at the newest schema is left alone, and a missing step is skipped
        assertEquals("a", DesignMigrations.migrate(JSONObject().put("name", "a"), 3, 3, steps).getString("name"))
        assertEquals("a", DesignMigrations.migrate(JSONObject().put("name", "a"), 1, 3, emptyMap()).getString("name"))
        assertEquals("a", DesignMigrations.migrate(JSONObject().put("name", "a").put("schema", 1), SCHEMA_VERSION).getString("name")) // none exist yet
    }
}
