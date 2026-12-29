package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * Every field of every kind of layer must survive being saved and read back. Each kind is built twice, once with every field set to something other than its default and once
 * with the least that is allowed; a field that is the same in both is a field this test does not exercise, and it fails by name. So a field added to a layer without being saved
 * (or without being added here) is caught the same day.
 */
class LayerCodecTest {
    private val spec = Anim.parse(JSONObject("""{"repeat":3,"step":{"x":0.1,"y":0.2,"rotate":5},"jitter":{"x":0.3,"y":0.2,"seed":4},"pause":0.2,"tracks":[{"p":"dy","from":0,"to":0.5,"ease":"in","mode":"bounce","cycles":2,"phase":0.25}]}"""))

    private val full: List<Layer> = listOf(
        Layer.Text("hi {x}", .1f, .2f, .3f, "@ink", "fredoka", Align.RIGHT, .02f, 7f, .5f, true, .1f, "@accent", "act:camera", "bob:2@0.5", spec),
        Layer.Clock("h:mm a", "HH:mm", .1f, .2f, .3f, "@ink", "dmserif", Align.LEFT, .6f, true, .05f, 90, "#ff0000", "act:alarms"),
        Layer.Shape(ShapeKind.ARC, .1f, .2f, .3f, .4f, .2f, Fill.Linear(listOf("@bg1", "@bg2"), 45f), "#00ff00", .01f, .02f, 10f, .7f, 120f, "minute", .5f, .6f, "act:maps", "pulse", spec),
        Layer.Ticks(.1f, .2f, .7f, 20, .02f, .06f, "@ink", true, "battery", .5f, "act:alarms"),
        Layer.Icon("iconoir:heart", .1f, .2f, .3f, "@accent", 1.5f, 5f, .4f, "act:phone", "sticker", "sway", spec),
        Layer.Calendar(.1f, .2f, .5f, .65f, "dmserif", "@ink", "@accent", "#112233", false, .6f, "act:calendar"),
        Layer.Ring(.1f, .2f, .5f, .6f, .2f, "@accent", "battery", .5f, "act:settings"),
        Layer.Image("photo", .1f, .2f, .3f, .4f, ShapeKind.ELLIPSE, .3f, "#ffffff", .02f, .03f, 4f, .8f, "bitmaps/a.png", "act:gallery", "#ff0000", 15, "frames", "contain", spec),
    )

    private val least: List<Layer> = listOf(
        Layer.Text("", 0f, 0f, .1f, "#000000"),
        Layer.Clock("h:mm", "H:mm", 0f, 0f, .1f, "#000000"),
        Layer.Shape(ShapeKind.RECT, 0f, 0f, 0f, 0f, 0f, Fill.Solid("#000000")),
        Layer.Ticks(0f, 0f, .8f, 12, .01f, .04f, "#000000"),
        Layer.Icon("iconoir:star", 0f, 0f, .2f, "#000000"),
        Layer.Calendar(0f, 0f, .8f, .6f, "quicksand", "#000000", "#000001", "#000002"),
        Layer.Ring(0f, 0f, 0f, 0f, .08f, "#000000", ""),
        Layer.Image("pic", 0f, 0f, 0f, 0f),
    )

    private val palette = mapOf("ink" to 0xFF111111.toInt(), "accent" to 0xFFFF0066.toInt(), "bg1" to 0xFFFFFFFF.toInt(), "bg2" to 0xFFEEEEEE.toInt())
    private fun template(l: Layer) = Template("t", "x", "Mine", WidgetSize.SMALL, Fill.Solid("@bg1"), .1f, listOf(l), palette, params = listOf(Param("photo", ParamType.IMAGE, "Photo"), Param("pic", ParamType.IMAGE, "Pic")))

    @Test fun everyKindOfLayerComesBackAsItWentIn() {
        for (l in full) {
            val json = TemplateJson.toJson(template(l))
            val back = TemplateJson.parse("t", json).template!!.layers.single()
            assertEquals("${l::class.simpleName}: $json", l, back)
        }
    }

    @Test fun theLeastAKindNeedsComesBackToo() {
        for (l in least) assertEquals(l::class.simpleName, l, TemplateJson.parse("t", TemplateJson.toJson(template(l))).template!!.layers.single())
    }

    @Test fun noFieldOfAnyKindIsLeftOutOfTheFullInstance() {
        assertEquals("one full and one least layer per kind", full.map { it::class }, least.map { it::class })
        for ((f, m) in full.zip(least)) {
            val fields = f::class.java.declaredFields.filter { !it.isSynthetic && !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            assertTrue(f::class.simpleName, fields.isNotEmpty())
            for (field in fields) {
                field.isAccessible = true
                assertNotEquals("${f::class.simpleName}.${field.name} is the same in the full and the least instance: set it in the full one (and save it)", field.get(m), field.get(f))
            }
        }
    }

    @Test fun everyKindOfLayerIsCovered() {
        // a new kind of layer must be added to both lists
        assertEquals(Layer::class.java.declaredClasses.count { Layer::class.java.isAssignableFrom(it) && it != Layer::class.java }, full.size)
    }
}
