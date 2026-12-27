package app.plait.forge

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import java.io.File
import java.util.UUID

/** Voice clips a widget can play: recorded here or picked from a file, kept inside the app (never shared, never uploaded). */
object Sounds {
    const val MAX_MS = 30_000
    private const val MAX_BYTES = 8L * 1024 * 1024
    private fun dir(ctx: Context) = File(ctx.filesDir, "sounds").apply { mkdirs() }

    /** Copy an audio file the person picked; null if it is too big, too long, or not audio. */
    fun import(ctx: Context, uri: Uri): String? = runCatching {
        val out = File(dir(ctx), UUID.randomUUID().toString().take(10) + ".audio")
        ctx.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o ->
            var total = 0L; val buf = ByteArray(16384)
            while (true) { val n = i.read(buf); if (n < 0) break; total += n; if (total > MAX_BYTES) { out.delete(); return null }; o.write(buf, 0, n) }
        } }
        val ms = durationMs(out.path)
        if (ms <= 0 || ms > 120_000) { out.delete(); return null }
        out.path
    }.getOrNull()

    fun durationMs(path: String): Int = runCatching {
        MediaMetadataRetriever().let { r -> try { r.setDataSource(path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toInt() ?: 0 } finally { r.release() } }
    }.getOrDefault(0)

    /** One recording at a time: [start], then [stop] for the saved path (null if nothing usable was recorded). */
    class Recorder(private val ctx: Context) {
        private var rec: MediaRecorder? = null
        private var file: File? = null

        @Suppress("DEPRECATION")
        fun start(): Boolean = runCatching {
            val f = File(dir(ctx), UUID.randomUUID().toString().take(10) + ".m4a")
            rec = (if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000); setAudioSamplingRate(44_100); setMaxDuration(MAX_MS); setOutputFile(f.path); prepare(); start()
            }
            file = f; true
        }.getOrElse { rec?.release(); rec = null; false }

        fun stop(): String? {
            val f = file; val r = rec; rec = null; file = null
            val ok = runCatching { r?.stop(); true }.getOrDefault(false)
            runCatching { r?.release() }
            if (!ok || f == null || !f.exists() || durationMs(f.path) < 300) { f?.delete(); return null }
            return f.path
        }
    }

    fun delete(path: String?) { if (path != null && path.contains("/sounds/")) File(path).delete() }
}
