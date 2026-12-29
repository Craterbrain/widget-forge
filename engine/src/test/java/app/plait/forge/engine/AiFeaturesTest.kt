package app.plait.forge.engine

import app.plait.forge.engine.data.DataSources
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class AiFeaturesTest {
    private val example = File("../content/src/main/assets/ai-example.json").readText().trim()
    private val names = Regex("\\{([A-Za-z0-9_]+)\\}")

    private fun reply(vararg layers: String, goal: Int? = null): String =
        JSONObject(example).put("layers", JSONArray("[" + layers.joinToString(",") + "]")).also { if (goal != null) it.put("goal", goal) }.toString()

    @Test fun featureIdsAreUniqueAndGroupsExist() {
        assertEquals(AiFeatures.ALL.size, AiFeatures.ALL.map { it.id }.toSet().size)
        AiFeatures.ALL.forEach { assertTrue(it.id, it.group in AiFeatures.GROUPS && it.label.isNotBlank() && it.hint.isNotBlank() && it.prompt.isNotBlank()) }
    }

    @Test fun aPromptNeverPromisesANameItsFeaturesDoNotDefine() {
        // every {name} written in a feature's text is one of its own values, a counter's placeholder, or `_id`
        AiFeatures.ALL.forEach { f ->
            val known = f.variables + f.iconVariables + setOf("_id", "clip", "s_NAME", "s_NAME_pct", "s_NAME_left", "s_NAME_icon")
            names.findAll(f.prompt).forEach { m -> assertTrue("${f.id} mentions {${m.groupValues[1]}}", m.groupValues[1] in known) }
        }
        // and the base prompt, which has no live values at all
        assertTrue(names.findAll(AiFeatures.CORE).none())
    }

    @Test fun everyValueAFeatureOffersIsReallyProvidedByTheApp() {
        val builtin = Vars.builtins(50, LocalDate.of(2026, 12, 28)).keys
        AiFeatures.ALL.forEach { f ->
            (f.variables + f.iconVariables).forEach { v ->
                assertTrue("${f.id}: {$v} is not provided by any data source", v in builtin || DataSources.list.any { it.provides(v) })
                assertTrue("${f.id}: {$v} has no sample", v in builtin || DataSources.list.any { s -> v in s.sample })
            }
        }
    }

    @Test fun aReplyMayUseEveryValueEveryFeatureOffers() {
        AiFeatures.ALL.forEach { f ->
            f.variables.forEach { v -> WidgetReply.parse(reply("""{"type":"text","text":"{$v}","x":0.5,"y":0.5,"size":0.2,"color":"@ink"}""")) }
            f.iconVariables.forEach { v -> WidgetReply.parse(reply("""{"type":"icon","icon":"material-fill:{$v}","x":0.5,"y":0.5,"size":0.3,"color":"@ink"}""")) }
            f.rings.forEach { v -> WidgetReply.parse(reply("""{"type":"ring","value":"$v","x":0.5,"y":0.5,"w":0.5,"h":0.5,"stroke":0.1,"color":"@accent"}""")) }
            f.taps.filter { !it.endsWith(":") || it == "media:" }.forEach { t ->
                val spec = if (t == "media:") "media:play_pause" else t
                WidgetReply.parse(reply("""{"type":"icon","icon":"material-fill:star","x":0.5,"y":0.5,"size":0.3,"color":"@ink","tap":"$spec"}"""))
            }
        }
    }

    @Test fun countersAndTheirTapsAreAccepted() {
        val t = WidgetReply.parse(reply(
            """{"type":"ring","value":"s_water_pct","x":0.5,"y":0.5,"w":0.6,"h":0.6,"stroke":0.1,"color":"@accent","tap":"state:water:+1:{_id}:day"}""",
            """{"type":"text","text":"{s_water} of 8","x":0.5,"y":0.5,"size":0.2,"color":"@ink"}""",
            """{"type":"icon","icon":"material-fill:{s_d1_icon}","x":0.2,"y":0.2,"size":0.2,"color":"@ink","tap":"state:d1:toggle:{_id}:week"}""", goal = 8))
        assertEquals("8", t.params.single { it.id == "goal" }.default)
        assertTrue(app.plait.forge.engine.icons.TapActions.valid((t.layers[0] as Layer.Ring).tap))
    }

    private fun withTap(spec: String) = reply("""{"type":"icon","icon":"material-fill:star","x":0.5,"y":0.5,"size":0.3,"color":"@ink","tap":"$spec"}""")

    @Test fun linksCallsMessagesAndAppsAreKeptNotRefused() {
        // a person who likes a design gets what it opens; the preview shows where each goes
        for (spec in listOf("url:https://example.com/page", "tel:+15551234", "sms:5551234", "app:com.example.app", "act:camera", "media:next", "sys:torch", "state:water:+1:{_id}:day")) {
            val t = WidgetReply.parse(withTap(spec))
            assertEquals(spec, (t.layers.first { it is Layer.Icon } as Layer.Icon).tap)
        }
    }

    @Test fun onlyTheTapsThatLeaveTheAppAreCalledExternal() {
        for (spec in listOf("url:https://example.com", "tel:5551234", "sms:5551234", "app:com.example")) assertTrue(spec, app.plait.forge.engine.icons.TapActions.isExternal(spec))
        for (spec in listOf("act:camera", "media:next", "sys:dnd", "state:water:+1:7", "", "url:javascript:alert(1)", "tel:abc")) assertFalse(spec, app.plait.forge.engine.icons.TapActions.isExternal(spec))
    }

    @Test fun aSoundTapAsksThePersonForTheClip() {
        val t = WidgetReply.parse(withTap("sound:{clip}"))
        val clip = t.params.single { it.id == "clip" }
        assertEquals(ParamType.AUDIO, clip.type)
        assertEquals("sound:{clip}", (t.layers.first { it is Layer.Icon } as Layer.Icon).tap)
        assertTrue(app.plait.forge.engine.icons.TapActions.valid("sound:{clip}"))
        // together with a counter's goal both parameters are there
        val both = WidgetReply.parse(reply("""{"type":"icon","icon":"material-fill:star","x":0.5,"y":0.5,"size":0.3,"color":"@ink","tap":"sound:{clip}"}""", goal = 5))
        assertEquals(setOf("goal", "clip"), both.params.map { it.id }.toSet())
        // no sound tap, no parameter
        assertTrue(WidgetReply.parse(withTap("act:camera")).params.none { it.id == "clip" })
        // a file path or another name is not a clip the person can give
        for (bad in listOf("sound:clip", "sound:/data/x.m4a", "sound:{other}", "sound:../x", "sound:")) assertThrows(bad, IllegalArgumentException::class.java) { WidgetReply.parse(withTap(bad)) }
    }

    @Test fun brokenTapsAndOnesAReplyCannotBackAreRefused() {
        for (bad in listOf("sys:reboot", "act:nothing", "state:water:+1", "state:water:rm:{_id}", "url:javascript:alert(1)", "url:file:///etc/passwd", "tel:abc", "tel:{phone}", "wave:hi")) {
            assertThrows(bad, IllegalArgumentException::class.java) { WidgetReply.parse(withTap(bad)) }
        }
    }

    @Test fun lookFeaturesAreAcceptedAndBadOnesRefused() {
        WidgetReply.parse(reply(
            """{"type":"text","text":"hi","x":0.5,"y":0.5,"size":0.2,"color":"@ink","caps":true,"spacing":0.1,"shadow":0.02,"rotate":-8,"color2":"@accent","motion":"bob"}""",
            """{"type":"icon","icon":"emoji:sparkles","x":0.2,"y":0.2,"size":0.2,"color":"@ink","style":"sticker","rotate":10,"motion":"twinkle:2"}""",
            """{"type":"rect","x":0.5,"y":0.5,"w":0.5,"h":0.4,"fill":{"colors":["@accent","@bg2"],"angle":90},"stroke":"#ffffff","strokeWidth":0.01,"shadow":0.02,"radius":0.3}""",
            """{"type":"clock","format":"h:mm","x":0.5,"y":0.5,"size":0.2,"color":"@ink","shiftMin":540,"caps":true}"""))
        for (bad in listOf("\"motion\":\"explode\"", "\"rotate\":90", "\"shadow\":0.9", "\"style\":\"jelly\"")) {
            assertThrows(bad, IllegalArgumentException::class.java) { WidgetReply.parse(reply("""{"type":"icon","icon":"emoji:star","x":0.5,"y":0.5,"size":0.2,"color":"@ink",$bad}""")) }
        }
        assertThrows(IllegalArgumentException::class.java) { WidgetReply.parse(reply("""{"type":"text","text":"x","x":0.5,"y":0.5,"size":0.2,"color":"@ink"}""", goal = 0)) }
    }

    @Test fun thePromptGrowsOnlyWithWhatIsPicked() {
        val base = AiFeatures.prompt(WidgetSize.MEDIUM, emptyList(), example, "a mint clock")
        val weather = AiFeatures.prompt(WidgetSize.MEDIUM, listOf(AiFeatures.byId("weather")!!), example, "a mint clock")
        val all = AiFeatures.prompt(WidgetSize.MEDIUM, AiFeatures.ALL, example, "a mint clock")
        assertTrue(AiFeatures.words(base) < AiFeatures.words(weather) && AiFeatures.words(weather) < AiFeatures.words(all))
        assertFalse(base.contains("{temp}")); assertTrue(weather.contains("{temp}")); assertFalse(weather.contains("{steps}"))
        assertFalse("no live-values paragraph without live features", base.contains("Only the names listed here exist"))
        assertTrue(weather.contains("Only the names listed here exist"))
        assertTrue(base.startsWith("Design one original")); assertTrue(base.contains("Size: \"medium\"")); assertTrue(base.trimEnd().endsWith("a mint clock"))
        assertTrue("the base prompt is the short one", AiFeatures.words(base) < 800)
    }

    @Test fun aDescriptionSuggestsTheFeaturesItNames() {
        assertEquals(setOf("counters", "weather"), AiFeatures.suggest("A cute water tracker with the weather in pink").map { it.id }.toSet().intersect(setOf("counters", "weather")))
        assertTrue(AiFeatures.suggest("a flashlight button").any { it.id == "switches" })
        assertTrue(AiFeatures.suggest("a button that opens my website").any { it.id == "apps" })
        assertTrue(AiFeatures.suggest("   ").isEmpty())
        assertFalse(AiFeatures.suggest("a countdown to my birthday").any { it.id == "counters" })
    }

    @Test fun thePromptDescribesOnlyTheSizeThatWasAskedFor() {
        fun prompt(size: WidgetSize?) = AiFeatures.prompt(size, emptyList(), example, "x")
        val small = prompt(WidgetSize.SMALL); val medium = prompt(WidgetSize.MEDIUM); val large = prompt(WidgetSize.LARGE); val open = prompt(null)
        assertTrue(small.contains("Size: \"small\"") && !small.contains("2.27") && !small.contains("\"medium\"") && !small.contains("\"large\""))
        assertTrue(large.contains("Size: \"large\"") && !large.contains("2.27") && !large.contains("\"medium\"") && !large.contains("\"small\""))
        assertTrue(medium.contains("Size: \"medium\"") && medium.contains("2.27") && !medium.contains("\"small\" (") && !medium.contains("\"large\""))
        // asked for one, the AI is told to set it; left open, it gets all three and a default
        assertTrue(medium.contains("Set \"size\" to \"medium\""))
        assertTrue(open.contains("\"small\"") && open.contains("\"medium\"") && open.contains("\"large\"") && open.contains("default to medium"))
        assertFalse(small.contains("Requested size"))
    }

    @Test fun theOpeningIsShort() {
        // it was 381 words, with a size line for each of the three sizes; now the one that was asked for
        val medium = AiFeatures.words(AiFeatures.core(WidgetSize.MEDIUM)); val small = AiFeatures.words(AiFeatures.core(WidgetSize.SMALL)); val open = AiFeatures.words(AiFeatures.core(null))
        assertTrue("$medium words", medium < 360); assertTrue(small < medium); assertTrue(medium < open)
    }

    @Test fun thePromptAndTheCheckerAgreeOnLoops() {
        val anim = AiFeatures.byId("anim")!!.prompt
        // it does not call a jumping loop optional: it says what the app refuses and what is allowed
        assertTrue(anim.contains("Animation is optional, but every animation repeats forever and so must close"))
        assertTrue(anim.contains("only on a layer that cannot be seen at that moment"))
        assertFalse(anim.contains("Optional mode: loop (jumps back"))
        // and the checker does what it says: a plain loop on something visible is refused, on something hidden at the jump it is accepted
        fun reply(a: String) = JSONObject(example).put("layers", JSONArray("""[{"type":"rect","x":0.5,"y":0.5,"w":0.3,"h":0.1,"fill":"@ink","anim":$a}]""")).toString()
        assertFalse(Diagnostics.reply(reply("""{"tracks":[{"p":"dx","from":0,"to":0.3,"mode":"loop"}]}""")) { true }.ok)
        assertTrue(Diagnostics.reply(reply("""{"tracks":[{"p":"dx","from":0,"to":0.3,"mode":"bounce"}]}""")) { true }.ok)
        assertTrue(Diagnostics.reply(reply("""{"tracks":[{"p":"dx","from":0,"to":0.3},{"p":"alpha","from":0,"to":0}]}""")) { true }.ok)
    }
}
