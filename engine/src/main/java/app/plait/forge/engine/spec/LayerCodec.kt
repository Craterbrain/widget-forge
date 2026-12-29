package app.plait.forge.engine.spec

import org.json.JSONObject
import app.plait.forge.engine.spec.TemplateJson.align
import app.plait.forge.engine.spec.TemplateJson.animOf
import app.plait.forge.engine.spec.TemplateJson.derive24
import app.plait.forge.engine.spec.TemplateJson.f
import app.plait.forge.engine.spec.TemplateJson.fill
import app.plait.forge.engine.spec.TemplateJson.fillJson
import app.plait.forge.engine.spec.TemplateJson.motionOf
import app.plait.forge.engine.spec.TemplateJson.shapeKind

/**
 * How each kind of layer is read from and written to a design's JSON. The reading and the writing of a kind sit side by side here, and `LayerCodecTest` fails if a field of any kind
 * is not saved, so a new field cannot be added to one and forgotten in the other.
 */
internal object LayerCodec {
    /** One layer from its JSON; [font] is the design's own face. Null, with a problem, for a type that is not known. */
    fun read(i: Int, l: JSONObject, font: String, problems: MutableList<String>): Layer? {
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


    /** One layer as JSON, leaving out what is at its default. */
    fun write(l: Layer): JSONObject = write0(l).also { o -> l.anim?.let { o.put("anim", Anim.toJson(it)) } }

    private fun write0(l: Layer): JSONObject = JSONObject().apply {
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
