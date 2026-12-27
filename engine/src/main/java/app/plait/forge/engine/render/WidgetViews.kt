package app.plait.forge.engine.render

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews
import app.plait.forge.engine.R
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*
import kotlin.math.max

/**
 * Builds the RemoteViews for a template. Art (shapes, rings, data text) is one bitmap; clock and date layers are
 * native TextClocks on top, so they keep time without any alarm. One RemoteViews per size the launcher may show,
 * so a resize never stretches a picture.
 */
object WidgetViews {
    private val SLOTS_N = intArrayOf(R.id.clock_n0, R.id.clock_n1, R.id.clock_n2, R.id.clock_n3)
    private val SLOTS_B = intArrayOf(R.id.clock_b0, R.id.clock_b1, R.id.clock_b2, R.id.clock_b3)

    /** The sizes (dp) the launcher is showing this widget at now. Falls back to the minimum size, then to the template's. */
    fun sizesOf(options: Bundle, t: Template): List<SizeF> {
        val list = options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        if (!list.isNullOrEmpty()) return list.distinct().take(MAX_SIZES)
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, t.size.defaultWidthDp)
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, t.size.defaultHeightDp)
        return listOf(SizeF(w.toFloat(), h.toFloat()))
    }

    fun build(ctx: Context, t: Template, sizes: List<SizeF>): RemoteViews {
        val vars = Vars.collect(ctx)
        val views = sizes.associateWith { one(ctx, t, vars, it) }
        return if (views.size == 1) views.values.first() else RemoteViews(views)
    }

    private fun one(ctx: Context, t: Template, vars: Map<String, String>, size: SizeF): RemoteViews {
        val dm = ctx.resources.displayMetrics
        // Keep the bitmap well under what a launcher accepts: no more pixels than half the screen.
        val budget = dm.widthPixels.toLong() * dm.heightPixels / 2
        var scale = dm.density
        val area = size.width * scale * size.height * scale
        if (area > budget) scale *= Math.sqrt(budget / area.toDouble()).toFloat()
        val bmp = CanvasRenderer.render(t, vars, (size.width * scale).toInt(), (size.height * scale).toInt(), nativeClocks = true)
        val rv = RemoteViews(ctx.packageName, R.layout.forge_widget)
        rv.setImageViewBitmap(R.id.forge_art, bmp)
        var n = 0; var b = 0
        for (c in t.clocks) {
            val id = if (c.bold) SLOTS_B.getOrNull(b++) else SLOTS_N.getOrNull(n++)
            if (id == null) continue // more than the slots there are; the parser reported it
            place(rv, id, c, size)
        }
        return rv
    }

    private fun place(rv: RemoteViews, id: Int, c: Layer.Clock, size: SizeF) {
        val dp = TypedValue.COMPLEX_UNIT_DIP
        val textDp = c.size * size.height
        val slotH = textDp * 1.3f
        rv.setViewVisibility(id, android.view.View.VISIBLE)
        rv.setCharSequence(id, "setFormat12Hour", c.format)
        rv.setCharSequence(id, "setFormat24Hour", c.format24)
        rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, textDp * 0.78f) // font size is smaller than the line box a canvas text size implies
        rv.setTextColor(id, c.color)
        rv.setViewLayoutHeight(id, slotH, dp)
        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, c.y * size.height - slotH / 2, dp)
        val x = c.x * size.width
        when (c.align) {
            Align.CENTER -> {
                // A full-width slot centred on x: pad the side that x leans away from.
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

    const val MAX_SIZES = 4
}
