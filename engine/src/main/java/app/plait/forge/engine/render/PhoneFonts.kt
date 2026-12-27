package app.plait.forge.engine.render

import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.SystemFonts
import java.io.File

/**
 * Every font file installed on the phone (Google Sans, Roboto Flex, the serif and mono families, and whatever the
 * maker or the person has added), as faces named `sys:<file name>`. Only files the system itself lists are accepted,
 * so a design from outside can't point at some other file. These are drawn into the widget's picture like the
 * bundled fonts, so they work on any launcher.
 */
object PhoneFonts {
    class Face(val id: String, val label: String, val file: File)

    private val skip = Regex("(?i)emoji|symbol|color|cjk|^NotoSans[A-Z]\\w*-|^NotoSerif[A-Z]\\w*-|^NotoNaskh|^NotoKufi|^NotoNastaliq|^Roboto(Static)?\\w*Regular\\.ttf$")
    private val keepNoto = Regex("^Noto(Sans|Serif)(Mono|Display)?-")

    private val all: List<Face> by lazy {
        runCatching {
            SystemFonts.getAvailableFonts().mapNotNull { f: Font -> f.file?.takeIf { it.isFile } }
                .filter { it.extension.equals("ttf", true) || it.extension.equals("otf", true) }
                .filter { !skip.containsMatchIn(it.name) || keepNoto.containsMatchIn(it.name) }
                .distinctBy { it.name }
                .map { Face("sys:" + it.name, label(it.nameWithoutExtension), it) }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }
    private val byId by lazy { all.associateBy { it.id } }

    fun list(): List<Face> = all
    fun isPhone(id: String) = id.startsWith("sys:")
    /** The typeface for [id], or null if the phone has no such font. */
    fun typeface(id: String): Typeface? = byId[id]?.let { runCatching { Typeface.createFromFile(it.file) }.getOrNull() }

    private fun label(stem: String) = stem.replace(Regex("([a-z])([A-Z])"), "$1 $2").replace('-', ' ').replace('_', ' ')
}
