package app.plait.forge.engine

import app.plait.forge.engine.kwgt.KwgtImport
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Runs the importer over every real preset in refs/ (git-ignored; the test is skipped when they are not there). It must never crash. */
class KwgtCorpusTest {
    private val files = listOf("../refs/KWGT-Widgets/widgets", "../refs/Kuper/app/src/main/assets/widgets", "../refs/YouShade")
        .flatMap { d -> File(d).walkTopDown().filter { it.isFile && (it.name.endsWith(".kwgt") || it.name.endsWith(".kwgt.zip")) }.toList() }.sortedBy { it.name }

    @Test fun everyPresetImportsOrFailsWithAMessage() {
        assumeTrue("no presets in refs/", files.isNotEmpty())
        val skipped = HashMap<String, Int>(); var ok = 0; var failed = 0
        val sb = StringBuilder()
        for (f in files) {
            try {
                val r = KwgtImport.import(f.readBytes())
                ok++
                val s = r.notes.filter { it.level == KwgtImport.Level.SKIPPED }.sumOf { it.count }
                sb.append("%-44s layers=%-3d skipped=%-3d approx=%d\n".format(f.name.take(44), r.template.layers.size, s, r.notes.count { it.level == KwgtImport.Level.APPROXIMATED }))
                r.notes.filter { it.level == KwgtImport.Level.SKIPPED }.forEach { skipped.merge(it.text.take(90), it.count, Int::plus) }
            } catch (e: KwgtImport.Failure) { failed++; sb.append("%-44s FAILED: %s\n".format(f.name.take(44), e.message)) }
        }
        println("KWGTCORPUS imported=$ok failed=$failed of ${files.size}\n$sb")
        println("KWGTCORPUS most common reasons parts were left out:")
        skipped.entries.sortedByDescending { it.value }.take(14).forEach { println("KWGTCORPUS  ${it.value}x ${it.key}") }
    }
}
