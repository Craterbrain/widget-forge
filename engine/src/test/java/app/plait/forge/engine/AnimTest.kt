package app.plait.forge.engine

import app.plait.forge.engine.spec.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AnimTest {
    private val example = File("../content/src/main/assets/ai-example.json").readText().trim()
    private fun line(a: String) = Layer.Shape(ShapeKind.RECT, .5f, .5f, 1f, .012f, 0f, Fill.Solid("@accent"), anim = Anim.parse(JSONObject(a)))
    private val grid = """{"repeat":8,"tracks":[{"p":"dy","from":0,"to":0.56,"ease":"in"},{"p":"sy","from":0.3,"to":2.5,"ease":"in"},{"p":"alpha","from":0,"to":1,"ease":"in"}]}"""
    private fun reply(layer: String, extra: JSONObject.() -> Unit = {}) = JSONObject(example).put("layers", JSONArray("[$layer]")).apply(extra).toString()
    private fun anim(a: String, type: String = "rect") = if (type != "text" && type != "icon")
        """{"type":"$type","x":0.5,"y":0.5,"w":${if (type == "rect") 1 else 0.5},"h":${if (type == "rect") 0.012 else 0.4},"fill":"@accent","anim":$a}""" else """{"type":"$type","x":0.5,"y":0.5,"size":0.2,"color":"@ink","${if (type == "text") "text" else "icon"}":"${if (type == "text") "hi" else "material-fill:star"}","anim":$a}"""

    @Test fun copiesAreAShareOfACycleBehindEachOther() {
        val ys = Anim.expand(line(grid), 0f).map { it.y }
        assertEquals(8, ys.size)
        // easing "in" is slow then fast: the copies are bunched near the start and spread toward the end
        val sorted = ys.sorted()
        assertTrue(sorted.zipWithNext { a, b -> b - a }.let { gaps -> gaps.last() > gaps.first() * 3 })
    }

    @Test fun aStaggeredSetLoopsWithNoSeam() {
        // by default the copies move one share (1/repeat) of a cycle over the whole loop, so the set of pictures at the end of the loop is the one it started as
        val a = Anim.expand(line(grid), 0f).map { Math.round(it.y * 1000) }.sorted()
        val mid = Anim.expand(line(grid), .5f).map { Math.round(it.y * 1000) }.sorted()
        assertNotEquals("it moves", a, mid)
        val c = Anim.expand(line(grid), 1f).map { Math.round(it.y * 1000) }.sorted()
        assertEquals(a, c)
    }

    @Test fun trackPropertiesAddOrMultiply() {
        val l = Layer.Shape(ShapeKind.RECT, .5f, .5f, .4f, .2f, 0f, Fill.Solid("@a"), rotate = 10f, alpha = .8f, anim = Anim.parse(JSONObject(
            """{"tracks":[{"p":"dx","from":0.1,"to":0.1},{"p":"rotate","from":5,"to":5},{"p":"scale","from":2,"to":2},{"p":"sx","from":0.5,"to":0.5},{"p":"alpha","from":0.5,"to":0.5}]}""")))
        val r = Anim.expand(l, 0.3f).single() as Layer.Shape
        assertEquals(.6f, r.x, 1e-5f); assertEquals(.5f, r.y, 1e-5f); assertEquals(15f, r.rotate, 1e-5f)
        assertEquals(.4f, r.w, 1e-5f); assertEquals(.4f, r.h, 1e-5f); assertEquals(.4f, r.alpha, 1e-5f)
        assertNull(r.anim)
        val text = Layer.Text("hi", .5f, .5f, .1f, "@ink", anim = l.anim)
        assertEquals(.2f, (Anim.expand(text, 0f).single() as Layer.Text).size, 1e-5f) // scale applies, sx does not
    }

    @Test fun bounceGoesToAndBackAndLoopRestarts() {
        val bounce = Anim.parse(JSONObject("""{"tracks":[{"p":"dy","from":0,"to":1,"mode":"bounce"}]}""")).tracks.single()
        assertEquals(0f, MotionOracle.value(bounce, 0f, 0, 1), 1e-5f); assertEquals(1f, MotionOracle.value(bounce, .5f, 0, 1), 1e-5f); assertEquals(0f, MotionOracle.value(bounce, 1f, 0, 1), 1e-4f)
        val loop = Anim.parse(JSONObject("""{"tracks":[{"p":"dy","from":0,"to":1,"cycles":2}]}""")).tracks.single()
        assertEquals(.5f, MotionOracle.value(loop, .25f, 0, 1), 1e-5f); assertEquals(0f, MotionOracle.value(loop, .5f, 0, 1), 1e-5f)
    }

    @Test fun easesAreShapedAsDescribed() {
        assertEquals(.25f, MotionOracle.ease("in", .5f), 1e-6f); assertEquals(.125f, MotionOracle.ease("in3", .5f), 1e-6f); assertEquals(.75f, MotionOracle.ease("out", .5f), 1e-6f); assertEquals(.5f, MotionOracle.ease("inout", .5f), 1e-6f)
        assertEquals(.3f, MotionOracle.ease("linear", .3f), 1e-6f); assertEquals(.3f, MotionOracle.ease("nonsense", .3f), 1e-6f)
    }

    @Test fun jitterAndStepScatterCopiesTheSameWayEveryTime() {
        val l = line("""{"repeat":6,"step":{"x":0.05},"jitter":{"x":0.2,"y":0.1,"seed":4},"tracks":[{"p":"alpha","from":1,"to":1}]}""")
        val a = Anim.expand(l, 0f); val b = Anim.expand(l, .7f)
        assertEquals(a.map { it.x to it.y }, b.map { it.x to it.y })
        a.forEachIndexed { i, c -> assertEquals(.5f + .05f * i, c.x, .2f + 1e-4f); assertEquals(.5f, c.y, .1f + 1e-4f) }
        assertTrue("not all in one place", a.map { it.y }.toSet().size > 3)
    }

    @Test fun anAnimationWithNothingUsableLeavesTheLayerAlone() {
        // an unknown property is dropped; with no track left there is no animation at all
        val spec = Anim.parse(JSONObject("""{"repeat":3,"tracks":[{"p":"colour","from":0,"to":1},{"p":"dy"}]}"""))
        assertEquals(1, spec.tracks.size) // "dy" without from and to reads as 0 to 1, as the lenient reader promises
        val none = Anim.parse(JSONObject("""{"tracks":[{"p":"colour","from":0,"to":1}]}"""))
        assertTrue(none.tracks.isEmpty())
        val plain = Layer.Shape(ShapeKind.RECT, .5f, .5f, 1f, 1f, 0f, Fill.Solid("@a"))
        assertEquals(listOf<Layer>(plain), Anim.expand(plain, .3f)); assertEquals(1, Anim.copies(plain)); assertNull(Anim.problem(plain))
        // a design whose only animation has no usable track reads as a still
        val t = TemplateJson.parse("x", """{"name":"x","size":"small","palette":{"a":"#fff"},"frames":8,"layers":[{"type":"rect","x":0.5,"y":0.5,"w":1,"h":1,"fill":"@a","anim":{"tracks":[{"p":"colour","from":0,"to":1}]}}]}""").template!!
        assertNull(t.layers.single().anim); assertFalse(t.animated)
    }

    @Test fun valuesOutOfRangeAreBroughtInToRange() {
        val s = Anim.parse(JSONObject("""{"repeat":999,"pause":5,"step":{"x":99},"tracks":[{"p":"dx","from":-500,"to":500,"cycles":0,"phase":7}]}"""))
        assertEquals(Anim.MAX_REPEAT, s.repeat); assertEquals(Anim.MAX_PAUSE, s.pause, 1e-6f); assertEquals(10f, s.stepX, 1e-6f)
        val tr = s.tracks.single(); assertEquals(-10f, tr.from, 1e-6f); assertEquals(10f, tr.to, 1e-6f); assertEquals(.01f, tr.cycles!!, 1e-6f); assertEquals(1f, tr.phase, 1e-6f)
    }

    @Test fun animSurvivesSavingAndReading() {
        val t = WidgetReply.parse(reply(anim(grid)) { put("frames", 14) })
        val l = t.layers.single() as Layer.Shape
        assertTrue(l.anim != null); assertEquals(14, t.animFrames)
        val json = TemplateJson.toJson(t)
        val layer = JSONObject(json).getJSONArray("layers").getJSONObject(0)
        assertTrue(layer.has("anim")); assertFalse(layer.has("motion"))
        val back = TemplateJson.parse("x", json).template!!
        assertEquals(t.layers, back.layers)
        assertEquals(14, back.animFrames); assertTrue(back.animated)
    }

    @Test fun anAnimationAsksForFramesUnlessTheyAreGiven() {
        assertEquals(16, WidgetReply.parse(reply(anim(grid))).animFrames)
        assertEquals(0, WidgetReply.parse(reply("""{"type":"rect","x":0.5,"y":0.5,"w":1,"h":0.1,"fill":"@accent"}""")).animFrames)
    }

    @Test fun aReplyMayAnimateTextIconsAndShapes() {
        val a = """{"repeat":3,"jitter":{"x":0.3,"y":0.2,"seed":7},"tracks":[{"p":"scale","from":0,"to":1.5,"ease":"out"},{"p":"alpha","from":1,"to":0},{"p":"dy","from":0,"to":-0.2,"mode":"bounce"}]}"""
        for (type in listOf("rect", "ellipse", "heart", "text", "icon")) WidgetReply.parse(reply(anim(a, type)))
    }

    @Test fun badAnimationsAreRefusedWithASentence() {
        val bad = mapOf(
            "unknown property" to """{"tracks":[{"p":"colour","from":0,"to":1}]}""",
            "sx on text" to null, "no tracks" to """{"repeat":2}""", "too many copies" to """{"repeat":99,"tracks":[{"p":"dy","from":0,"to":1}]}""",
            "missing to" to """{"tracks":[{"p":"dy","from":0}]}""", "bad ease" to """{"tracks":[{"p":"dy","from":0,"to":1,"ease":"bouncy"}]}""",
            "twice" to """{"tracks":[{"p":"dy","from":0,"to":1},{"p":"dy","from":1,"to":0}]}""", "huge" to """{"tracks":[{"p":"dy","from":0,"to":99}]}""",
            "negative alpha" to """{"tracks":[{"p":"alpha","from":-1,"to":1}]}""", "extra field" to """{"tracks":[{"p":"dy","from":0,"to":1}],"script":"x"}""",
            "bad mode" to """{"tracks":[{"p":"dy","from":0,"to":1,"mode":"spin"}]}""", "bad phase" to """{"tracks":[{"p":"dy","from":0,"to":1,"phase":3}]}""")
        for ((why, a) in bad) {
            val layer = if (a == null) anim("""{"tracks":[{"p":"sx","from":1,"to":2}]}""", "text") else anim(a)
            assertThrows(why, IllegalArgumentException::class.java) { WidgetReply.parse(reply(layer)) }
        }
        assertThrows("both", IllegalArgumentException::class.java) { WidgetReply.parse(reply("""{"type":"rect","x":0.5,"y":0.5,"w":1,"h":0.1,"fill":"@a","motion":"bob","anim":$grid}""")) }
        assertThrows("ring", IllegalArgumentException::class.java) { WidgetReply.parse(reply("""{"type":"ring","value":"battery","x":0.5,"y":0.5,"w":0.5,"h":0.5,"stroke":0.1,"color":"@accent","anim":$grid}""")) }
        assertThrows("frames", IllegalArgumentException::class.java) { WidgetReply.parse(reply(anim(grid)) { put("frames", 60) }) }
        val many = (1..6).joinToString(",") { """{"type":"rect","x":0.5,"y":0.5,"w":1,"h":0.1,"fill":"@accent","anim":{"repeat":24,"tracks":[{"p":"dy","from":0,"to":1}]}}""" }
        assertThrows("budget", IllegalArgumentException::class.java) { WidgetReply.parse(reply(many)) }
    }

    @Test fun everyLoopMustClose() {
        // a line coming toward you that starts faint at the horizon and leaves off the bottom: closes
        WidgetReply.parse(reply(anim(grid)))
        // ripples born from nothing: closes; bounce: closes
        WidgetReply.parse(reply(anim("""{"repeat":3,"tracks":[{"p":"scale","from":0,"to":2,"ease":"out"},{"p":"alpha","from":0.9,"to":0}]}""", "ellipse")))
        WidgetReply.parse(reply(anim("""{"tracks":[{"p":"dy","from":0,"to":0.2,"mode":"bounce"}]}""", "text")))
        // a single visible layer that slides and then jumps back: does not close
        for (jump in listOf("""{"tracks":[{"p":"dy","from":0,"to":0.56}]}""",
            """{"repeat":8,"tracks":[{"p":"dy","from":0,"to":0.56},{"p":"alpha","from":0.5,"to":1}]}""", // copies are born visible at the start
            """{"repeat":4,"tracks":[{"p":"dy","from":0,"to":0.56,"cycles":0.4},{"p":"alpha","from":0,"to":1}]}""")) // a fraction of a cycle that is not a share of the copies
            assertTrue(jump, runCatching { WidgetReply.parse(reply(anim(jump))) }.exceptionOrNull()?.message.orEmpty().contains("does not close"))
        // and it says how to fix it
        assertTrue(runCatching { WidgetReply.parse(reply(anim("""{"tracks":[{"p":"dy","from":0,"to":0.56}]}"""))) }.exceptionOrNull()!!.message!!.contains("bounce"))
    }

    @Test fun namedMotionsThatTravelNeedWholeAmounts() {
        for (m in listOf("swim:1.5", "rise:0.5", "fall:2.5")) assertThrows(m, IllegalArgumentException::class.java) { WidgetReply.parse(reply("""{"type":"text","text":"x","x":0.5,"y":0.5,"size":0.2,"color":"@ink","motion":"$m"}""")) }
        for (m in listOf("swim:2", "rise", "fall:1", "bob:1.5", "sway:0.5", "pulse:2.5", "twinkle")) WidgetReply.parse(reply("""{"type":"text","text":"x","x":0.5,"y":0.5,"size":0.2,"color":"@ink","motion":"$m"}"""))
    }

    @Test fun everyShippedAnimationCloses() {
        val dir = File("../content/src/main/assets/templates")
        var n = 0
        dir.listFiles { f -> f.name.endsWith(".json") }!!.forEach { f ->
            val t = TemplateJson.parse(f.name, f.readText()).template ?: return@forEach
            t.layers.filter { it.anim != null }.forEach { l -> n++; assertNull("${f.name}: " + Anim.problem(l), Anim.problem(l)); assertTrue("${f.name} has no frames", t.animFrames >= 2) }
            t.layers.filter { it.motion.isNotEmpty() && it.anim == null }.forEach { l -> assertNull("${f.name}: ${l.motion}", Anim.checkNamedMotion(l.motion)) }
        }
        assertTrue("at least one shipped design uses anim", n >= 2)
    }

    private val shine = """{"pause":0.6,"tracks":[{"p":"dx","from":-0.75,"to":0.75}]}"""
    private fun band(a: String = shine) = Layer.Shape(ShapeKind.RECT, .5f, .5f, .07f, 1.5f, 0f, Fill.Solid("#ffffff"), rotate = 18f, alpha = .25f, anim = Anim.parse(JSONObject(a)))

    @Test fun anAnimationPlaysThenRestsInItsStartingPose() {
        val l = band()
        // it plays over the first 40% of the loop: half way across at 20%
        assertEquals(.5f, Anim.expand(l, .2f).single().x, 1e-4f)
        // from 40% on it rests where it began and does not move
        val rest1 = Anim.expand(l, .41f).single().x; val rest2 = Anim.expand(l, .99f).single().x
        assertEquals(.5f - .75f, rest1, 1e-4f); assertEquals(rest1, rest2, 1e-6f)
        // no pause: unchanged behavior
        assertEquals(.5f - .75f + 1.5f * .41f, Anim.expand(band("""{"tracks":[{"p":"dx","from":-0.75,"to":0.75}]}"""), .41f).single().x, 1e-4f)
    }

    @Test fun thePauseSeamIsTheEndOfThePlayingPartNotTheEndOfTheLoop() {
        assertNull(Anim.problem(band()))
        // an animation that ends visible and jumps back is caught even when a pause follows it
        assertNotNull(Anim.problem(band("""{"pause":0.5,"tracks":[{"p":"dy","from":0,"to":0.2}]}""")))
        // one that comes back to where it started by itself is fine
        assertNull(Anim.problem(Layer.Icon("emoji:bell", .5f, .5f, .3f, "@ink", anim = Anim.parse(JSONObject("""{"pause":0.7,"tracks":[{"p":"rotate","from":0,"to":20,"mode":"bounce"},{"p":"scale","from":1,"to":1.2,"mode":"bounce"}]}""")))))
    }

    @Test fun framesThatLookTheSameAreOnePictureSoAPauseIsFree() {
        val t = TemplateJson.parse("x", File("../content/src/main/assets/templates/shine_clock.json").readText()).template!!
        assertEquals(40, t.animFrames)
        assertEquals(2, t.animOverlay.size) // the time and the date sit on top as their own picture
        val g = app.plait.forge.engine.render.Motion.frameGroups(t.withoutOverlay(), 40)
        // 40% of 40 frames play (16 pictures) and the other 24 are the resting picture, the same as the first
        assertEquals(16, g.count)
        assertEquals(g.of[0], g.of[39]); assertEquals(g.of[0], g.of[16]); assertNotEquals(g.of[0], g.of[8])
        assertEquals(0, g.first[0])
        // with no pause every frame is its own picture
        val moving = t.copy(layers = t.layers.map { if (it.anim != null) (it as Layer.Shape).copy(anim = Anim.parse(JSONObject("""{"tracks":[{"p":"dx","from":-0.75,"to":0.75}]}"""))) else it })
        assertEquals(40, app.plait.forge.engine.render.Motion.frameGroups(moving.withoutOverlay(), 40).count)
    }

    @Test fun aReplyMayPauseAndAsksForFrames() {
        val line = """{"type":"rect","x":0.5,"y":0.5,"w":0.07,"h":1.5,"fill":"#ffffff","rotate":18,"alpha":0.25,"anim":$shine}"""
        val t = WidgetReply.parse(reply(line) { put("frames", 40) })
        assertEquals(40, t.animFrames); assertEquals(.6f, t.layers.single().anim!!.pause, 1e-6f)
        // too many different pictures: 50 frames that all move
        val busy = """{"type":"rect","x":0.5,"y":0.5,"w":0.07,"h":1.5,"fill":"#ffffff","alpha":0.25,"anim":{"tracks":[{"p":"dx","from":-0.75,"to":0.75}]}}"""
        assertTrue(runCatching { WidgetReply.parse(reply(busy) { put("frames", 50) }) }.exceptionOrNull()!!.message!!.contains("different pictures"))
        WidgetReply.parse(reply(busy) { put("frames", 24) })
        assertThrows(IllegalArgumentException::class.java) { WidgetReply.parse(reply(busy) { put("frames", 61) }) }
        for (bad in listOf("0.95", "-0.1", "\"long\"")) assertThrows(bad, IllegalArgumentException::class.java) {
            WidgetReply.parse(reply("""{"type":"rect","x":0.5,"y":0.5,"w":0.07,"h":1.5,"fill":"#ffffff","anim":{"tracks":[{"p":"dx","from":-0.75,"to":0.75}],"pause":$bad}}""")) }
    }

    @Test fun theAnimationFeatureTeachesWhatTheCheckerAccepts() {
        val prompt = AiFeatures.byId("anim")!!.prompt
        // the grid example in the prompt is a layer a reply may carry, exactly as written
        val start = prompt.indexOf("{\"type\":\"rect\""); val json = prompt.substring(start, prompt.indexOf("}]}}", start) + 4)
        val t = WidgetReply.parse(reply(json))
        assertEquals(9, Anim.copies(t.layers.single()))
        Anim.PROPS.forEach { assertTrue(it, prompt.contains(it)) }
        Anim.EASES.forEach { assertTrue(it, prompt.contains(it)) }
    }
}
