package app.plait.forge.engine.icons

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.IBinder
import java.io.File

/**
 * Plays a voice clip when a widget is tapped (the `sound:` tap action). It is a short foreground service so a clip longer than a broadcast may live still finishes;
 * it stops itself when the clip ends, and a second tap while it plays stops it. Only files inside the app's own `sounds` folder are played.
 */
class SoundService : Service() {
    private var player: MediaPlayer? = null
    private var playing: String? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val path = intent?.getStringExtra("path")
        startForeground(1, notification())
        if (path == null) { stopSelf(); return START_NOT_STICKY }
        val same = playing == path && player?.isPlaying == true
        release()
        if (same) { stopSelf(); return START_NOT_STICKY } // a second tap stops it
        val f = File(path)
        val ok = runCatching { f.canonicalPath.startsWith(File(filesDir, "sounds").canonicalPath + File.separator) && f.isFile }.getOrDefault(false)
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            setOnCompletionListener { release(); stopSelf() }
            setOnErrorListener { _, _, _ -> release(); stopSelf(); true }
            runCatching { setDataSource(path); prepare(); start(); playing = path }.onFailure { release(); stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun release() { runCatching { player?.release() }; player = null; playing = null }
    override fun onDestroy() { release(); super.onDestroy() }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sound", "Playing a clip", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "sound").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Playing").setOngoing(false).build()
    }

    companion object {
        fun pending(ctx: Context, path: String): PendingIntent =
            PendingIntent.getForegroundService(ctx, path.hashCode(), Intent(ctx, SoundService::class.java).putExtra("path", path), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
