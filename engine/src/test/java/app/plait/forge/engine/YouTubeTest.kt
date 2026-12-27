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
