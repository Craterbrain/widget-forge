package app.plait.forge.engine.util

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** At most [max] bytes of the stream (what `readNBytes(max)` does, which Android only has from version 13). */
fun InputStream.readUpTo(max: Int): ByteArray {
    val out = ByteArrayOutputStream(minOf(max, 64 * 1024)); val buf = ByteArray(8192); var left = max
    while (left > 0) { val n = read(buf, 0, minOf(buf.size, left)); if (n < 0) break; out.write(buf, 0, n); left -= n }
    return out.toByteArray()
}
