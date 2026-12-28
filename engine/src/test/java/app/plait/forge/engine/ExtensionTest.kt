package app.plait.forge.engine

import android.content.Context
import android.app.PendingIntent
import app.plait.forge.engine.data.*
import app.plait.forge.engine.icons.TapActions
import app.plait.forge.engine.icons.TapHandler
import app.plait.forge.engine.spec.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** The two places a host app extends the engine: its own data (a [DataSource]) and its own kind of tap (a [TapHandler]). */
class ExtensionTest {
    private fun design(text: String, tap: String = "", params: List<Param> = emptyList()) = Template("t", "t", "Mine", WidgetSize.SMALL, Fill.Solid("#fff"), 0f,
        listOf(Layer.Text(text, .5f, .5f, .1f, "#000", tap = tap)), params = params)

    private object Garden : PrefixSource(listOf("garden")) {
        override val id = "garden"; override val label = "Garden"; override val why = "shows how thirsty your plants are."
        override val access = Access.Permission("com.example.permission.PLANTS")
        override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = mapOf("garden_water" to "Needs a drink")
        override val sample = mapOf("garden_water" to "Fine")
    }

    private object Wave : TapHandler {
        override val prefix = "wave:"
        override fun valid(spec: String) = spec.drop(5).all { it.isLetter() } && spec.length > 5
        override fun label(spec: String) = "Wave at " + spec.drop(5)
        override fun pending(ctx: Context, spec: String): PendingIntent? = null
    }

    @After fun cleanUp() { DataSources.unregister("garden"); TapActions.unregister("wave:") }

    @Test fun aRegisteredSourceIsFoundByTheNamesItProvides() {
        assertTrue(DataSources.needed(design("{garden_water}")).isEmpty())
        DataSources.register(Garden)
        assertEquals(setOf("garden"), DataSources.needed(design("{garden_water} {battery_pct}")).map { it.id }.toSet())
        assertSame(Garden, DataSources.byId("garden"))
        // the person's own parameter of that name is theirs
        assertTrue(DataSources.needed(design("{garden_water}", params = listOf(Param("garden_water", ParamType.TEXT, "Water")))).isEmpty())
    }

    @Test fun registeringAgainReplacesTheSameId() {
        DataSources.register(Garden)
        val other = object : PrefixSource(listOf("garden")) {
            override val id = "garden"; override val label = "Garden 2"; override val why = "x"
            override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = emptyMap<String, String>()
            override val sample = emptyMap<String, String>()
        }
        DataSources.register(other)
        assertEquals(1, DataSources.list.count { it.id == "garden" }); assertEquals("Garden 2", DataSources.byId("garden")!!.label)
    }

    @Test fun everyBuiltInSourceHasAnIdLabelAndSampleAndNoTwoShareAnId() {
        val all = DataSources.list
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach { s -> assertTrue(s.id, s.label.isNotBlank() && s.why.isNotBlank()); assertTrue("${s.id} has no sample values", s.sample.isNotEmpty()) }
    }

    @Test fun aSampleCoversEveryNameASourceClaimsInTheLibrary() {
        // every variable a shipped design names that a source provides must have a sample value, or the gallery shows `{name}` as is
        val samples = DataSources.list.flatMap { it.sample.keys }.toSet() + setOf("_id")
        java.io.File("../content/src/main/assets/templates").listFiles { f -> f.name.endsWith(".json") }!!.forEach { f ->
            val t = TemplateJson.parse(f.name, f.readText()).template ?: return@forEach
            val params = t.params.map { it.id }.toSet()
            DataSources.variablesUsed(t).filter { v -> v !in params && !v.startsWith("sys_") && DataSources.list.any { it.provides(v) } }.forEach { v -> assertTrue("${f.name}: {$v} has no sample", v in samples) }
        }
    }

    @Test fun aRegisteredTapIsValidatedAndLabelledLikeTheBuiltInOnes() {
        assertFalse(TapActions.valid("wave:hello"))
        TapActions.register(Wave)
        assertTrue(TapActions.valid("wave:hello")); assertFalse(TapActions.valid("wave:he11o")); assertFalse(TapActions.valid("wave:"))
        assertEquals("Wave at hello", TapActions.label("wave:hello"))
        assertEquals("Call 555", TapActions.label("tel:555")); assertEquals("Nothing", TapActions.label("")); assertEquals("zzz:what", TapActions.label("zzz:what"))
        assertFalse(TapActions.valid("zzz:what"))
    }
}
