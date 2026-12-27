package app.plait.forge.engine.kwgt

import app.plait.forge.engine.spec.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Reads a KWGT preset (`.kwgt`, a zip with `preset.json`, `fonts/`, `bitmaps/`) and turns what it can into a [Template].
 *
 * It converts the static look: text, date and time, battery, shapes, rings, pictures and fonts that ship in the file,
 * stacks and overlaps. It does not run Kustom's formula language, so anything that depends on a formula (weather,
 * music, conditions, toggles) is dropped or frozen, and every such decision is reported in [Result.notes].
 */
object KwgtImport {
    enum class Level { OK, APPROXIMATED, SKIPPED }
    class Note(val level: Level, val text: String, val count: Int = 1)
    class Result(val template: Template, val files: Map<String, ByteArray>, val notes: List<Note>)
    class Failure(message: String) : Exception(message)

    /** Pixels per Kustom unit at 100% scale. */
    const val UNIT = 2.225f

    const val MAX_ENTRIES = 600
    const val MAX_TOTAL_BYTES = 48L * 1024 * 1024

    /** Files we keep from the zip: fonts and bitmaps, by path under the design folder. */
    fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        var total = 0L; var n = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                if (++n > MAX_ENTRIES) throw Failure("This file has too many parts to be a widget.")
                val name = e.name
                // keep only what a design needs, and never a path that climbs out of the folder
                val keep = name == "preset.json" || ((name.startsWith("fonts/") || name.startsWith("bitmaps/") || name.startsWith("icons/")) && !name.contains(".."))
                val data = z.readBytes()
                total += data.size
                if (total > MAX_TOTAL_BYTES) throw Failure("This file is too big to import.")
                if (keep) out[name] = data
            }
        }
        return out
    }

    fun import(bytes: ByteArray, fallbackName: String = "Imported widget"): Result {
        val files = readZip(bytes)
        val json = files["preset.json"] ?: throw Failure("That doesn't look like a KWGT widget (no preset.json).")
        val root = try { JSONObject(String(json)) } catch (e: Exception) { throw Failure("The widget's preset.json can't be read.") }
        val info = root.optJSONObject("preset_info") ?: JSONObject()
        val rootNode = root.optJSONObject("preset_root") ?: throw Failure("The widget has no content.")
        val w = info.optDouble("width", 1000.0).toFloat().coerceAtLeast(1f)
        val h = info.optDouble("height", 1000.0).toFloat().coerceAtLeast(1f)
        val c = Converter(files, w, h)
        // Kustom's units are not pixels: one unit is UNIT px at scale 1 (measured on two presets against their own thumbnails, within 0.2%)
        val rootScale = rootNode.optDouble("config_scale_value", 100.0).toFloat() / 100f * UNIT
        val item = c.process(rootNode, rootScale, root = true)
        val aspect = w / h
        val size = when { aspect > 1.7f -> WidgetSize.MEDIUM; w >= 700f && aspect < 1.5f -> WidgetSize.LARGE; else -> WidgetSize.SMALL }
        val layers = item.parts.map { c.toLayer(it, 0f, 0f) }.also { if (it.isEmpty()) throw Failure("Nothing in this widget could be converted.") }
        val used = files.filterKeys { k -> layers.any { l -> (l is Layer.Image && l.src == k) || (l is Layer.Text && l.font == "file:$k") || (l is Layer.Clock && l.font == "file:$k") } }
        val t = Template(
            "imp", info.optString("title").ifBlank { fallbackName }, "Mine", size, Fill.Solid("#00000000"), 0f, layers,
            palette = c.palette(), designAspect = aspect, recolor = "auto",
        )
        return Result(t, used, c.notes())
    }

    // ---- conversion ----

    private sealed interface Part { val dx: Float; val dy: Float; val bw: Float; val bh: Float; fun at(dx: Float, dy: Float): Part }
    private data class PText(val text: String, val clock: String?, val size: Float, val color: String, val font: String, val align: Align,
        val caps: Boolean, val spacing: Float, val shadow: Float, override val bw: Float, override val bh: Float, override val dx: Float = 0f, override val dy: Float = 0f) : Part { override fun at(dx: Float, dy: Float) = copy(dx = dx, dy = dy) }
    private data class PShape(val ellipse: Boolean, val radius: Float, val fill: String?, val stroke: String?, val strokeW: Float, val shadow: Float,
        override val bw: Float, override val bh: Float, override val dx: Float = 0f, override val dy: Float = 0f) : Part { override fun at(dx: Float, dy: Float) = copy(dx = dx, dy = dy) }
    private data class PRing(val stroke: Float, val color: String, val value: String, override val bw: Float, override val bh: Float, override val dx: Float = 0f, override val dy: Float = 0f) : Part { override fun at(dx: Float, dy: Float) = copy(dx = dx, dy = dy) }
    private data class PImage(val src: String, val alpha: Float, override val bw: Float, override val bh: Float, override val dx: Float = 0f, override val dy: Float = 0f) : Part { override fun at(dx: Float, dy: Float) = copy(dx = dx, dy = dy) }

    /** A group's drawn parts, positioned relative to the group's centre, and its size. */
    private class Item(val parts: List<Part>, val w: Float, val h: Float)

    private class Converter(val files: Map<String, ByteArray>, val W: Float, val H: Float) {
        private val log = LinkedHashMap<Pair<Level, String>, Int>()
        private fun note(l: Level, text: String) { log.merge(l to text, 1, Int::plus) }
        fun notes(): List<Note> = log.map { (k, n) -> Note(k.first, k.second, n) }.sortedBy { it.level.ordinal }

        fun process(n: JSONObject, eff: Float, root: Boolean = false): Item = when (val type = n.optString("internal_type")) {
            "RootLayerModule", "OverlapLayerModule", "KomponentModule", "StackLayerModule" -> group(n, eff, type == "StackLayerModule", root)
            "TextModule", "CurvedTextModule" -> text(n, eff, type == "CurvedTextModule")
            "ShapeModule" -> shape(n, eff)
            "ProgressModule" -> progress(n, eff)
            "BitmapModule" -> bitmap(n, eff)
            "FontIconModule" -> icon(n, eff)
            else -> { note(Level.SKIPPED, "$type is not supported yet"); Item(emptyList(), 0f, 0f) }
        }

        private fun pad(k: JSONObject, side: String, eff: Float) = k.optDouble("position_padding_$side", 0.0).toFloat() * eff

        private fun group(n: JSONObject, eff: Float, stack: Boolean, root: Boolean): Item {
            val kids = n.optJSONArray("viewgroup_items") ?: JSONArray()
            val items = mutableListOf<Pair<Item, JSONObject>>()
            for (i in 0 until kids.length()) {
                val k = kids.getJSONObject(i)
                // a child's size and offsets are in this group's units; its own scale applies to what is inside it
                val ke = eff * (k.optDouble("config_scale_value", 100.0).toFloat() / 100f)
                val it = process(k, ke)
                if (it.parts.isNotEmpty()) items += it to k
            }
            if (items.isEmpty()) return Item(emptyList(), 0f, 0f)
            val parts = mutableListOf<Part>()
            if (stack) {
                val horizontal = n.optString("config_stacking").contains("HORIZONTAL")
                val margin = n.optDouble("config_margin", 0.0).toFloat() * eff
                fun span(it: Item, k: JSONObject) = if (horizontal) it.w + pad(k, "left", eff) + pad(k, "right", eff) else it.h + pad(k, "top", eff) + pad(k, "bottom", eff)
                val total = items.sumOf { span(it.first, it.second).toDouble() }.toFloat() + margin * (items.size - 1)
                var cursor = -total / 2
                for ((it, k) in items) {
                    val sp = span(it, k)
                    val c = cursor + sp / 2 + (if (horizontal) (pad(k, "left", eff) - pad(k, "right", eff)) / 2 else (pad(k, "top", eff) - pad(k, "bottom", eff)) / 2)
                    val ox = off(k, "position_offset_x", eff); val oy = off(k, "position_offset_y", eff)
                    it.parts.forEach { p -> parts += p.at(p.dx + (if (horizontal) c else 0f) + ox, p.dy + (if (horizontal) 0f else c) + oy) }
                    cursor += sp + margin
                }
                val w = if (horizontal) total else items.maxOf { it.first.w + pad(it.second, "left", eff) + pad(it.second, "right", eff) }
                val h = if (horizontal) items.maxOf { it.first.h + pad(it.second, "top", eff) + pad(it.second, "bottom", eff) } else total
                return anchored(n, Item(parts, w, h), root)
            }
            for ((it, k) in items) {
                val ox = off(k, "position_offset_x", eff); val oy = off(k, "position_offset_y", eff)
                it.parts.forEach { p -> parts += p.at(p.dx + ox, p.dy + oy) }
            }
            if (root) return Item(parts, W, H) // the canvas is the root: positions stay relative to its centre
            return anchored(n, centred(parts), root)
        }

        /** A group is as big as its contents and is placed by its middle: the offsets inside only matter relative to each other. */
        private fun centred(parts: List<Part>): Item {
            val l = parts.minOf { it.dx - it.bw / 2 }; val r = parts.maxOf { it.dx + it.bw / 2 }
            val t = parts.minOf { it.dy - it.bh / 2 }; val b = parts.maxOf { it.dy + it.bh / 2 }
            val cx = (l + r) / 2; val cy = (t + b) / 2
            return Item(parts.map { it.at(it.dx - cx, it.dy - cy) }, r - l, b - t)
        }

        private fun anchored(n: JSONObject, it: Item, root: Boolean): Item = it

        private fun off(k: JSONObject, key: String, eff: Float) = k.optDouble(key, 0.0).toFloat() * eff

        private fun dynamic(n: JSONObject, what: String) {
            val f = n.optJSONObject("internal_formulas")
            if (f != null && f.length() > 0) note(Level.APPROXIMATED, "$what had formulas (colours, sizes, conditions); their current values are not followed")
        }

        /** Kustom's outer shadow as the one soft shadow we have: its blur, in fractions of the canvas height. */
        private fun shadow(n: JSONObject, eff: Float): Float {
            if (n.optString("fx_shadow", "NONE") != "OUTER") return 0f
            note(Level.APPROXIMATED, "Shadows are drawn as one soft shadow (colour and direction are not kept)")
            return (n.optDouble("fx_shadow_blur", 10.0).toFloat() * eff / H * 0.5f).coerceIn(0f, 0.05f)
        }

        private fun text(n: JSONObject, eff: Float, curved: Boolean): Item {
            dynamic(n, "Text")
            if (curved) note(Level.APPROXIMATED, "Curved text is drawn straight")
            val expr = n.optString("text_expression", "")
            val conv = convertExpr(expr)
            if (conv == null) { note(Level.SKIPPED, "Text driven only by a formula ($expr) was left out"); return Item(emptyList(), 0f, 0f) }
            val size = n.optDouble("text_size", 20.0).toFloat() * eff
            val lines = n.optDouble("text_lines", 1.0).toInt().coerceAtLeast(1)
            val fixedW = if (n.optString("text_size_type") == "FIXED_WIDTH") n.optDouble("text_width", 0.0).toFloat() * eff else 0f
            val textLen = (conv.second ?: conv.first).split("\n").maxOf { it.length }
            val estW = if (fixedW > 0f) fixedW else textLen * size * 0.55f
            val estH = size * 1.25f * maxOf(lines, conv.first.count { it == '\n' } + 1)
            val align = when (n.optString("text_align")) { "LEFT" -> Align.LEFT; "RIGHT" -> Align.RIGHT; else -> Align.CENTER }
            val caps = n.optJSONArray("text_filter")?.let { a -> (0 until a.length()).any { a.getString(it) == "UP" } } ?: false
            val shift = when (align) { Align.LEFT -> -estW / 2; Align.RIGHT -> estW / 2; else -> 0f }
            val p = PText(conv.first, conv.second, size, color(n.optString("paint_color", "#FFFFFFFF")), font(n.optString("text_family")), align, caps,
                (n.optDouble("text_spacing", 0.0).toFloat() / 100f).coerceIn(-0.2f, 1f), shadow(n, eff), estW, estH, shift, 0f)
            return Item(listOf(p), estW, estH)
        }

        /** An icon from an icon font that came in the file (a .ttf in `icons/` with an IcoMoon .json of names). */
        private fun icon(n: JSONObject, eff: Float): Item {
            val f = n.optJSONObject("internal_formulas")
            if (f != null && f.has("icon_icon")) { note(Level.SKIPPED, "Icons chosen by a formula (the weather icon and the like) were left out"); return Item(emptyList(), 0f, 0f) }
            val setFile = n.optString("icon_set").substringAfter("/icons/", "")
            val ttf = "icons/$setFile"
            val map = files["icons/" + setFile.substringBeforeLast('.') + ".json"] ?: files["icons/" + setFile.substringBeforeLast('.').lowercase() + ".json"]
            if (setFile.isEmpty() || !files.containsKey(ttf) || map == null) { note(Level.SKIPPED, "An icon from a font that is not inside the file was left out"); return Item(emptyList(), 0f, 0f) }
            val name = n.optString("icon_icon")
            val code = runCatching {
                val icons = JSONObject(String(map)).getJSONArray("icons")
                (0 until icons.length()).map { icons.getJSONObject(it).optJSONObject("properties") }.firstOrNull { it?.optString("name") == name }?.getInt("code")
            }.getOrNull()
            if (code == null) { note(Level.SKIPPED, "Icon \"$name\" was not found in its font"); return Item(emptyList(), 0f, 0f) }
            val size = n.optDouble("icon_size", 50.0).toFloat() * eff
            val p = PText(String(Character.toChars(code)), null, size, color(n.optString("paint_color", "#FFFFFFFF")), "file:$ttf", Align.CENTER, false, 0f, shadow(n, eff), size, size,
                pad(n, "left", eff) / 2 - pad(n, "right", eff) / 2, pad(n, "top", eff) / 2 - pad(n, "bottom", eff) / 2)
            return Item(listOf(p), size, size)
        }

        /** (text with {vars}, clock pattern if the whole text is one date or time), or null when nothing usable is left. */
        fun convertExpr(expr: String): Pair<String, String?>? {
            val tokens = Regex("\\$([^$]*)\\$")
            val single = tokens.matchEntire(expr.trim())
            single?.let { m -> Regex("^df\\((.*)\\)$").matchEntire(m.groupValues[1].trim())?.let { d -> return "" to d.groupValues[1].trim().trim('"') } }
            var usable = false; var frozen = false
            val unknown = mutableListOf<String>()
            val out = tokens.replace(expr) { m ->
                val f = m.groupValues[1].trim()
                val df = Regex("^df\\((.*)\\)$").matchEntire(f)
                when {
                    df != null -> { frozen = true; usable = true; runCatching { SimpleDateFormat(df.groupValues[1].trim('"'), Locale.getDefault()).format(Date()) }.getOrDefault("") }
                    f == "bi(level)" -> { usable = true; "{battery}" }
                    else -> { unknown += f; "" }
                }
            }.replace("\\n", "\n")
            if (frozen) note(Level.APPROXIMATED, "A date or time mixed with other text is frozen at import (make it its own text to keep it live)")
            if (out.isBlank()) return null // the caller reports a text that is all formula
            unknown.forEach { note(Level.SKIPPED, "Formula \$$it\$ has no equivalent; left out of the text") }
            return out to null
        }

        private fun shape(n: JSONObject, eff: Float): Item {
            dynamic(n, "Shape")
            val type = n.optString("shape_type", "RECT")
            if (type !in setOf("RECT", "CIRCLE", "OVAL", "SQUARE")) { note(Level.SKIPPED, "Shape type $type is not supported yet"); return Item(emptyList(), 0f, 0f) }
            val w = n.optDouble("shape_width", 100.0).toFloat() * eff
            val h = if (type == "CIRCLE" || type == "SQUARE") w else n.optDouble("shape_height", 100.0).toFloat() * eff
            val col = color(n.optString("paint_color", "#FFFFFFFF"))
            val stroke = n.optString("paint_style") == "STROKE"
            val sw = n.optDouble("paint_stroke", 2.0).toFloat() * eff
            val corners = n.optDouble("shape_corners", 0.0).toFloat() * eff
            val p = PShape(type == "CIRCLE" || type == "OVAL", corners, if (stroke) null else col, if (stroke) col else null, sw, shadow(n, eff), w, h)
            return Item(listOf(p), w, h)
        }

        private fun progress(n: JSONObject, eff: Float): Item {
            val style = n.optString("style_style"); val what = n.optString("progress_progress")
            val battery = what == "BATTERY"
            if (style != "CIRCLE" || (!battery && what != "CUSTOM")) { note(Level.SKIPPED, "Progress ($style of $what) is not supported yet; only rings"); return Item(emptyList(), 0f, 0f) }
            if (!battery) note(Level.APPROXIMATED, "A ring driven by a formula (memory, steps...) shows the battery instead")
            val d = n.optDouble("style_size", 100.0).toFloat() * eff
            val sw = n.optDouble("style_height", 10.0).toFloat() * eff
            return Item(listOf(PRing(sw, color(n.optString("color_fgcolor", n.optString("paint_color", "#FFFFFFFF"))), "battery", d, d)), d, d)
        }

        private fun bitmap(n: JSONObject, eff: Float): Item {
            val f = n.optJSONObject("internal_formulas")
            if (f != null && (f.has("bitmap_alpha") || f.has("bitmap_bitmap"))) { note(Level.SKIPPED, "Pictures chosen by a formula (weather icons and the like) were left out"); return Item(emptyList(), 0f, 0f) }
            val path = n.optString("bitmap_bitmap").substringAfter("/bitmaps/", "")
            val key = "bitmaps/$path"
            val data = files[key]
            if (path.isEmpty() || data == null) { note(Level.SKIPPED, "A picture that is not inside the file was left out"); return Item(emptyList(), 0f, 0f) }
            val dim = pngSize(data)
            val scale = (n.optDouble("bitmap_size", 100.0).toFloat() / 100f) * eff
            val w = (n.optDouble("bitmap_width", (dim?.first ?: 100).toDouble()).toFloat()) * (if (n.has("bitmap_width")) eff else scale)
            val h = (n.optDouble("bitmap_height", (dim?.second ?: 100).toDouble()).toFloat()) * (if (n.has("bitmap_height")) eff else scale)
            return Item(listOf(PImage(key, (n.optDouble("bitmap_alpha", 100.0).toFloat() / 100f).coerceIn(0f, 1f), w, h)), w, h)
        }

        private fun pngSize(b: ByteArray): Pair<Int, Int>? {
            if (b.size < 24 || b[1].toInt() != 'P'.code) return null
            fun i(o: Int) = ((b[o].toInt() and 255) shl 24) or ((b[o + 1].toInt() and 255) shl 16) or ((b[o + 2].toInt() and 255) shl 8) or (b[o + 3].toInt() and 255)
            return i(16) to i(20)
        }

        /** Every colour of the widget, kept as a role (`c1`, `c2` ...) so the whole design can be recoloured at once. */
        private val roles = LinkedHashMap<Int, String>()

        private fun color(s: String): String {
            val argb = TemplateJson.parseColor(s) ?: 0xFFFFFFFF.toInt()
            if (argb ushr 24 == 0) return "#00000000" // nothing to recolour
            return "@" + roles.getOrPut(argb) { "c${roles.size + 1}" }
        }

        fun palette(): Map<String, Int> = roles.entries.associate { (argb, role) -> role to argb }

        private fun font(family: String): String {
            if (family.isBlank()) return "sys_sans"
            val file = family.substringAfter("/fonts/", "")
            if (file.isNotEmpty() && files.containsKey("fonts/$file")) return "file:fonts/$file"
            val n = family.lowercase()
            val pick = when {
                listOf("script", "hand", "brush", "pacifico", "vibes", "sacramento", "lobster").any { it in n } -> "pacifico"
                listOf("serif", "times", "garamond", "playfair", "georgia", "didot", "bodoni").any { it in n } && "sans" !in n -> "playfair"
                listOf("bold", "black", "heavy", "extrabold").any { it in n } -> "quicksand_bold"
                else -> "quicksand"
            }
            note(Level.APPROXIMATED, "Font ${family.substringAfterLast('/')} is not in the file; $pick used instead")
            return pick
        }

        /** Convert a positioned part (px from the canvas centre) to a layer in canvas fractions. */
        fun toLayer(p: Part, ox: Float, oy: Float): Layer {
            val x = 0.5f + (p.dx + ox) / W; val y = 0.5f + (p.dy + oy) / H
            return when (p) {
                is PText -> if (p.clock != null) Layer.Clock(p.clock, TemplateJson.derive24(p.clock), x, y, p.size / H, p.color, p.font, p.align, 1f, p.caps, p.spacing)
                    else Layer.Text(p.text, x, y, p.size / H, p.color, p.font, p.align, p.shadow, 0f, 1f, p.caps, p.spacing)
                is PShape -> Layer.Shape(if (p.ellipse) ShapeKind.ELLIPSE else ShapeKind.RECT, x, y, p.bw / W, p.bh / H,
                    if (p.ellipse) 0f else (p.radius / minOf(p.bw, p.bh)).coerceIn(0f, 0.5f), Fill.Solid(p.fill ?: "#00000000"), p.stroke, p.strokeW / minOf(W, H), p.shadow)
                is PRing -> Layer.Ring(x, y, p.bw / W, p.bh / H, (p.stroke / p.bw).coerceIn(0.02f, 0.4f), p.color, p.value)
                is PImage -> Layer.Image("", x, y, p.bw / W, p.bh / H, alpha = p.alpha, src = p.src)
            }
        }
    }
}
