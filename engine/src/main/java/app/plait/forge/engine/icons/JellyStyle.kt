package app.plait.forge.engine.icons

import app.plait.forge.engine.spec.ShapeKind

enum class Backdrop { NONE, FLAT, JELLY }

/** Stable template keys, including the original glyph-only and tile-only variants. */
data class JellyStyle(
    val glossyGlyph: Boolean = true,
    val background: Backdrop = Backdrop.NONE,
    val shape: ShapeKind = ShapeKind.RECT,
    /** A light glyph on a tile, for small icons on a busy wallpaper (not part of a template key). */
    val pale: Boolean = false,
) {
    val key: String get() = when (background) {
        Backdrop.NONE -> if (glossyGlyph) "jelly" else ""
        Backdrop.FLAT -> if (glossyGlyph) "jelly-flat" else "flat-tile"
        Backdrop.JELLY -> if (glossyGlyph) "jelly-both" else "jelly-tile"
    }

    companion object {
        private val variants = Backdrop.entries.flatMap { bg ->
            listOf(JellyStyle(true, bg), JellyStyle(false, bg))
        }.associateBy { it.key }

        fun parse(key: String) = variants[key] ?: variants.getValue("")
    }
}
