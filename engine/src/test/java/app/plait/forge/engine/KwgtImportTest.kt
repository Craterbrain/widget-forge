package app.plait.forge.engine

import app.plait.forge.engine.kwgt.KwgtImport
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class KwgtImportTest {
    private val U = KwgtImport.UNIT // one Kustom unit in pixels, measured against real presets' own thumbnails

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
        assertEquals("hh:mm", c.format); assertEquals(0xFFEEDDCC.toInt(), r.template.color(c.color))
        assertEquals("auto", r.template.recolor)
        assertEquals(0.5f, c.x, 0.001f); assertEquals(80 * U / 400, c.size, 0.001f)
    }

    @Test fun batteryLevelBecomesAVariable() {
        val t = import("""{"internal_type":"TextModule","text_expression":"${'$'}bi(level)${'$'}%","text_size":40}""").template
        assertEquals("{battery}%", (t.layers.single() as Layer.Text).text)
    }

    @Test fun shapesKeepSizePositionAndStroke() {
        val l = import("""{"internal_type":"ShapeModule","shape_type":"RECT","shape_width":100,"shape_height":200,"position_offset_x":40,"position_offset_y":-100,"paint_style":"STROKE","paint_stroke":4,"paint_color":"#FFFFFFFF"}""")
            .template.layers.single() as Layer.Shape
        assertEquals(0.5f + 40 * U / 400, l.x, 0.001f); assertEquals(0.5f - 100 * U / 400, l.y, 0.001f)
        assertEquals(100 * U / 400, l.w, 0.001f); assertEquals(200 * U / 400, l.h, 0.001f)
        assertNotNull(l.stroke); assertEquals(4 * U / 400, l.strokeWidth, 0.001f)
    }

    @Test fun stacksPlaceChildrenOneAfterAnother() {
        val r = import("""{"internal_type":"StackLayerModule","config_stacking":"VERTICAL_CENTER","config_margin":0,"viewgroup_items":[
            {"internal_type":"ShapeModule","shape_width":100,"shape_height":100},{"internal_type":"ShapeModule","shape_width":100,"shape_height":100}]}""")
        val (a, b) = r.template.layers.map { it as Layer.Shape }
        assertEquals(0.5f - 50 * U / 400, a.y, 0.001f); assertEquals(0.5f + 50 * U / 400, b.y, 0.001f)
    }

    @Test fun rootScaleScalesEverything() {
        val r = KwgtImport.import(zip(mapOf("preset.json" to """{"preset_info":{"width":400,"height":400},"preset_root":{"internal_type":"RootLayerModule","config_scale_value":200,"viewgroup_items":[
            {"internal_type":"ShapeModule","shape_width":50,"shape_height":50}]}}""".toByteArray())))
        assertEquals(50 * 2 * U / 400, (r.template.layers.single() as Layer.Shape).w, 0.001f)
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

    @Test fun groupsAreCenteredAsABlock() {
        // two children both offset -100 sideways inside one overlap: the block is placed by its middle, so both land on the group's offset
        val r = import("""{"internal_type":"OverlapLayerModule","position_offset_x":0,"viewgroup_items":[
            {"internal_type":"ShapeModule","shape_type":"CIRCLE","shape_width":40,"position_offset_x":-100},
            {"internal_type":"ShapeModule","shape_type":"CIRCLE","shape_width":10,"position_offset_x":-100}]}""")
        r.template.layers.forEach { assertEquals(0.5f, (it as Layer.Shape).x, 0.001f) }
    }

    @Test fun iconsComeFromTheFontsOwnMap() {
        val map = """{"icons":[{"properties":{"name":"star","code":61445}},{"properties":{"name":"heart","code":61444}}]}"""
        val r = import("""{"internal_type":"FontIconModule","icon_icon":"heart","icon_size":30,"icon_set":"kfile://x/icons/awesome.ttf"}""",
            mapOf("icons/awesome.ttf" to byteArrayOf(1), "icons/awesome.json" to map.toByteArray()))
        val t = r.template.layers.single() as Layer.Text
        assertEquals(String(Character.toChars(61444)), t.text); assertEquals("file:icons/awesome.ttf", t.font)
        assertTrue(r.files.containsKey("icons/awesome.ttf"))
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

class KwgtImportMoreTest {
    private val U = KwgtImport.UNIT
    private fun zip(files: Map<String, ByteArray>): ByteArray {
        val b = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(b).use { z -> files.forEach { (n, d) -> z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(d); z.closeEntry() } }
        return b.toByteArray()
    }
    private fun import(root: String, globals: String = "{}", w: Int = 400, h: Int = 400, hasIcon: (String) -> Boolean = { true }) =
        KwgtImport.import(zip(mapOf("preset.json" to """{"preset_info":{"width":$w,"height":$h},"preset_root":{"internal_type":"RootLayerModule","globals_list":$globals,"viewgroup_items":[$root]}}""".toByteArray())), hasIcon = hasIcon)

    @Test fun mixedDatesAndWordsStayOneLivePattern() {
        val c = import("""{"internal_type":"TextModule","text_expression":"${'$'}df(EEE)${'$'} the ${'$'}df(d)${'$'}"}""").template.layers.single() as Layer.Clock
        assertEquals("EEE' the 'd", c.format)
    }

    @Test fun upperCaseWrapperBecomesCaps() {
        val c = import("""{"internal_type":"TextModule","text_expression":"${'$'}tc(up, df(MMM))${'$'}"}""").template.layers.single() as Layer.Clock
        assertTrue(c.caps); assertEquals("MMM", c.format)
    }

    @Test fun anOffsetDateIsTheNextOrPreviousMinute() {
        val next = import("""{"internal_type":"TextModule","text_expression":"${'$'}df(mm, r1m)${'$'}"}""").template.layers.single() as Layer.Clock
        val prev = import("""{"internal_type":"TextModule","text_expression":"${'$'}df(mm, a1m)${'$'}"}""").template.layers.single() as Layer.Clock
        assertEquals(1, next.shiftMin); assertEquals(-1, prev.shiftMin); assertEquals("mm", next.format)
    }

    @Test fun aTextWithNoExpressionShowsTheTime() {
        val c = import("""{"internal_type":"TextModule","text_size":50}""").template.layers.single() as Layer.Clock
        assertEquals("hh:mm", c.format)
    }

    @Test fun sizesFollowGlobalsAndFormulas() {
        // side = the smaller of the canvas sides, in units; a shape as wide as `side` fills it
        val g = """{"side":{"type":"NUMBER","toggles":10,"global_formula":"${'$'}if(si(rwidth)>si(rheight), si(rheight), si(rwidth))${'$'}"}}"""
        val r = import("""{"internal_type":"ShapeModule","shape_type":"CIRCLE","shape_width":5,"internal_toggles":{"shape_width":100},"internal_globals":{"shape_width":"side"}}""", g, 400, 600)
        val s = r.template.layers.single() as Layer.Shape
        assertEquals(1f, s.w, 0.01f) // the full width of a 400 x 600 canvas
    }

    @Test fun colorsFollowGlobalsAndKeepTheirTransparency() {
        val g = """{"fg":{"type":"COLOR","toggles":10,"global_formula":"${'$'}if(si(darkmode)=1, #FFFFFFFF, #FF1B1B1D)${'$'}"},"soft":{"type":"COLOR","toggles":10,"global_formula":"${'$'}ce(gv(fg), alpha, 50)${'$'}"}}"""
        val r = import("""{"internal_type":"ShapeModule","shape_width":10,"shape_height":10,"internal_toggles":{"paint_color":100},"internal_globals":{"paint_color":"soft"}}""", g)
        val fill = (r.template.layers.single() as Layer.Shape).fill as Fill.Solid
        assertEquals(0x80FFFFFF.toInt(), r.template.color(fill.color))
    }

    @Test fun analogHandsTurnAboutTheirContainer() {
        val hand = """{"internal_type":"OverlapLayerModule","config_rotate_mode":"CLOCK_MINUTE","viewgroup_items":[
            {"internal_type":"ShapeModule","shape_type":"RECT","shape_width":10,"shape_height":100,"position_padding_bottom":90}]}"""
        val s = import(hand).template.layers.single() as Layer.Shape
        assertEquals("minute", s.spin)
        assertEquals(0.5f, s.pivotX, 0.001f); assertEquals(0.5f, s.pivotY, 0.001f) // the container's middle
        assertTrue("the hand reaches up from the pivot", s.y < 0.5f)
        assertTrue(import(hand).template.ticksEveryMinute)
    }

    @Test fun secondHandsAreLeftOutAndSaid() {
        val r = import("""{"internal_type":"OverlapLayerModule","config_rotate_mode":"CLOCK_SECOND","viewgroup_items":[{"internal_type":"ShapeModule","shape_width":10,"shape_height":10}]}
            ,{"internal_type":"ShapeModule","shape_width":5,"shape_height":5}""")
        assertEquals(1, r.template.layers.size)
        assertTrue(r.notes.any { it.text.contains("Second hands") })
    }

    @Test fun moreShapesAndTicks() {
        val r = import("""{"internal_type":"ShapeModule","shape_type":"EXAGON","shape_width":10,"shape_height":10},
            {"internal_type":"ShapeModule","shape_type":"TRIANGLE","shape_width":10,"shape_height":10},
            {"internal_type":"ShapeModule","shape_type":"ARC","shape_width":50,"shape_height":50,"shape_angle":90,"paint_stroke":4},
            {"internal_type":"ProgressModule","style_style":"CIRCLE","progress_mode":"SHAPES","progress_progress":"CUSTOM","progress_count":12,"progress_max":12,"progress_level":12,"style_size":100,"style_width":2,"style_height":8}""")
        val kinds = r.template.layers.filterIsInstance<Layer.Shape>().map { it.kind }
        assertEquals(listOf(ShapeKind.HEXAGON, ShapeKind.TRIANGLE, ShapeKind.ARC), kinds)
        assertEquals(90f, r.template.layers.filterIsInstance<Layer.Shape>().last().sweep, 0.01f)
        assertEquals(12, r.template.layers.filterIsInstance<Layer.Ticks>().single().count)
    }

    @Test fun materialNamesBecomeIconsWhenOurCatalogHasThem() {
        val has = { id: String -> id == "material-fill:skip_next" }
        val ok = import("""{"internal_type":"FontIconModule","icon_icon":"skip_next","icon_size":30}""", hasIcon = has).template.layers.single() as Layer.Icon
        assertEquals("material-fill:skip_next", ok.icon)
        assertTrue(runCatching { import("""{"internal_type":"FontIconModule","icon_icon":"nonexistent_icon"}""", hasIcon = has) }.isFailure)
    }
}

class IconSpecTest {
    @Test fun iconAndTicksRoundTrip() {
        val t = TemplateJson.parse("x", """{"name":"x","palette":{"ink":"#000"},"layers":[
            {"type":"icon","icon":"iconoir:heart","x":0.3,"y":0.4,"size":0.2,"color":"@ink","weight":1.4,"tap":"tel:+15551234"},
            {"type":"ticks","x":0.5,"y":0.5,"size":0.9,"count":60,"w":0.004,"h":0.02,"color":"@ink","round":true},
            {"type":"hexagon","x":0.5,"y":0.5,"w":0.3,"h":0.3,"fill":"@ink","spin":"hour","pivotX":0.5,"pivotY":0.5}]}""").template!!
        val again = TemplateJson.parse("x", TemplateJson.toJson(t)).template!!
        assertEquals(t.layers, again.layers)
        assertEquals("tel:+15551234", (again.layers[0] as Layer.Icon).tap)
    }

    @Test fun tapActionsAcceptOnlyWhatTheyKnow() {
        val v = app.plait.forge.engine.icons.TapActions
        assertTrue(v.valid("act:camera")); assertTrue(v.valid("app:com.example.x")); assertTrue(v.valid("tel:+1 (555) 123-4567")); assertTrue(v.valid("url:https://example.org/x"))
        assertFalse(v.valid("act:nuke")); assertFalse(v.valid("tel:abc")); assertFalse(v.valid("url:javascript:alert(1)")); assertFalse(v.valid("url:file:///etc/passwd")); assertFalse(v.valid("content://x")); assertFalse(v.valid(""))
    }

    @Test fun theBundledCatalogIsWellFormed() {
        val dir = java.io.File("../content/src/main/assets/icons")
        val sets = dir.listFiles { f -> f.name.endsWith(".json") && f.name != "LICENSES.json" }!!
        assertTrue("fifteen icon sets", sets.size >= 15)
        for (f in sets) {
            val o = org.json.JSONObject(f.readText()); val icons = o.getJSONObject("icons")
            assertTrue("${f.name} has icons", icons.length() > 100)
            assertEquals(4, o.getJSONArray("vb").length())
            assertTrue(o.getString("license").isNotBlank())
            icons.keys().forEach { k -> val d = icons.getString(k).removePrefix("e:"); assertTrue("${f.name}/$k", d.startsWith("M") || d.startsWith("m")) }
        }
        val lic = org.json.JSONObject(java.io.File(dir, "LICENSES.json").readText())
        assertEquals(sets.map { it.nameWithoutExtension }.toSet(), lic.keys().asSequence().toSet())
    }
}
