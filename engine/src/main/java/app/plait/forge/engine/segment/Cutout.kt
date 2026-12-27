package app.plait.forge.engine.segment

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.io.File
import java.nio.FloatBuffer
import java.util.EnumSet

/**
 * Cuts the subject (a person, a pet, a thing) out of a photo, on the phone, in three steps:
 *  1. IS-Net (the "dichotomous image segmentation" network of Qin et al., ECCV 2022, Apache-2.0) looks at the photo at 1024 px and says how much each pixel
 *     belongs to the main subject. It sees the whole body of a small figure and the fine edges that a 257 px model loses.
 *  2. Disconnected specks are dropped.
 *  3. A guided filter (He et al., TPAMI 2013) snaps that answer onto the real edges in the full-size photo, so fur and hair edges follow the picture
 *     instead of the network's blur.
 * Nothing is uploaded. The model runs through ONNX Runtime; on first use the phone's accelerator (NNAPI) is tried against the processor, outputs compared,
 * and whichever is faster and agrees is used from then on (kept in the app's own settings).
 */
object Cutout {
    private const val MODEL = "models/isnet_quint8.onnx"
    private const val SIDE = 1024
    private val env: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }
    @Volatile private var cpu: OrtSession? = null
    @Volatile private var accel: OrtSession? = null

    private fun modelFile(ctx: Context): File {
        val f = File(File(ctx.cacheDir, "models").apply { mkdirs() }, "isnet_quint8.onnx")
        if (!f.isFile || f.length() == 0L) ctx.assets.open(MODEL).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
        return f
    }

    @Synchronized private fun cpuSession(ctx: Context): OrtSession = cpu ?: env.createSession(modelFile(ctx).path, OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(maxOf(2, Runtime.getRuntime().availableProcessors() / 2)); setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }).also { cpu = it }

    private fun accelSession(ctx: Context): OrtSession? = accel ?: runCatching {
        env.createSession(modelFile(ctx).path, OrtSession.SessionOptions().apply { addNnapi(EnumSet.of(NNAPIFlags.USE_FP16)); setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT) })
    }.getOrNull()?.also { accel = it }

    private fun infer(s: OrtSession, input: FloatArray): FloatArray {
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, SIDE.toLong(), SIDE.toLong())).use { t ->
            s.run(mapOf(s.inputNames.first() to t)).use { r -> val fb = (r[0] as OnnxTensor).floatBuffer; return FloatArray(fb.remaining()).also { fb.get(it) } }
        }
    }

    /** The subject mask at 1024 x 1024 (0..1), from the processor or the accelerator, whichever this phone has shown to be faster and correct. */
    private fun mask(ctx: Context, input: FloatArray): FloatArray {
        val prefs = ctx.applicationContext.getSharedPreferences("cutout", 0)
        val cpuS = cpuSession(ctx)
        when (prefs.getString("ep", "")) {
            "nnapi" -> accelSession(ctx)?.let { a -> runCatching { return normalize(infer(a, input)) } }
            "cpu", "probing" -> { // "probing" is left behind if the accelerator test never finished (a driver crash): do not try again
                if (prefs.getString("ep", "") == "probing") prefs.edit().putString("ep", "cpu").commit()
                return normalize(infer(cpuS, input))
            }
        }
        // first time: race them, and only believe the accelerator if it agrees with the processor
        val t0 = System.nanoTime(); val c = normalize(infer(cpuS, input)); val tCpu = System.nanoTime() - t0
        prefs.edit().putString("ep", "probing").commit()
        val a = accelSession(ctx)
        var choice = "cpu"
        if (a != null) runCatching {
            val t1 = System.nanoTime(); val o = normalize(infer(a, input)); val tAcc = System.nanoTime() - t1
            if (tAcc < tCpu * 0.8 && meanAbsDiff(c, o) < 0.03f) choice = "nnapi"
            android.util.Log.i("Cutout", "cpu ${tCpu / 1_000_000} ms, nnapi ${tAcc / 1_000_000} ms, diff ${meanAbsDiff(c, o)} -> $choice")
        }
        prefs.edit().putString("ep", choice).apply()
        return c
    }

    private fun meanAbsDiff(a: FloatArray, b: FloatArray): Float { var s = 0.0; for (i in a.indices) s += Math.abs(a[i] - b[i]); return (s / a.size).toFloat() }

    /** Stretches [a] to exactly 0..1 (the network's output is a probability that rarely reaches either end). */
    internal fun normalize(a: FloatArray): FloatArray {
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        for (v in a) { if (v < lo) lo = v; if (v > hi) hi = v }
        val d = (hi - lo).takeIf { it > 1e-6f } ?: 1f
        return FloatArray(a.size) { (a[it] - lo) / d }
    }

    /** Clears specks: groups of connected subject pixels much smaller than the biggest group are not part of the subject. */
    internal fun dropSpecks(fg: FloatArray, w: Int, h: Int, keepRatio: Float = 0.08f) {
        val label = IntArray(w * h); val sizes = ArrayList<Int>(); val stack = IntArray(w * h)
        for (start in fg.indices) {
            if (fg[start] <= 0.3f || label[start] != 0) continue
            val id = sizes.size + 1; var n = 0; var sp = 0
            stack[sp++] = start; label[start] = id
            while (sp > 0) {
                val i = stack[--sp]; n++
                val x = i % w; val y = i / w
                if (x > 0 && fg[i - 1] > 0.3f && label[i - 1] == 0) { label[i - 1] = id; stack[sp++] = i - 1 }
                if (x < w - 1 && fg[i + 1] > 0.3f && label[i + 1] == 0) { label[i + 1] = id; stack[sp++] = i + 1 }
                if (y > 0 && fg[i - w] > 0.3f && label[i - w] == 0) { label[i - w] = id; stack[sp++] = i - w }
                if (y < h - 1 && fg[i + w] > 0.3f && label[i + w] == 0) { label[i + w] = id; stack[sp++] = i + w }
            }
            sizes += n
        }
        val biggest = sizes.maxOrNull() ?: return
        for (i in fg.indices) { val l = label[i]; if (l != 0 && sizes[l - 1] < biggest * keepRatio) fg[i] = 0f }
    }

    /** Mean over a (2r+1) square, with the picture's edge repeated, by running sums: cost does not grow with r. */
    internal fun box(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(w * h); val out = FloatArray(w * h); val k = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w; var sum = 0f
            for (x in -r..r) sum += a[row + x.coerceIn(0, w - 1)]
            for (x in 0 until w) { tmp[row + x] = sum / k; sum += a[row + (x + r + 1).coerceAtMost(w - 1)] - a[row + (x - r).coerceAtLeast(0)] }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (y in -r..r) sum += tmp[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) { out[y * w + x] = sum / k; sum += tmp[(y + r + 1).coerceAtMost(h - 1) * w + x] - tmp[(y - r).coerceAtLeast(0) * w + x] }
        }
        return out
    }

    /** The guided filter of He, Sun and Tang: [p] smoothed so that its edges follow those of the guide picture [g] (luma 0..1). */
    internal fun guidedFilter(g: FloatArray, p: FloatArray, w: Int, h: Int, r: Int, eps: Float): FloatArray {
        val mg = box(g, w, h, r); val mp = box(p, w, h, r)
        val mgg = box(FloatArray(g.size) { g[it] * g[it] }, w, h, r); val mgp = box(FloatArray(g.size) { g[it] * p[it] }, w, h, r)
        val a = FloatArray(g.size); val b = FloatArray(g.size)
        for (i in g.indices) { val v = mgg[i] - mg[i] * mg[i]; a[i] = (mgp[i] - mg[i] * mp[i]) / (v + eps); b[i] = mp[i] - a[i] * mg[i] }
        val ma = box(a, w, h, r); val mb = box(b, w, h, r)
        return FloatArray(g.size) { (ma[it] * g[it] + mb[it]).coerceIn(0f, 1f) }
    }

    internal fun smoothstep(lo: Float, hi: Float, v: Float): Float { val t = ((v - lo) / (hi - lo)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    /**
     * [src] with everything but the subject made transparent; null if no subject is found. With [edge] a white sticker outline is added around it.
     * Blocking and heavy (seconds): call off the main thread.
     */
    fun cut(ctx: Context, src: Bitmap, edge: Boolean = false): Bitmap? {
        val t0 = System.nanoTime()
        val w = src.width; val h = src.height
        // the network's view: 1024 x 1024, each channel (x / 255 - 0.5)
        val small = Bitmap.createScaledBitmap(src, SIDE, SIDE, true)
        val sp = IntArray(SIDE * SIDE); small.getPixels(sp, 0, SIDE, 0, 0, SIDE, SIDE); small.recycle()
        val n = SIDE * SIDE
        val input = FloatArray(3 * n)
        for (i in 0 until n) { val p = sp[i]; input[i] = ((p shr 16) and 255) / 255f - .5f; input[n + i] = ((p shr 8) and 255) / 255f - .5f; input[2 * n + i] = (p and 255) / 255f - .5f }
        val m = mask(ctx, input)
        if (m.count { it > 0.5f } < n * 0.01f) return null // nothing worth cutting out
        dropSpecks(m, SIDE, SIDE)

        // bilinear up to the photo's size, then let the photo's own edges correct it
        val coarse = FloatArray(w * h)
        for (y in 0 until h) {
            val fy = ((y + 0.5f) * SIDE / h - 0.5f).coerceIn(0f, SIDE - 1f); val y0 = fy.toInt(); val y1 = minOf(y0 + 1, SIDE - 1); val wy = fy - y0
            for (x in 0 until w) {
                val fx = ((x + 0.5f) * SIDE / w - 0.5f).coerceIn(0f, SIDE - 1f); val x0 = fx.toInt(); val x1 = minOf(x0 + 1, SIDE - 1); val wx = fx - x0
                val top = m[y0 * SIDE + x0] * (1 - wx) + m[y0 * SIDE + x1] * wx
                val bot = m[y1 * SIDE + x0] * (1 - wx) + m[y1 * SIDE + x1] * wx
                coarse[y * w + x] = top * (1 - wy) + bot * wy
            }
        }
        val full = IntArray(w * h); src.getPixels(full, 0, w, 0, 0, w, h)
        val luma = FloatArray(w * h) { val p = full[it]; (0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)) / 255f }
        val r = maxOf(4, maxOf(w, h) / 160)
        val refined = guidedFilter(luma, coarse, w, h, r, 1e-4f)
        val alpha = IntArray(w * h) { (smoothstep(0.12f, 0.88f, refined[it]) * 255f + 0.5f).toInt() }

        val silhouette = if (edge) IntArray(w * h) { 0x00FFFFFF or (alpha[it] shl 24) } else null
        for (i in full.indices) full[i] = (full[i] and 0x00FFFFFF) or (alpha[i] shl 24)
        val subject = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); subject.setPixels(full, 0, w, 0, 0, w, h)
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(res)
        if (silhouette != null) {
            val sil = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); sil.setPixels(silhouette, 0, w, 0, 0, w, h)
            val rr = maxOf(w, h) * 0.012f
            for (a in 0 until 12) { val ang = a * Math.PI / 6; c.drawBitmap(sil, (Math.cos(ang) * rr).toFloat(), (Math.sin(ang) * rr).toFloat(), null) }
            sil.recycle()
        }
        c.drawBitmap(subject, 0f, 0f, null)
        subject.recycle()
        android.util.Log.i("Cutout", "${w}x$h cut in ${(System.nanoTime() - t0) / 1_000_000} ms")
        return res
    }
}
