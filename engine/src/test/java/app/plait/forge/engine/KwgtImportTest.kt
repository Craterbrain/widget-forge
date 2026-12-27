package app.plait.forge.engine

import app.plait.forge.engine.kwgt.KwgtImport
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class KwgtImportTest {
    private fun zip(files: Map<String, ByteArray>): ByteArray {
        val b = ByteArrayOutputStream()
        ZipOutputStream(b).use { z -> files.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } }
        return b.toByteArray()
    }

    private fun preset(root: String, w: Int = 400, h: Int = 400) =
        """{"preset_info":{"title":"Test","width":$w,"height":$h},"preset_root":{"internal_type":"RootLayerModule","config_scale_value":100,"viewgroup_items":[$root]}}"""

    private fun import(root: String, extra: Map<String, ByteArray> = emptyMap(), w: Int = 400, h: Int = 400) =
        KwgtImport.import(zip(mapOf("preset.json" to preset(root, w, h).toByteArray()) + extra))

    @Test fun aDateExpressionBecomesALiveClock() {
        val r = import("""{"internal_type":"TextModule","text_expression":"${'$'}df(hh:mm)${'$'}","text_size":80,"paint_color":"#FFEEDDCC"}""")
        val c = r.template.layers.single() as Layer.Clock
        assertEquals("hh:mm", c.format); assertEquals("#eeddcc", c.color)
        assertEquals(0.5f, c.x, 0.001f); assertEquals(0.2f, c.size, 0.001f) // 80 of 400
    }

    @Test fun batteryLevelBecomesAVariable() {
        val t = import("""{"internal_type":"TextModule","text_expression":"${'$'}bi(level)${'$'}%","text_size":40}""").template
        assertEquals("{battery}%", (t.layers.single() as Layer.Text).text)
    }

    @Test fun shapesKeepSizePositionAndStroke() {
        val l = import("""{"internal_type":"ShapeModule","shape_type":"RECT","shape_width":100,"shape_height":200,"position_offset_x":40,"position_offset_y":-100,"paint_style":"STROKE","paint_stroke":4,"paint_color":"#FFFFFFFF"}""")
            .template.layers.single() as Layer.Shape
        assertEquals(0.6f, l.x, 0.001f); assertEquals(0.25f, l.y, 0.001f)
        assertEquals(0.25f, l.w, 0.001f); assertEquals(0.5f, l.h, 0.001f)
        assertNotNull(l.stroke); assertEquals(0.01f, l.strokeWidth, 0.001f)
    }

    @Test fun stacksPlaceChildrenOneAfterAnother() {
        val r = import("""{"internal_type":"StackLayerModule","config_stacking":"VERTICAL_CENTER","config_margin":0,"viewgroup_items":[
            {"internal_type":"ShapeModule","shape_width":100,"shape_height":100},{"internal_type":"ShapeModule","shape_width":100,"shape_height":100}]}""")
        val (a, b) = r.template.layers.map { it as Layer.Shape }
        assertEquals(0.375f, a.y, 0.001f); assertEquals(0.625f, b.y, 0.001f)
    }

    @Test fun rootScaleScalesEverything() {
        val r = KwgtImport.import(zip(mapOf("preset.json" to """{"preset_info":{"width":400,"height":400},"preset_root":{"internal_type":"RootLayerModule","config_scale_value":200,"viewgroup_items":[
            {"internal_type":"ShapeModule","shape_width":50,"shape_height":50}]}}""".toByteArray())))
        assertEquals(0.25f, (r.template.layers.single() as Layer.Shape).w, 0.001f)
    }

    @Test fun embeddedFontsAndPicturesTravelWithTheDesign() {
        val png = ByteArray(32).also { it[1] = 'P'.code.toByte(); it[19] = 40; it[23] = 20 } // 40 x 20
        val r = import("""[{"internal_type":"TextModule","text_expression":"hi","text_family":"kfile://x/fonts/Fancy.ttf","text_size":30},
            {"internal_type":"BitmapModule","bitmap_bitmap":"kfile://x/bitmaps/star.png"}]""".trim('[', ']'),
            mapOf("fonts/Fancy.ttf" to byteArrayOf(1), "bitmaps/star.png" to png))
        assertEquals("file:fonts/Fancy.ttf", (r.template.layers[0] as Layer.Text).font)
        assertEquals("bitmaps/star.png", (r.template.layers[1] as Layer.Image).src)
        assertEquals(setOf("fonts/Fancy.ttf", "bitmaps/star.png"), r.files.keys)
    }

    @Test fun formulaDrivenPartsAreLeftOutAndReported() {
        val r = import("""{"internal_type":"ShapeModule","shape_width":10,"shape_height":10},
            {"internal_type":"BitmapModule","bitmap_bitmap":"kfile://x/bitmaps/a.png","internal_formulas":{"bitmap_alpha":"${'$'}if(1=1,100,0)${'$'}"}},
            {"internal_type":"TextModule","text_expression":"${'$'}wi(temp)${'$'}"},
            {"internal_type":"WeirdModule"}""")
        assertEquals(1, r.template.layers.size)
        assertEquals(3, r.notes.count { it.level == KwgtImport.Level.SKIPPED })
    }

    @Test fun capsAndSpacingAreKept() {
        val l = import("""{"internal_type":"TextModule","text_expression":"hello","text_filter":["UP"],"text_spacing":10}""").template.layers.single() as Layer.Text
        assertTrue(l.caps); assertEquals(0.1f, l.spacing, 0.001f)
    }

    @Test fun designKeepsItsShape() {
        val t = import("""{"internal_type":"ShapeModule","shape_width":10,"shape_height":10}""", w = 800, h = 400).template
        assertEquals(2f, t.designAspect!!, 0.001f); assertEquals(WidgetSize.MEDIUM, t.size)
    }

    @Test fun roundTripsThroughTemplateJson() {
        val t = import("""{"internal_type":"TextModule","text_expression":"${'$'}df(EEE)${'$'}","text_filter":["UP"],"text_spacing":20}""").template
        val back = TemplateJson.parse("x", TemplateJson.toJson(t)).template!!
        assertEquals(t.layers, back.layers); assertEquals(t.designAspect, back.designAspect)
    }

    @Test fun badFilesFailWithAMessageNotACrash() {
        assertTrue(runCatching { KwgtImport.import(byteArrayOf(1, 2, 3)) }.exceptionOrNull() is KwgtImport.Failure)
        assertTrue(runCatching { KwgtImport.import(zip(mapOf("x.txt" to byteArrayOf(1)))) }.exceptionOrNull() is KwgtImport.Failure)
        assertTrue(runCatching { import("""{"internal_type":"WeirdModule"}""") }.exceptionOrNull() is KwgtImport.Failure)
    }

    @Test fun pathsThatClimbOutAreNeverKept() {
        val r = import("""{"internal_type":"ShapeModule","shape_width":10,"shape_height":10}""", mapOf("fonts/../../evil.ttf" to byteArrayOf(1), "fonts/ok.ttf" to byteArrayOf(2)))
        assertTrue(r.files.keys.none { it.contains("..") })
    }
}
