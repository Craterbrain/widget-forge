package app.plait.forge.engine.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks for a newer Widget Forge on GitHub. Only when the person taps "Check for updates": one request to the public releases API, nothing about the
 * phone or the person is sent. The app never downloads or installs anything by itself; it points to the release page.
 */
object Updates {
    const val REPO = "Craterbrain/widget-forge"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    class Release(val version: String, val page: String, val notes: String)

    /** `v0.2.0` or `0.2.0` -> [0, 2, 0]; anything after the numbers (a `-beta`) is ignored. */
    internal fun parts(v: String): List<Int> = v.trim().removePrefix("v").removePrefix("V").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }

    /** Is [latest] a newer version than [current]? */
    fun isNewer(latest: String, current: String): Boolean {
        val a = parts(latest); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) { val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }; if (x != y) return x > y }
        return false
    }

    fun parse(json: String): Release? = runCatching {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        Release(o.getString("tag_name").removePrefix("v"), o.optString("html_url").ifBlank { RELEASES_PAGE }, o.optString("body").trim())
    }.getOrNull()

    /** The newest published release, or null if it could not be read. Blocking: call it off the main thread. */
    fun latest(): Release? = runCatching {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        c.setRequestProperty("Accept", "application/vnd.github+json"); c.setRequestProperty("User-Agent", "WidgetForge-update-check")
        try { if (c.responseCode == 200) parse(c.inputStream.bufferedReader().use { it.readText() }) else null } finally { c.disconnect() }
    }.getOrNull()
}
