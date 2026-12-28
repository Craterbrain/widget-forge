package app.plait.forge.engine

import app.plait.forge.engine.pack.Pack
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackTest {
    private fun zip(files: Map<String, ByteArray>): ByteArray {
        val b = ByteArrayOutputStream()
        ZipOutputStream(b).use { z -> files.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } }
        return b.toByteArray()
    }

    private fun design(dir: String? = null, font: String = "quicksand", src: String = "") = Template(
        "u:x", "My pretty widget", "Mine", WidgetSize.MEDIUM, Fill.Solid("@bg1"), .2f,
        listOf(Layer.Text("hi {who}", .5f, .5f, .2f, "@ink", font), Layer.Image("", .5f, .5f, .3f, .3f, src = src), Layer.Icon("iconoir:heart", .2f, .2f, .1f, "@ink", tap = "tel:{phone}")),
        palette = mapOf("bg1" to 0xFFFFE3EC.toInt(), "ink" to 0xFF7A1D3F.toInt()), params = listOf(Param("who", ParamType.TEXT, "Name", "Mia"), Param("phone", ParamType.TEXT, "Phone")), dir = dir,
    )

    @Test fun aDesignSurvivesExportAndRead() {
        val t = design()
        val r = Pack.read(Pack.export(t, "Mia"))
        assertEquals(t.layers, r.template.layers); assertEquals(t.params, r.template.params); assertEquals(t.palette, r.template.palette)
        assertEquals("Mia", r.author); assertTrue(r.files.isEmpty())
    }

    @Test fun importedFontsAndPicturesTravelWithIt() {
        val dir = createTempDir("forge-pack")
        try {
            File(dir, "fonts").mkdirs(); File(dir, "bitmaps").mkdirs()
            File(dir, "fonts/Fancy.ttf").writeBytes(byteArrayOf(1, 2, 3)); File(dir, "bitmaps/star.png").writeBytes(byteArrayOf(4, 5))
            File(dir, "fonts/Unused.ttf").writeBytes(byteArrayOf(9))
            val t = design(dir.path, "file:fonts/Fancy.ttf", "bitmaps/star.png")
            assertEquals(listOf("bitmaps/star.png", "fonts/Fancy.ttf"), Pack.filesOf(t))
            val r = Pack.read(Pack.export(t))
            assertEquals(setOf("fonts/Fancy.ttf", "bitmaps/star.png"), r.files.keys) // the unused font stays home
        } finally { dir.deleteRecursively() }
    }

    @Test fun aPackNeverCarriesWhatItDoesNotUse() {
        val body = TemplateJson.toJson(design())
        val r = Pack.read(zip(mapOf("design.json" to body.toByteArray(), "fonts/other.ttf" to byteArrayOf(1), "bitmaps/evil.png" to byteArrayOf(2))))
        assertTrue(r.files.isEmpty())
    }

    @Test fun pathsThatClimbOutAreNeverKept() {
        val t = design(src = "bitmaps/../../evil.png")
        assertTrue(Pack.filesOf(t).isEmpty())
        assertFalse(Pack.safe("../x")); assertFalse(Pack.safe("/etc/passwd")); assertFalse(Pack.safe("fonts\\x.ttf")); assertFalse(Pack.safe("lib/x.so")); assertTrue(Pack.safe("fonts/a.ttf"))
    }

    @Test fun badPacksFailWithAMessage() {
        assertTrue(runCatching { Pack.read(byteArrayOf(1, 2, 3)) }.exceptionOrNull() is Pack.Failure)
        assertTrue(runCatching { Pack.read(zip(mapOf("x.txt" to byteArrayOf(1)))) }.exceptionOrNull() is Pack.Failure)
        assertTrue(runCatching { Pack.read(zip(mapOf("design.json" to "{nope".toByteArray()))) }.exceptionOrNull() is Pack.Failure)
        val future = zip(mapOf("design.json" to TemplateJson.toJson(design()).toByteArray(), "meta.json" to """{"format":99}""".toByteArray()))
        assertTrue(runCatching { Pack.read(future) }.exceptionOrNull()!!.message!!.contains("newer"))
    }

    @Test fun tooManyOrTooBigIsRefused() {
        val many = (1..Pack.MAX_ENTRIES + 5).associate { "fonts/f$it.ttf" to byteArrayOf(1) } + ("design.json" to TemplateJson.toJson(design()).toByteArray())
        assertTrue(runCatching { Pack.read(zip(many)) }.exceptionOrNull() is Pack.Failure)
    }

    @Test fun packsAreToldApartFromKwgtPresets() {
        assertTrue(Pack.looksLikePack(Pack.export(design())))
        assertFalse(Pack.looksLikePack(zip(mapOf("preset.json" to "{}".toByteArray()))))
        assertFalse(Pack.looksLikePack(byteArrayOf(1, 2, 3)))
    }

    @Test fun fileNamesAreSafeAndHashesAreStable() {
        assertEquals("my-pretty-widget.forge", Pack.fileName("My pretty widget!"))
        assertEquals("design.forge", Pack.fileName("???"))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Pack.sha256("abc".toByteArray()))
    }
}

