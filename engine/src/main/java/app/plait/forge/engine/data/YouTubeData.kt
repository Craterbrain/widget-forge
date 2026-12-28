package app.plait.forge.engine.data

import app.plait.forge.engine.util.readUpTo

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * A YouTube widget: the picture and title of a video, or of the newest video of a channel, for a link the person pastes. No account, no API key:
 * the title comes from YouTube's public oEmbed, the picture from its image server, a channel's newest video from its public feed.
 * The only thing sent is the video or channel id from that link. Variables: `{yt_title}` (broken into two short lines), `{yt_title_wide}`, `{yt_channel}`, `{yt_url}`.
 */
internal object YouTubeData {
    sealed class Target { data class Video(val id: String) : Target(); data class Channel(val id: String) : Target() }

    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val CHANNEL_ID = Regex("^UC[A-Za-z0-9_-]{22}$")
    private const val MAX_BYTES = 3_000_000
    const val CHANNEL_STALE_MS = 30 * 60_000L

    /** What a pasted link points at; null if it is neither a video nor a channel id link. */
    fun parse(link: String): Target? {
        val s = link.trim()
        if (s.isEmpty()) return null
        if (VIDEO_ID.matches(s)) return Target.Video(s)
        if (CHANNEL_ID.matches(s)) return Target.Channel(s)
        val uri = runCatching { java.net.URI(if (s.startsWith("http")) s else "https://$s") }.getOrNull() ?: return null
        val host = uri.host?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val parts = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        return when {
            host == "youtu.be" -> parts.firstOrNull()?.takeIf { VIDEO_ID.matches(it) }?.let { Target.Video(it) }
            host == "youtube.com" || host == "music.youtube.com" -> when {
                parts.firstOrNull() == "channel" && parts.getOrNull(1)?.let { CHANNEL_ID.matches(it) } == true -> Target.Channel(parts[1])
                parts.firstOrNull() in setOf("shorts", "live", "embed", "v") -> parts.getOrNull(1)?.takeIf { VIDEO_ID.matches(it) }?.let { Target.Video(it) }
                parts.firstOrNull() == "watch" -> uri.query.orEmpty().split('&').firstOrNull { it.startsWith("v=") }?.drop(2)?.takeIf { VIDEO_ID.matches(it) }?.let { Target.Video(it) }
                else -> null
            }
            else -> null
        }
    }

    class Info(val id: String, val title: String, val channel: String, val at: Long)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("youtube", 0)
    private fun key(link: String) = "l" + link.trim().hashCode()
    fun thumbFile(ctx: Context, id: String) = File(File(ctx.filesDir, "youtube").apply { mkdirs() }, "$id.jpg")

    fun cached(ctx: Context, link: String): Info? = prefs(ctx).getString(key(link), null)?.let { s ->
        runCatching { JSONObject(s).let { Info(it.getString("id"), it.getString("title"), it.optString("channel"), it.optLong("at")) } }.getOrNull()
    }

    fun thumb(ctx: Context, link: String): String? = cached(ctx, link)?.let { thumbFile(ctx, it.id) }?.takeIf { it.isFile }?.path

    fun isStale(ctx: Context, link: String, now: Long = System.currentTimeMillis()): Boolean {
        val t = parse(link) ?: return false
        val c = cached(ctx, link) ?: return true
        return t is Target.Channel && now - c.at > CHANNEL_STALE_MS || !thumbFile(ctx, c.id).isFile
    }

    /** Breaks a title into at most [lines] lines of about [width] characters, ending in … if it had to be cut. */
    fun wrapTitle(title: String, width: Int, lines: Int = 2): String {
        val words = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = ArrayList<String>(); var cur = ""
        for ((i, w) in words.withIndex()) {
            if (cur.isNotEmpty() && cur.length + 1 + w.length > width) {
                out += cur; cur = ""
                if (out.size == lines) { out[lines - 1] = out[lines - 1].take(width - 1).trimEnd() + "…"; return out.joinToString("\n") }
            }
            cur = if (cur.isEmpty()) w else "$cur $w"
            if (i == words.lastIndex) out += cur
        }
        if (out.size > lines) { val keep = out.take(lines).toMutableList(); keep[lines - 1] = keep[lines - 1].take(width - 1).trimEnd() + "…"; return keep.joinToString("\n") }
        return out.joinToString("\n")
    }

    fun vars(ctx: Context, link: String?): Map<String, String> {
        val c = link?.let { cached(ctx, it) }
        if (c == null) return mapOf("yt_title" to if (link.isNullOrBlank()) "Paste a YouTube link\nwhen you add this" else "Loading…", "yt_title_wide" to if (link.isNullOrBlank()) "Paste a YouTube link when you add this" else "Loading…", "yt_channel" to "", "yt_url" to "")
        return mapOf("yt_title" to wrapTitle(c.title, 24), "yt_title_wide" to wrapTitle(c.title, 44), "yt_channel" to c.channel, "yt_url" to "https://www.youtube.com/watch?v=${c.id}")
    }

    val SAMPLE = mapOf("yt_title" to "How I plan my week\nin a cozy notebook", "yt_title_wide" to "How I plan my week in a cozy notebook", "yt_channel" to "Pastel Days", "yt_url" to "https://www.youtube.com")

    private fun get(url: String, max: Int = 400_000): ByteArray? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("User-Agent", "WidgetForge")
        try { if (c.responseCode != 200) null else c.inputStream.use { it.readUpTo(max) } } finally { c.disconnect() }
    }.getOrNull()

    /** Newest video of a channel, from its public feed: (video id, title, channel name). */
    fun parseFeed(xml: String): Triple<String, String, String>? {
        val entry = xml.substringAfter("<entry>", "")
        if (entry.isEmpty()) return null
        fun tag(s: String, t: String) = Regex("<$t>([^<]*)</$t>").find(s)?.groupValues?.get(1)?.let(::unescape)
        val id = tag(entry, "yt:videoId") ?: return null
        val author = Regex("<author>\\s*<name>([^<]*)</name>").find(xml)?.groupValues?.get(1)?.let(::unescape).orEmpty()
        return Triple(id, tag(entry, "title").orEmpty(), author)
    }
    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")

    /** Fetches what [link] points at and stores it. Blocking: call off the main thread. True if there is a title and picture. */
    fun refresh(ctx: Context, link: String): Boolean {
        val target = parse(link) ?: return false
        var id: String; var title: String; var channel: String
        when (target) {
            is Target.Channel -> {
                val feed = get("https://www.youtube.com/feeds/videos.xml?channel_id=${target.id}", 600_000)?.toString(Charsets.UTF_8) ?: return false
                val f = parseFeed(feed) ?: return false
                id = f.first; title = f.second; channel = f.third
            }
            is Target.Video -> {
                id = target.id
                val o = get("https://www.youtube.com/oembed?url=" + URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8") + "&format=json")?.toString(Charsets.UTF_8)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return false
                title = o.optString("title"); channel = o.optString("author_name")
            }
        }
        val f = thumbFile(ctx, id)
        if (!f.isFile) {
            val bytes = get("https://i.ytimg.com/vi/$id/maxresdefault.jpg", MAX_BYTES)?.takeIf { it.size > 5000 } ?: get("https://i.ytimg.com/vi/$id/mqdefault.jpg", MAX_BYTES) ?: return false
            f.writeBytes(bytes)
        }
        prefs(ctx).edit().putString(key(link), JSONObject().put("id", id).put("title", title).put("channel", channel).put("at", System.currentTimeMillis()).toString()).apply()
        return title.isNotBlank()
    }
}
