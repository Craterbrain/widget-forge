package app.plait.forge.engine.segment

import android.content.Context
import android.graphics.*
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.exp

/**
 * Cuts the subject (a person, a pet, an object it knows) out of a photo, on the phone: DeepLab v3 (a small segmentation model, Apache-2.0)
 * decides per pixel what is background, and the answer is smoothed and applied as transparency. Nothing is uploaded.
 */
object Cutout {
    private const val MODEL = "models/deeplab_v3.tflite"
    @Volatile private var interp: Interpreter? = null

    @Synchronized private fun interpreter(ctx: Context): Interpreter = interp ?: run {
        val fd = ctx.assets.openFd(MODEL)
        val buf = fd.createInputStream().channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        Interpreter(buf, Interpreter.Options().setNumThreads(4)).also { interp = it }
    }

    /** How sure the model is (0..1) that each pixel of a size x size picture is the subject: softmax over the classes, one minus the background's share. */
    internal fun foreground(logits: FloatArray, classes: Int): FloatArray {
        val n = logits.size / classes
        return FloatArray(n) { i ->
            val o = i * classes
            var mx = Float.NEGATIVE_INFINITY; for (c in 0 until classes) mx = maxOf(mx, logits[o + c])
            var sum = 0f; var bg = 0f
            for (c in 0 until classes) { val e = exp(logits[o + c] - mx); sum += e; if (c == 0) bg = e }
            1f - bg / sum
        }
    }

    /** Clears specks: groups of connected subject pixels much smaller than the biggest group are not part of the subject. */
    internal fun dropSpecks(fg: FloatArray, w: Int, h: Int, keepRatio: Float = 0.12f) {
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

    /** A steeper S-curve on a 0..1 probability, so the edge is crisp but not jagged. */
    internal fun sharpen(p: Float): Float { val t = ((p - 0.15f) / 0.3f).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    /**
     * [src] with everything but the subject made transparent; null if the model finds no subject. With [edge] a white sticker outline is added around it.
     * Blocking and a little heavy (a second or two): call off the main thread.
     */
    fun cut(ctx: Context, src: Bitmap, edge: Boolean = false): Bitmap? {
        val it = interpreter(ctx)
        val shape = it.getInputTensor(0).shape() // [1, h, w, 3]
        val ih = shape[1]; val iw = shape[2]
        val small = Bitmap.createScaledBitmap(src, iw, ih, true)
        val px = IntArray(iw * ih); small.getPixels(px, 0, iw, 0, 0, iw, ih); small.recycle()
        val input = ByteBuffer.allocateDirect(iw * ih * 3 * 4).order(ByteOrder.nativeOrder())
        for (p in px) { input.putFloat(((p shr 16) and 255) / 127.5f - 1f); input.putFloat(((p shr 8) and 255) / 127.5f - 1f); input.putFloat((p and 255) / 127.5f - 1f) }
        input.rewind()
        val os = it.getOutputTensor(0).shape() // [1, h, w, classes]
        val classes = os.last()
        val out = ByteBuffer.allocateDirect(os.fold(1) { a, b -> a * b } * 4).order(ByteOrder.nativeOrder())
        synchronized(this) { it.run(input, out) } // one model, one run at a time
        out.rewind()
        val logits = FloatArray(out.capacity() / 4); out.asFloatBuffer().get(logits)
        val fg = foreground(logits, classes)
        if (fg.count { it > 0.5f } < fg.size * 0.01f) return null // nothing worth cutting out
        dropSpecks(fg, iw, ih)

        // the model's answer, enlarged smoothly (bilinear) to the photo's size, then sharpened into the transparency of each pixel
        val w = src.width; val h = src.height
        val alpha = IntArray(w * h)
        for (y in 0 until h) {
            val fy = ((y + 0.5f) * ih / h - 0.5f).coerceIn(0f, ih - 1f); val y0 = fy.toInt(); val y1 = minOf(y0 + 1, ih - 1); val wy = fy - y0
            for (x in 0 until w) {
                val fx = ((x + 0.5f) * iw / w - 0.5f).coerceIn(0f, iw - 1f); val x0 = fx.toInt(); val x1 = minOf(x0 + 1, iw - 1); val wx = fx - x0
                val top = fg[y0 * iw + x0] * (1 - wx) + fg[y0 * iw + x1] * wx
                val bot = fg[y1 * iw + x0] * (1 - wx) + fg[y1 * iw + x1] * wx
                alpha[y * w + x] = (sharpen(top * (1 - wy) + bot * wy) * 255f + 0.5f).toInt()
            }
        }
        val full = IntArray(w * h); src.getPixels(full, 0, w, 0, 0, w, h)
        val silhouette = if (edge) IntArray(w * h) { 0x00FFFFFF or (alpha[it] shl 24) } else null
        for (i in full.indices) full[i] = (full[i] and 0x00FFFFFF) or (alpha[i] shl 24)
        val subject = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); subject.setPixels(full, 0, w, 0, 0, w, h)
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(res)
        if (silhouette != null) {
            val sil = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); sil.setPixels(silhouette, 0, w, 0, 0, w, h)
            val r = maxOf(w, h) * 0.012f
            for (a in 0 until 12) { val ang = a * Math.PI / 6; c.drawBitmap(sil, (Math.cos(ang) * r).toFloat(), (Math.sin(ang) * r).toFloat(), null) }
            sil.recycle()
        }
        c.drawBitmap(subject, 0f, 0f, null)
        subject.recycle()
        return res
    }
}
