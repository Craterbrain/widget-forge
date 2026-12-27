package app.plait.forge.ui

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.render.Assets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private class Wall(val source: String, val title: String, val credit: String, val license: String, val key: String = source)

private fun walls(ctx: android.content.Context): List<Wall> {
    val j = runCatching { JSONObject(ctx.assets.open("wallpapers/CREDITS.json").bufferedReader().use { it.readText() }) }.getOrNull() ?: return emptyList()
    return j.keys().asSequence().map { k -> j.getJSONObject(k).let { Wall("asset:wallpapers/$k.jpg", it.optString("title"), it.optString("artist"), it.optString("license"), k) } }
        .sortedWith(compareBy({ !it.key.startsWith("mint_") }, { it.title })).toList() // the photographs first
}

/** Browse the bundled backgrounds and set one as the home or lock screen. */
@Composable
fun WallpapersScreen() {
    val ctx = LocalContext.current
    val all = remember { walls(ctx) }
    var open by remember { mutableStateOf<Wall?>(null) }
    var searching by remember { mutableStateOf(false) }
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            PlaitTonalButton({ searching = true }, Modifier.fillMaxWidth()) { Text("Search Unsplash for more") }
        }
        items(all, key = { it.key }) { w ->
            val bmp by produceState<Bitmap?>(null, w.key) { value = withContext(Dispatchers.IO) { Assets.photo(w.source, 500, ctx) } }
            Column(Modifier.clip(MaterialTheme.shapes.large).clickable { open = w }) {
                Box(Modifier.fillMaxWidth().aspectRatio(0.62f).clip(MaterialTheme.shapes.large)) {
                    bmp?.let { Image(it.asImageBitmap(), w.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                Text(w.title, Modifier.padding(horizontal = 4.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
    open?.let { WallpaperSheet(it, onDismiss = { open = null }) }
    if (searching) UnsplashSheet({ searching = false }, multi = false, orientation = "portrait", saveFolder = "walls") { picks ->
        picks.firstOrNull()?.let { open = Wall(it.path, "Unsplash photo", it.credit, "Unsplash License") }
    }
}

@Composable
private fun WallpaperSheet(w: Wall, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pos by remember { mutableFloatStateOf(0.5f) }
    val dm = ctx.resources.displayMetrics
    val ratio = dm.widthPixels.toFloat() / dm.heightPixels
    val bmp by produceState<Bitmap?>(null, w.key) { value = withContext(Dispatchers.IO) { Assets.photo(w.source, 2400, ctx) } }
    PlaitScrollSheet(onDismiss, w.title) {
        Text("${w.credit}  ·  ${w.license}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth(0.5f).aspectRatio(ratio).align(Alignment.CenterHorizontally).clip(MaterialTheme.shapes.large)) {
            bmp?.let { Image(it.asImageBitmap(), w.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(2 * pos - 1, 0f)) }
        }
        SliderRow("Move", pos, 0f..1f, { pos = it }) { "" }
        fun set(flags: Int) = scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val b = bmp ?: error("not loaded")
                    // keep the part of the picture the preview shows: the full height, as wide as the screen is
                    val cw = minOf(b.width.toFloat(), b.height * ratio).toInt(); val x = ((b.width - cw) * pos).toInt()
                    val crop = Bitmap.createBitmap(b, Rect(x, 0, x + cw, b.height).left, 0, cw, b.height)
                    WallpaperManager.getInstance(ctx).setBitmap(crop, null, true, flags)
                }.isSuccess
            }
            Toast.makeText(ctx, if (ok) "Wallpaper set" else "That couldn't be set as a wallpaper", Toast.LENGTH_SHORT).show()
            if (ok) onDismiss()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaitTonalButton({ set(WallpaperManager.FLAG_SYSTEM) }, Modifier.weight(1f)) { Text("Home") }
            PlaitTonalButton({ set(WallpaperManager.FLAG_LOCK) }, Modifier.weight(1f)) { Text("Lock") }
            PlaitFilledButton({ set(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) }, Modifier.weight(1f)) { Text("Both") }
        }
    }
}
