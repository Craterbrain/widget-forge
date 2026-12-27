package app.plait.forge.engine.pack

import app.plait.forge.engine.spec.Layer
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.TemplateJson
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A `.forge` pack: one design to share. A zip with `design.json` (the template), `meta.json`, and the fonts and pictures that came with the design.
 * It never holds a person's own photos (those are filled in when a widget is added) or anything about their phone.
 */
object Pack {
    const val FORMAT = 1
    const val MIME = "application/vnd.widgetforge.pack"
    const val EXTENSION = "forge"
    const val MAX_ENTRIES = 200
    const val MAX_TOTAL_BYTES = 32L * 1024 * 1024

    class Failure(message: String) : Exception(message)
    class Result(val template: Template, val files: Map<String, ByteArray>, val problems: List<String>, val author: String)

    /** The files of [t]'s own folder that the design uses: its imported fonts and pictures. */
    fun filesOf(t: Template): List<String> {
        val used = mutableSetOf<String>()
        t.layers.forEach { l ->
            when (l) {
                is Layer.Text -> if (l.font.startsWith("file:")) used += l.font.drop(5)
                is Layer.Clock -> if (l.font.startsWith("file:")) used += l.font.drop(5)
                is Layer.Calendar -> if (l.font.startsWith("file:")) used += l.font.drop(5)
                is Layer.Image -> if (l.src.isNotEmpty() && !l.src.startsWith("asset:")) used += l.src
                else -> {}
            }
        }
        return used.filter { safe(it) }.sorted()
    }

    /** A path inside a pack we are willing to read or write: relative, no climbing out, and only the folders a design uses. */
    fun safe(name: String): Boolean =
        !name.contains("..") && !name.startsWith("/") && !name.contains('\\') && (name.startsWith("fonts/") || name.startsWith("bitmaps/") || name.startsWith("images/"))

    fun export(t: Template, author: String = ""): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(name: String, bytes: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
            put("design.json", TemplateJson.toJson(t.copy(id = "pack")).toByteArray())
            put("meta.json", JSONObject().put("format", FORMAT).put("name", t.name).put("author", author).toString().toByteArray())
            t.dir?.let { dir -> filesOf(t).forEach { f -> File(dir, f).takeIf { it.isFile }?.let { put(f, it.readBytes()) } } }
        }
        return out.toByteArray()
    }

    /** True when [bytes] is a zip with a design.json at its root (a pack), as opposed to a KWGT preset. */
    fun looksLikePack(bytes: ByteArray): Boolean = runCatching {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> generateSequence { z.nextEntry }.any { it.name == "design.json" } }
    }.getOrDefault(false)

    fun read(bytes: ByteArray): Result {
        var json: ByteArray? = null; var meta: ByteArray? = null
        val files = LinkedHashMap<String, ByteArray>()
        var total = 0L; var n = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.isDirectory) continue
                    if (++n > MAX_ENTRIES) throw Failure("This pack has too many parts.")
                    val data = z.readBytes(); total += data.size
                    if (total > MAX_TOTAL_BYTES) throw Failure("This pack is too big.")
                    when { e.name == "design.json" -> json = data; e.name == "meta.json" -> meta = data; safe(e.name) -> files[e.name] = data }
                }
            }
        } catch (e: Failure) { throw e } catch (e: Exception) { throw Failure("That isn't a Widget Forge pack.") }
        val design = json ?: throw Failure("That isn't a Widget Forge pack (no design in it).")
        val m = meta?.let { runCatching { JSONObject(String(it)) }.getOrNull() }
        if ((m?.optInt("format", 1) ?: 1) > FORMAT) throw Failure("This pack needs a newer Widget Forge.")
        val parsed = TemplateJson.parse("pack", String(design))
        val t = parsed.template ?: throw Failure(parsed.problems.firstOrNull() ?: "The design in this pack can't be read.")
        // keep only the files the design uses: a pack cannot smuggle other things into the app's folder
        val used = filesOf(t).toSet()
        return Result(t, files.filterKeys { it in used }, parsed.problems, m?.optString("author").orEmpty())
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** A file name for sharing [name]: letters, digits and dashes. */
    fun fileName(name: String): String = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "design" } + "." + EXTENSION
}
