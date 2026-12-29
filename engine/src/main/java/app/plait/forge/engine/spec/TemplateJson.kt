package app.plait.forge.engine.spec

import org.json.JSONArray
import org.json.JSONObject

/** A template read from JSON plus everything that was wrong with it. A template with problems still loads when it can. */
class Parsed(val template: Template?, val problems: List<String>)

object TemplateJson {
    const val MAX_CLOCKS_PER_FONT = 3

    fun parse(id: String, json: String, known: Set<String> = DesignFeatures.KNOWN): Parsed {
        val problems = mutableListOf<String>()
        val raw = try { JSONObject(json) } catch (e: Exception) { return Parsed(null, listOf("not JSON: ${e.message}")) }
        val schema = raw.optInt("schema", 1)
        if (schema > SCHEMA_VERSION) return Parsed(null, listOf("needs a newer app (schema $schema)"))
        // a design that uses something this build does not know would show as a different widget; refuse it and say what it needs
        val unknown = DesignFeatures.listed(raw).filter { it !in known }
        if (unknown.isNotEmpty()) return Parsed(null, listOf("needs a newer app (it uses ${unknown.joinToString()})"))
        val o = DesignMigrations.migrate(raw, schema)
        val name = o.optString("name").ifBlank { problems += "no name"; id }
        val size = runCatching { WidgetSize.valueOf(o.optString("size", "small").uppercase()) }
            .getOrElse { problems += "unknown size '${o.optString("size")}'"; WidgetSize.SMALL }
        val palette = colors(o.optJSONObject("palette"), problems)
        val colorways = buildMap {
            o.optJSONObject("colorways")?.let { cw -> cw.keys().forEach { k -> put(k, colors(cw.optJSONObject(k), problems)) } }
        }
        val params = buildList {
            val pa = o.optJSONArray("params")
            for (i in 0 until (pa?.length() ?: 0)) {
                val p = pa!!.optJSONObject(i) ?: continue
                val type = runCatching { ParamType.valueOf(p.optString("type").uppercase()) }.getOrNull()
                if (type == null || p.optString("id").isBlank()) { problems += "param $i: needs id and type text|date|image|gallery|audio"; continue }
                add(Param(p.getString("id"), type, p.optString("label", p.getString("id")), p.optString("default")))
            }
        }
        val font = o.optString("font", DEFAULT_FONT)
        val layers = mutableListOf<Layer>()
        val arr = o.optJSONArray("layers")
        if (arr == null) problems += "no layers"
        for (i in 0 until (arr?.length() ?: 0)) {
            val l = arr!!.optJSONObject(i) ?: run { problems += "layer $i is not an object"; null } ?: continue
            LayerCodec.read(i, l, font, problems)?.let { layers += it }
        }
        val perFont = layers.filterIsInstance<Layer.Clock>().filter { Fonts.isSystem(it.font) }.groupBy { it.font }
        layers.forEachIndexed { n, l -> Anim.problem(l)?.let { problems += "layer $n: $it" }; if (l.motion.isNotEmpty() && l.anim == null) Anim.checkNamedMotion(l.motion)?.let { problems += "layer $n: $it" } }
        perFont.forEach { (f, l) -> if (l.size > MAX_CLOCKS_PER_FONT) problems += "${l.size} clock layers in font '$f'; only the first $MAX_CLOCKS_PER_FONT show" }
        val imageParams = params.filter { it.type == ParamType.IMAGE || it.type == ParamType.GALLERY }.map { it.id }.toSet()
        layers.filterIsInstance<Layer.Image>().filter { it.src.isEmpty() && it.param !in imageParams && !it.param.startsWith("sys_") }.forEach { problems += "image layer uses unknown param '${it.param}'" }
        val t = Template(
            id, name, o.optString("category", "Mine"), size, fill(o.opt("bg"), "#202020"), f(o, "radius", 0.16f),
            layers, palette, colorways, params, font, if (o.has("designAspect")) f(o, "designAspect").takeIf { it > 0f } else null,
            recolor = o.optString("recolor").ifBlank { null }, animFrames = o.optInt("frames"), animateWhen = o.optString("animateWhen"),
        )
        (listOf(t.bg.inks()) + layers.map { it.inks() }).flatten().filter { !it.startsWith("@") && parseColor(it) == null }
            .distinct().forEach { problems += "bad color '$it'" }
        (listOf(t.bg.inks()) + layers.map { it.inks() }).flatten().filter { it.startsWith("@") && it.drop(1) !in palette }
            .distinct().forEach { problems += "color role '$it' is not in the palette" }
        return Parsed(t, problems)
    }

    internal fun motionOf(l: JSONObject): String = l.optString("motion")
    internal fun animOf(l: JSONObject): AnimSpec? = l.optJSONObject("anim")?.let { Anim.parse(it) }?.takeIf { it.tracks.isNotEmpty() }

