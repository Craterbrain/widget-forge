package app.plait.forge.ui

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
    var video by remember { mutableStateOf(false) }
    var memo by remember { mutableStateOf(false) }
    if (video) VideoWallpaperSheet { video = false }
    if (memo) LiveMemoSheet { memo = false }
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaitFilledButton({ video = true }, Modifier.weight(1f)) { Text("Video wallpaper") }
                PlaitFilledButton({ memo = true }, Modifier.weight(1f)) { Text("Live memo") }
            }
        }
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

/** A live wallpaper from a video: choose one (it stays in the app), choose sound on or off, and the system's own screen sets it. */
@Composable
internal fun VideoWallpaperSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf(app.plait.forge.LiveWall.path(ctx)) }
    var sound by remember { mutableStateOf(app.plait.forge.LiveWall.sound(ctx)) }
    var busy by remember { mutableStateOf(false) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { busy = true; scope.launch {
            val p = withContext(Dispatchers.IO) { app.plait.forge.LiveWall.import(ctx, uri) }
            busy = false
            if (p != null) path = p else Toast.makeText(ctx, "That isn't a video under 250 MB", Toast.LENGTH_LONG).show()
        } }
    }
    val thumb by produceState<Bitmap?>(null, path) { value = path?.let { p -> withContext(Dispatchers.IO) { app.plait.forge.LiveWall.thumbnail(p) } } }
    PlaitSheet(onDismiss, "Video wallpaper") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text("Your video plays on the home screen, looping, and stops whenever you are in an app. With no video it drifts in your colours.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.large), contentAlignment = Alignment.Center) {
                thumb?.let { Image(it.asImageBitmap(), "Video", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Text(if (busy) "Copying…" else "No video yet")
            }
            PlaitTonalButton({ pick.launch(arrayOf("video/*")) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (path == null) "Choose a video" else "Choose another video") }
            PlaitSwitchRow("Play the video's sound", sound) { on -> sound = on; app.plait.forge.LiveWall.setSound(ctx, on) }
            PlaitFilledButton({ runCatching { ctx.startActivity(app.plait.forge.LiveWall.setIntent(ctx)) }.onFailure { Toast.makeText(ctx, "This phone can't set a live wallpaper from here", Toast.LENGTH_LONG).show() } }, Modifier.fillMaxWidth()) { Text("Set as wallpaper") }
            if (path != null) PlaitTextButton("Remove the video", { app.plait.forge.LiveWall.clear(ctx); path = null }, Modifier.fillMaxWidth())
        }
    }
}

/** A small note over the top of the screen, in every app, until you hide it. */
@Composable
internal fun LiveMemoSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(app.plait.forge.LiveMemo.text(ctx)) }
    var style by remember { mutableStateOf(app.plait.forge.LiveMemo.style(ctx)) }
    var on by remember { mutableStateOf(app.plait.forge.LiveMemo.on(ctx)) }
    var tick by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { tick++ }
    val allowed = tick >= 0 && app.plait.forge.LiveMemo.canShow(ctx)
    PlaitSheet(onDismiss, "Live memo") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text("A little pill at the top of your screen with a note for yourself, over every app. Tap it to read it all.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlaitTextField(text, { text = it.take(app.plait.forge.LiveMemo.MAX); app.plait.forge.LiveMemo.save(ctx, text, style) }, "Your memo", singleLine = false, minLines = 2, maxLines = 4, help = "${text.length} / ${app.plait.forge.LiveMemo.MAX}")
            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                app.plait.forge.LiveMemo.STYLES.forEach { (id, n) -> PlaitFilterChip(n, style == id, { style = id; app.plait.forge.LiveMemo.save(ctx, text, id) }) }
            }
            if (!allowed) {
                Text("Android asks you to allow showing over other apps first. It is only used for this note.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PlaitTonalButton({ ctx.startActivity(app.plait.forge.LiveMemo.permissionIntent(ctx)) }, Modifier.fillMaxWidth()) { Text("Allow showing over other apps") }
            }
            PlaitSwitchRow("Show it now", on && allowed) { v ->
                if (v) { app.plait.forge.LiveMemo.save(ctx, text, style); app.plait.forge.LiveMemo.show(ctx); on = app.plait.forge.LiveMemo.on(ctx) } else { app.plait.forge.LiveMemo.hide(ctx); on = false }
            }
        }
    }
}
