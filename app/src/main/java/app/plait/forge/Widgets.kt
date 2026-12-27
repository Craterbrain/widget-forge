package app.plait.forge

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import app.plait.forge.engine.Catalog
import app.plait.forge.engine.render.WidgetViews
import java.util.Calendar

abstract class ForgeProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { Widgets.update(ctx, mgr, it) }
        Redraw.schedule(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) =
        Widgets.update(ctx, mgr, id)

    override fun onDeleted(ctx: Context, ids: IntArray) = WidgetStore(ctx).forget(ids)
}

class SmallWidget : ForgeProvider()
class MediumWidget : ForgeProvider()
class LargeWidget : ForgeProvider()

object Widgets {
    val providers = listOf(SmallWidget::class.java, MediumWidget::class.java, LargeWidget::class.java)

    fun ids(ctx: Context): List<Int> {
        val m = AppWidgetManager.getInstance(ctx)
        return providers.flatMap { m.getAppWidgetIds(ComponentName(ctx, it)).toList() }
    }

    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val store = WidgetStore(ctx)
        // A pinned widget may never see the config screen, so it claims the template chosen in the app.
        val tid = store.templateOf(id) ?: store.takePending()?.also { store.assign(id, it) } ?: return
        val t = Catalog.load(ctx, tid) ?: return
        val sizes = WidgetViews.sizesOf(mgr.getAppWidgetOptions(id), t)
        mgr.updateAppWidget(id, WidgetViews.build(ctx, t, sizes))
    }

    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        ids(ctx).forEach { update(ctx, m, it) }
    }

    /** True when some placed widget has bitmap content that goes stale (a clock-only widget never does). */
    fun anyNeedsRedraw(ctx: Context): Boolean {
        val store = WidgetStore(ctx)
        return ids(ctx).any { id -> store.templateOf(id)?.let { Catalog.load(ctx, it)?.needsRedraw } == true }
    }
}

/**
 * Redraws widgets whose bitmap shows data. Only while such a widget exists, and never more than every 15 minutes
 * (inexact, so the system can batch it), plus once just after midnight for anything built from the date.
 */
class Redraw : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { Widgets.updateAll(ctx); schedule(ctx) }

    companion object {
        fun schedule(ctx: Context) {
            val am = ctx.getSystemService(AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, Redraw::class.java), PendingIntent.FLAG_IMMUTABLE)
            if (!Widgets.anyNeedsRedraw(ctx)) { am.cancel(pi); return }
            val now = System.currentTimeMillis()
            val midnight = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 5); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            am.setWindow(AlarmManager.RTC, minOf(now + 15 * 60_000, midnight), 5 * 60_000, pi)
        }
    }
}
