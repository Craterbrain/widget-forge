package app.plait.forge.engine.render

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.util.Log
import android.util.SizeF
import app.plait.forge.engine.icons.TapRegistry
import app.plait.forge.engine.spec.Template
import java.util.concurrent.ConcurrentHashMap

/**
 * Sends a widget to the launcher, and as little of it as will do. A still widget is cheap to send. An animated one carries all its frames (about 10 MB), so when
 * nothing that shows has changed since the last time, sending it again is a waste, and when only the clock over the frames has moved on, the clock goes alone.
 *
 * An updater remembers what it sent per widget, so a host keeps one (a [app.plait.forge.engine.Forge] owns one). Hosts call [push] for every update and need to know nothing more: it decides ([decide]), sends ([AppWidgetManager.updateAppWidget] or `partiallyUpdateAppWidget`) and says what it did.
 * What was last sent is kept in memory per widget, so a restarted process sends everything once; an hour-old copy is sent again anyway, in case the launcher lost it.
 */
class WidgetUpdater {
    private val last = ConcurrentHashMap<Int, Last>()

    fun push(ctx: android.content.Context, mgr: AppWidgetManager, id: Int, t: Template, input: RenderInput, sizes: List<SizeF>, onTap: PendingIntent? = null, taps: TapRegistry = TapRegistry.default): Sent {
        val how = WidgetViews.play(ctx, t, input)
        // a still design is always sent whole (and any memory of it dropped)
        if (how == WidgetViews.Play.STILL || !t.animated) {
            last.remove(id)
            mgr.updateAppWidget(id, WidgetViews.build(ctx, t, input, sizes, onTap, taps))
            return Sent.FULL
        }
        // frames carry a clock drawn over them as a picture of its own; a document draws everything itself, so its fingerprint is the whole design (a clock's minute included)
        val frames = how == WidgetViews.Play.FRAMES
        val frameSig = FrameCache.signature(if (frames) t.withoutOverlay() else t, input, sizes)
        val overlaySig = if (frames && t.animOverlay.isNotEmpty()) FrameCache.signature(t.overlayOnly(), input, sizes) else ""
        val now = System.currentTimeMillis()
        val canSendClock = frames && t.animOverlay.isNotEmpty()
        val sent = decide(last[id], frameSig, overlaySig, now, canSendClock)
        when (sent) {
            Sent.SKIPPED -> {}
            Sent.CLOCK_ONLY -> {
                val views = WidgetViews.overlayUpdate(ctx, t, input, sizes)
                if (views != null) { mgr.partiallyUpdateAppWidget(id, views); last[id] = Last(frameSig, overlaySig, last[id]!!.at) }
                else { mgr.updateAppWidget(id, WidgetViews.build(ctx, t, input, sizes, onTap, taps)); last[id] = Last(frameSig, overlaySig, now) }
            }
            Sent.FULL -> { mgr.updateAppWidget(id, WidgetViews.build(ctx, t, input, sizes, onTap, taps)); last[id] = Last(frameSig, overlaySig, now) }
        }
        Log.d("ForgePush", "$id: $sent (${how.name.lowercase()})")
        return sent
    }

    /** Forget what was sent for a widget (it was removed). */
    fun forget(id: Int) { last.remove(id) }


    enum class Sent {
        /** The whole widget. */
        FULL,
        /** Only the picture over the animation (a clock). */
        CLOCK_ONLY,
        /** Nothing: what the launcher shows is already right. */
        SKIPPED,
    }

    /** What was last sent for a widget: the fingerprints of its frames and of the picture over them, and when. */
    internal class Last(val frames: String, val overlay: String, val at: Long)

    companion object {


        internal const val MAX_AGE_MS = 60 * 60_000L

        /** The decision, apart from the sending: what to do given what was last sent and what is to be shown now. [canSendClockOnly] is false when there is no picture over the frames to send alone. */
        internal fun decide(last: Last?, frames: String, overlay: String, now: Long, canSendClockOnly: Boolean): Sent = when {
            last == null || last.frames != frames || now - last.at >= MAX_AGE_MS -> Sent.FULL
            last.overlay == overlay -> Sent.SKIPPED
            canSendClockOnly -> Sent.CLOCK_ONLY
            else -> Sent.FULL // something over the frames changed and cannot be sent alone: send everything rather than leave it stale
        }

    }
}
