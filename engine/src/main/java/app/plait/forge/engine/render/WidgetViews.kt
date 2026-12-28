package app.plait.forge.engine.render

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import app.plait.forge.engine.R
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

/**
 * Builds the RemoteViews for a template. Art (shapes, rings, photos, data text) is one bitmap; clock and date layers
 * are native TextClocks on top, so they keep time with no alarm. One RemoteViews per size the launcher may show,
 * so a resize never stretches a picture.
 */
object WidgetViews {
    const val MAX_SIZES = 4
    /** Frames in a loop. A pause is frames that do not change and share one picture, so this can be well above [MAX_DISTINCT_FRAMES]. */
    const val MAX_FRAMES = 60
    /** Different pictures in a loop: about as many as fit the launcher's picture memory at a useful size. */
    const val MAX_DISTINCT_FRAMES = 24
    /** More frames than this means something spinning: it uses the layout with the short interval and the cross-fade. */
    const val SPIN_FRAMES = 12

    /** The sizes (dp) the launcher is showing this widget at now. Falls back to the minimum size, then to the template's. */
    fun sizesOf(options: Bundle, t: Template): List<SizeF> {
        val list = androidx.core.os.BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        if (!list.isNullOrEmpty()) return list.distinct().take(MAX_SIZES)
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, t.size.defaultWidthDp)
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, t.size.defaultHeightDp)
        return listOf(SizeF(w.toFloat(), h.toFloat()))
    }

    fun build(ctx: Context, t: Template, input: RenderInput, sizes: List<SizeF>, onTap: PendingIntent? = null): RemoteViews {
        // an animated design carries several frames, so it is drawn for one size only (the largest) to stay inside the launcher's picture memory;
        // a spinning record is one small document per size instead, so it gets every size (a document is not scaled to the box it lands in)
        val record = t.animatingNow(input.vars) && RemoteSpin.spinLayers(t).isNotEmpty() && RemoteSpin.enabled(ctx)
        val use = if (t.animatingNow(input.vars) && !record) listOf(sizes.maxByOrNull { it.width * it.height }!!) else sizes
        val views = use.associateWith { one(ctx, t, input, it, onTap) }
        return if (views.size == 1) views.values.first() else RemoteViews(views)
    }

    private fun overlayPicture(ctx: Context, t: Template, input: RenderInput, size: SizeF, scale: Float): Bitmap =
        CanvasRenderer.render(ctx, t.overlayOnly(), input, (size.width * scale).toInt(), (size.height * scale).toInt(), nativeClocks = true)

    /** The size an animated design is drawn for, and the scale (pixels per dp) it is drawn at: the one place both [one] and [overlayUpdate] agree on. */
    private fun scaleFor(ctx: Context, size: SizeF): Float {
        val dm = ctx.resources.displayMetrics
        val budget = dm.widthPixels.toLong() * dm.heightPixels / 2
        var scale = dm.density
        val area = size.width * scale * size.height * scale
        if (area > budget) scale *= Math.sqrt(budget / area.toDouble()).toFloat()
        return scale
    }

    /**
     * Only the changing top picture of an animated widget (its clock), for `partiallyUpdateAppWidget`: a new minute without sending the frames again.
     * Null when this widget has no such picture or is not animating now.
     */
    fun overlayUpdate(ctx: Context, t: Template, input: RenderInput, sizes: List<SizeF>): RemoteViews? {
        if (t.animOverlay.isEmpty() || !t.animatingNow(input.vars) || (RemoteSpin.spinLayers(t).isNotEmpty())) return null
        val size = sizes.maxByOrNull { it.width * it.height } ?: return null
        val rv = RemoteViews(ctx.packageName, if (t.animFrames > SPIN_FRAMES) R.layout.forge_widget_spin else R.layout.forge_widget)
        rv.setImageViewBitmap(R.id.forge_overlay, overlayPicture(ctx, t, input, size, scaleFor(ctx, size)))
        return rv
    }

    private fun one(ctx: Context, t: Template, input: RenderInput, size: SizeF, onTap: PendingIntent?): RemoteViews {
        val dm = ctx.resources.displayMetrics
        // Keep the bitmap well under what a launcher accepts: no more pixels than half the screen.
        val budget = dm.widthPixels.toLong() * dm.heightPixels / 2
        var scale = dm.density
        val area = size.width * scale * size.height * scale
        if (area > budget) scale *= Math.sqrt(budget / area.toDouble()).toFloat()
        // A spinning record turns only through the launcher-played document (Android 16+). No frames: when that is not possible the record is drawn still.
        val record = t.animatingNow(input.vars) && RemoteSpin.spinLayers(t).isNotEmpty()
        if (record && RemoteSpin.enabled(ctx)) RemoteSpin.build(ctx, t, input, size, onTap)?.let { return it }
        val animating = t.animatingNow(input.vars) && !record
        val rv = RemoteViews(ctx.packageName, if (animating && t.animFrames > SPIN_FRAMES) R.layout.forge_widget_spin else R.layout.forge_widget)
        // a launcher may apply this on top of the view it already shows, so say everything: no frames left from before, and which of the two is visible
        rv.removeAllViews(R.id.forge_flip)
        rv.setViewVisibility(R.id.forge_overlay, View.GONE)
        if (animating) {
            val still = t.withoutOverlay() // a clock drawn on top is its own picture, below, so these frames hold still from minute to minute
            var n = t.animFrames.coerceIn(2, MAX_FRAMES)
            var groups = Motion.frameGroups(still, n)
            // too many different pictures would not fit: play fewer frames
            if (groups.count > MAX_DISTINCT_FRAMES) { n = n.coerceAtMost(MAX_DISTINCT_FRAMES); groups = Motion.frameGroups(still, n) }
            // all the different pictures together stay under about 2.4 million pixels (a RemoteViews may hold about 3.4 million on a phone this size)
            val dp2 = size.width * size.height
            val fscale = minOf(scale, Math.sqrt(2_400_000.0 / groups.count / dp2).toFloat())
            val fw = (size.width * fscale).toInt(); val fh = (size.height * fscale).toInt()
            // the set is built once for this exact design, size and data, and reused by every update that follows; frames that look the same are one picture
            val frames = FrameCache.frames(FrameCache.signature(still, input, listOf(size)) + "|$n|${fw}x$fh") {
                val pictures = groups.first.map { i -> CanvasRenderer.render(ctx, still, RenderInput(input.vars, input.photos, input.now, i / n.toFloat()), fw, fh, nativeClocks = true) }
                (0 until n).map { pictures[groups.of[it]] }
            }
            for (frame in frames) {
                val f = RemoteViews(ctx.packageName, R.layout.forge_frame)
                f.setImageViewBitmap(R.id.forge_frame_img, frame)
                rv.addView(R.id.forge_flip, f)
            }
            if (t.animOverlay.isNotEmpty()) {
                rv.setImageViewBitmap(R.id.forge_overlay, overlayPicture(ctx, t, input, size, scale)); rv.setViewVisibility(R.id.forge_overlay, View.VISIBLE)
            }
            rv.setViewVisibility(R.id.forge_flip, View.VISIBLE); rv.setViewVisibility(R.id.forge_art, View.GONE)
        } else {
            val bmp = CanvasRenderer.render(ctx, t, input, (size.width * scale).toInt(), (size.height * scale).toInt(), nativeClocks = true)
            rv.setImageViewBitmap(R.id.forge_art, bmp)
            rv.setViewVisibility(R.id.forge_flip, View.GONE); rv.setViewVisibility(R.id.forge_art, View.VISIBLE)
        }
        if (onTap != null) rv.setOnClickPendingIntent(R.id.forge_root, onTap)
        placeTaps(ctx, t, rv, size, input.vars)
        for ((face, clocks) in t.clocks.groupBy { it.font }) {
            val nested = RemoteViews(ctx.packageName, FaceLayouts.layout(face))
            clocks.take(TemplateJson.MAX_CLOCKS_PER_FONT).forEachIndexed { i, c -> place(ctx, t, nested, FaceLayouts.slotIds[i], c, size) }
            rv.addView(R.id.forge_clocks, nested)
        }
        return rv
    }

    private val TAPS = intArrayOf(R.id.tap0, R.id.tap1, R.id.tap2, R.id.tap3, R.id.tap4, R.id.tap5, R.id.tap6, R.id.tap7)
    const val MAX_TAPS = 8

    /** Invisible buttons over the layers that do something when tapped (an icon that opens an app), placed in the design's box. */
    /** The places that do something when tapped, as boxes in dp over the whole widget (never smaller than a finger) with what they run. */
    fun tapTargets(ctx: Context, t: Template, size: SizeF, vars: Map<String, String>): List<Pair<android.graphics.RectF, PendingIntent>> {
        // the design may sit in a smaller box centered in the widget
        val a = t.shapeAspect
        val bw = minOf(size.width, size.height * a)
        val bh = bw / a
        val ox = (size.width - bw) / 2; val oy = (size.height - bh) / 2
        val out = ArrayList<Pair<android.graphics.RectF, PendingIntent>>()
        for (l in t.layers) {
            if (out.size >= MAX_TAPS) break
            if (l.tap.isEmpty()) continue
            val pi = app.plait.forge.engine.icons.TapActions.pending(ctx, interpolate(l.tap, vars)) ?: continue
            val (w, h) = when (l) {
                is Layer.Icon -> (l.size * bh).coerceAtLeast(40f) to (l.size * bh).coerceAtLeast(40f) // never smaller than a finger
                is Layer.Image -> maxOf(l.w * bw, 40f) to maxOf(l.h * bh, 40f)
                is Layer.Shape -> maxOf(l.w * bw, 40f) to maxOf(l.h * bh, 40f)
                else -> { // text, a clock, a ring...: the box it is drawn in (measured in dp as if the canvas were that big)
                    val b = layerBounds(ctx, t, l, vars, bw.toInt().coerceAtLeast(1), bh.toInt().coerceAtLeast(1))
                    maxOf(b.width(), 40f) to maxOf(b.height(), 40f)
                }
            }
            val b = if (l is Layer.Icon || l is Layer.Image || l is Layer.Shape) null else layerBounds(ctx, t, l, vars, bw.toInt().coerceAtLeast(1), bh.toInt().coerceAtLeast(1))
            val mx = b?.centerX() ?: (l.x * bw); val my = b?.centerY() ?: (l.y * bh)
            val left = ox + mx - w / 2; val top = oy + my - h / 2
            out += android.graphics.RectF(left, top, left + w, top + h) to pi
        }
        return out
    }

    /** Invisible buttons over the layers that do something when tapped (an icon that opens an app), placed in the design's box. */
    private fun placeTaps(ctx: Context, t: Template, rv: RemoteViews, size: SizeF, vars: Map<String, String>) {
        val dp = TypedValue.COMPLEX_UNIT_DIP
        tapTargets(ctx, t, size, vars).forEachIndexed { n, (r, pi) ->
            val id = TAPS[n]
            rv.setViewVisibility(id, View.VISIBLE)
            rv.setViewLayoutWidth(id, r.width(), dp); rv.setViewLayoutHeight(id, r.height(), dp)
            rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, r.left, dp)
            rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, r.top, dp)
            rv.setOnClickPendingIntent(id, pi)
        }
    }

    private fun place(ctx: Context, t: Template, rv: RemoteViews, id: Int, c: Layer.Clock, size: SizeF) {
        val dp = TypedValue.COMPLEX_UNIT_DIP
        // the design sits in its own box, centered in the widget when the widget is another shape: the clock belongs to that box, like the picture does
        val a = t.shapeAspect
        val bw = minOf(size.width, size.height * a)
        val bh = bw / a
        val ox = (size.width - bw) / 2; val oy = (size.height - bh) / 2
        // Native text cannot shrink itself, so shrink it here: measure the widest text this pattern can show.
        val p = Paint().apply { typeface = Assets.typeface(ctx, c.font) }
        val avail = CanvasRenderer.availableWidth(c.x, c.align, 1000) * bw / 1000f
        val textDp = CanvasRenderer.fitSize(p, widest(c.format, p), c.size * bh, avail)
        val slotH = textDp * 1.35f
        rv.setViewVisibility(id, View.VISIBLE)
        rv.setCharSequence(id, "setFormat12Hour", c.format)
        rv.setCharSequence(id, "setFormat24Hour", c.format24)
        rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, textDp)
        rv.setTextColor(id, withAlpha(t.color(c.color), c.alpha))
        rv.setViewLayoutHeight(id, slotH, dp)
        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, oy + c.y * bh - slotH / 2, dp)
        val x = ox + c.x * bw
        when (c.align) {
            Align.CENTER -> {
                // A full-width slot centered on x: pad the side that x leans away from.
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, max(0f, 2 * x - size.width), dp)
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_END, max(0f, size.width - 2 * x), dp)
                rv.setInt(id, "setGravity", Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL)
            }
            Align.LEFT -> {
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, x, dp)
                rv.setInt(id, "setGravity", Gravity.START or Gravity.CENTER_VERTICAL)
            }
            Align.RIGHT -> {
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_END, size.width - x, dp)
                rv.setInt(id, "setGravity", Gravity.END or Gravity.CENTER_VERTICAL)
            }
        }
    }

    private fun withAlpha(color: Int, a: Float) = (color and 0x00FFFFFF) or (((color ushr 24) * a).toInt() shl 24)

    /** The widest text [format] can produce over a year of days and a day of hours, measured in [p]'s font. */
    fun widest(format: String, p: Paint): String {
        val f = runCatching { SimpleDateFormat(format, Locale.getDefault()) }.getOrNull() ?: return format
        val cal = Calendar.getInstance()
        p.textSize = 100f
        var best = ""; var bestW = -1f
        for (i in 0 until 60) {
            cal.set(2026, (i % 12), 1 + (i * 7) % 28, (i * 5) % 24, (i * 11) % 60)
            val s = f.format(cal.time)
            val w = p.measureText(s)
            if (w > bestW) { best = s; bestW = w }
        }
        return best
    }
}
