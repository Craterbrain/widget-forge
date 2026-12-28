package app.plait.forge.engine.spec

import app.plait.forge.engine.data.Vars
import org.json.JSONObject

/** The paste format is deliberately smaller than a pack: no file references, formulas, phone numbers or links. What it may use is defined by [AiFeatures]. */
object WidgetReply {
    private val shapes = setOf("rect", "ellipse", "triangle", "rtriangle", "heart", "scallop", "arch", "hexagon")
    private val roles = setOf("bg1", "bg2", "ink", "accent", "card", "oncard")
    /** Every live value a pasted design may name: what any feature of the AI prompt offers (see [AiFeatures]). Counters make up their own `s_name` values. */
    val variables: Set<String> get() = AiFeatures.variables
    private fun variableOk(name: String) = name in AiFeatures.variables || AiFeatures.counterVariable.matches(name)
    private fun iconVariableOk(name: String) = name in AiFeatures.iconVariables || AiFeatures.counterVariable.matches(name)
    private fun ringOk(v: String) = v in AiFeatures.rings || (v.startsWith("s_") && v.endsWith("_pct") && AiFeatures.counterVariable.matches(v))
    private val iconName = Regex("[a-z0-9-]+:([a-z0-9_-]+|\\{[a-z0-9_]+\\})")
    private val fields = setOf("type", "x", "y", "alpha", "tap", "anim")
    private val animatable = setOf("text", "icon") + shapes
    private val motions = setOf("bob", "sway", "pulse", "twinkle", "rise", "fall", "swim")
    private val textFields = setOf("font", "size", "color", "align", "caps", "spacing", "shadow", "rotate", "color2", "motion")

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
        root.only(setOf("schema", "name", "size", "font", "radius", "bg", "palette", "layers", "goal", "frames"))
        if (root.has("frames")) require(root.optInt("frames", 0) in 2..60) { "frames must be a whole number from 2 to 60." }
        if (root.has("goal")) require(root.optInt("goal", 0) in 1..999) { "goal must be a whole number from 1 to 999." }
        require(root.optInt("schema") == 1) { "Use schema 1." }
        require(root.optString("name").trim().length in 1..80) { "Give the widget a short name." }
        require(root.optString("size") in setOf("small", "medium", "large")) { "Size must be small, medium or large." }
        root.font()
        if (root.has("radius")) root.range("radius", 0.0, .5)
        val palette = requireNotNull(root.optJSONObject("palette")) { "Include a palette." }
        require(palette.keys().asSequence().toSet() == roles) { "Use all six palette roles: ${roles.joinToString()}." }
        require(root.opt("bg") is String || (root.optJSONObject("bg")?.optJSONArray("colors")?.length() ?: 0) in 2..8) {
            "Use a background color or a gradient with 2–8 colors."
        }
        root.optJSONObject("bg")?.let { gradient ->
            gradient.only(setOf("angle", "colors"))
            if (gradient.has("angle")) gradient.range("angle", -360.0, 360.0)
        }
        val layers = requireNotNull(root.optJSONArray("layers")) { "Include a layers array." }
        require(layers.length() in 1..40) { "Use 1–40 layers." }
        var copies = 0
        for (i in 0 until layers.length()) {
            val l = requireNotNull(layers.optJSONObject(i)) { "Layer ${i+1} must be an object." }
            val type0 = l.optString("type")
            l.range("x", 0.0, 1.0)
            l.range("y", 0.0, 1.0)
            if (l.has("alpha")) l.range("alpha", 0.0, 1.0)
            if (l.has("tap")) require(AiFeatures.tapAllowed(l.optString("tap").replace("{_id}", "1"))) { "Unsupported tap '${l.optString("tap")}'. Use the taps in the prompt." }
            if (l.has("anim")) {
                require(type0 in animatable) { "anim works on text, icon and shape layers." }
                require(!l.has("motion")) { "Use anim or motion on a layer, not both." }
                Anim.check(l.optJSONObject("anim") ?: throw IllegalArgumentException("anim must be an object."), type0)?.let { throw IllegalArgumentException(it) }
                copies += l.optJSONObject("anim")!!.optInt("repeat", 1)
                // the loop must close: build the layer as the app will and test the seam
                TemplateJson.parse("check", JSONObject().put("schema", 1).put("name", "x").put("size", "medium").put("palette", palette).put("bg", "@bg1").put("layers", org.json.JSONArray().put(l)).toString())
                    .template?.layers?.firstOrNull()?.let { layer -> Anim.seamless(layer)?.let { throw IllegalArgumentException(it) } }
            }
            if (l.has("motion")) Anim.checkNamedMotion(l.optString("motion"))?.let { throw IllegalArgumentException(it) }
            if (l.has("motion")) require(l.optString("motion").substringBefore(':').substringBefore('@') in motions) { "Unsupported motion '${l.optString("motion")}'." }
            when (val type = l.optString("type")) {
                "clock", "text" -> {
                    l.only(fields + (if (type == "clock") setOf("font", "size", "color", "align", "caps", "spacing", "color2", "shiftMin", "format") else textFields + "text"))
                    if (l.has("rotate")) l.range("rotate", -45.0, 45.0)
                    if (l.has("shadow")) l.range("shadow", 0.0, .05)
                    if (l.has("spacing")) l.range("spacing", -.05, .5)
                    if (l.has("shiftMin")) l.range("shiftMin", -840.0, 840.0)
                    l.range("size", .01, 1.0)
                    l.font()
                    require(l.optString("align", "center") in setOf("center", "left", "right")) { "Invalid alignment." }
                    require(l.opt("color") is String) { "Specify a text or clock color." }
                    if (type == "clock") {
                        val fmt = l.optString("format")
                        require(fmt.length <= 40 && Vars.validFormat(fmt) && Vars.validFormat(TemplateJson.derive24(fmt))) {
                            "Invalid clock format. Try h:mm or EEE, MMM d."
                        }
                    } else {
                        val label = l.optString("text")
                        require(label.length in 1..160) { "Use 1–160 characters per text layer." }
                        Regex("\\{([^}]*)\\}").findAll(label).forEach {
                            require(variableOk(it.groupValues[1])) { "Unsupported variable ${it.value}." }
                        }
                    }
                }
                "icon" -> {
                    l.only(fields + setOf("icon", "size", "color", "rotate", "style", "motion"))
                    if (l.has("rotate")) l.range("rotate", -45.0, 45.0)
                    if (l.has("style")) require(l.optString("style") == "sticker") { "Icon style can only be sticker." }
                    l.range("size", .02, 1.0)
                    require(l.opt("color") is String) { "Specify an icon color." }
                    val icon = l.optString("icon")
                    require(iconName.matches(icon)) { "Write icons like material-fill:favorite, or material-fill:{weather_icon}." }
                    Regex("\\{([^}]*)\\}").findAll(icon).forEach { require(iconVariableOk(it.groupValues[1])) { "Unsupported icon variable ${it.value}." } }
                }
                in shapes, "ring" -> {
                    l.range("w", .001, 2.0)
                    l.range("h", .001, 2.0)
                    if (type == "ring") {
                        l.only(fields + setOf("w", "h", "value", "stroke", "color"))
                        l.range("stroke", .02, .3)
                        require(ringOk(l.optString("value"))) { "That ring value is not supported. Use one from the prompt." }
                    } else {
                        l.only(fields + setOf("w", "h", "radius", "rotate", "fill", "stroke", "strokeWidth", "shadow", "motion"))
                        if (l.has("radius")) l.range("radius", 0.0, .5)
                        if (l.has("rotate")) l.range("rotate", -360.0, 360.0)
                        if (l.has("strokeWidth")) l.range("strokeWidth", 0.0, .05)
                        if (l.has("shadow")) l.range("shadow", 0.0, .05)
                        if (l.has("stroke")) require(l.opt("stroke") is String) { "stroke is one color." }
                        val fill = l.opt("fill")
                        require(fill is String || (fill is JSONObject && (fill.optJSONArray("colors")?.length() ?: 0) in 2..4)) { "Use one color, or a gradient with 2 to 4 colors, for each shape." }
                    }
                }
                else -> throw IllegalArgumentException("Unsupported layer '$type'. Use the types in the prompt.")
            }
        }
        require(copies <= Anim.MAX_COPIES) { "Too many animated copies (${Anim.MAX_COPIES} at most in all)." }
        // an animation needs frames to play: more than 12 plays fast and smooth, up to 12 plays in slow steps
        if (!root.has("frames") && (0 until layers.length()).any { layers.getJSONObject(it).has("anim") }) root.put("frames", 16)
        // a counter's goal and a sound's clip are parameters the person fills in when adding the widget
        val params = org.json.JSONArray()
        if (root.has("goal")) params.put(JSONObject().put("id", "goal").put("type", "text").put("label", "Goal").put("default", root.optInt("goal").toString()))
        if ((0 until layers.length()).any { layers.getJSONObject(it).optString("tap") == AiFeatures.SOUND_TAP })
            params.put(JSONObject().put("id", "clip").put("type", "audio").put("label", "Sound").put("default", ""))
        if (params.length() > 0) root.put("params", params)
        root.remove("goal")
        val result = TemplateJson.parse("new", root.toString())
        require(result.problems.isEmpty()) { result.problems.first() }
        val t = requireNotNull(result.template)
        if (t.animated) {
            // the loop is its frames; frames that look the same (a pause) cost nothing, but there is only room for so many different pictures
            val pictures = app.plait.forge.engine.render.Motion.frameGroups(t.withoutOverlay(), t.animFrames.coerceIn(2, 60)).count
            require(pictures <= 24) { "The animation has $pictures different pictures; 24 at most fit. Use fewer frames, or a pause (it adds frames that do not change)." }
        }
        require(t.layers.count { it is Layer.Clock } <= 3) { "Use at most three clocks." }
        return t.copy(designAspect = t.size.defaultWidthDp.toFloat() / t.size.defaultHeightDp)
    }
}
