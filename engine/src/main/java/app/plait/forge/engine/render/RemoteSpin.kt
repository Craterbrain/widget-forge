package app.plait.forge.engine.render

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.remote.core.RemoteContext
import androidx.compose.remote.core.operations.RootContentBehavior
import androidx.compose.remote.core.operations.utilities.AnimatedFloatExpression
import androidx.compose.remote.creation.CreationDisplayInfo
import androidx.compose.remote.creation.RemoteComposeWriterAndroid
import androidx.compose.remote.creation.RemoteComposeWriterInterface
import androidx.compose.remote.creation.actions.HostAction
import androidx.compose.remote.creation.modifiers.RecordingModifier
import androidx.compose.remote.creation.profile.RcPlatformProfiles
import androidx.compose.remote.creation.profile.WidgetsProfileWriterV6
import app.plait.forge.engine.spec.Fill
import app.plait.forge.engine.spec.Layer
import app.plait.forge.engine.spec.Template

/**
 * Smooth spinning for Android 16 and newer. Instead of a stack of pictures swapped four times a second, the widget is one small *document* that the launcher
 * plays itself: the still scene as a picture, and each spinning thing (the record's cover) as its own picture turned by the launcher's clock, 120 degrees a
 * second, at the screen's full frame rate. Nothing wakes this app between frames. There is no picture-swapping fallback: on a phone that cannot play it, or if building it fails, the record is drawn still.
 */
object RemoteSpin {
    const val DEGREES_PER_SECOND = 120f
    private const val FIRST_TAP_ID = 2001
    private const val WHOLE_ID = 1

    fun enabled(ctx: Context): Boolean = Build.VERSION.SDK_INT >= 36 &&
        ctx.getSharedPreferences("render", Context.MODE_PRIVATE).getBoolean("smoothSpin", true) &&
        runCatching { RemoteViews.DrawInstructions.getSupportedVersion() >= 6 }.getOrDefault(false)

    fun setEnabled(ctx: Context, on: Boolean) = ctx.getSharedPreferences("render", Context.MODE_PRIVATE).edit().putBoolean("smoothSpin", on).apply()

    fun spinLayers(t: Template): List<Layer> = t.layers.filter { it.motion.startsWith("spin") }

