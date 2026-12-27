package app.plait.forge

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** What one placed icon widget shows and opens (kept in the app only). */
class IconWidgetData(val pkg: String, val label: String, val showLabel: Boolean, val picture: String) {
    fun toJson(): String = JSONObject().put("pkg", pkg).put("label", label).put("show", showLabel).put("pic", picture).toString()
    companion object {
        fun parse(s: String?): IconWidgetData? = runCatching { JSONObject(s ?: return null).let { IconWidgetData(it.getString("pkg"), it.optString("label"), it.optBoolean("show", true), it.getString("pic")) } }.getOrNull()
    }
}

object IconWidgets {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("iconwidgets", Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.filesDir, "iconwidgets").apply { mkdirs() }

    /** Saves the picture and queues [pkg] to be claimed by the widget the launcher is about to create. */
    fun setPending(ctx: Context, pkg: String, label: String, showLabel: Boolean, bmp: Bitmap) {
        val f = File(dir(ctx), UUID.randomUUID().toString().take(10) + ".png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        prefs(ctx).edit().putString("pending", IconWidgetData(pkg, label, showLabel, f.path).toJson()).apply()
    }
    fun takePending(ctx: Context): IconWidgetData? = IconWidgetData.parse(prefs(ctx).getString("pending", null))?.also { prefs(ctx).edit().remove("pending").apply() }
    fun get(ctx: Context, id: Int) = IconWidgetData.parse(prefs(ctx).getString("w$id", null))
    fun put(ctx: Context, id: Int, d: IconWidgetData) = prefs(ctx).edit().putString("w$id", d.toJson()).apply()
    fun forget(ctx: Context, ids: IntArray) {
        ids.forEach { get(ctx, it)?.let { d -> File(d.picture).delete() } }
        prefs(ctx).edit().apply { ids.forEach { remove("w$it") } }.apply()
    }

    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val d = get(ctx, id) ?: takePending(ctx)?.also { put(ctx, id, it) } ?: return
        val rv = RemoteViews(ctx.packageName, R.layout.icon_widget)
        val bmp = BitmapFactory.decodeFile(d.picture)
        if (bmp != null) rv.setImageViewBitmap(R.id.iw_icon, bmp)
        rv.setTextViewText(R.id.iw_label, d.label)
        rv.setViewVisibility(R.id.iw_label, if (d.showLabel && d.label.isNotBlank()) View.VISIBLE else View.GONE)
        ctx.packageManager.getLaunchIntentForPackage(d.pkg)?.let { launch ->
            rv.setOnClickPendingIntent(R.id.iw_root, PendingIntent.getActivity(ctx, id, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        mgr.updateAppWidget(id, rv)
    }

    /** Asks the launcher to add one icon widget showing [bmp] that opens [pkg]. False if the launcher cannot. */
    fun requestPin(ctx: Context, pkg: String, label: String, showLabel: Boolean, bmp: Bitmap): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        setPending(ctx, pkg, label, showLabel, bmp)
        return mgr.requestPinAppWidget(ComponentName(ctx, IconWidget::class.java), null, null)
    }
}

/** A 1 x 1 widget that is one replacement icon: no badge on it, unlike a shortcut. */
class IconWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = ids.forEach { IconWidgets.update(ctx, mgr, it) }
    override fun onDeleted(ctx: Context, ids: IntArray) = IconWidgets.forget(ctx, ids)
}
