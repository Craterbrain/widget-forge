package app.plait.forge.engine

import app.plait.forge.engine.catalog.Catalog
import app.plait.forge.engine.pack.Pack
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val sha = "a".repeat(64)
    private fun entry(id: String = "x", pack: String = "packs/x.forge", sha256: String = sha, bytes: Long = 100) =
        """{"id":"$id","name":"N","author":"A","category":"Clocks","size":"small","pack":"$pack","sha256":"$sha256","bytes":$bytes}"""

    @Test fun anIndexIsRead() {
        val ix = Catalog.parse("""{"format":1,"name":"Club","designs":[${entry("a")},${entry("b", "packs/b.forge")}]}""")
        assertEquals("Club", ix.name); assertEquals(listOf("a", "b"), ix.designs.map { it.id })
        assertEquals("Clocks", ix.designs[0].category)
    }

    @Test fun entriesWeCannotCheckOrCannotTrustAreNotShown() {
        val bad = listOf(
            entry(pack = "../../evil.forge"), entry(pack = "/etc/passwd.forge"), entry(pack = "https://evil.example/x.forge"), entry(pack = "packs/x.zip"),
            entry(sha256 = "xyz"), entry(sha256 = ""), entry(bytes = 0), entry(bytes = Catalog.MAX_PACK_BYTES + 1), entry(id = ""),
        )
        assertTrue(Catalog.parse("""{"designs":[${bad.joinToString(",")}]}""").designs.isEmpty())
    }

    @Test fun notACatalogIsAMessage() {
        assertTrue(runCatching { Catalog.parse("nope") }.exceptionOrNull() is Catalog.Failure)
        assertTrue(runCatching { Catalog.parse("""{"format":1}""") }.exceptionOrNull() is Catalog.Failure)
        assertTrue(runCatching { Catalog.parse("""{"format":9,"designs":[]}""") }.exceptionOrNull()!!.message!!.contains("newer"))
    }

    @Test fun onlyHttpsExceptTheDevMachine() {
        assertTrue(Catalog.allowedUrl("https://example.org/forge/index.json")); assertTrue(Catalog.allowedUrl("http://10.0.2.2:8765/index.json"))
        assertFalse(Catalog.allowedUrl("http://example.org/index.json")); assertFalse(Catalog.allowedUrl("file:///etc/passwd")); assertFalse(Catalog.allowedUrl("ftp://x/y")); assertFalse(Catalog.allowedUrl("nonsense"))
    }

    @Test fun theChecksumIsWhatTheToolWrites() {
        // tools/make_catalog.py uses hashlib.sha256, this uses MessageDigest: they must agree
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Pack.sha256(ByteArray(0)))
    }
}