    internal fun shapeKind(s: String) = when (s) { "ellipse" -> ShapeKind.ELLIPSE; "heart" -> ShapeKind.HEART; "arch" -> ShapeKind.ARCH; "scallop" -> ShapeKind.SCALLOP; "triangle" -> ShapeKind.TRIANGLE; "rtriangle" -> ShapeKind.RTRIANGLE
        "hexagon" -> ShapeKind.HEXAGON; "arc" -> ShapeKind.ARC; "slice" -> ShapeKind.SLICE; else -> ShapeKind.RECT }

    internal fun fill(v: Any?, d: String): Fill = when (v) {
        is JSONObject -> {
            val cs = v.optJSONArray("colors") ?: v.optJSONArray("gradient")
            val list = (0 until (cs?.length() ?: 0)).map { cs!!.getString(it) }
            if (list.size >= 2) Fill.Linear(list, v.optDouble("angle", 90.0).toFloat()) else Fill.Solid(list.firstOrNull() ?: d)
        }
        is String -> Fill.Solid(v)
        else -> Fill.Solid(d)
    }

    private fun colors(o: JSONObject?, problems: MutableList<String>): Map<String, Int> = buildMap {
        o?.keys()?.forEach { k ->
            val c = parseColor(o.optString(k))
            if (c != null) put(k, c) else problems += "palette '$k': bad color"
        }
    }

    /** `h:mm a` on a 12-hour clock becomes `HH:mm` on a 24-hour one. */
    fun derive24(format12: String): String = format12.replace("h", "HH").replace("a", "").trim()

    internal fun f(o: JSONObject, k: String, d: Float = 0f) = o.optDouble(k, d.toDouble()).toFloat()
    internal fun align(o: JSONObject) = when (o.optString("align")) { "left" -> Align.LEFT; "right" -> Align.RIGHT; else -> Align.CENTER }

    /** `#rgb`, `#rrggbb` or `#aarrggbb`; null when it is none of those. */
    fun parseColor(s: String): Int? {
        if (!s.startsWith("#")) return null
        val h = s.drop(1)
        val full = when (h.length) { 3 -> h.map { "$it$it" }.joinToString("").let { "FF$it" }; 6 -> "FF$h"; 8 -> h; else -> return null }
        return full.toLongOrNull(16)?.toInt()
    }

    fun hex(c: Int): String = "#%08x".format(c).let { if (it.startsWith("#ff")) "#" + it.drop(3) else it }

    // ---- writing ----

    fun toJson(t: Template): String {
        val o = JSONObject()
        o.put("schema", SCHEMA_VERSION).put("name", t.name).put("category", t.category).put("size", t.size.name.lowercase())
        o.put("radius", t.radius).put("bg", fillJson(t.bg)).put("font", t.font)
        t.designAspect?.let { o.put("designAspect", it) }
        t.recolor?.let { o.put("recolor", it) }
        DesignFeatures.required(t).takeIf { it.isNotEmpty() }?.let { o.put("requires", org.json.JSONArray(it.sorted())) }
        if (t.animFrames > 1) o.put("frames", t.animFrames)
        if (t.animateWhen.isNotEmpty()) o.put("animateWhen", t.animateWhen)
        if (t.palette.isNotEmpty()) o.put("palette", JSONObject().also { p -> t.palette.forEach { (k, v) -> p.put(k, hex(v)) } })
        if (t.colorways.isNotEmpty()) o.put("colorways", JSONObject().also { cw ->
            t.colorways.forEach { (n, m) -> cw.put(n, JSONObject().also { p -> m.forEach { (k, v) -> p.put(k, hex(v)) } }) }
        })
        if (t.params.isNotEmpty()) o.put("params", JSONArray().also { a ->
            t.params.forEach { a.put(JSONObject().put("id", it.id).put("type", it.type.name.lowercase()).put("label", it.label).put("default", it.default)) }
        })
        o.put("layers", JSONArray().also { a -> t.layers.forEach { a.put(LayerCodec.write(it)) } })
        return o.toString(1)
    }

    internal fun fillJson(f: Fill): Any = when (f) {
        is Fill.Solid -> f.color
        is Fill.Linear -> JSONObject().put("colors", JSONArray(f.colors)).put("angle", f.angle)
    }


}

fun Fill.inks(): List<Ink> = when (this) { is Fill.Solid -> listOf(color); is Fill.Linear -> colors }

fun Layer.inks(): List<Ink> = when (this) {
    is Layer.Text -> listOfNotNull(color, color2)
    is Layer.Clock -> listOfNotNull(color, color2)
    is Layer.Shape -> fill.inks() + listOfNotNull(stroke)
    is Layer.Ring -> listOf(color)
    is Layer.Calendar -> listOf(color, accent, onAccent)
    is Layer.Icon -> listOf(color)
    is Layer.Ticks -> listOf(color)
    is Layer.Image -> listOfNotNull(border, tint)
}
