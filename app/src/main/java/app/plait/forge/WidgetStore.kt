package app.plait.forge

import android.content.Context

/** Which template each placed widget shows, and the one the user just chose in the app for the next pin. */
class WidgetStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("forge", 0)

    fun templateOf(widgetId: Int): String? = p.getString("w$widgetId", null)
    fun assign(widgetId: Int, templateId: String) = p.edit().putString("w$widgetId", templateId).apply()
    fun forget(ids: IntArray) = p.edit().apply { ids.forEach { remove("w$it") } }.apply()

    /** A pinned widget does not always reach its config screen; it claims this instead. */
    fun setPending(templateId: String) = p.edit().putString("pending", templateId).apply()
    fun takePending(): String? = p.getString("pending", null)?.also { p.edit().remove("pending").apply() }
}
