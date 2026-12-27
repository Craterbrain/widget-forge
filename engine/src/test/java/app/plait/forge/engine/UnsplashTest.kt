package app.plait.forge.engine

import app.plait.forge.engine.unsplash.Unsplash
import org.junit.Assert.*
import org.junit.Test

class UnsplashTest {
    private fun photo(id: String, regular: String = "https://images.unsplash.com/photo-$id?ixid=abc&w=1080", name: String = "Ana Lopez") = """{"id":"$id","color":"#a0c0e0","alt_description":"pink flowers","width":4000,"height":6000,
        "urls":{"regular":"$regular","small":"https://images.unsplash.com/photo-$id?ixid=abc&w=400"},"links":{"html":"https://unsplash.com/photos/$id","download_location":"https://api.unsplash.com/photos/$id/download?ixid=abc"},
        "user":{"name":"$name","links":{"html":"https://unsplash.com/@ana"}}}"""

    @Test fun aSearchAnswerIsRead() {
        val p = Unsplash.parse("""{"total":120,"total_pages":5,"results":[${photo("a")},${photo("b", name = "Ben")}]}""")
        assertEquals(120, p.total); assertEquals(2, p.photos.size)
        val a = p.photos[0]
        assertEquals("pink flowers", a.description); assertEquals("https://unsplash.com/@ana", a.authorUrl); assertTrue(a.regularUrl.contains("ixid=abc")) // the ixid stays
        assertEquals("Photo by Ben on Unsplash", Unsplash.credit(p.photos[1]))
    }

    @Test fun linksBackCarryOurSource() {
        assertEquals("https://unsplash.com/@ana?utm_source=widget_forge&utm_medium=referral", Unsplash.withUtm("https://unsplash.com/@ana"))
        assertTrue(Unsplash.withUtm("https://unsplash.com/photos/x?a=1").contains("a=1&utm_source=widget_forge"))
        assertEquals("", Unsplash.withUtm(""))
    }

    @Test fun addressesWeWouldNotFetchAreDropped() {
        val p = Unsplash.parse("""{"results":[${photo("ok")},${photo("bad", regular = "http://evil.example/x.jpg")},${photo("file", regular = "file:///etc/passwd")}]}""")
        assertEquals(listOf("ok"), p.photos.map { it.id })
    }

    @Test fun brokenAnswersAreAMessage() {
        assertTrue(runCatching { Unsplash.parse("nope") }.exceptionOrNull() is Unsplash.Failure)
        assertTrue(runCatching { Unsplash.parse("""{"errors":["x"]}""") }.exceptionOrNull() is Unsplash.Failure)
        assertEquals(0, Unsplash.parse("""{"total":0,"total_pages":0,"results":[]}""").photos.size)
        assertEquals(1, Unsplash.parse("""{"results":[{"id":"broken"},${photo("fine")}]}""").photos.size) // one bad entry does not hide the rest
    }

    @Test fun keysThatCouldNotBeKeysNeverReachAHeader() {
        assertTrue(Unsplash.validKey("aBcDeF1234567890-_xyz"))
        assertFalse(Unsplash.validKey("short")); assertFalse(Unsplash.validKey("has space in it 12345")); assertFalse(Unsplash.validKey("line\nbreak12345678")); assertFalse(Unsplash.validKey(""))
    }
}
