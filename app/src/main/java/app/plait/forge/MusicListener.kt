package app.plait.forge

import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import app.plait.forge.engine.data.MusicState

/**
 * Lets Android tell us what is playing (title, artist, cover, playing or paused) so music widgets can show it. It exists only because Android ties that
 * information to notification access; it reads nothing from notifications. Active only while the person has switched the access on.
 */
class MusicListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishSoon()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishSoon()
        override fun onSessionDestroyed() = publishSoon()
    }
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { attach(it.orEmpty()) }

    override fun onListenerConnected() {
        val msm = getSystemService(MediaSessionManager::class.java)
        val me = ComponentName(this, MusicListener::class.java)
        runCatching { msm.addOnActiveSessionsChangedListener(sessionsChanged, me); attach(msm.getActiveSessions(me)) }
    }

    override fun onListenerDisconnected() {
        runCatching { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsChanged) }
        controllers.forEach { it.unregisterCallback(callback) }; controllers = emptyList()
        MusicState.clear(this); Widgets.updateAll(this)
    }

    private fun attach(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = list; controllers.forEach { it.registerCallback(callback) }
        publishSoon()
    }

    private fun publishSoon() { main.removeCallbacks(publish); main.postDelayed(publish, 300) }

    private val publish = Runnable {
        // the one that is playing, else the first
        val c = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: controllers.firstOrNull()
        val md = c?.metadata
        if (c == null || md == null) { MusicState.clear(this) }
        else {
            val title = md.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(); val artist = (md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
            MusicState.save(this, title, artist, c.playbackState?.state == PlaybackState.STATE_PLAYING, c.packageName)
            val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            val f = MusicState.artFile(this)
            if (art != null) runCatching {
                val small = Bitmap.createScaledBitmap(art, 400, 400 * art.height / art.width.coerceAtLeast(1), true)
                f.outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 90, it) }
            } else f.delete()
        }
        Widgets.updateAll(this)
    }
}
