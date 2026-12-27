package app.plait.forge

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.ThemeSettings
import app.plait.forge.engine.theme.Theming
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** The settings of the live wallpaper (kept in the app only): which video, with or without sound. */
object LiveWall {
    private const val MAX_BYTES = 250L * 1024 * 1024
    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("livewall", Context.MODE_PRIVATE)
    fun path(ctx: Context): String? = prefs(ctx).getString("video", null)?.takeIf { File(it).isFile }
    fun sound(ctx: Context) = prefs(ctx).getBoolean("sound", false)
    fun setSound(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("sound", on).apply()
    fun clear(ctx: Context) { path(ctx)?.let { File(it).delete() }; prefs(ctx).edit().remove("video").apply() }

    /** Copy a video the person picked into the app; null if it is too big or not a video. */
    fun import(ctx: Context, uri: Uri): String? = runCatching {
        val dir = File(ctx.filesDir, "livewall").apply { mkdirs() }
        val out = File(dir, "wall-${System.currentTimeMillis()}.mp4")
        ctx.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o ->
            var total = 0L; val buf = ByteArray(64 * 1024)
            while (true) { val n = i.read(buf); if (n < 0) break; total += n; if (total > MAX_BYTES) { out.delete(); return null }; o.write(buf, 0, n) }
        } }
        val ok = MediaMetadataRetriever().let { r -> try { r.setDataSource(out.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes" } finally { r.release() } }
        if (!ok) { out.delete(); return null }
        clear(ctx) // one video at a time
        prefs(ctx).edit().putString("video", out.path).apply()
        out.path
    }.getOrNull()

    fun thumbnail(path: String): Bitmap? = runCatching {
        MediaMetadataRetriever().let { r -> try { r.setDataSource(path); r.getFrameAtTime(500_000) } finally { r.release() } }
    }.getOrNull()

    /** Opens the system's own "set live wallpaper" screen for ours. */
    fun setIntent(ctx: Context): Intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(ctx, VideoWallpaperService::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun isActive(ctx: Context): Boolean = WallpaperManager.getInstance(ctx).wallpaperInfo?.packageName == ctx.packageName
}

/**
 * A live wallpaper: the chosen video, looping, filling the screen (cropped, never stretched), paused whenever the wallpaper is not showing.
 * With no video chosen it draws slow drifting colour in the phone's Monet colours instead of staying blank.
 */
class VideoWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = E()

    private inner class E : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private var holder: SurfaceHolder? = null
        private var visible = false
        private var player: MediaPlayer? = null
        private val handler = Handler(Looper.getMainLooper())
        private var t0 = System.nanoTime()
        private var colors = IntArray(0)
        private val frame = object : Runnable { override fun run() { drawGradient(); if (visible && player == null) handler.postDelayed(this, 40) } }

        override fun onCreate(sh: SurfaceHolder) { super.onCreate(sh); LiveWall.prefs(this@VideoWallpaperService).registerOnSharedPreferenceChangeListener(this) }
        override fun onDestroy() { LiveWall.prefs(this@VideoWallpaperService).unregisterOnSharedPreferenceChangeListener(this); stop(); super.onDestroy() }
        override fun onSurfaceCreated(sh: SurfaceHolder) { holder = sh; if (visible) start() }
        override fun onSurfaceChanged(sh: SurfaceHolder, f: Int, w: Int, h: Int) { if (player == null && visible) drawGradient() }
        override fun onSurfaceDestroyed(sh: SurfaceHolder) { stop(); holder = null }
        override fun onVisibilityChanged(v: Boolean) { visible = v; if (v) start() else pause() }
        override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) { if (visible) { stop(); start() } }

        private fun start() {
            val sh = holder ?: return
            val path = LiveWall.path(this@VideoWallpaperService)
            if (path == null) { stop(); colors = palette(); handler.removeCallbacks(frame); handler.post(frame); return }
            player?.let { runCatching { if (!it.isPlaying) it.start() }; return }
            player = MediaPlayer().apply {
                runCatching {
                    setSurface(sh.surface); setDataSource(path); isLooping = true
                    val vol = if (LiveWall.sound(this@VideoWallpaperService)) 1f else 0f; setVolume(vol, vol)
                    setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                    setOnErrorListener { _, _, _ -> stop(); handler.post(frame); true }
                    prepare(); start()
                }.onFailure { release(); player = null; handler.post(frame) }
            }
        }
        private fun pause() { handler.removeCallbacks(frame); runCatching { player?.pause() } }
        private fun stop() { handler.removeCallbacks(frame); runCatching { player?.release() }; player = null }

        private fun palette(): IntArray = runCatching {
            val tones = Theming.tones(this@VideoWallpaperService, Monet.WALLPAPER, ThemeSettings(this@VideoWallpaperService))!!
            intArrayOf(tones.at(Monet.A1, 70f), tones.at(Monet.A2, 60f), tones.at(Monet.A3, 75f), tones.at(Monet.A1, 90f))
        }.getOrDefault(intArrayOf(0xFFFF8FB8.toInt(), 0xFFB79BFF.toInt(), 0xFF8FD3FF.toInt(), 0xFFFFE4EE.toInt()))

        private fun drawGradient() {
            val sh = holder ?: return
            val c = runCatching { sh.lockCanvas() }.getOrNull() ?: return
            try {
                val w = c.width.toFloat(); val h = c.height.toFloat(); val t = (System.nanoTime() - t0) / 1e9f
                c.drawColor(colors.getOrElse(3) { Color.WHITE })
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0..2) {
                    val a = t * (0.07f + 0.03f * i) + i * 2.1f
                    val cx = w * (0.5f + 0.38f * cos(a)); val cy = h * (0.5f + 0.34f * sin(a * 1.3f))
                    val r = maxOf(w, h) * (0.55f + 0.1f * i)
                    p.shader = RadialGradient(cx, cy, r, intArrayOf((colors[i] and 0x00FFFFFF) or (0xCC shl 24), colors[i] and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                    c.drawRect(0f, 0f, w, h, p)
                }
            } finally { runCatching { sh.unlockCanvasAndPost(c) } }
        }
    }
}
