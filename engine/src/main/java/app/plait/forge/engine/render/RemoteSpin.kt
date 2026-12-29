package app.plait.forge.engine.render

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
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
import app.plait.forge.engine.icons.TapRegistry
import app.plait.forge.engine.spec.Anim
import app.plait.forge.engine.spec.AnimLimits
import app.plait.forge.engine.spec.Bind
import app.plait.forge.engine.spec.Ex
import app.plait.forge.engine.spec.Fill
import app.plait.forge.engine.spec.Move
import app.plait.forge.engine.spec.MotionExpr
import app.plait.forge.engine.spec.NamedMotion
import app.plait.forge.engine.spec.Layer
import app.plait.forge.engine.spec.Template

/**
 * Smooth animation for Android 16 and newer (spinning records, and every other moving design). Instead of a stack of pictures swapped four times a second, the widget is one small *document* that the launcher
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
     * Can the launcher play this design? Every moving layer must be something expressible as a move of its picture: a custom animation, a named motion, a spin. A picture that steps
     * through photos by the frame (`frames`) is not, and a design with many moving layers is not (each is a picture inside the document).
     */
    fun documentable(t: Template): Boolean {
        val movers = t.layers.filter { it.moves }
        if (movers.isEmpty() || movers.size > MAX_MOVERS || t.layers.any(Motion::dependsOnPhase)) return false
        return movers.all { l -> l.anim != null || NamedMotion.parse(l.motion)?.let { it.name == "spin" || MotionExpr.named(it, Ex.c(0f), 0f, 0f) != null } == true }
    }

    private const val MAX_MOVERS = 8

    private fun unmoved(l: Layer): Layer = when (l) {
        is Layer.Image -> l.copy(motion = "", anim = null, rotate = 0f); is Layer.Shape -> l.copy(motion = "", anim = null, rotate = 0f)
        is Layer.Icon -> l.copy(motion = "", anim = null, rotate = 0f); is Layer.Text -> l.copy(motion = "", anim = null, rotate = 0f); else -> l
    }

    /**
     * One document per size the launcher lists. The player does not scale a document to the box it is shown in (one drawn at another size is shown
     * at its own pixel size and cropped), so each size gets a document drawn for exactly that size, and the launcher picks the matching one.
     *
     * The still layers are pictures (a run of them between two moving layers is one picture); each moving layer is a small picture of itself, drawn once per copy under a move that the
     * launcher computes from its own clock ([MotionExpr]): the loop's clock is the clock's seconds over the loop's length, so a loop here lasts as long as the same design does in frames.
     * Everything is clipped to the rounded corners. Spinning layers turn at a fixed speed instead (a record keeps turning, it does not loop).
     */
    // only reached when enabled() says this phone can play a document (Android 16+)
    @android.annotation.SuppressLint("NewApi")
    fun build(ctx: Context, t: Template, input: RenderInput, size: SizeF, onTap: PendingIntent?, tapKinds: TapRegistry = TapRegistry.default): RemoteViews? = runCatching {
        val started = System.nanoTime()
        val dm = ctx.resources.displayMetrics
        // a picture of each still run plus one per moving layer: keep each modest, the whole document crosses a binder call
        val scale = minOf(dm.density, Math.sqrt(450_000.0 / (size.width * size.height)).toFloat())
        val w = (size.width * scale).toInt().coerceAtLeast(16); val h = (size.height * scale).toInt().coerceAtLeast(16)
        val box = CanvasRenderer.designBox(t, w, h)
        val clear = Fill.Solid("#00000000")

        class Sprite(val layer: Layer, val bitmap: Bitmap, val rect: RectF)
        class Piece(val still: Bitmap?, val sprite: Sprite?)
        val pieces = ArrayList<Piece>()
        var run = ArrayList<Layer>()
        var first = true
        fun flush(force: Boolean = false) {
            if (run.isEmpty() && !(force && first)) return
            // the first picture carries the background; the rounded corners are cut by the document's clip, not baked in
            pieces += Piece(CanvasRenderer.render(ctx, t.copy(layers = run.toList(), bg = if (first) t.bg else clear, radius = 0f, animFrames = 0), input, w, h, nativeClocks = false), null)
            first = false; run = ArrayList()
        }
        for (l in t.layers) {
            if (!l.moves) { run += l; continue }
            flush(force = true) // the background is drawn even when a moving layer is the very first thing
            val base = unmoved(l)
            // pictures that grow are drawn larger, so they stay sharp
            val grow = (l.anim?.tracks?.filter { it.p == "scale" || it.p == "sx" || it.p == "sy" }?.maxOfOrNull { maxOf(it.from, it.to) } ?: if (l.motion.startsWith("pulse")) 1.1f else 1f).coerceIn(1f, 2f)
            val full = CanvasRenderer.render(ctx, t.copy(layers = listOf(base), bg = clear, radius = 0f, animFrames = 0), input, (w * grow).toInt(), (h * grow).toInt(), nativeClocks = false)
            val b = layerBounds(ctx, t, base, input.vars, box.width().toInt(), box.height().toInt()).apply { offset(box.left, box.top) }
            val r = RectF(maxOf(0f, b.left), maxOf(0f, b.top), minOf(w.toFloat(), b.right), minOf(h.toFloat(), b.bottom))
            if (r.width() < 2 || r.height() < 2) { full.recycle(); continue }
            val crop = Bitmap.createBitmap(full, (r.left * grow).toInt(), (r.top * grow).toInt(), (r.width() * grow).toInt().coerceAtLeast(1), (r.height() * grow).toInt().coerceAtLeast(1)); full.recycle()
            if (isClear(crop)) { crop.recycle(); continue }
            pieces += Piece(null, Sprite(l, crop, r))
        }
        flush()
        if (pieces.none { it.sprite != null }) return@runCatching null

        val rc = WidgetsProfileWriterV6.createWriter(CreationDisplayInfo(w, h, dm.densityDpi), t.name, RcPlatformProfiles.WIDGETS_V6) as RemoteComposeWriterAndroid
        // if the launcher shows the document in a box of another shape (mid-resize), scale it to fit and center it: never stretch it
        rc.setRootContentBehavior(RootContentBehavior.NONE, RootContentBehavior.ALIGNMENT_CENTER, RootContentBehavior.SIZING_SCALE, RootContentBehavior.SCALE_FIT)
        val taps = WidgetViews.tapTargets(ctx, t, size, input.vars, tapKinds)
        fun id(e: Ex): Float = if (e.tokens.size == 1) e.tokens[0] else rc.floatExpression(*e.array())
        val bw = box.width(); val bh = box.height()
        rc.root(RemoteComposeWriterInterface {
            // a box over everything holds the picture and, above it, one clickable box per place that does something (the layout's own click action,
            // not the older click areas, which the player outlines and labels when it is a debug build)
            rc.startBox(RecordingModifier().fillMaxSize())
            rc.canvas(RecordingModifier().fillMaxSize(), RemoteComposeWriterInterface {
                // the loop's clock: 0 up to 1 over the loop, from the launcher's own seconds, so it keeps going with the app asleep
                val loopSeconds = AnimLimits.loopSeconds(t.animFrames.coerceIn(2, AnimLimits.MAX_FRAMES))
                val tau = Ex.c(rc.floatExpression(*(Ex.c(RemoteContext.FLOAT_CONTINUOUS_SEC) / loopSeconds).fract().array()))
                // every step of an expression becomes a small expression of its own (the library takes at most 32 tokens in one)
                val bind = Bind { e -> if (e.tokens.size == 1) e else { check(e.tokens.size <= Bind.MAX_TOKENS) { "an expression of ${e.tokens.size} tokens" }; Ex.c(rc.floatExpression(*e.array())) } }
                val clip = Path().apply { val r = t.radius * minOf(bw, bh); addRoundRect(box.left, box.top, box.right, box.bottom, r, r, Path.Direction.CW) }
                rc.save(); rc.addClipPath(rc.addPathData(clip))
                var copiesLeft = Anim.MAX_COPIES
                for ((n, p) in pieces.withIndex()) {
                    p.still?.let { rc.drawBitmap(it, "still$n") }
                    val sp = p.sprite ?: continue
                    val l = sp.layer; val r = sp.rect
                    val cx = r.centerX(); val cy = r.centerY()
                    val moves: List<Move> = when {
                        l.motion.startsWith("spin") -> emptyList()
                        l.anim != null -> (0 until l.anim!!.repeat).take(maxOf(1, copiesLeft)).map { MotionExpr.move(l.anim!!, tau, it, bind) }.also { copiesLeft -= it.size }
                        else -> listOfNotNull(NamedMotion.parse(l.motion)?.let { MotionExpr.named(it, tau, l.x, l.y, bind) })
                    }
                    if (l.motion.startsWith("spin")) {
                        rc.save()
                        rc.rotate(rc.floatExpression(RemoteContext.FLOAT_CONTINUOUS_SEC, DEGREES_PER_SECOND, AnimatedFloatExpression.MUL), cx, cy)
                        rc.drawBitmap(sp.bitmap, r.left, r.top, r.right, r.bottom, "spinner")
                        rc.restore()
                    }
                    for (m in moves) {
                        rc.save()
                        rc.translate(id(m.dx * bw), id(m.dy * bh))
                        rc.rotate(id(m.rotate + l.rotate), cx, cy)
                        // text and icons only ever resize evenly; shapes and pictures can stretch
                        val evenly = l is Layer.Text || l is Layer.Icon
                        rc.scale(id(if (evenly) m.scale else m.sx), id(if (evenly) m.scale else m.sy), cx, cy)
                        val fades = m.alpha.tokens.size > 1 || m.alpha.tokens[0] != 1f
                        if (fades) rc.getRcPaint().setAlpha(id(m.alpha)).commit()
                        rc.drawBitmap(sp.bitmap, r.left, r.top, r.right, r.bottom, "mover$n")
                        if (fades) rc.getRcPaint().setAlpha(1f).commit()
                        rc.restore()
                    }
                }
                rc.restore()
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
        android.util.Log.d("ForgePush", "document for ${t.id}: ${bytes.size / 1024} KB, ${pieces.count { it.still != null }} still pictures and ${pieces.count { it.sprite != null }} moving ones, built in ${(System.nanoTime() - started) / 1_000_000} ms")
        val rv = RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(bytes)).build())
        if (onTap != null) rv.setOnClickPendingIntent(WHOLE_ID, onTap)
        taps.forEachIndexed { i, (_, pi) -> rv.setOnClickPendingIntent(FIRST_TAP_ID + i, pi) }
        rv
    }.onFailure { android.util.Log.w("RemoteSpin", "could not build the animation document", it) }.getOrNull()

    private fun isClear(b: Bitmap): Boolean {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return px.none { it ushr 24 > 8 }
    }
}
