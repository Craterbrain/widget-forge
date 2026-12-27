package app.plait.forge.engine.icons

import android.content.Context
import android.graphics.*
import androidx.core.graphics.PathParser
import org.json.JSONObject

/**
 * The bundled icon catalogue: several open icon sets as path data (`assets/icons/<set>.json`, built by `tools/make_icons.py`).
 * An icon id is `set:name`. Outline sets are drawn as a line, the others as a fill.
 */
object Icons {
    class IconSet(val id: String, val label: String, val stroke: Boolean, val strokeWidth: Float, val vb: FloatArray, val paths: Map<String, String>) {
        val names: List<String> by lazy { paths.keys.sorted() }
    }

    /** Sets in the order the picker shows them. */
    val SET_IDS = listOf("iconoir", "phosphor", "material", "lucide", "tabler", "bootstrap", "heroicons", "fluent",
        "iconoir-solid", "phosphor-fill", "material-fill", "tabler-fill", "bootstrap-fill", "heroicons-solid", "fluent-fill")
    val LABELS = mapOf("iconoir" to "Outline", "phosphor" to "Rounded", "material" to "Material", "lucide" to "Lucide", "tabler" to "Tabler", "bootstrap" to "Bootstrap", "heroicons" to "Hero", "fluent" to "Fluent",
        "iconoir-solid" to "Solid", "phosphor-fill" to "Bubbly", "material-fill" to "Material solid", "tabler-fill" to "Tabler solid", "bootstrap-fill" to "Bootstrap solid", "heroicons-solid" to "Hero solid", "fluent-fill" to "Fluent solid")

    private val sets = HashMap<String, IconSet?>()
    private val parsed = HashMap<String, Path?>()

    @Synchronized fun set(ctx: Context, id: String): IconSet? = sets.getOrPut(id) {
        runCatching {
            val o = JSONObject(ctx.assets.open("icons/$id.json").bufferedReader().use { it.readText() })
            val vb = o.getJSONArray("vb"); val icons = o.getJSONObject("icons")
            val m = HashMap<String, String>(icons.length() * 2)
            icons.keys().forEach { m[it] = icons.getString(it) }
            IconSet(id, LABELS[id] ?: id, o.getString("style") == "stroke", o.optDouble("stroke", 0.0).toFloat(), FloatArray(4) { vb.getDouble(it).toFloat() }, m)
        }.getOrNull()
    }

    fun split(icon: String): Pair<String, String> = icon.substringBefore(':', "") to icon.substringAfter(':', icon)

    /** Preserve a motif when switching libraries, including common naming differences. */
    fun inSet(ctx: Context, glyph: String, setId: String): String? {
        val paths = set(ctx, setId)?.paths ?: return null
        val name = split(glyph).second
        val alias = when (name) {
            "heart" -> "favorite"
            "favorite" -> "heart"
            "home" -> "house"
            "house" -> "home"
            else -> null
        }
        return listOfNotNull(name, alias, name.replace('-', '_'), name.replace('_', '-'), "star")
            .firstOrNull { it in paths }?.let { "$setId:$it" }
    }

    @Synchronized private fun path(ctx: Context, setId: String, name: String): Pair<IconSet, Path>? {
        val s = set(ctx, setId) ?: return null
        val d = s.paths[name] ?: return null
        // data that starts with `e:` was drawn with fill-rule evenodd (holes), the rest with the default winding rule
        val p = parsed.getOrPut("$setId:$name") { runCatching { PathParser.createPathFromPathData(d.removePrefix("e:")).also { if (d.startsWith("e:")) it.fillType = Path.FillType.EVEN_ODD } }.getOrNull() } ?: return null
        return s to p
    }

    fun exists(ctx: Context, icon: String): Boolean = split(icon).let { (s, n) -> set(ctx, s)?.paths?.containsKey(n) == true }

    /** Draws [icon] centred at ([cx], [cy]) in a square of [box] px, in [color]; [weight] scales an outline set's line. Returns false if it is not in the catalogue. */
    fun draw(ctx: Context, c: Canvas, icon: String, cx: Float, cy: Float, box: Float, color: Int, weight: Float = 1f): Boolean {
        val (setId, name) = split(icon)
        val (s, p) = path(ctx, setId, name) ?: return false
        val scale = box / maxOf(s.vb[2], s.vb[3])
        val m = Matrix().apply {
            postTranslate(-(s.vb[0] + s.vb[2] / 2), -(s.vb[1] + s.vb[3] / 2)); postScale(scale, scale); postTranslate(cx, cy)
        }
        val out = Path(p).also { it.transform(m) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        if (s.stroke) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = s.strokeWidth * scale * weight
            paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
        } else paint.style = Paint.Style.FILL
        c.drawPath(out, paint)
        return true
    }

    /** An installed app's own icon, drawn in a rounded square of [box] px. */
    fun drawApp(ctx: Context, c: Canvas, pkg: String, cx: Float, cy: Float, box: Float, alpha: Int = 255): Boolean {
        val d = runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull() ?: return false
        val half = box / 2
        c.save()
        c.clipPath(Path().apply { addRoundRect(cx - half, cy - half, cx + half, cy + half, box * 0.24f, box * 0.24f, Path.Direction.CW) })
        d.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt()); d.alpha = alpha; d.draw(c)
        c.restore()
        return true
    }

    /** Variables an icon name can use: `{battery_icon}` follows the level, `{charge_icon}` also shows charging. */
    fun batteryIcon(level: Int): String = when { level >= 90 -> "battery_full"; level >= 65 -> "battery_5_bar"; level >= 40 -> "battery_3_bar"; level >= 15 -> "battery_1_bar"; else -> "battery_alert" }
}
