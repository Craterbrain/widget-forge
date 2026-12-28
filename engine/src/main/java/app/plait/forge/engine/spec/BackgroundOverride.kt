package app.plait.forge.engine.spec

/**
 * A different background for one placed widget, chosen on the widget's page without opening the editor. It lives in the widget's own values
 * (`_bg`, `_bgphoto`, `_ink`), so the design itself is never touched.
 *
 * `_bg` is `#rrggbb` (one colour), `#rrggbb,#rrggbb@135` (a gradient at that angle) or `photo` (the picture in `_bgphoto`). The things that lie over the whole
 * widget (a full-size card shape) are painted the same, so the change shows; smaller cards stay as they are, with the new background around them.
 * Text colour follows: light on a dark background, dark on a light one, unless `_ink` says `light` or `dark`.
 */
object BackgroundOverride {
    const val KEY = "_bg"; const val INK = "_ink"; const val PHOTO = "_bgphoto"
    private const val LIGHT = 0xFFFFFFFF.toInt(); private const val DARK = 0xFF2A1A24.toInt()

    /** WCAG relative luminance of an ARGB colour, 0 (black) to 1 (white). */
    fun luminance(argb: Int): Double {
        fun ch(v: Int): Double { val c = v / 255.0; return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(argb shr 16 and 0xff) + 0.7152 * ch(argb shr 8 and 0xff) + 0.0722 * ch(argb and 0xff)
    }

    private fun clear(f: Fill) = (f as? Fill.Solid)?.color?.let { it.startsWith("#") && it.length == 9 && it.substring(1, 3) == "00" } == true
    private fun centred(l: Layer.Shape) = Math.abs(l.x - .5f) < .03f && Math.abs(l.y - .5f) < .03f && l.spin.isEmpty() && !clear(l.fill) && l.tap.isEmpty()
    /** The big card or panel the design mostly shows (a full-size shape, or a centred rounded card or circle over most of it): it is the "background" a person sees. */
    private fun surface(l: Layer) = l is Layer.Shape && (l.kind == ShapeKind.RECT || l.kind == ShapeKind.ELLIPSE) && l.w >= .85f && l.h >= .8f && centred(l)

    fun parseFill(spec: String): Fill? {
        val colour = Regex("#[0-9a-fA-F]{6}")
        if (!spec.startsWith("#")) return null
        val ends = colour.findAll(spec).map { it.value }.toList()
        return when (ends.size) { 1 -> Fill.Solid(ends[0]); 2 -> Fill.Linear(ends, spec.substringAfter('@', "135").toFloatOrNull() ?: 135f); else -> null }
    }

    private fun lum(t: Template, f: Fill): Double = when (f) {
        is Fill.Solid -> luminance(t.color(f.color))
        is Fill.Linear -> f.colors.map { luminance(t.color(it)) }.average()
    }

    fun apply(t: Template, v: Map<String, String>): Template {
        val spec = v[KEY].orEmpty(); val inkPref = v[INK].orEmpty()
        if (spec.isEmpty() && inkPref.isEmpty()) return t
        var out = t; var behind = lum(t, t.bg)
        val fill = parseFill(spec)
        if (fill != null) {
            out = out.copy(bg = fill, layers = out.layers.map { l -> if (surface(l)) (l as Layer.Shape).copy(fill = fill) else l })
            behind = lum(out, fill)
        } else if (spec == "photo" && !v[PHOTO].isNullOrBlank()) {
            val photo = Layer.Image("sys_bgphoto", .5f, .5f, 1f, 1f, ShapeKind.RECT, 0f)
            // a soft veil keeps text readable on any picture
            val veil = Layer.Shape(ShapeKind.RECT, .5f, .5f, 1f, 1f, 0f, Fill.Solid("#33000000"))
            out = out.copy(layers = listOf<Layer>(photo, veil) + out.layers.filterNot { surface(it) })
            behind = .12
        }
        // text on the background ("ink") and text on a card ("oncard") both follow what is now behind them
        fun want(role: String): Int? {
            val now = luminance(out.color("@$role"))
            return when (inkPref) { "light" -> LIGHT; "dark" -> DARK; else -> if (behind < .42 && now < .5) LIGHT else if (behind > .62 && now > .6) DARK else null }
        }
        val roles = listOf("ink", "oncard").mapNotNull { r -> want(r)?.let { r to it } }.toMap().toMutableMap()
        // the accent (dates, small words) keeps enough contrast too: lightened on a dark background, deepened on a light one
        fun mix(c: Int, to: Int, t: Float): Int {
            fun ch(sh: Int): Int = (((c shr sh) and 0xff) * (1 - t) + ((to shr sh) and 0xff) * t).toInt() shl sh
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }
        val accent = out.color("@accent"); val al = luminance(accent)
        if (behind < .42 && al < .3) roles["accent"] = mix(accent, LIGHT, .6f) else if (behind > .62 && al > .55) roles["accent"] = mix(accent, 0xFF000000.toInt(), .45f)
        return if (roles.isNotEmpty() && (spec.isNotEmpty() || inkPref.isNotEmpty())) out.copy(palette = out.palette + roles) else out
    }
}
