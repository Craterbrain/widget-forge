package app.plait.forge.engine.spec

import app.plait.forge.engine.data.Vars
import org.json.JSONObject

/** The paste format is deliberately smaller than a pack. No file references, actions or formulas. */
object WidgetReply {
    private val shapes = setOf("rect", "ellipse", "triangle", "rtriangle", "heart", "scallop", "arch", "hexagon")
    private val roles = setOf("bg1", "bg2", "ink", "accent", "card", "oncard")
    private val variables = setOf("battery_pct", "year", "day_of_year", "year_pct", "days_left_in_year")
    private val fields = setOf("type", "x", "y", "alpha")

    private fun JSONObject.only(allowed: Set<String>) {
        keys().forEach { require(it in allowed) { "Unsupported field '$it'. Ask the AI to remove it." } }
    }

    private fun JSONObject.range(key: String, min: Double, max: Double) {
        require(optDouble(key, Double.NaN) in min..max) { "$key must be between $min and $max." }
    }

    private fun JSONObject.font() {
        if (has("font")) require(Fonts.faces.any { it.id == optString("font") }) { "Use a bundled font like quicksand." }
    }

    fun parse(reply: String): Template {
        require(reply.length <= 32000) { "Ask for a shorter design with at most 40 layers." }
        val text = reply.trim().let { if (it.startsWith("```") && it.endsWith("```")) it.substringAfter('\n').dropLast(3).trim() else it }
        require(text.startsWith('{') && text.endsWith('}')) { "Copy just the JSON object from the reply, including both braces." }
        val root = try { JSONObject(text) } catch (_: org.json.JSONException) {
            throw IllegalArgumentException("Incomplete or invalid JSON. Ask the AI to resend one complete object.")
        }
        root.only(setOf("schema", "name", "size", "font", "radius", "bg", "palette", "layers"))
        require(root.optInt("schema") == 1) { "Use schema 1." }
        require(root.optString("name").trim().length in 1..80) { "Give the widget a short name." }
        require(root.optString("size") in setOf("small", "medium", "large")) { "Size must be small, medium or large." }
        root.font()
        if (root.has("radius")) root.range("radius", 0.0, .5)
        val palette = requireNotNull(root.optJSONObject("palette")) { "Include a palette." }
        require(palette.keys().asSequence().toSet() == roles) { "Use all six palette roles: ${roles.joinToString()}." }
        require(root.opt("bg") is String || (root.optJSONObject("bg")?.optJSONArray("colors")?.length() ?: 0) in 2..8) {
            "Use a background colour or a gradient with 2–8 colours."
        }
        root.optJSONObject("bg")?.let { gradient ->
            gradient.only(setOf("angle", "colors"))
            if (gradient.has("angle")) gradient.range("angle", -360.0, 360.0)
        }
        val layers = requireNotNull(root.optJSONArray("layers")) { "Include a layers array." }
        require(layers.length() in 1..40) { "Use 1–40 layers." }
        for (i in 0 until layers.length()) {
            val l = requireNotNull(layers.optJSONObject(i)) { "Layer ${i+1} must be an object." }
            l.range("x", 0.0, 1.0)
            l.range("y", 0.0, 1.0)
            if (l.has("alpha")) l.range("alpha", 0.0, 1.0)
            when (val type = l.optString("type")) {
                "clock", "text" -> {
                    l.only(fields + setOf("font", "size", "color", "align", if (type == "clock") "format" else "text"))
                    l.range("size", .01, 1.0)
                    l.font()
                    require(l.optString("align", "center") in setOf("center", "left", "right")) { "Invalid alignment." }
                    require(l.opt("color") is String) { "Specify a text or clock colour." }
                    if (type == "clock") {
                        val fmt = l.optString("format")
                        require(fmt.length <= 40 && Vars.validFormat(fmt) && Vars.validFormat(TemplateJson.derive24(fmt))) {
                            "Invalid clock format. Try h:mm or EEE, MMM d."
                        }
                    } else {
                        val label = l.optString("text")
                        require(label.length in 1..160) { "Use 1–160 characters per text layer." }
                        Regex("\\{([^}]*)\\}").findAll(label).forEach {
                            require(it.groupValues[1] in variables) { "Unsupported variable ${it.value}." }
                        }
                    }
                }
                in shapes, "ring" -> {
                    l.range("w", .001, 2.0)
                    l.range("h", .001, 2.0)
                    if (type == "ring") {
                        l.only(fields + setOf("w", "h", "value", "stroke", "color"))
                        l.range("stroke", .02, .3)
                        require(l.optString("value") in setOf("battery", "year_pct")) { "Use battery or year_pct for a ring." }
                    } else {
                        l.only(fields + setOf("w", "h", "radius", "rotate", "fill"))
                        if (l.has("radius")) l.range("radius", 0.0, .5)
                        if (l.has("rotate")) l.range("rotate", -360.0, 360.0)
                        require(l.opt("fill") is String) { "Use a single colour for each shape." }
                    }
                }
                else -> throw IllegalArgumentException("Unsupported layer '$type'. Use the types in the prompt.")
            }
        }
        val result = TemplateJson.parse("new", root.toString())
        require(result.problems.isEmpty()) { result.problems.first() }
        val t = requireNotNull(result.template)
        require(t.layers.count { it is Layer.Clock } <= 3) { "Use at most three clocks." }
        return t.copy(designAspect = t.size.defaultWidthDp.toFloat() / t.size.defaultHeightDp)
    }
}
