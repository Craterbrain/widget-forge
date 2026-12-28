package app.plait.forge.engine.unsplash

import app.plait.forge.engine.util.readUpTo

import app.plait.forge.engine.catalog.Catalog
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Photo search on Unsplash, following the API guidelines: the image URLs come from the API and are used as given (they carry an `ixid`), a photo that is
 * used triggers its `download_location`, and every use shows "Photo by NAME on Unsplash" with links back (with our UTM source). The access key is the
 * person's own, pasted on their phone; it is sent only to Unsplash. Search asks for the safe-content filter.
 */
object Unsplash {
    const val DEFAULT_BASE = "https://api.unsplash.com"
    const val UTM = "utm_source=widget_forge&utm_medium=referral"
    const val MAX_PHOTO_BYTES = 12L * 1024 * 1024
    private const val MAX_JSON_BYTES = 2_000_000

    class Photo(val id: String, val description: String, val color: String, val thumbUrl: String, val regularUrl: String, val downloadLocation: String,
        val author: String, val authorUrl: String, val photoUrl: String, val width: Int, val height: Int)
    class Page(val total: Int, val totalPages: Int, val photos: List<Photo>)
    class Failure(message: String) : Exception(message)

    fun parse(json: String): Page {
        val o = try { JSONObject(json) } catch (e: Exception) { throw Failure("Unsplash sent something unexpected.") }
        val arr = o.optJSONArray("results") ?: throw Failure("Unsplash sent something unexpected.")
        val photos = (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val p = arr.getJSONObject(i); val urls = p.getJSONObject("urls"); val links = p.getJSONObject("links"); val u = p.getJSONObject("user")
                val regular = urls.getString("regular"); val thumb = urls.optString("small", urls.optString("thumb", regular))
                // only addresses we are willing to fetch: https (or the local test server)
                if (!Catalog.allowedUrl(regular) || !Catalog.allowedUrl(thumb)) return@runCatching null
                Photo(p.getString("id"), p.optString("alt_description").ifBlank { p.optString("description") }.take(120), p.optString("color", "#cccccc"), thumb, regular,
                    links.getString("download_location"), u.optString("name", "Unknown"), u.optJSONObject("links")?.optString("html").orEmpty(), links.optString("html"),
                    p.optInt("width"), p.optInt("height"))
            }.getOrNull()
        }
        return Page(o.optInt("total"), o.optInt("total_pages"), photos)
    }

    fun withUtm(url: String): String = if (url.isBlank()) url else url + (if ('?' in url) "&" else "?") + UTM

    /** The credit that must appear wherever the photo does. */
    fun credit(p: Photo) = "Photo by ${p.author} on Unsplash"

    /** An access key is letters, digits, dashes and underscores; anything else could not be one and must not reach a header. */
    fun validKey(k: String) = k.length in 10..120 && k.all { it.isLetterOrDigit() || it == '-' || it == '_' }

    private fun request(url: String, key: String, max: Long, auth: Boolean = true): ByteArray {
        if (!Catalog.allowedUrl(url)) throw Failure("That address isn't allowed.")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 15000; c.setRequestProperty("Accept-Version", "v1"); c.setRequestProperty("User-Agent", "WidgetForge")
        if (auth) c.setRequestProperty("Authorization", "Client-ID $key")
        try {
            when (val code = c.responseCode) {
                200 -> {}
                401 -> throw Failure("Unsplash doesn't accept that access key.")
                403 -> throw Failure("Unsplash's hourly limit for this key is used up. Try again later.")
                else -> throw Failure("Unsplash answered $code.")
            }
            val b = c.inputStream.use { it.readUpTo((max + 1).toInt()) }
            if (b.size > max) throw Failure("That photo is bigger than expected.")
            return b
        } catch (e: Failure) { throw e } catch (e: Exception) { throw Failure("Couldn't reach Unsplash.") } finally { c.disconnect() }
    }

    /** Blocking. [orientation]: landscape, portrait, squarish or null. */
    fun search(base: String, key: String, query: String, page: Int = 1, orientation: String? = null): Page {
        if (!validKey(key)) throw Failure("That doesn't look like an Unsplash access key.")
        val q = "query=${URLEncoder.encode(query.trim(), "UTF-8")}&page=$page&per_page=24&content_filter=high" + (orientation?.let { "&orientation=$it" } ?: "")
        return parse(String(request("$base/search/photos?$q", key, MAX_JSON_BYTES.toLong())))
    }

    /** Tells Unsplash the photo was used (required). Failures are not the person's problem. Blocking. */
    fun trackDownload(key: String, p: Photo) { runCatching { request(p.downloadLocation, key, MAX_JSON_BYTES.toLong()) } }

    /** The photo itself, from the URL the API gave, unchanged. Blocking. */
    fun fetchPhoto(key: String, p: Photo): ByteArray = request(p.regularUrl, key, MAX_PHOTO_BYTES, auth = false)

    fun fetchThumb(p: Photo): ByteArray = request(p.thumbUrl, "", 2_000_000, auth = false)
}
