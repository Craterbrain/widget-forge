package app.plait.forge.engine.catalog

import app.plait.forge.engine.util.readUpTo

import app.plait.forge.engine.pack.Pack
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * A catalog is a folder anyone can host (a git repository's raw files, a web server): an `index.json` listing designs, and the `.forge` packs it points to.
 * No server code, no account. Each entry carries its pack's SHA-256 and size, and a download is checked against both before it is read.
 *
 * ```
 * {"format":1,"name":"Pastel club","designs":[{"id":"pink-clock","name":"Pink clock","author":"Mia","category":"Clocks","size":"small","pack":"packs/pink-clock.forge","sha256":"…","bytes":4096}]}
 * ```
 */
object Catalog {
    class Entry(val id: String, val name: String, val author: String, val category: String, val size: String, val pack: String, val sha256: String, val bytes: Long)
    class Index(val name: String, val designs: List<Entry>)
    class Failure(message: String) : Exception(message)

    const val MAX_INDEX_BYTES = 1_000_000
    const val MAX_PACK_BYTES = 8L * 1024 * 1024

    fun parse(json: String): Index {
        val o = try { JSONObject(json) } catch (e: Exception) { throw Failure("That address doesn't hold a catalog.") }
        if (o.optInt("format", 1) > 1) throw Failure("This catalog needs a newer Widget Forge.")
        val arr = o.optJSONArray("designs") ?: throw Failure("That catalog has no designs list.")
        val out = (0 until arr.length()).mapNotNull { i ->
            val d = arr.optJSONObject(i) ?: return@mapNotNull null
            val pack = d.optString("pack"); val sha = d.optString("sha256").lowercase()
            // an entry we cannot check is an entry we do not show
            if (d.optString("id").isBlank() || !safePath(pack) || !Regex("[0-9a-f]{64}").matches(sha) || d.optLong("bytes") !in 1..MAX_PACK_BYTES) return@mapNotNull null
            Entry(d.getString("id"), d.optString("name", d.getString("id")), d.optString("author"), d.optString("category", "Community"), d.optString("size", "small"), pack, sha, d.getLong("bytes"))
        }
        return Index(o.optString("name", "Catalog"), out)
    }

    /** A pack path inside the catalog folder: relative, no climbing out, no other host. */
    fun safePath(p: String) = p.isNotBlank() && !p.contains("..") && !p.startsWith("/") && !p.contains("://") && !p.contains('\\') && p.endsWith("." + Pack.EXTENSION)

    /** Only https (and plain http to the machine you are developing on). */
    fun allowedUrl(u: String): Boolean {
        val url = runCatching { URL(u) }.getOrNull() ?: return false
        return url.protocol == "https" || (url.protocol == "http" && url.host in setOf("localhost", "127.0.0.1", "10.0.2.2"))
    }

    private fun get(url: String, max: Long): ByteArray {
        if (!allowedUrl(url)) throw Failure("Catalogs must use https.")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 12000; c.instanceFollowRedirects = true; c.setRequestProperty("User-Agent", "WidgetForge")
        try {
            if (c.responseCode != 200) throw Failure("The catalog answered ${c.responseCode}.")
            val b = c.inputStream.use { it.readUpTo((max + 1).toInt()) }
            if (b.size > max) throw Failure("That file is bigger than a design should be.")
            return b
        } catch (e: Failure) { throw e } catch (e: Exception) { throw Failure("Couldn't reach the catalog.") } finally { c.disconnect() }
    }

    /** Blocking: call off the main thread. [base] is the address of index.json. */
    fun fetchIndex(base: String): Index = parse(String(get(base, MAX_INDEX_BYTES.toLong())))

    /** Downloads one design's pack and checks it is the file the index promised. Blocking. */
    fun fetchPack(base: String, e: Entry): Pack.Result {
        val bytes = get(base.substringBeforeLast('/') + "/" + e.pack, MAX_PACK_BYTES)
        if (bytes.size.toLong() != e.bytes || Pack.sha256(bytes) != e.sha256) throw Failure("That download doesn't match the catalog's checksum, so it was thrown away.")
        return Pack.read(bytes)
    }
}
