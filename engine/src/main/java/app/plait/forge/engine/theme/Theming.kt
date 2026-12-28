package app.plait.forge.engine.theme

import android.content.Context
import app.plait.forge.engine.spec.Template

/** Where the app-wide Monet colors come from: the wallpaper (Android's own palette) or one color the person picked. OFF = no app-wide choice. */
enum class ColorSource { OFF, WALLPAPER, CUSTOM }

class ThemeSettings(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("theme", 0)

    var source: ColorSource
        get() = runCatching { ColorSource.valueOf(p.getString("source", "WALLPAPER")!!) }.getOrDefault(ColorSource.WALLPAPER)
        set(v) { p.edit().putString("source", v.name).apply() }

    /** The custom color (ARGB, opaque). */
    var seed: Int
        get() = p.getInt("seed", 0xFFE0508A.toInt())
        set(v) { p.edit().putInt("seed", v or (0xFF shl 24)).apply() }

    /** The colorway a new widget starts in: Monet when the person has chosen a source, otherwise the design's own colors. */
    val defaultColorway: String? get() = if (source == ColorSource.OFF) null else Monet.WALLPAPER
}

object Theming {
    /** The tones behind a colorway id. `monet` is the app-wide source; `seed:#rrggbb` is one color chosen for one widget. */
    fun tones(ctx: Context, colorway: String?, settings: ThemeSettings): Tones? = when {
        colorway == Monet.WALLPAPER -> if (settings.source == ColorSource.CUSTOM) Monet.fromSeed(settings.seed) else Monet.system(ctx)
        else -> Monet.tonesFor(ctx, colorway)
    }

    /** [t] in the colors of [colorway]: a named colorway, Monet, or a seed color. */
    fun apply(ctx: Context, t: Template, colorway: String?, settings: ThemeSettings = ThemeSettings(ctx)): Template =
        tones(ctx, colorway, settings)?.let { Monet.apply(t, it, Monet.isDark(ctx)) } ?: t.withColorway(colorway)
}
