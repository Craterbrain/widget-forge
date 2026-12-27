package app.plait.forge

import android.content.Context
import org.json.JSONObject

/** What one placed widget shows: a template, a colourway, and what the person filled in (names, dates, photo paths). */
data class Instance(val template: String, val colorway: String?, val values: Map<String, String>) {
    fun toJson(): String = JSONObject().put("t", template).put("c", colorway).put("v", JSONObject(values)).toString()

    companion object {
        fun parse(s: String?): Instance? = runCatching {
            val o = JSONObject(s ?: return null)
            val v = o.optJSONObject("v")
            Instance(o.getString("t"), o.optString("c").ifBlank { null }, buildMap { v?.keys()?.forEach { put(it, v.getString(it)) } })
        }.getOrNull()
    }
}

class WidgetStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("forge", 0)

    fun get(widgetId: Int): Instance? = Instance.parse(p.getString("w$widgetId", null))
    fun put(widgetId: Int, i: Instance) = p.edit().putString("w$widgetId", i.toJson()).apply()
    fun forget(ids: IntArray) = p.edit().apply { ids.forEach { remove("w$it") } }.apply()

    /** The choice made in the app for the widget about to be pinned; the new widget claims it. */
    fun setPending(i: Instance) = p.edit().putString("pending", i.toJson()).apply()
    fun takePending(): Instance? = Instance.parse(p.getString("pending", null))?.also { p.edit().remove("pending").apply() }
}
