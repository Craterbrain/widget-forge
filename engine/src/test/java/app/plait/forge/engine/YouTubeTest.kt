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
        val xml = """<feed><title>x</title><author><name>Pastel &amp; Co</name></author><entry><id>y</id><yt:videoId>abcdefghijk</yt:videoId><title>Cosy &lt;3 day</title></entry><entry><yt:videoId>zzzzzzzzzzz</yt:videoId><title>old</title></entry></feed>"""
        assertEquals(Triple("abcdefghijk", "Cosy <3 day", "Pastel & Co"), YouTubeData.parseFeed(xml))
        assertNull(YouTubeData.parseFeed("<feed></feed>"))
    }
    @Test fun wrapsTitlesInTwoLines() {
        assertEquals("How I plan my week in a\ncosy notebook", YouTubeData.wrapTitle("How I plan my week in a cosy notebook", 24))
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
    @Test fun backgroundIsNotForeground() {
        // two pixels, three classes: first is clearly class 0 (background), second clearly class 2
        val fg = app.plait.forge.engine.segment.Cutout.foreground(floatArrayOf(9f, 0f, 0f, 0f, 0f, 9f), 3)
        assertTrue(fg[0] < 0.01f); assertTrue(fg[1] > 0.99f)
    }
    @Test fun sharpenIsAMonotoneSCurve() {
        val c = app.plait.forge.engine.segment.Cutout
        assertEquals(0f, c.sharpen(0.1f), 0f); assertEquals(1f, c.sharpen(0.9f), 0f)
        assertTrue(c.sharpen(0.25f) < c.sharpen(0.3f))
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
