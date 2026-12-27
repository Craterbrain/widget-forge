package app.plait.forge.engine.spec

import org.json.JSONObject

/** A template read from JSON plus everything that was wrong with it. A template with problems still loads when it can. */
class Parsed(val template: Template?, val problems: List<String>)

object TemplateJson {
    fun parse(id: String, json: String): Parsed {
        val problems = mutableListOf<String>()
        val o = try { JSONObject(json) } catch (e: Exception) { return Parsed(null, listOf("not JSON: ${e.message}")) }
        val schema = o.optInt("schema", 1)
        if (schema > SCHEMA_VERSION) return Parsed(null, listOf("needs a newer app (schema $schema)"))
        val name = o.optString("name").ifBlank { problems += "no name"; id }
        val size = runCatching { WidgetSize.valueOf(o.optString("size", "small").uppercase()) }
            .getOrElse { problems += "unknown size '${o.optString("size")}'"; WidgetSize.SMALL }
        val layers = mutableListOf<Layer>()
        val arr = o.optJSONArray("layers")
        if (arr == null) problems += "no layers"
        for (i in 0 until (arr?.length() ?: 0)) {
            val l = arr!!.optJSONObject(i) ?: run { problems += "layer $i is not an object"; null } ?: continue
            when (val type = l.optString("type")) {
                "text" -> layers += Layer.Text(
                    l.optString("text"), f(l, "x"), f(l, "y"), f(l, "size", 0.1f),
                    color(l, "color", problems), align(l), l.optBoolean("bold"),
                )
                "clock" -> {
                    val fmt = l.optString("format")
                    if (fmt.isBlank()) problems += "layer $i: clock without format"
                    layers += Layer.Clock(
                        fmt, l.optString("format24").ifBlank { derive24(fmt) },
                        f(l, "x"), f(l, "y"), f(l, "size", 0.1f), color(l, "color", problems), align(l), l.optBoolean("bold"),
                    )
                }
                "rect" -> layers += Layer.Rect(f(l, "x"), f(l, "y"), f(l, "w"), f(l, "h"), f(l, "radius"), color(l, "color", problems))
                "ring" -> layers += Layer.Ring(
                    f(l, "x"), f(l, "y"), f(l, "w"), f(l, "h"), f(l, "stroke", 0.08f),
                    color(l, "color", problems), l.optString("value"),
                )
                else -> problems += "layer $i: unknown type '$type'"
            }
        }
        val clocks = layers.count { it is Layer.Clock }
        if (clocks > MAX_CLOCKS) problems += "$clocks clock layers; only the first $MAX_CLOCKS show"
        val t = Template(id, name, size, color(o, "bg", problems, 0xFF202020.toInt()), f(o, "radius", 0.16f), layers)
        return Parsed(t, problems)
    }

    /** `h:mm a` on a 12-hour clock becomes `HH:mm` on a 24-hour one. */
    fun derive24(format12: String): String = format12.replace("h", "HH").replace("a", "").trim()

    const val MAX_CLOCKS = 4

    private fun f(o: JSONObject, k: String, d: Float = 0f) = o.optDouble(k, d.toDouble()).toFloat()
    private fun align(o: JSONObject) = when (o.optString("align")) { "left" -> Align.LEFT; "right" -> Align.RIGHT; else -> Align.CENTER }

    private fun color(o: JSONObject, k: String, problems: MutableList<String>, d: Int = 0xFFFFFFFF.toInt()): Int {
        val s = o.optString(k)
        if (s.isEmpty()) return d
        return parseColor(s) ?: run { problems += "bad color '$s'"; d }
    }

    /** `#rgb`, `#rrggbb` or `#aarrggbb`; null when it is none of those. */
    fun parseColor(s: String): Int? {
        if (!s.startsWith("#")) return null
        val h = s.drop(1)
        val full = when (h.length) { 3 -> h.map { "$it$it" }.joinToString("").let { "FF$it" }; 6 -> "FF$h"; 8 -> h; else -> return null }
        return full.toLongOrNull(16)?.toInt()
    }
}
