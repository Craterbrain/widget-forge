package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import org.json.JSONObject

class WidgetReplyTest {
    private val assets = File("../content/src/main/assets")
    private val example = assets.resolve("widget-prompt.txt").readLines().first { it.startsWith("{") }

    @Test fun exampleMatchesShippedArtAndSurvivesSave() {
        val t = WidgetReply.parse("```json\n$example\n```")
        val shipped = TemplateJson.parse("sample", assets.resolve("templates/night_crossing.json").readText()).template!!
        assertEquals(shipped.layers, t.layers)
        assertEquals(shipped.palette, t.palette)
        assertEquals("new", t.id)
        assertEquals(t.layers, TemplateJson.parse("saved", TemplateJson.toJson(t)).template!!.layers)
    }

    @Test fun differentDesignAndSizes() {
        for (size in WidgetSize.entries) {
            val obj = JSONObject(example).put("size", size.name.lowercase()).put("name", "Orbit")
            obj.put("layers", org.json.JSONArray("""[{"type":"ring","x":0.5,"y":0.5,"w":0.8,"h":0.8,"stroke":0.1,"value":"battery","color":"@accent"}]"""))
            val t = WidgetReply.parse(obj.toString())
            assertEquals(size, t.size)
            assertTrue(t.layers.single() is Layer.Ring)
        }
    }

    @Test fun rejectsBrokenAndUnsupportedReplies() {
        for (bad in listOf("not JSON", example.dropLast(3), example.replace("dmserif", "file:bad"),
            example.replace("ellipse", "image"), example.replace("@bg1", "@missing"),
            example.replace("h:mm", "not valid"), example.replace("{battery_pct}", "{unknown}"),
            JSONObject(example).put("id", "u:existing").toString(), JSONObject(example).put("layers", org.json.JSONArray()).toString())) {
            assertThrows(IllegalArgumentException::class.java) { WidgetReply.parse(bad) }
        }
    }
}
