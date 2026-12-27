package app.plait.forge.engine.data

import android.content.Context
import java.io.File

/** What is playing, kept by the app's notification listener and read by widgets. Album art is a small file the listener writes. */
object MusicState {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("music", 0)
    fun artFile(ctx: Context) = File(ctx.filesDir, "music_art.png")

    fun save(ctx: Context, title: String, artist: String, playing: Boolean, pkg: String = "") =
        prefs(ctx).edit().putString("title", title).putString("artist", artist).putBoolean("playing", playing).putString("pkg", pkg).apply()

    fun clear(ctx: Context) { prefs(ctx).edit().clear().apply(); artFile(ctx).delete() }

    fun vars(ctx: Context): Map<String, String> {
        val p = prefs(ctx)
        val title = p.getString("title", "").orEmpty(); val playing = p.getBoolean("playing", false); val pkg = p.getString("pkg", "").orEmpty()
        return mapOf("music_title" to title.ifEmpty { "Nothing playing" }, "music_artist" to p.getString("artist", "").orEmpty(), "music_playing" to if (playing) "1" else "0",
            "play_icon" to if (playing) "pause" else "play_arrow",
            // what a tap should open: the app that is playing, else the phone's music app
            "music_pkg" to pkg, "music_open" to if (pkg.isNotBlank()) "app:$pkg" else "act:music")
    }

    val SAMPLE = mapOf("music_title" to "Golden Hour", "music_artist" to "JVKE", "music_playing" to "1", "play_icon" to "pause", "music_pkg" to "", "music_open" to "act:music")
}
