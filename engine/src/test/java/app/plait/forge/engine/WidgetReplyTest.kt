package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import org.json.JSONObject

class WidgetReplyTest {
    private val assets = File("../content/src/main/assets")
    private val example = assets.resolve("ai-example.json").readText().trim()

    @Test fun exampleMatchesShippedArtAndSurvivesSave() {
        val t = WidgetReply.parse("```json\n$example\n```")
        val shipped = TemplateJson.parse("sample", assets.resolve("templates/night_crossing.json").readText()).template!!
        // the same art, but the one live value in the shipped layer is plain text in the example
        assertEquals(shipped.layers.size, t.layers.size)
        assertEquals(shipped.layers.filterNot { it is Layer.Text }, t.layers.filterNot { it is Layer.Text })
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
            example.replace("h:mm", "not valid"), example.replace("GOOD EVENING", "{unknown}"),
            JSONObject(example).put("id", "u:existing").toString(), JSONObject(example).put("layers", org.json.JSONArray()).toString())) {
            assertThrows(IllegalArgumentException::class.java) { WidgetReply.parse(bad) }
        }
    }
}
