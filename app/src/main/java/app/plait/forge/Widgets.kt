package app.plait.forge

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import app.plait.forge.engine.Library
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.data.Need
import app.plait.forge.engine.data.MusicState
import app.plait.forge.engine.data.StepsData
import app.plait.forge.engine.data.WeatherData
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.render.WidgetViews
import app.plait.forge.engine.spec.ParamType
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.Theming
import java.util.Calendar

abstract class ForgeProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { Widgets.update(ctx, mgr, it) }
        Redraw.schedule(ctx)
        DataRefresh.async(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) =
        Widgets.update(ctx, mgr, id)

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val store = WidgetStore(ctx)
        ids.forEach { id -> store.get(id)?.let { Photos.deleteFor(it) } }
        store.forget(ids)
        ids.forEach { app.plait.forge.engine.data.WidgetState.forget(ctx, it) }
    }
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

    /** The template a widget shows, with its colorway applied. */
    fun templateOf(ctx: Context, lib: Library, i: Instance): Template? = lib.get(i.template)?.let { app.plait.forge.engine.spec.BackgroundOverride.apply(Theming.apply(ctx, it, i.colorway), i.values) }

    fun inputFor(ctx: Context, t: Template, i: Instance, widgetId: Int = 0): RenderInput {
        val photos = t.params.filter { it.type == ParamType.IMAGE || it.type == ParamType.GALLERY }.mapNotNull { p -> i.values[p.id]?.let { p.id to it } }.toMap().toMutableMap()
        // the subject cut out of a photo (found when the photo was chosen), for designs that put it in front of their text
        t.params.filter { it.type == ParamType.IMAGE }.forEach { p -> i.values[p.id + "_pop"]?.let { photos["sys_${p.id}_pop"] = it } }
        i.values[app.plait.forge.engine.spec.BackgroundOverride.PHOTO]?.let { photos["sys_bgphoto"] = it }
        // the cover of whatever is playing is not something a person picks: the music listener keeps it as a file
        MusicState.artFile(ctx).takeIf { it.isFile }?.let { photos["sys_music_art"] = it.path }
        i.values["link"]?.let { l -> app.plait.forge.engine.data.YouTubeData.thumb(ctx, l) }?.let { photos["sys_youtube_thumb"] = it }
        var vars = Vars.collect(ctx, t.params, i.values, needs = Need.of(t))
        // a widget that keeps its own numbers (water, a tally) knows which one it is, so its taps reach the right counts
        val used = Need.variablesUsed(t)
        if (widgetId != 0 || used.any { it.startsWith("s_") }) {
            val goal = (i.values["goal"] ?: t.params.firstOrNull { it.id == "goal" }?.default)?.trim()?.toIntOrNull() ?: 10
            vars = vars + mapOf("_id" to "$widgetId") + app.plait.forge.engine.data.WidgetState.vars(ctx, widgetId, used, goal)
        }
        return RenderInput(vars, photos)
    }

    /** Every kind of phone data the placed widgets use. */
    fun needs(ctx: Context): Set<Need> {
        val store = WidgetStore(ctx); val lib = Library(ctx)
        return ids(ctx).mapNotNull { id -> store.get(id)?.let { templateOf(ctx, lib, it) } }.flatMap { Need.of(it) }.toSet()
    }

    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val store = WidgetStore(ctx)
        // A pinned widget may never see the config screen, so it claims the template chosen in the app.
        val inst = store.get(id) ?: store.takePending()?.also { store.put(id, it) } ?: return
        val t = templateOf(ctx, Library(ctx), inst) ?: return
        val sizes = WidgetViews.sizesOf(mgr.getAppWidgetOptions(id), t)
        val tap = PendingIntent.getActivity(
            ctx, id, Intent(ctx, MainActivity::class.java).setData(Uri.parse("forge://widget/$id")).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        mgr.updateAppWidget(id, WidgetViews.build(ctx, t, inputFor(ctx, t, inst, id), sizes, tap))
    }

    /** What the launcher's widget picker shows for each size: one of our own designs, drawn now (Android 15+; older systems show the icon). */
    fun publishPreviews(ctx: Context) {
        if (android.os.Build.VERSION.SDK_INT < 35) return
        val lib = Library(ctx); val mgr = AppWidgetManager.getInstance(ctx)
        val picks = mapOf(SmallWidget::class.java to "b:soft_time", MediumWidget::class.java to "b:glass_clock", LargeWidget::class.java to "b:month_big")
        for ((cls, id) in picks) runCatching {
            val t = Theming.apply(ctx, lib.get(id) ?: return@runCatching, Monet.WALLPAPER)
            val sizes = listOf(android.util.SizeF(t.size.defaultWidthDp.toFloat(), t.size.defaultHeightDp.toFloat()))
            val rv = WidgetViews.build(ctx, t, RenderInput(Vars.collect(ctx, t.params, emptyMap())), sizes)
            mgr.setWidgetPreview(ComponentName(ctx, cls), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, rv)
        }
    }

    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        ids(ctx).forEach { update(ctx, m, it) }
    }

    fun redrawNeed(ctx: Context): Cadence {
        val store = WidgetStore(ctx); val lib = Library(ctx)
        val insts = ids(ctx).mapNotNull { store.get(it) }
        val ts = insts.mapNotNull { templateOf(ctx, lib, it) }
        // a widget in Monet colors must follow the wallpaper and light/dark, so it is redrawn now and then too
        val follows = insts.any { it.colorway == Monet.WALLPAPER || it.colorway?.startsWith(Monet.SEED_PREFIX) == true }
        return when { ts.any { it.ticksEveryMinute } -> Cadence.MINUTE; follows || ts.any { it.needsRedraw } -> Cadence.SLOW; else -> Cadence.NONE }
    }
}

