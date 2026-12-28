package app.plait.forge.engine.spec

import org.json.JSONArray
import org.json.JSONObject

/** A template read from JSON plus everything that was wrong with it. A template with problems still loads when it can. */
class Parsed(val template: Template?, val problems: List<String>)

object TemplateJson {
    const val MAX_CLOCKS_PER_FONT = 3

    fun parse(id: String, json: String): Parsed {
        val problems = mutableListOf<String>()
        val o = try { JSONObject(json) } catch (e: Exception) { return Parsed(null, listOf("not JSON: ${e.message}")) }
        val schema = o.optInt("schema", 1)
        if (schema > SCHEMA_VERSION) return Parsed(null, listOf("needs a newer app (schema $schema)"))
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
            layer(i, l, font, problems)?.let { layers += it }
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

    private fun motionOf(l: JSONObject): String = l.optString("motion")
    private fun animOf(l: JSONObject): AnimSpec? = l.optJSONObject("anim")?.let { Anim.parse(it) }?.takeIf { it.tracks.isNotEmpty() }

    private fun layer(i: Int, l: JSONObject, font: String, problems: MutableList<String>): Layer? {
        val face = l.optString("font", font).also { if (!Fonts.isKnown(it)) problems += "layer $i: unknown font '$it'" }
            .let { if (Fonts.isKnown(it)) it else DEFAULT_FONT }
        return when (val type = l.optString("type")) {
            "text" -> Layer.Text(l.optString("text"), f(l, "x"), f(l, "y"), f(l, "size", 0.1f), l.optString("color", "#ffffff"),
                face, align(l), f(l, "shadow"), f(l, "rotate"), f(l, "alpha", 1f), l.optBoolean("caps"), f(l, "spacing"), l.optString("color2").ifBlank { null }, l.optString("tap"), motionOf(l), anim = animOf(l))
            "clock" -> {
                val fmt = l.optString("format")
                if (fmt.isBlank()) problems += "layer $i: clock without format"
                Layer.Clock(fmt, l.optString("format24").ifBlank { derive24(fmt) }, f(l, "x"), f(l, "y"), f(l, "size", 0.1f),
                    l.optString("color", "#ffffff"), face, align(l), f(l, "alpha", 1f), l.optBoolean("caps"), f(l, "spacing"), l.optInt("shiftMin"), l.optString("color2").ifBlank { null }, l.optString("tap"))
            }
            "icon" -> Layer.Icon(l.optString("icon"), f(l, "x"), f(l, "y"), f(l, "size", 0.2f), l.optString("color", "#ffffff"), f(l, "weight", 1f),
                f(l, "rotate"), f(l, "alpha", 1f), l.optString("tap"), l.optString("style"), motionOf(l), anim = animOf(l))
            "calendar" -> Layer.Calendar(f(l, "x"), f(l, "y"), f(l, "w", 0.8f), f(l, "h", 0.6f), face, l.optString("color", "#000000"),
                l.optString("accent", "#ff4f86"), l.optString("onAccent", "#ffffff"), l.optBoolean("weekdays", true), f(l, "alpha", 1f), l.optString("tap"))
            "ticks" -> Layer.Ticks(f(l, "x"), f(l, "y"), f(l, "size", 0.8f), l.optInt("count", 12), f(l, "w", 0.01f), f(l, "h", 0.04f), l.optString("color", "#ffffff"),
                l.optBoolean("round"), l.optString("value"), f(l, "alpha", 1f), l.optString("tap"))
            "rect", "ellipse", "heart", "arch", "scallop", "triangle", "rtriangle", "hexagon", "arc", "slice" -> Layer.Shape(
                shapeKind(type), f(l, "x"), f(l, "y"), f(l, "w"), f(l, "h"), f(l, "radius"),
                fill(l.opt("fill") ?: l.opt("color"), "#ffffff"), l.optString("stroke").ifBlank { null }, f(l, "strokeWidth"),
                f(l, "shadow"), f(l, "rotate"), f(l, "alpha", 1f), f(l, "sweep", 360f), l.optString("spin"), f(l, "pivotX", -1f), f(l, "pivotY", -1f), l.optString("tap"), motionOf(l), anim = animOf(l),
            )
            "ring" -> Layer.Ring(f(l, "x"), f(l, "y"), f(l, "w"), f(l, "h"), f(l, "stroke", 0.08f), l.optString("color", "#ffffff"),
                l.optString("value"), f(l, "alpha", 1f), l.optString("tap"))
            "image" -> Layer.Image(l.optString("param"), f(l, "x"), f(l, "y"), f(l, "w"), f(l, "h"),
                shapeKind(l.optString("shape", "rect")), f(l, "radius"),
                l.optString("border").ifBlank { null }, f(l, "borderWidth"), f(l, "shadow"), f(l, "rotate"), f(l, "alpha", 1f), l.optString("src"), l.optString("tap"), l.optString("tint").ifBlank { null }, l.optInt("cycleMin"), motionOf(l), l.optString("fit"), anim = animOf(l))
            else -> { problems += "layer $i: unknown type '$type'"; null }
        }
    }

    private fun shapeKind(s: String) = when (s) { "ellipse" -> ShapeKind.ELLIPSE; "heart" -> ShapeKind.HEART; "arch" -> ShapeKind.ARCH; "scallop" -> ShapeKind.SCALLOP; "triangle" -> ShapeKind.TRIANGLE; "rtriangle" -> ShapeKind.RTRIANGLE
        "hexagon" -> ShapeKind.HEXAGON; "arc" -> ShapeKind.ARC; "slice" -> ShapeKind.SLICE; else -> ShapeKind.RECT }

    private fun fill(v: Any?, d: String): Fill = when (v) {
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

    private fun f(o: JSONObject, k: String, d: Float = 0f) = o.optDouble(k, d.toDouble()).toFloat()
    private fun align(o: JSONObject) = when (o.optString("align")) { "left" -> Align.LEFT; "right" -> Align.RIGHT; else -> Align.CENTER }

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
        if (t.animFrames > 1) o.put("frames", t.animFrames)
        if (t.animateWhen.isNotEmpty()) o.put("animateWhen", t.animateWhen)
        if (t.palette.isNotEmpty()) o.put("palette", JSONObject().also { p -> t.palette.forEach { (k, v) -> p.put(k, hex(v)) } })
        if (t.colorways.isNotEmpty()) o.put("colorways", JSONObject().also { cw ->
            t.colorways.forEach { (n, m) -> cw.put(n, JSONObject().also { p -> m.forEach { (k, v) -> p.put(k, hex(v)) } }) }
        })
        if (t.params.isNotEmpty()) o.put("params", JSONArray().also { a ->
            t.params.forEach { a.put(JSONObject().put("id", it.id).put("type", it.type.name.lowercase()).put("label", it.label).put("default", it.default)) }
        })
        o.put("layers", JSONArray().also { a -> t.layers.forEach { a.put(layerJson(it)) } })
        return o.toString(1)
    }

    private fun fillJson(f: Fill): Any = when (f) {
        is Fill.Solid -> f.color
        is Fill.Linear -> JSONObject().put("colors", JSONArray(f.colors)).put("angle", f.angle)
    }

    private fun layerJson(l: Layer): JSONObject = layerJson0(l).also { o -> l.anim?.let { o.put("anim", Anim.toJson(it)) } }

    private fun layerJson0(l: Layer): JSONObject = JSONObject().apply {
        fun common() { if (l.rotate != 0f) put("rotate", l.rotate); if (l.alpha != 1f) put("alpha", l.alpha) }
        put("x", l.x).put("y", l.y)
        when (l) {
            is Layer.Text -> { put("type", "text").put("text", l.text).put("size", l.size).put("color", l.color).put("font", l.font).put("align", l.align.name.lowercase()); if (l.shadow != 0f) put("shadow", l.shadow); if (l.caps) put("caps", true); if (l.spacing != 0f) put("spacing", l.spacing); l.color2?.let { put("color2", it) }; if (l.tap.isNotEmpty()) put("tap", l.tap); if (l.motion.isNotEmpty()) put("motion", l.motion); common() }
            is Layer.Clock -> { put("type", "clock").put("format", l.format).put("format24", l.format24).put("size", l.size).put("color", l.color).put("font", l.font).put("align", l.align.name.lowercase()); if (l.caps) put("caps", true); if (l.spacing != 0f) put("spacing", l.spacing); if (l.shiftMin != 0) put("shiftMin", l.shiftMin); l.color2?.let { put("color2", it) }; if (l.tap.isNotEmpty()) put("tap", l.tap); common() }
            is Layer.Shape -> { put("type", l.kind.name.lowercase()).put("w", l.w).put("h", l.h).put("radius", l.radius).put("fill", fillJson(l.fill)); l.stroke?.let { put("stroke", it).put("strokeWidth", l.strokeWidth) }; if (l.shadow != 0f) put("shadow", l.shadow)
                if (l.sweep != 360f) put("sweep", l.sweep); if (l.spin.isNotEmpty()) put("spin", l.spin); if (l.pivotX >= 0f) put("pivotX", l.pivotX).put("pivotY", l.pivotY); if (l.tap.isNotEmpty()) put("tap", l.tap); if (l.motion.isNotEmpty()) put("motion", l.motion); common() }
            is Layer.Ticks -> { put("type", "ticks").put("size", l.size).put("count", l.count).put("w", l.w).put("h", l.h).put("color", l.color); if (l.round) put("round", true); if (l.value.isNotEmpty()) put("value", l.value); if (l.tap.isNotEmpty()) put("tap", l.tap); common() }
            is Layer.Icon -> { put("type", "icon").put("icon", l.icon).put("size", l.size).put("color", l.color); if (l.weight != 1f) put("weight", l.weight); if (l.style.isNotEmpty()) put("style", l.style); if (l.tap.isNotEmpty()) put("tap", l.tap); if (l.motion.isNotEmpty()) put("motion", l.motion); common() }
            is Layer.Calendar -> { put("type", "calendar").put("w", l.w).put("h", l.h).put("font", l.font).put("color", l.color).put("accent", l.accent).put("onAccent", l.onAccent).put("weekdays", l.weekdays); if (l.tap.isNotEmpty()) put("tap", l.tap); common() }
            is Layer.Ring -> { put("type", "ring").put("w", l.w).put("h", l.h).put("stroke", l.stroke).put("color", l.color).put("value", l.value); if (l.tap.isNotEmpty()) put("tap", l.tap); common() }
            is Layer.Image -> { put("type", "image").put("param", l.param).put("w", l.w).put("h", l.h).put("shape", l.kind.name.lowercase()).put("radius", l.radius); if (l.src.isNotEmpty()) put("src", l.src); l.tint?.let { put("tint", it) }; if (l.cycleMin != 0) put("cycleMin", l.cycleMin); if (l.fit.isNotEmpty()) put("fit", l.fit); if (l.tap.isNotEmpty()) put("tap", l.tap); l.border?.let { put("border", it).put("borderWidth", l.borderWidth) }; if (l.shadow != 0f) put("shadow", l.shadow); if (l.motion.isNotEmpty()) put("motion", l.motion); common() }
        }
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
