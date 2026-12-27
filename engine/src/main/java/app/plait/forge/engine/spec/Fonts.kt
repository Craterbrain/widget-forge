package app.plait.forge.engine.spec

/**
 * The font faces a layer can use. A face is one file (a weight and style of a family, all OFL-1.1, see
 * assets/fonts/LICENSES.json) or, for [system] faces, one of the phone's own families.
 *
 * Why the split: a launcher draws a widget in its own process and does not load fonts that belong to an app, so a
 * clock in a bundled font has to be drawn into the picture (and redrawn each minute). A clock in a system face is a
 * native TextClock that keeps time by itself.
 */
object Fonts {
    class Face(val id: String, val label: String, val system: String? = null)

    val faces = listOf(
        Face("quicksand", "Quicksand"), Face("quicksand_bold", "Quicksand Bold"), Face("fredoka", "Fredoka"),
        Face("playfair", "Playfair"), Face("playfair_bold", "Playfair Bold"), Face("playfair_italic", "Playfair Italic"),
        Face("dmserif", "DM Serif"), Face("cormorant_italic", "Cormorant Italic"),
        Face("pacifico", "Pacifico"), Face("sacramento", "Sacramento"), Face("greatvibes", "Great Vibes"), Face("caveat", "Caveat"),
        Face("shrikhand", "Shrikhand"), Face("unbounded", "Unbounded"),
        Face("dancing", "Dancing Script"), Face("parisienne", "Parisienne"), Face("lobster", "Lobster"), Face("comfortaa", "Comfortaa"),
        Face("baloo", "Baloo"), Face("poppins", "Poppins"), Face("poppins_bold", "Poppins Bold"), Face("abril", "Abril Fatface"),
        Face("sys_sans", "Phone", "sans-serif"), Face("sys_medium", "Phone Medium", "sans-serif-medium"),
        Face("sys_serif", "Phone Serif", "serif"), Face("sys_mono", "Phone Mono", "monospace"),
    )
    private val byId = faces.associateBy { it.id }
    /** `file:fonts/X.ttf` is a font that came inside an imported design; `sys:Name.ttf` is a font file installed on the phone. */
    fun isKnown(id: String) = id in byId || id.startsWith("file:") || id.startsWith("sys:")
    fun isSystem(id: String) = byId[id]?.system != null
    fun systemFamily(id: String): String? = byId[id]?.system
}
