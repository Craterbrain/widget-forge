package app.plait.forge.engine

import android.content.Context
import app.plait.forge.engine.spec.Parsed
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.TemplateJson
import java.io.File
import java.util.UUID

/**
 * Every template the app can show: the ones that ship in assets (ids `b:name`) and the person's own designs
 * (ids `u:uuid`, one JSON file each in `designs/`).
 */
class Library(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "designs").apply { mkdirs() }

    fun builtIn(): List<Template> = synchronized(cache) {
        if (cache.isEmpty()) {
            ctx.assets.list("templates").orEmpty().filter { it.endsWith(".json") }.sorted().forEach { f ->
                val id = "b:" + f.removeSuffix(".json")
                val p = runCatching { TemplateJson.parse(id, ctx.assets.open("templates/$f").bufferedReader().use { it.readText() }) }
                    .getOrElse { Parsed(null, listOf(it.message ?: "unreadable")) }
                p.template?.let { cache += it }
            }
        }
        cache.sortedWith(compareBy({ ORDER.indexOf(it.category).let { i -> if (i < 0) 99 else i } }, { it.name })).toList()
    }

    private fun load(id: String, f: File): Template? = runCatching {
        TemplateJson.parse(id, f.readText()).template?.let { t -> File(dir, id.drop(2)).takeIf { it.isDirectory }?.let { t.copy(dir = it.path) } ?: t }
    }.getOrNull()

    fun mine(): List<Template> = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedByDescending { it.lastModified() }
        .mapNotNull { f -> load("u:" + f.nameWithoutExtension, f) }

    fun get(id: String): Template? = if (id.startsWith("u:")) {
        File(dir, id.drop(2) + ".json").takeIf { it.isFile }?.let { load(id, it) }
    } else builtIn().firstOrNull { it.id == id }

    /** Saves an imported widget: its JSON plus the fonts and pictures that came with it, in a folder of its own. */
    fun saveImported(r: app.plait.forge.engine.kwgt.KwgtImport.Result): String = saveWithFiles(r.template, r.files)

    fun saveImported(r: app.plait.forge.engine.pack.Pack.Result): String = saveWithFiles(r.template.copy(category = "Mine"), r.files)

    /** Writes [t] as a new design of the person's own with [files] (paths such as `fonts/x.ttf`) beside it. */
    fun saveWithFiles(t: Template, files: Map<String, ByteArray>): String {
        val id = "u:" + UUID.randomUUID().toString().take(8)
        val folder = File(dir, id.drop(2))
        files.forEach { (name, bytes) -> File(folder, name).also { it.parentFile?.mkdirs() }.writeBytes(bytes) }
        File(dir, id.drop(2) + ".json").writeText(TemplateJson.toJson(t.copy(id = id)))
        return id
    }

    /** Adds a file to the design's own folder (a font the person imported), creating the folder; returns its path inside it. */
    fun addFile(id: String, path: String, bytes: ByteArray) {
        require(id.startsWith("u:") && app.plait.forge.engine.pack.Pack.safe(path))
        File(File(dir, id.drop(2)), path).also { it.parentFile?.mkdirs() }.writeBytes(bytes)
    }

    /** Writes [t] as a design of the person's own and returns its id. A built-in or unsaved template gets a new id. */
    fun save(t: Template): String {
        val id = if (t.id.startsWith("u:")) t.id else "u:" + UUID.randomUUID().toString().take(8)
        // fonts and pictures that sit in another folder (a scratch folder while editing) move in with the design
        val own = File(dir, id.drop(2))
        t.dir?.let { src -> if (File(src).canonicalPath != own.canonicalPath) app.plait.forge.engine.pack.Pack.filesOf(t).forEach { f -> File(src, f).takeIf { it.isFile }?.copyTo(File(own, f).also { it.parentFile?.mkdirs() }, overwrite = true) } }
        File(dir, id.drop(2) + ".json").writeText(TemplateJson.toJson(t.copy(id = id, category = "Mine")))
        return id
    }

    fun delete(id: String) {
        if (!id.startsWith("u:")) return
        File(dir, id.drop(2) + ".json").delete()
        File(dir, id.drop(2)).deleteRecursively()
    }

    private companion object {
        val cache = mutableListOf<Template>()
        val ORDER = listOf("Clocks", "Photos", "Art", "Icons", "Data", "Dates", "Countdown", "Notes", "Battery")
    }
}