    /**
     * One document per size the launcher lists. The player does not scale a document to the box it is shown in (one drawn at another size is shown
     * at its own pixel size and cropped), so each size gets a document drawn for exactly that size, and the launcher picks the matching one.
     */
    // only reached when enabled() says this phone can play a document (Android 16+)
    @android.annotation.SuppressLint("NewApi")
    fun build(ctx: Context, t: Template, input: RenderInput, size: SizeF, onTap: PendingIntent?): RemoteViews? = runCatching {
        val dm = ctx.resources.displayMetrics
        // one picture of the scene plus one per spinner: keep each modest, the whole document crosses a binder call
        val scale = minOf(dm.density, Math.sqrt(450_000.0 / (size.width * size.height)).toFloat())
        val w = (size.width * scale).toInt().coerceAtLeast(16); val h = (size.height * scale).toInt().coerceAtLeast(16)
        val spin = spinLayers(t)
        // the still layers split around the spinners, so what the design puts above the record (the shine, the hub) stays above it
        val firstSpin = t.layers.indexOfFirst { it in spin }
        val under = t.layers.filterIndexed { i, l -> l !in spin && i < firstSpin }
        val over = t.layers.filterIndexed { i, l -> l !in spin && i > firstSpin }
        val scene = CanvasRenderer.render(ctx, t.copy(layers = under, animFrames = 0), input, w, h, nativeClocks = false)
        val above = if (over.isEmpty()) null else CanvasRenderer.render(ctx, t.copy(layers = over, bg = Fill.Solid("#00000000"), radius = 0f, animFrames = 0), input, w, h, nativeClocks = false)

        class Spinner(val bitmap: Bitmap, val box: RectF)
        val box = CanvasRenderer.designBox(t, w, h)
        val spinners = spin.mapNotNull { l ->
            // the layer alone on a clear background, cropped to the box it is drawn in
            val alone = t.copy(layers = listOf(stripMotion(l)), bg = Fill.Solid("#00000000"), radius = 0f, animFrames = 0)
            val full = CanvasRenderer.render(ctx, alone, input, w, h, nativeClocks = false)
            val b = layerBounds(ctx, t, l, input.vars, box.width().toInt(), box.height().toInt()).apply { offset(box.left, box.top) }
            val r = RectF(maxOf(0f, b.left), maxOf(0f, b.top), minOf(w.toFloat(), b.right), minOf(h.toFloat(), b.bottom))
            if (r.width() < 2 || r.height() < 2) return@mapNotNull null
            val crop = Bitmap.createBitmap(full, r.left.toInt(), r.top.toInt(), r.width().toInt(), r.height().toInt()); full.recycle()
            if (isClear(crop)) { crop.recycle(); null } else Spinner(crop, r)
        }

        val rc = WidgetsProfileWriterV6.createWriter(CreationDisplayInfo(w, h, dm.densityDpi), t.name, RcPlatformProfiles.WIDGETS_V6) as RemoteComposeWriterAndroid
        // if the launcher shows the document in a box of another shape (mid-resize), scale it to fit and centre it: never stretch it
        rc.setRootContentBehavior(RootContentBehavior.NONE, RootContentBehavior.ALIGNMENT_CENTER, RootContentBehavior.SIZING_SCALE, RootContentBehavior.SCALE_FIT)
        val taps = WidgetViews.tapTargets(ctx, t, size, input.vars)
        rc.root(RemoteComposeWriterInterface {
            // a box over everything holds the picture and, above it, one clickable box per place that does something (the layout's own click action,
            // not the older click areas, which the player outlines and labels when it is a debug build)
            rc.startBox(RecordingModifier().fillMaxSize())
            rc.canvas(RecordingModifier().fillMaxSize(), RemoteComposeWriterInterface {
                rc.drawBitmap(scene, "scene")
                for (s in spinners) {
                    val cx = s.box.centerX(); val cy = s.box.centerY()
                    rc.save()
                    // the angle is the launcher's own clock times a speed, so it keeps turning with the app asleep
                    rc.rotate(rc.floatExpression(RemoteContext.FLOAT_CONTINUOUS_SEC, DEGREES_PER_SECOND, AnimatedFloatExpression.MUL), cx, cy)
                    rc.drawBitmap(s.bitmap, s.box.left, s.box.top, s.box.right, s.box.bottom, "spinner")
                    rc.restore()
                }
                if (above != null) rc.drawBitmap(above, "above")
            })
            if (onTap != null) { rc.startBox(RecordingModifier().fillMaxSize().onClick(HostAction(WHOLE_ID))); rc.endBox() }
            taps.forEachIndexed { i, (r, _) ->
                rc.startBox(RecordingModifier().fillMaxSize().padding(r.left * scale, r.top * scale, 0f, 0f))
                rc.startBox(RecordingModifier().width(r.width() * scale).height(r.height() * scale).onClick(HostAction(FIRST_TAP_ID + i))); rc.endBox()
                rc.endBox()
            }
            rc.endBox()
        })
        val bytes = rc.buffer().copyOf(rc.bufferSize()) // the writer's array is a 1 MB buffer; the platform reads every byte of what it is given as an operation
        val rv = RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(bytes)).build())
        if (onTap != null) rv.setOnClickPendingIntent(WHOLE_ID, onTap)
        taps.forEachIndexed { i, (_, pi) -> rv.setOnClickPendingIntent(FIRST_TAP_ID + i, pi) }
        rv
    }.onFailure { android.util.Log.w("RemoteSpin", "could not build the spinning document", it) }.getOrNull()

    private fun stripMotion(l: Layer): Layer = when (l) {
        is Layer.Image -> l.copy(motion = ""); is Layer.Shape -> l.copy(motion = ""); is Layer.Icon -> l.copy(motion = ""); is Layer.Text -> l.copy(motion = ""); else -> l
    }

    private fun isClear(b: Bitmap): Boolean {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return px.none { it ushr 24 > 8 }
    }
}