/**
 * Redraws widgets whose picture shows something that changes. Only while such a widget exists:
 * - every minute, on the minute, if a clock in a bundled font is drawn into the picture (exact alarm: a clock that is
 *   late is a broken clock; this is what USE_EXACT_ALARM is for);
 * - otherwise at most every 15 minutes (inexact, so the system can batch it) and once just after midnight.
 */
class Redraw : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val pending = goAsync()
        // fetching the weather or reading the step sensor waits on something, so not on the main thread
        Thread { try { DataRefresh.run(ctx); Widgets.updateAll(ctx); schedule(ctx) } finally { pending.finish() } }.start()
    }

    companion object {
        fun schedule(ctx: Context) {
            val am = ctx.getSystemService(AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, Redraw::class.java), PendingIntent.FLAG_IMMUTABLE)
            val need = Widgets.redrawNeed(ctx)
            if (need == Cadence.NONE) { am.cancel(pi); return }
            val now = System.currentTimeMillis()
            if (need == Cadence.MINUTE) {
                val next = (now / 60_000 + 1) * 60_000 + 200
                // USE_EXACT_ALARM (a clock app's permission) is declared in the manifest and granted at install
                @Suppress("MissingPermission") if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
                else am.setWindow(AlarmManager.RTC_WAKEUP, next, 30_000, pi)
                return
            }
            val midnight = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 5); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            am.setWindow(AlarmManager.RTC, minOf(now + 15 * 60_000, midnight), 5 * 60_000, pi)
        }
    }
}

/** How often the pictures of the placed widgets must be redrawn. */
enum class Cadence { NONE, SLOW, MINUTE }

/** Brings weather and steps up to date, but only when a placed widget uses them. Blocking. */
object DataRefresh {
    fun run(ctx: Context) {
        val needs = Widgets.needs(ctx)
        if (Need.WEATHER in needs && WeatherData.isStale(ctx)) WeatherData.refresh(ctx)
        if (Need.STEPS in needs) StepsData.refresh(ctx)
        if (Need.YOUTUBE in needs) {
            val store = WidgetStore(ctx); val lib = Library(ctx)
            Widgets.ids(ctx).mapNotNull { id -> store.get(id)?.takeIf { i -> Widgets.templateOf(ctx, lib, i)?.let { Need.YOUTUBE in Need.of(it) } == true } }
                .mapNotNull { it.values["link"] }.distinct().filter { app.plait.forge.engine.data.YouTubeData.isStale(ctx, it) }.forEach { app.plait.forge.engine.data.YouTubeData.refresh(ctx, it) }
        }
    }

    /** The same, in the background, then redraw: for the moment a widget is added or a city chosen. */
    fun async(ctx: Context) { val app = ctx.applicationContext; Thread { run(app); Widgets.updateAll(app) }.start() }
}

/** Widgets survive a reboot or an update of the app; the redraw alarm does not, so re-arm it. */
class Rearm : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return; Widgets.updateAll(ctx); Redraw.schedule(ctx); if (LiveMemo.on(ctx)) LiveMemo.show(ctx) }
}

/**
 * A tap on a tools widget: a counter that goes up (`state:`) or a switch that flips (`sys:`). Then the widgets are drawn again, so the number or icon changes at once.
 */
class ToolReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val spec = i.getStringExtra("spec") ?: return
        val pending = goAsync()
        // the flashlight asks the camera service, so not on the main thread
        Thread {
            try {
                if (spec.startsWith("state:")) app.plait.forge.engine.data.WidgetState.tap(ctx, spec)
                else if (spec.startsWith("sys:")) app.plait.forge.engine.icons.SysActions.run(ctx, spec.drop(4))
                Widgets.updateAll(ctx)
            } finally { pending.finish() }
        }.start()
    }
}
