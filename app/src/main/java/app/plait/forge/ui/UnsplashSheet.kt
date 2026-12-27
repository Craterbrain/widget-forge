package app.plait.forge.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.Photos
import app.plait.forge.engine.unsplash.Unsplash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The person's own Unsplash access key (and, for testing, another server to ask instead). Stays on the phone; sent only to Unsplash. */
class UnsplashStore(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("unsplash", 0)
    var key: String get() = p.getString("key", "").orEmpty(); set(v) { p.edit().putString("key", v.trim()).apply() }
    val base: String get() = p.getString("base", Unsplash.DEFAULT_BASE) ?: Unsplash.DEFAULT_BASE
}

/** A photo that was chosen, saved on the phone, with the credit that must go with it. */
class Picked(val path: String, val credit: String, val authorUrl: String)

private val thumbs = object : LruCache<String, Bitmap>(16 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }

/**
 * Search Unsplash and choose photos. First time: paste a free access key (get one at unsplash.com/developers). Photos are saved to [saveFolder] when chosen, Unsplash is told
 * they were used, and each [Picked] carries "Photo by NAME on Unsplash" to show next to it. [orientation] limits results to portrait, landscape or squarish.
 */
@Composable
fun UnsplashSheet(onDismiss: () -> Unit, multi: Boolean, orientation: String?, saveFolder: String = "photos", onPicked: (List<Picked>) -> Unit) {
    val ctx = LocalContext.current
    val store = remember { UnsplashStore(ctx) }
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(store.key) }
    var draft by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val chosen = remember { mutableStateListOf<Unsplash.Photo>() }
    PlaitSheet(onDismiss, "Search Unsplash") {
        if (key.isBlank()) {
            Text("Unsplash lets apps search its free photos with a personal access key. It is free: make an Unsplash developer account, create an app, and paste its Access Key here. The key stays on this phone and is only ever sent to Unsplash.",
                style = MaterialTheme.typography.bodyMedium)
            PlaitTonalButton({ uri.openUri("https://unsplash.com/developers") }, Modifier.fillMaxWidth()) { Text("Get a key at unsplash.com/developers") }
            PlaitTextField(draft, { draft = it }, "Access key", singleLine = true, error = if (draft.isNotEmpty() && !Unsplash.validKey(draft.trim())) "That doesn't look like a key" else null)
            PlaitFilledButton({ store.key = draft; key = store.key }, Modifier.fillMaxWidth(), enabled = Unsplash.validKey(draft.trim())) { Text("Save key") }
        } else {
            PlaitTextField(query, { query = it }, null, placeholder = "Search photos: cherry blossom, pastel sky, cat…", singleLine = true)
            val page by produceState<Unsplash.Page?>(null, query, key) {
                error = null; value = null
                if (query.trim().length >= 2) {
                    delay(450) // wait for the typing to pause: searches are limited per hour
                    withContext(Dispatchers.IO) { runCatching { Unsplash.search(store.base, key, query, orientation = orientation) } }
                        .onSuccess { value = it }.onFailure { error = (it as? Unsplash.Failure)?.message ?: "Couldn't search just now." }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            page?.let { pg ->
                if (pg.photos.isEmpty()) Text("Nothing found for “$query”.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().height(360.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(pg.photos, key = { it.id }) { p ->
                        val on = chosen.any { it.id == p.id }
                        val bmp by produceState<Bitmap?>(thumbs.get(p.thumbUrl), p.thumbUrl) {
                            if (value == null) value = withContext(Dispatchers.IO) { runCatching { Unsplash.fetchThumb(p).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull() }?.also { thumbs.put(p.thumbUrl, it) }
                        }
                        Box(Modifier.aspectRatio(0.8f).clip(MaterialTheme.shapes.medium).background(runCatching { Color(android.graphics.Color.parseColor(p.color)) }.getOrDefault(Color.LightGray))
                            .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier)
                            .clickable { if (on) chosen.removeAll { it.id == p.id } else { if (!multi) chosen.clear(); if (chosen.size < 8) chosen.add(p) } }) {
                            bmp?.let { Image(it.asImageBitmap(), p.description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            Text(p.author, Modifier.align(Alignment.BottomStart).background(Color(0x66000000)).padding(horizontal = 4.dp, vertical = 1.dp).fillMaxWidth(),
                                style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
            Text("Photos from Unsplash. Each credit shows with the photo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlaitFilledButton({
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        runCatching {
                            chosen.map { p ->
                                val path = Photos.saveBytes(ctx, Unsplash.fetchPhoto(key, p), saveFolder) ?: throw Unsplash.Failure("That photo couldn't be opened.")
                                Unsplash.trackDownload(key, p) // tell Unsplash the photo was used
                                Picked(path, Unsplash.credit(p), Unsplash.withUtm(p.authorUrl))
                            }
                        }
                    }
                    busy = false
                    r.onSuccess { onPicked(it); onDismiss() }.onFailure { error = (it as? Unsplash.Failure)?.message ?: "Couldn't download that photo." }
                }
            }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty() && !busy) { Text(if (busy) "Saving…" else if (chosen.isEmpty()) "Choose a photo" else "Use ${chosen.size} photo" + if (chosen.size > 1) "s" else "") }
            PlaitTextButton("Use a different key", { store.key = ""; key = "" })
        }
    }
}
