package app.plait.forge.engine

import app.plait.forge.engine.pack.Pack
import app.plait.forge.engine.spec.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** What a .forge pack carries (only the design's own files, never the app's bundled ones) and how it is versioned. */
class PackAssetsTest {
    private fun zip(files: Map<String, ByteArray>): ByteArray {
        val b = ByteArrayOutputStream()
        ZipOutputStream(b).use { z -> files.forEach { (n, d) -> z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } }
        return b.toByteArray()
    }

    private fun design(dir: String? = null, font: String = "quicksand") = Template(
        "u:x", "My pretty widget", "Mine", WidgetSize.MEDIUM, Fill.Solid("@bg1"), .2f,
        listOf(Layer.Text("hi", .5f, .5f, .2f, font.let { "@ink" }, font)),
        palette = mapOf("bg1" to 0xFFFFE3EC.toInt(), "ink" to 0xFF7A1D3F.toInt()), dir = dir,
    )

    private fun entries(bytes: ByteArray) = java.util.zip.ZipInputStream(bytes.inputStream()).use { z -> generateSequence { z.nextEntry }.map { it.name }.toList() }

    @Test fun builtInAssetsAreReferencedNotPackaged() {
        // a bundled font, a bundled wallpaper, an emoji and an icon are named in the design; none of their files may travel in the pack
        val t = Template("u:x", "Refs", "Mine", WidgetSize.SMALL, Fill.Solid("@bg1"), .2f,
            listOf(Layer.Text("hi", .5f, .5f, .2f, "@ink", "fredoka"), Layer.Image("", .5f, .5f, 1f, 1f, src = "asset:wallpapers/forge_candy_stripes.jpg"),
                Layer.Icon("emoji:rabbit-face", .2f, .2f, .1f, "@ink"), Layer.Icon("material-fill:favorite", .8f, .2f, .1f, "@ink")),
            palette = mapOf("bg1" to 0xFFFFE3EC.toInt(), "ink" to 0xFF7A1D3F.toInt()), dir = "/nonexistent")
        val bytes = Pack.export(t)
        assertEquals(listOf("design.json", "meta.json"), entries(bytes))
        val back = Pack.read(bytes).template
        assertEquals(t.layers, back.layers) // the references come back exactly as written
    }

    @Test fun onlyTheDesignsOwnFilesTravel() {
        val dir = createTempDir().also { File(it, "fonts").mkdirs(); File(it, "bitmaps").mkdirs(); File(it, "fonts/mine.ttf").writeBytes(ByteArray(1500) { 1 }); File(it, "fonts/unused.ttf").writeBytes(byteArrayOf(2)); File(it, "bitmaps/x.png").writeBytes(byteArrayOf(3)) }
        val t = design(dir.path, font = "file:fonts/mine.ttf")
        assertEquals(listOf("design.json", "fonts/mine.ttf", "meta.json"), entries(Pack.export(t)).sorted())
        dir.deleteRecursively()
    }

    @Test fun aPackSaysWhichFormatAndSchemaItIs() {
        val bytes = Pack.export(design())
        val z = java.util.zip.ZipInputStream(bytes.inputStream())
        val files = generateSequence { z.nextEntry }.associate { it.name to z.readBytes() }
        assertEquals(Pack.FORMAT, org.json.JSONObject(String(files["meta.json"]!!)).getInt("format"))
        assertEquals(SCHEMA_VERSION, org.json.JSONObject(String(files["design.json"]!!)).getInt("schema"))
        // a newer format or a newer schema is refused with a message, never half-read
        val newerFormat = zip(mapOf("design.json" to files["design.json"]!!, "meta.json" to """{"format":${Pack.FORMAT + 1}}""".toByteArray()))
        assertTrue(runCatching { Pack.read(newerFormat) }.exceptionOrNull()?.message.orEmpty().contains("newer"))
        val newerSchema = String(files["design.json"]!!).replace(Regex("\"schema\"\\s*:\\s*$SCHEMA_VERSION"), "\"schema\":${SCHEMA_VERSION + 1}").also { assertNotEquals(String(files["design.json"]!!), it) }
        assertTrue(runCatching { Pack.read(zip(mapOf("design.json" to newerSchema.toByteArray()))) }.isFailure)
    }
}
