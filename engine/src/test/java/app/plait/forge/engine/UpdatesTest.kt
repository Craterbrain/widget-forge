package app.plait.forge.engine

import app.plait.forge.engine.data.Updates
import org.junit.Assert.*
import org.junit.Test

class UpdatesTest {
    @Test fun newerVersionsAreRecognised() {
        assertTrue(Updates.isNewer("v0.2.0", "0.1.9")); assertTrue(Updates.isNewer("0.1.10", "0.1.9")); assertTrue(Updates.isNewer("1.0", "0.9.9"))
        assertFalse(Updates.isNewer("v0.1.9", "0.1.9")); assertFalse(Updates.isNewer("0.1.8", "0.1.9")); assertFalse(Updates.isNewer("0.1", "0.1.0"))
    }
    @Test fun aReleaseIsRead() {
        val r = Updates.parse("""{"tag_name":"v0.2.0","html_url":"https://github.com/x/y/releases/tag/v0.2.0","body":"New things","draft":false,"prerelease":false}""")!!
        assertEquals("0.2.0", r.version); assertEquals("https://github.com/x/y/releases/tag/v0.2.0", r.page); assertEquals("New things", r.notes)
        assertNull(Updates.parse("""{"tag_name":"v9","draft":true}""")); assertNull(Updates.parse("not json"))
    }
}
