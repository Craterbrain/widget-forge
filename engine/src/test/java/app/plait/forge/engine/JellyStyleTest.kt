package app.plait.forge.engine

import app.plait.forge.engine.icons.Backdrop
import app.plait.forge.engine.icons.JellyStyle
import app.plait.forge.engine.spec.Layer
import app.plait.forge.engine.spec.TemplateJson
import org.junit.Assert.assertEquals
import org.junit.Test

class JellyStyleTest {
    @Test fun legacyKeysPreserveLayerChoices() {
        assertEquals(JellyStyle(true, Backdrop.NONE), JellyStyle.parse("jelly"))
        assertEquals(JellyStyle(false, Backdrop.JELLY), JellyStyle.parse("jelly-tile"))
        assertEquals(JellyStyle(false, Backdrop.NONE), JellyStyle.parse("unknown"))
    }

    @Test fun eachCombinationSurvivesTemplateSave() {
        for (bg in Backdrop.entries) for (gloss in listOf(false, true)) {
            val style = JellyStyle(gloss, bg)
            val json = """{"name":"Test","layers":[{"type":"icon","icon":"material:star","style":"${style.key}","size":0.4}]}"""
            val template = requireNotNull(TemplateJson.parse("test", json).template)
            val saved = requireNotNull(TemplateJson.parse("test", TemplateJson.toJson(template)).template)
            val layer = saved.layers.single() as Layer.Icon
            assertEquals(style, JellyStyle.parse(layer.style))
            assertEquals("material:star", layer.icon)
        }
    }
}