class ContentLayersTest {
    @Test fun aSlideshowStepsThroughItsPhotos() {
        val v = "/a.jpg|/b.jpg|/c.jpg"
        val h = 3_600_000L
        assertEquals("/a.jpg", app.plait.forge.engine.render.PhotoChoice.pick(v, 60, 0))
        assertEquals("/b.jpg", app.plait.forge.engine.render.PhotoChoice.pick(v, 60, h))
        assertEquals("/c.jpg", app.plait.forge.engine.render.PhotoChoice.pick(v, 60, 2 * h + 5))
        assertEquals("/a.jpg", app.plait.forge.engine.render.PhotoChoice.pick(v, 60, 3 * h)) // wraps round
        assertEquals("/a.jpg", app.plait.forge.engine.render.PhotoChoice.pick(v, 0, 7 * h)) // 0 = never changes
        assertNull(app.plait.forge.engine.render.PhotoChoice.pick("", 60, 0))
        assertEquals("/only.jpg", app.plait.forge.engine.render.PhotoChoice.pick("/only.jpg", 15, 12345 * h))
    }

    @Test fun galleryParamsAndCycleAndGradientRoundTrip() {
        val t = TemplateJson.parse("x", """{"name":"x","palette":{"a":"#f00","b":"#00f"},"params":[{"id":"p","type":"gallery","label":"Photos"}],"layers":[
            {"type":"image","param":"p","x":.5,"y":.5,"w":.5,"h":.5,"cycleMin":30},
            {"type":"text","text":"hi","x":.5,"y":.5,"size":.2,"color":"@a","color2":"@b"},
            {"type":"clock","format":"h:mm","font":"pacifico","x":.5,"y":.5,"size":.2,"color":"@a","color2":"@b"}]}""")
        assertTrue(parsedProblems(t), t.problems.isEmpty())
        val again = TemplateJson.parse("x", TemplateJson.toJson(t.template!!)).template!!
        assertEquals(t.template!!.layers, again.layers)
        assertEquals(ParamType.GALLERY, again.params.single().type)
        assertEquals(30, (again.layers[0] as Layer.Image).cycleMin); assertEquals("@b", (again.layers[1] as Layer.Text).color2)
        assertTrue(again.needsRedraw)
    }

    private fun parsedProblems(p: Parsed) = p.problems.toString()

    @Test fun aGradientClockIsDrawnNotNative() {
        val t = TemplateJson.parse("x", """{"name":"x","palette":{"a":"#f00","b":"#00f"},"layers":[{"type":"clock","format":"h:mm","font":"sys_sans","x":.5,"y":.5,"size":.2,"color":"@a","color2":"@b"}]}""").template!!
        assertEquals(0, t.clocks.size)
    }

    @Test fun everyBundledFaceHasAFontFile() {
        val fonts = java.io.File("src/main/res/font")
        for (f in Fonts.faces.filter { !Fonts.isSystem(it.id) }) assertTrue("${f.id}.ttf", java.io.File(fonts, f.id + ".ttf").isFile)
        val lic = org.json.JSONObject(java.io.File("../content/src/main/assets/fonts/LICENSES.json").readText())
        for (f in Fonts.faces.filter { !Fonts.isSystem(it.id) }) assertEquals("OFL-1.1", lic.getJSONObject(f.id).getString("license"))
    }
}
