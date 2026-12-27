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

    /** [hasIcon] says whether the icon catalogue has an id (`material-fill:skip_next`); an icon it lacks is left out and reported. */
    fun import(bytes: ByteArray, fallbackName: String = "Imported widget", hasIcon: (String) -> Boolean = { true }): Result {
        val files = readZip(bytes)
        val json = files["preset.json"] ?: throw Failure("That doesn't look like a KWGT widget (no preset.json).")
        val root = try { JSONObject(String(json)) } catch (e: Exception) { throw Failure("The widget's preset.json can't be read.") }
        val info = root.optJSONObject("preset_info") ?: JSONObject()
        val rootNode = root.optJSONObject("preset_root") ?: throw Failure("The widget has no content.")
        val w = info.optDouble("width", 1000.0).toFloat().coerceAtLeast(1f)
        val h = info.optDouble("height", 1000.0).toFloat().coerceAtLeast(1f)
        val c = Converter(files, w, h, hasIcon)
        // Kustom's units are not pixels: one unit is UNIT px at scale 1 (measured on two presets against their own thumbnails, within 0.2%)
        val rootScale = rootNode.optDouble("config_scale_value", 100.0).toFloat() / 100f * UNIT
        val item = c.process(rootNode, rootScale, root = true)
        val aspect = w / h
        val size = when { aspect > 1.7f -> WidgetSize.MEDIUM; w >= 700f && aspect < 1.5f -> WidgetSize.LARGE; else -> WidgetSize.SMALL }
        val layers = item.parts.map { c.toLayer(it) }.also { if (it.isEmpty()) throw Failure("Nothing in this widget could be converted.") }
        val used = files.filterKeys { k -> layers.any { l -> (l is Layer.Image && l.src == k) || (l is Layer.Text && l.font == "file:$k") || (l is Layer.Clock && l.font == "file:$k") } }
        val t = Template(
            "imp", info.optString("title").ifBlank { fallbackName }, "Mine", size, Fill.Solid("#00000000"), 0f, layers,
            palette = c.palette(), designAspect = aspect, recolor = "auto",
        )
        return Result(t, used, c.notes())
    }

    // ---- conversion ----

    /** What a part draws. */
    private sealed interface Kind {
        data class Text(val text: String, val clock: String?, val size: Float, val color: String, val font: String, val align: Align, val caps: Boolean, val spacing: Float, val shadow: Float, val shift: Int = 0) : Kind
        data class Shape(val kind: ShapeKind, val radius: Float, val fill: String?, val stroke: String?, val strokeW: Float, val shadow: Float, val sweep: Float) : Kind
        data class Ring(val stroke: Float, val color: String, val value: String) : Kind
        data class Ticks(val count: Int, val w: Float, val h: Float, val color: String, val round: Boolean, val value: String) : Kind
        data class Image(val src: String, val alpha: Float, val tint: String?) : Kind
        data class Icon(val icon: String, val color: String, val size: Float) : Kind
    }

    /** A drawn thing, [dx] and [dy] px from the middle of whatever contains it. [spin] turns it with the clock about ([pvx], [pvy]), the same frame. */
    private data class Part(val kind: Kind, val dx: Float, val dy: Float, val bw: Float, val bh: Float,
        val spin: String = "", val spinOff: Float = 0f, val pvx: Float? = null, val pvy: Float? = null) {
        fun shift(ox: Float, oy: Float) = copy(dx = dx + ox, dy = dy + oy, pvx = pvx?.plus(ox), pvy = pvy?.plus(oy))
    }

    /** A group's parts, relative to the group's origin, and the size of what they cover. */
    private class Item(val parts: List<Part>, val w: Float, val h: Float)

    private class Converter(val files: Map<String, ByteArray>, val W: Float, val H: Float, val hasIcon: (String) -> Boolean) {
        private val log = LinkedHashMap<Pair<Level, String>, Int>()
        private fun note(l: Level, text: String) { log.merge(l to text, 1, Int::plus) }
        fun notes(): List<Note> = log.map { (k, n) -> Note(k.first, k.second, n) }.sortedBy { it.level.ordinal }
        private val none = Item(emptyList(), 0f, 0f)

        // ---- globals and number formulas ----
        /** Global variables in scope: the root's, then a Komponent's own on top while we are inside it. */
        private val scopes = ArrayDeque<JSONObject>()
        private val formula = Formula({ name -> globalValue(name) }, W / KwgtImport.UNIT.toDouble(), H / KwgtImport.UNIT.toDouble())
        private var resolving = HashSet<String>()

        private fun globalValue(name: String): Any? {
            val g = scopes.lastOrNull { it.has(name) }?.optJSONObject(name) ?: return null
            if (!resolving.add(name)) return null // a global that refers to itself
            try {
                val gf = g.optString("global_formula")
                if (g.optInt("toggles") == 10 && gf.isNotEmpty()) formula.value(gf)?.let { return it }
                return when (g.optString("type")) { "NUMBER", "SWITCH" -> g.optDouble("value", 0.0); else -> g.opt("value") }
            } finally { resolving.remove(name) }
        }

        /** A number property: its global (toggle 100), its formula (toggle 10), or the static value; formulas that cannot be run fall back to the static value. */
        private fun num(n: JSONObject, key: String, default: Double): Double {
            val toggles = n.optJSONObject("internal_toggles")
            when (toggles?.optInt(key, 0)) {
                100 -> n.optJSONObject("internal_globals")?.optString(key)?.takeIf { it.isNotEmpty() }?.let { g -> (globalValue(g) as? Double)?.let { return it } }
                10 -> n.optJSONObject("internal_formulas")?.optString(key)?.takeIf { it.isNotEmpty() }?.let { f -> formula.number(f)?.let { return it } }
            }
            return n.optDouble(key, default)
        }
        private fun numF(n: JSONObject, key: String, default: Double) = num(n, key, default).toFloat()

        /** A colour property: its global (toggle 100), its formula (toggle 10), or the static value. */
        private fun col(n: JSONObject, key: String, default: String): String {
            val toggles = n.optJSONObject("internal_toggles")
            when (toggles?.optInt(key, 0)) {
                100 -> n.optJSONObject("internal_globals")?.optString(key)?.takeIf { it.isNotEmpty() }?.let { g -> (globalValue(g) as? String)?.let { return it } }
                10 -> n.optJSONObject("internal_formulas")?.optString(key)?.takeIf { it.isNotEmpty() }?.let { f -> formula.value(f)?.let { if (it is String) return it } }
            }
            return n.optString(key, default).ifEmpty { default }
        }

        fun process(n: JSONObject, eff: Float, root: Boolean = false): Item {
            val globals = n.optJSONObject("globals_list")
            if (globals != null) scopes.addLast(globals)
            try { return processNode(n, eff, root) } finally { if (globals != null) scopes.removeLast() }
        }

        private fun processNode(n: JSONObject, eff: Float, root: Boolean): Item = when (val type = n.optString("internal_type")) {
            "RootLayerModule", "OverlapLayerModule", "KomponentModule", "StackLayerModule" -> group(n, eff, type == "StackLayerModule", root)
            "TextModule", "CurvedTextModule" -> text(n, eff, type == "CurvedTextModule")
            "ShapeModule" -> shape(n, eff)
            "ProgressModule" -> progress(n, eff)
            "BitmapModule" -> bitmap(n, eff)
            "FontIconModule" -> icon(n, eff)
            else -> { note(Level.SKIPPED, "$type is not supported yet"); none }
        }

        private fun pad(k: JSONObject, side: String, eff: Float) = numF(k, "position_padding_$side", 0.0) * eff
        private fun off(k: JSONObject, key: String, eff: Float) = numF(k, key, 0.0) * eff

        /** "clock hand" turning of a container: the mode and extra degrees, whether set directly or by a formula. */
        private fun rotation(n: JSONObject): Pair<String, Float>? {
            val f = n.optJSONObject("internal_formulas")?.optString("config_rotate_mode").orEmpty()
            val mode = f.ifEmpty { n.optString("config_rotate_mode") }
            val off = n.optDouble("config_rotate_offset", 0.0).toFloat()
            return when {
                mode.startsWith("CLOCK_HOUR") -> "hour" to off
                mode == "CLOCK_MINUTE" || mode == "CLOCK_MINUTE_SMOOTH" -> "minute" to off
                mode.startsWith("CLOCK_SECOND") -> null // handled by the caller: the whole hand is left out
                mode == "MANUAL" && off != 0f -> "" to off
                else -> null
            }
        }

        private fun group(n: JSONObject, eff: Float, stack: Boolean, root: Boolean): Item {
            val kids = n.optJSONArray("viewgroup_items") ?: JSONArray()
            val modeNow = n.optJSONObject("internal_formulas")?.optString("config_rotate_mode").orEmpty().ifEmpty { n.optString("config_rotate_mode") }
            if (!root && modeNow.startsWith("CLOCK_SECOND")) {
                note(Level.SKIPPED, "Second hands need redrawing every second, so they were left out"); return none
            }
            val items = mutableListOf<Pair<Item, JSONObject>>()
            for (i in 0 until kids.length()) {
                val k = kids.getJSONObject(i)
                // a child's size and offsets are in this group's units; its own scale applies to what is inside it
                val ke = eff * (k.optDouble("config_scale_value", 100.0).toFloat() / 100f)
                val it = process(k, ke)
                if (it.parts.isNotEmpty()) items += it to k
            }
            if (items.isEmpty()) return none
            val spinning = if (root) null else rotation(n)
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
                    it.parts.forEach { p -> parts += p.shift((if (horizontal) c else 0f) + ox, (if (horizontal) 0f else c) + oy) }
                    cursor += sp + margin
                }
                val w = if (horizontal) total else items.maxOf { it.first.w + pad(it.second, "left", eff) + pad(it.second, "right", eff) }
                val h = if (horizontal) items.maxOf { it.first.h + pad(it.second, "top", eff) + pad(it.second, "bottom", eff) } else total
                return Item(parts, w, h)
            }
            for ((it, k) in items) {
                var ox = off(k, "position_offset_x", eff); var oy = off(k, "position_offset_y", eff)
                // padding pushes a module in from the edge it is anchored to; on the centre that is half of it the other way
                ox += (pad(k, "left", eff) - pad(k, "right", eff)) / 2; oy += (pad(k, "top", eff) - pad(k, "bottom", eff)) / 2
                val anchor = k.optString("position_anchor")
                if (root && anchor.isNotEmpty() && anchor != "CENTER") {
                    // anchored to the canvas edge: the module's own box touches it (plus padding), then the offset nudges
                    val ax = if (anchor.contains("LEFT")) -W / 2 + it.w / 2 + pad(k, "left", eff) else if (anchor.contains("RIGHT")) W / 2 - it.w / 2 - pad(k, "right", eff) else 0f
                    val ay = if (anchor.startsWith("TOP")) -H / 2 + it.h / 2 + pad(k, "top", eff) else if (anchor.startsWith("BOTTOM")) H / 2 - it.h / 2 - pad(k, "bottom", eff) else 0f
                    ox = ax + off(k, "position_offset_x", eff); oy = ay + off(k, "position_offset_y", eff)
                }
                it.parts.forEach { p -> parts += p.shift(ox, oy) }
            }
            if (root) return Item(parts, W, H) // the canvas is the root: positions stay relative to its centre
            if (spinning != null) {
                // a turning container keeps its own origin as the pivot; nothing is re-centred
                val turned = parts.map { if (it.spin.isEmpty()) it.copy(spin = spinning.first, spinOff = it.spinOff + spinning.second, pvx = 0f, pvy = 0f) else it }
                return Item(turned, boxW(parts), boxH(parts))
            }
            return centred(parts)
        }

        private fun boxW(p: List<Part>) = p.maxOf { it.dx + it.bw / 2 } - p.minOf { it.dx - it.bw / 2 }
        private fun boxH(p: List<Part>) = p.maxOf { it.dy + it.bh / 2 } - p.minOf { it.dy - it.bh / 2 }

        /** A group is as big as its contents and is placed by its middle: the offsets inside only matter relative to each other. */
        private fun centred(parts: List<Part>): Item {
            val l = parts.minOf { it.dx - it.bw / 2 }; val r = parts.maxOf { it.dx + it.bw / 2 }
            val t = parts.minOf { it.dy - it.bh / 2 }; val b = parts.maxOf { it.dy + it.bh / 2 }
            val cx = (l + r) / 2; val cy = (t + b) / 2
            return Item(parts.map { it.shift(-cx, -cy) }, r - l, b - t)
        }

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
            // a text module with no expression shows the time (that is what a new one does)
            val expr = n.optString("text_expression", "").ifEmpty { if (n.has("text_expression")) "" else "\$df(hh:mm)\$" }
            val conv = convertExpr(expr)
            if (conv == null) { note(Level.SKIPPED, "Text driven only by a formula ($expr) was left out"); return none }
            val size = numF(n, "text_size", 20.0) * eff
            val lines = n.optDouble("text_lines", 1.0).toInt().coerceAtLeast(1)
            val fixedW = if (n.optString("text_size_type") == "FIXED_WIDTH") numF(n, "text_width", 0.0) * eff else 0f
            val textLen = (conv.clock ?: conv.text).split("\n").maxOf { it.length }
            val estW = if (fixedW > 0f) fixedW else textLen * size * 0.55f
            val estH = size * 1.25f * maxOf(lines, conv.text.count { it == '\n' } + 1)
            val align = when (n.optString("text_align")) { "LEFT" -> Align.LEFT; "RIGHT" -> Align.RIGHT; else -> Align.CENTER }
            val caps = conv.caps || (n.optJSONArray("text_filter")?.let { a -> (0 until a.length()).any { a.getString(it) == "UP" } } ?: false)
            val shift = when (align) { Align.LEFT -> -estW / 2; Align.RIGHT -> estW / 2; else -> 0f }
            val k = Kind.Text(conv.text, conv.clock, size, color(col(n, "paint_color", "#FFFFFFFF")), font(n.optString("text_family")), align, caps,
                (n.optDouble("text_spacing", 0.0).toFloat() / 100f).coerceIn(-0.2f, 1f), shadow(n, eff), conv.shiftMin)
            return Item(listOf(Part(k, shift, 0f, estW, estH)), estW, estH)
        }

        /** An icon: from an icon font that came in the file, or, with no icon font named, a Material one. */
        private fun icon(n: JSONObject, eff: Float): Item {
            val f = n.optJSONObject("internal_formulas")
            if (f != null && f.has("icon_icon")) { note(Level.SKIPPED, "Icons chosen by a formula (the weather icon and the like) were left out"); return none }
            val name = n.optString("icon_icon")
            val size = numF(n, "icon_size", 50.0) * eff
            val shiftX = pad(n, "left", eff) / 2 - pad(n, "right", eff) / 2; val shiftY = pad(n, "top", eff) / 2 - pad(n, "bottom", eff) / 2
            val setFile = n.optString("icon_set").substringAfter("/icons/", "")
            val col = color(col(n, "paint_color", "#FFFFFFFF"))
            if (setFile.isEmpty()) {
                // Kustom's own Material names; ours are the Material Symbols of the same names
                val id = listOf("material-fill:$name", "material:$name").firstOrNull(hasIcon)
                if (id == null) { note(Level.SKIPPED, "Icon \"$name\" has no match in our icon sets"); return none }
                return Item(listOf(Part(Kind.Icon(id, col, size), shiftX, shiftY, size, size)), size, size)
            }
            val ttf = "icons/$setFile"
            val map = files["icons/" + setFile.substringBeforeLast('.') + ".json"] ?: files["icons/" + setFile.substringBeforeLast('.').lowercase() + ".json"]
            if (!files.containsKey(ttf) || map == null) { note(Level.SKIPPED, "An icon from a font that is not inside the file was left out"); return none }
            val code = runCatching {
                val icons = JSONObject(String(map)).getJSONArray("icons")
                (0 until icons.length()).map { icons.getJSONObject(it).optJSONObject("properties") }.firstOrNull { it?.optString("name") == name }?.getInt("code")
            }.getOrNull()
            if (code == null) { note(Level.SKIPPED, "Icon \"$name\" was not found in its font"); return none }
            val k = Kind.Text(String(Character.toChars(code)), null, size, col, "file:$ttf", Align.CENTER, false, 0f, shadow(n, eff))
            return Item(listOf(Part(k, shiftX, shiftY, size, size)), size, size)
        }

        class Conv(val text: String, val clock: String?, val caps: Boolean, val shiftMin: Int = 0)

        /** What a text expression becomes: a live date pattern when it is only dates and plain words, else text with what we can fill in. Null when nothing usable is left. */
        fun convertExpr(expr0: String): Conv? {
            var expr = expr0.trim(); var caps = false
            Regex("^[$]tc\\((up|low|cap),\\s*(.*)\\)[$]$").matchEntire(expr)?.let { expr = "$" + it.groupValues[2] + "$"; caps = it.groupValues[1] == "up" }
            val tokens = Regex("\\$([^$]*)\\$")
            val df = Regex("^df\\((.*)\\)$")
            val parts = mutableListOf<Pair<Boolean, String>>() // (isToken, text)
            var last = 0
            for (m in tokens.findAll(expr)) { if (m.range.first > last) parts += false to expr.substring(last, m.range.first); parts += true to m.groupValues[1].trim(); last = m.range.last + 1 }
            if (last < expr.length) parts += false to expr.substring(last)
            val tokenParts = parts.filter { it.first }
            if (tokenParts.isNotEmpty() && tokenParts.all { df.matches(it.second) }) {
                // only dates and plain words: one live pattern, with the words quoted. df(pattern, r1m) is the time a minute from now, a1m a minute ago.
                var shift = 0
                val pattern = parts.joinToString("") { (tok, t) ->
                    if (!tok) return@joinToString "'" + t.replace("'", "''").replace("\\n", "\n") + "'"
                    val args = df.matchEntire(t)!!.groupValues[1]
                    val comma = args.lastIndexOf(',')
                    val off = if (comma > 0) Regex("^([ra])(\\d+)([mhd])$").matchEntire(args.substring(comma + 1).trim()) else null
                    if (off != null) {
                        val n = off.groupValues[2].toInt() * when (off.groupValues[3]) { "h" -> 60; "d" -> 1440; else -> 1 }
                        shift = if (off.groupValues[1] == "r") n else -n
                        args.substring(0, comma).trim().trim('"')
                    } else args.trim().trim('"')
                }
                return Conv("", pattern, caps, shift)
            }
            if (tokenParts.isEmpty()) return expr.replace("\\n", "\n").takeIf { it.isNotBlank() }?.let { Conv(it, null, caps) }
            var usable = false; var frozen = false
            val unknown = mutableListOf<String>()
            val out = parts.joinToString("") { (tok, t) ->
                if (!tok) return@joinToString t
                val d = df.matchEntire(t)
                when {
                    d != null -> { frozen = true; usable = true; runCatching { SimpleDateFormat(d.groupValues[1].trim('"'), Locale.getDefault()).format(Date()) }.getOrDefault("") }
                    t == "bi(level)" -> { usable = true; "{battery}" }
                    else -> { unknown += t; "" }
                }
            }.replace("\\n", "\n")
            if (frozen) note(Level.APPROXIMATED, "A date or time mixed with other text is frozen at import (make it its own text to keep it live)")
            if (out.isBlank()) return null // the caller reports a text that is all formula
            unknown.forEach { note(Level.SKIPPED, "Formula \$$it\$ has no equivalent; left out of the text") }
            return Conv(out, null, caps)
        }

        private fun shape(n: JSONObject, eff: Float): Item {
            dynamic(n, "Shape")
            val type = n.optString("shape_type", "RECT")
            val kind = when (type) {
                "RECT", "SQUARE" -> ShapeKind.RECT; "CIRCLE", "OVAL" -> ShapeKind.ELLIPSE; "TRIANGLE" -> ShapeKind.TRIANGLE; "RTRIANGLE" -> ShapeKind.RTRIANGLE
                "EXAGON", "HEXAGON" -> ShapeKind.HEXAGON; "ARC" -> ShapeKind.ARC; "SLICE" -> ShapeKind.SLICE
                else -> { note(Level.SKIPPED, "Shape type $type is not supported yet"); return none }
            }
            val w = numF(n, "shape_width", 100.0) * eff
            val h = if (type == "CIRCLE" || type == "SQUARE") w else numF(n, "shape_height", 100.0) * eff
            val col = color(col(n, "paint_color", "#FFFFFFFF"))
            val stroke = n.optString("paint_style") == "STROKE" || kind == ShapeKind.ARC
            val sw = numF(n, "paint_stroke", 2.0) * eff
            val corners = numF(n, "shape_corners", 0.0) * eff
            val k = Kind.Shape(kind, corners, if (stroke) null else col, if (stroke) col else null, sw, shadow(n, eff), n.optDouble("shape_angle", 360.0).toFloat())
            return Item(listOf(Part(k, 0f, 0f, w, h)), w, h)
        }

        private fun progress(n: JSONObject, eff: Float): Item {
            val style = n.optString("style_style"); val what = n.optString("progress_progress")
            if (style != "CIRCLE") { note(Level.SKIPPED, "Progress bars of style $style are not supported yet; only rings"); return none }
            val d = numF(n, "style_size", 100.0) * eff
            val sw = numF(n, "style_height", 10.0) * eff
            val fg = color(col(n, "color_fgcolor", col(n, "paint_color", "#FFFFFFFF")))
            if (n.optString("progress_mode") == "SHAPES") {
                // a ring of repeated marks: clock ticks, or a segmented meter
                val round = n.optString("style_shape") == "CIRCLE"
                val level = n.optDouble("progress_level", 0.0); val max = n.optDouble("progress_max", 100.0)
                val formula = n.optJSONObject("internal_formulas")?.has("progress_level") == true
                val value = if (what == "BATTERY") "battery" else if (!formula && max > 0 && level >= max) "" else { note(Level.APPROXIMATED, "A segmented meter driven by a formula shows full"); "" }
                val k = Kind.Ticks(n.optInt("progress_count", 12), numF(n, "style_width", 4.0) * eff, numF(n, "style_height", 10.0) * eff, fg, round, value)
                return Item(listOf(Part(k, 0f, 0f, d, d)), d, d)
            }
            val battery = what == "BATTERY"
            if (!battery && what != "CUSTOM") { note(Level.SKIPPED, "Progress of $what is not supported yet; only rings"); return none }
            if (!battery) note(Level.APPROXIMATED, "A ring driven by a formula (memory, steps...) shows the battery instead")
            return Item(listOf(Part(Kind.Ring(sw, fg, "battery"), 0f, 0f, d, d)), d, d)
        }

        private fun bitmap(n: JSONObject, eff: Float): Item {
            val f = n.optJSONObject("internal_formulas")
            if (f != null && (f.has("bitmap_alpha") || f.has("bitmap_bitmap"))) { note(Level.SKIPPED, "Pictures chosen by a formula (weather icons and the like) were left out"); return none }
            val path = n.optString("bitmap_bitmap").substringAfter("/bitmaps/", "")
            val key = "bitmaps/$path"
            val data = files[key]
            if (path.isEmpty() || data == null) { note(Level.SKIPPED, "A picture that is not inside the file was left out"); return none }
            val dim = pngSize(data)
            val scale = (n.optDouble("bitmap_size", 100.0).toFloat() / 100f) * eff
            val w = (n.optDouble("bitmap_width", (dim?.first ?: 100).toDouble()).toFloat()) * (if (n.has("bitmap_width")) eff else scale)
            val h = (n.optDouble("bitmap_height", (dim?.second ?: 100).toDouble()).toFloat()) * (if (n.has("bitmap_height")) eff else scale)
            val tint = if (n.optString("bitmap_filter") == "COLORIZE") color(col(n, "bitmap_filter_color", "#FFFFFFFF")) else null
            return Item(listOf(Part(Kind.Image(key, (n.optDouble("bitmap_alpha", 100.0).toFloat() / 100f).coerceIn(0f, 1f), tint), 0f, 0f, w, h)), w, h)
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
        fun toLayer(p: Part): Layer {
            val x = 0.5f + p.dx / W; val y = 0.5f + p.dy / H
            return when (val k = p.kind) {
                is Kind.Text -> if (k.clock != null) Layer.Clock(k.clock, TemplateJson.derive24(k.clock), x, y, k.size / H, k.color, k.font, k.align, 1f, k.caps, k.spacing, k.shift)
                    else Layer.Text(k.text, x, y, k.size / H, k.color, k.font, k.align, k.shadow, 0f, 1f, k.caps, k.spacing)
                is Kind.Shape -> Layer.Shape(k.kind, x, y, p.bw / W, p.bh / H,
                    if (k.kind == ShapeKind.RECT) (k.radius / minOf(p.bw, p.bh)).coerceIn(0f, 0.5f) else 0f, Fill.Solid(k.fill ?: "#00000000"), k.stroke, k.strokeW / minOf(W, H), k.shadow,
                    p.spinOff, 1f, k.sweep, p.spin, p.pvx?.let { 0.5f + it / W } ?: -1f, p.pvy?.let { 0.5f + it / H } ?: -1f)
                is Kind.Ring -> Layer.Ring(x, y, p.bw / W, p.bh / H, (k.stroke / p.bw).coerceIn(0.02f, 0.4f), k.color, k.value)
                is Kind.Ticks -> Layer.Ticks(x, y, p.bw / H, k.count, k.w / H, k.h / H, k.color, k.round, k.value)
                is Kind.Image -> Layer.Image("", x, y, p.bw / W, p.bh / H, alpha = k.alpha, src = k.src, tint = k.tint)
                is Kind.Icon -> Layer.Icon(k.icon, x, y, k.size / H, k.color)
            }
        }
    }
}
