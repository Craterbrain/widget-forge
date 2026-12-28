package app.plait.forge.engine

import app.plait.forge.engine.data.YouTubeData
import app.plait.forge.engine.data.YouTubeData.Target
import org.junit.Assert.*
import org.junit.Test

class YouTubeTest {
    @Test fun readsVideoLinks() {
        val id = "dQw4w9WgXcQ"
        listOf("https://youtu.be/$id", "youtu.be/$id?t=3", "https://www.youtube.com/watch?v=$id&list=x", "https://m.youtube.com/watch?v=$id", "https://www.youtube.com/shorts/$id", "https://youtube.com/live/$id", id)
            .forEach { assertEquals(it, Target.Video(id), YouTubeData.parse(it)) }
    }
    @Test fun readsChannelLinks() {
        val c = "UCuAXFkgsw1L7xaCfnd5JJOw"
        assertEquals(Target.Channel(c), YouTubeData.parse("https://www.youtube.com/channel/$c"))
        assertEquals(Target.Channel(c), YouTubeData.parse(c))
    }
    @Test fun rejectsOtherThings() {
        listOf("", "hello", "https://example.com/watch?v=dQw4w9WgXcQ", "https://www.youtube.com/@someone", "https://www.youtube.com/watch?v=short").forEach { assertNull(it, YouTubeData.parse(it)) }
    }
    @Test fun readsAFeed() {
        val xml = """<feed><title>x</title><author><name>Pastel &amp; Co</name></author><entry><id>y</id><yt:videoId>abcdefghijk</yt:videoId><title>Cozy &lt;3 day</title></entry><entry><yt:videoId>zzzzzzzzzzz</yt:videoId><title>old</title></entry></feed>"""
        assertEquals(Triple("abcdefghijk", "Cozy <3 day", "Pastel & Co"), YouTubeData.parseFeed(xml))
        assertNull(YouTubeData.parseFeed("<feed></feed>"))
    }
    @Test fun wrapsTitlesInTwoLines() {
        assertEquals("How I plan my week in a\ncozy notebook", YouTubeData.wrapTitle("How I plan my week in a cozy notebook", 24))
        val long = YouTubeData.wrapTitle("This is a really very long video title that goes on and on and on for a while", 20)
        assertEquals(2, long.split("\n").size); assertTrue(long.endsWith("…"))
    }
}

class LutTest {
    private fun identity(n: Int) = buildString {
        append("# test\nTITLE \"id\"\nLUT_3D_SIZE $n\n")
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) append("${r / (n - 1f)} ${g / (n - 1f)} ${b / (n - 1f)}\n")
    }
    @Test fun identityTableChangesNothing() {
        val l = app.plait.forge.engine.render.Lut.parse(identity(5))!!
        listOf(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF7F3AC8.toInt()).forEach { c ->
            val o = l.map(c)
            for (s in intArrayOf(16, 8, 0)) assertEquals(((c shr s) and 255).toDouble(), ((o shr s) and 255).toDouble(), 2.0)
        }
    }
    @Test fun invertingTableInverts() {
        val inv = identity(3).lines().joinToString("\n") { l -> val p = l.split(" "); if (p.size == 3 && p[0].toFloatOrNull() != null) p.joinToString(" ") { (1f - it.toFloat()).toString() } else l }
        val l = app.plait.forge.engine.render.Lut.parse(inv)!!
        assertEquals(255, l.map(0xFF000000.toInt()) and 255)
        assertEquals(0, l.map(0xFFFFFFFF.toInt()) and 255)
    }
    @Test fun rejectsBadTables() {
        assertNull(app.plait.forge.engine.render.Lut.parse("LUT_1D_SIZE 4\n0 0 0\n"))
        assertNull(app.plait.forge.engine.render.Lut.parse("LUT_3D_SIZE 2\n0 0 0\n"))
        assertNull(app.plait.forge.engine.render.Lut.parse("hello"))
    }
}

class CutoutTest {
    private val c = app.plait.forge.engine.segment.Cutout
    @Test fun normalizeStretchesToZeroOne() {
        val n = c.normalize(floatArrayOf(0.2f, 0.4f, 0.6f)); assertEquals(0f, n[0], 1e-6f); assertEquals(1f, n[2], 1e-6f); assertEquals(0.5f, n[1], 1e-6f)
    }
    @Test fun boxMeanOfAConstantIsThatConstant() {
        val a = FloatArray(30 * 20) { 0.7f }; c.box(a, 30, 20, 3).forEach { assertEquals(0.7f, it, 1e-4f) }
    }
    @Test fun guidedFilterSnapsAFuzzyEdgeToTheGuide() {
        // a guide with a hard step at x = 20, and a blurry mask whose step is off to one side and soft
        val w = 40; val h = 8
        val g = FloatArray(w * h) { if (it % w < 20) 0.1f else 0.9f }
        val p = FloatArray(w * h) { val x = it % w; (((x - 23) / 8f) + 0.5f).coerceIn(0f, 1f) }
        val q = c.guidedFilter(g, p, w, h, 4, 1e-4f)
        assertTrue("left of the guide's edge stays background", q[3 * w + 17] < 0.2f)
        assertTrue("just right of the guide's edge is pulled towards subject (was ${p[3 * w + 21]}, now ${q[3 * w + 21]})", q[3 * w + 21] > p[3 * w + 21] + 0.15f)
    }
    @Test fun smoothstepIsClampedAndMonotone() {
        assertEquals(0f, c.smoothstep(0.1f, 0.9f, 0f), 0f); assertEquals(1f, c.smoothstep(0.1f, 0.9f, 1f), 0f)
        assertTrue(c.smoothstep(0.1f, 0.9f, 0.4f) < c.smoothstep(0.1f, 0.9f, 0.6f))
    }
}

class SpeckTest {
    @Test fun smallBlobsGoButTheSubjectStays() {
        val w = 20; val h = 20; val fg = FloatArray(w * h)
        for (y in 4..15) for (x in 4..15) fg[y * w + x] = 1f      // the subject, 12 x 12
        fg[1 * w + 1] = 1f; fg[1 * w + 2] = 1f                    // a 2-pixel speck
        app.plait.forge.engine.segment.Cutout.dropSpecks(fg, w, h)
        assertEquals(0f, fg[1 * w + 1], 0f); assertEquals(1f, fg[10 * w + 10], 0f)
    }
}
