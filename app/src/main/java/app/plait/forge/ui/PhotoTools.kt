package app.plait.forge.ui

import app.plait.forge.engine.util.readUpTo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.plait.design.*
import app.plait.forge.Photos
import app.plait.forge.engine.render.Lut
import app.plait.forge.engine.render.PhotoFilters
import app.plait.forge.engine.spec.Param
import app.plait.forge.engine.spec.ParamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private fun load(path: String, maxSide: Int): Bitmap? = runCatching {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(path, b)
    var s = 1; while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= maxSide) s *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
}.getOrNull()

/** Under a photo field: take a picture with the phone's own camera app, and give the photo(s) a look (filters or your own `.cube` colour table). */
@Composable
fun PhotoTools(p: Param, values: MutableMap<String, String>, several: Boolean = false, cutOut: Boolean = true) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var filtering by remember { mutableStateOf(false) }
    var cutting by remember { mutableStateOf(false) }
    var shot by remember { mutableStateOf<File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = shot; shot = null
        if (ok && f != null) scope.launch {
            val path = withContext(Dispatchers.IO) { Photos.import(ctx, Uri.fromFile(f)).also { f.delete() } }
            if (path == null) { Toast.makeText(ctx, "That photo couldn't be opened", Toast.LENGTH_SHORT).show(); return@launch }
            val old = values[p.id]?.split("|")?.filter { it.isNotBlank() }.orEmpty()
            values[p.id] = if (p.type == ParamType.GALLERY) (old + path).takeLast(8).joinToString("|") else path
            values.remove(p.id + "_orig"); values.remove(p.id + "_cut"); values.remove(p.id + "_credit"); values.remove(p.id + "_creditUrl")
        } else f?.delete()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        PlaitTonalButton({
            val f = File(File(ctx.cacheDir, "share").apply { mkdirs() }, "camera-${UUID.randomUUID().toString().take(6)}.jpg"); shot = f
            runCatching { camera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)) }.onFailure { Toast.makeText(ctx, "No camera app found", Toast.LENGTH_SHORT).show() }
        }, Modifier.weight(1f)) { Text(if (several) "Take: ${p.label}" else "Take a photo") }
        PlaitTonalButton({ filtering = true }, Modifier.weight(1f), enabled = !values[p.id].isNullOrBlank()) { Text(if (several) "Filter: ${p.label}" else "Filters") }
    }
    if (cutOut) PlaitTonalButton({ cutting = true }, Modifier.fillMaxWidth(), enabled = !values[p.id].isNullOrBlank()) { Text(if (values[p.id + "_cut"] != null) "Cut-out: change" else if (several) "Cut out the subject: ${p.label}" else "Cut out the subject") }
    if (filtering) FilterSheet(p, values) { filtering = false }
    if (cutting) CutoutSheet(p, values) { cutting = false }
}

@Composable
private fun FilterSheet(p: Param, values: MutableMap<String, String>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = values[p.id]?.split("|")?.filter { it.isNotBlank() && File(it).isFile }.orEmpty()
    val originals = values[p.id + "_orig"]?.split("|")?.filter { it.isNotBlank() && File(it).isFile }?.takeIf { it.size == current.size } ?: current
    var look by remember { mutableStateOf("rosy") }
    var strength by remember { mutableFloatStateOf(1f) }
    var lut by remember { mutableStateOf<Lut?>(null) }
    var busy by remember { mutableStateOf(false) }
    val base = remember(originals) { originals.firstOrNull()?.let { load(it, 720) } }
    val thumb = remember(base) { base?.let { Bitmap.createScaledBitmap(it, 120, (120f * it.height / it.width).toInt().coerceAtLeast(1), true) } }
    val preview by produceState<Bitmap?>(null, look, strength, lut, base) { value = base?.let { b -> withContext(Dispatchers.Default) { PhotoFilters.apply(b, look, strength, if (look == "lut") lut else null) } } }
    val lutPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val l = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readUpTo(8_000_000).toString(Charsets.UTF_8) } }.getOrNull()?.let { Lut.parse(it) } }
            if (l != null) { lut = l; look = "lut" } else Toast.makeText(ctx, "That isn't a 3D .cube table", Toast.LENGTH_LONG).show()
        }
    }
    PlaitSheet(onDismiss, "Photo look") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(260.dp).clip(MaterialTheme.shapes.large), contentAlignment = Alignment.Center) {
                preview?.let { Image(it.asImageBitmap(), "Preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: Text("…")
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PhotoFilters.LOOKS.forEach { l ->
                    val t by produceState<Bitmap?>(null, thumb, l.id) { value = thumb?.let { b -> withContext(Dispatchers.Default) { PhotoFilters.apply(b, l.id) } } }
                    Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { look = l.id }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(64.dp).clip(MaterialTheme.shapes.small)) { t?.let { Image(it.asImageBitmap(), l.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
                        Text(l.label, style = MaterialTheme.typography.labelMedium, color = if (look == l.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            SliderRow("Strength", strength, 0f..1f, { strength = it }) { "${(it * 100).toInt()}%" }
            PlaitTonalButton({ lutPick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text(if (lut != null) "Your .cube table: loaded (choose another)" else "Use your own .cube colour table…") }
            PlaitFilledButton({
                busy = true
                scope.launch {
                    val outs = withContext(Dispatchers.Default) {
                        originals.mapNotNull { src ->
                            val b = load(src, 1600) ?: return@mapNotNull null
                            val f = PhotoFilters.apply(b, look, strength, if (look == "lut") lut else null)
                            val png = b.hasAlpha() // a cut-out keeps its transparency
                            val out = File(File(ctx.filesDir, "photos").apply { mkdirs() }, UUID.randomUUID().toString().take(10) + if (png) ".png" else ".jpg")
                            out.outputStream().use { f.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }; out.path
                        }
                    }
                    busy = false
                    if (outs.size == originals.size && outs.isNotEmpty()) {
                        if (values[p.id + "_orig"] == null) values[p.id + "_orig"] = originals.joinToString("|") else current.forEach { File(it).delete() } // earlier filtered copies
                        values[p.id] = outs.joinToString("|"); onDismiss()
                    } else Toast.makeText(ctx, "Couldn't apply that look", Toast.LENGTH_SHORT).show()
                }
            }, Modifier.fillMaxWidth(), enabled = !busy && originals.isNotEmpty()) { Text(if (busy) "Working…" else "Use this look") }
            if (values[p.id + "_orig"] != null) PlaitTextButton("Go back to the original", {
                current.forEach { File(it).delete() }; values[p.id] = originals.joinToString("|"); values.remove(p.id + "_orig"); onDismiss()
            }, Modifier.fillMaxWidth())
        }
    }
}

/** Take the subject out of the photo(s): see the result on a colour first, add a white sticker edge if you like, or put the background back. */
@Composable
private fun CutoutSheet(p: Param, values: MutableMap<String, String>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val had = values[p.id + "_cut"]
    val current = values[p.id]?.split("|")?.filter { it.isNotBlank() && File(it).isFile }.orEmpty()
    val sources = had?.split("|")?.filter { it.isNotBlank() && File(it).isFile }?.takeIf { it.size == current.size } ?: current
    var edge by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val base = remember(sources) { sources.firstOrNull()?.let { load(it, 720) } }
    val preview by produceState<Bitmap?>(null, base, edge) { value = base?.let { b -> withContext(Dispatchers.Default) { runCatching { app.plait.forge.engine.segment.Cutout.cut(ctx, b, edge) }.getOrNull() } } }
    PlaitSheet(onDismiss, "Cut out the subject") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text("Finds the person, pet or thing in the photo and removes the background. It happens on your phone.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.fillMaxWidth().height(260.dp).clip(MaterialTheme.shapes.large).background(androidx.compose.ui.graphics.Color(0xFFFFC2D6)), contentAlignment = Alignment.Center) {
                val pv = preview
                if (pv != null) Image(pv.asImageBitmap(), "Preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) else Text(if (base == null) "No photo" else "Looking for the subject…")
            }
            PlaitSwitchRow("White sticker edge", edge) { edge = it }
            PlaitFilledButton({
                busy = true
                scope.launch {
                    val outs = withContext(Dispatchers.Default) {
                        sources.mapNotNull { src ->
                            val b = load(src, 1600) ?: return@mapNotNull null
                            val cut = runCatching { app.plait.forge.engine.segment.Cutout.cut(ctx, b, edge) }.getOrNull() ?: return@mapNotNull null
                            val out = File(File(ctx.filesDir, "photos").apply { mkdirs() }, UUID.randomUUID().toString().take(10) + ".png")
                            out.outputStream().use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }; out.path
                        }
                    }
                    busy = false
                    if (outs.size == sources.size && outs.isNotEmpty()) {
                        if (had == null) values[p.id + "_cut"] = sources.joinToString("|") else current.forEach { File(it).delete() }
                        values.remove(p.id + "_orig")
                        values[p.id] = outs.joinToString("|"); onDismiss()
                    } else Toast.makeText(ctx, "Couldn't find a subject to cut out", Toast.LENGTH_LONG).show()
                }
            }, Modifier.fillMaxWidth(), enabled = !busy && preview != null) { Text(if (busy) "Working…" else "Use the cut-out") }
            if (had != null) PlaitTextButton("Put the background back", {
                current.forEach { File(it).delete() }; values[p.id] = sources.joinToString("|"); values.remove(p.id + "_cut"); values.remove(p.id + "_orig"); onDismiss()
            }, Modifier.fillMaxWidth())
        }
    }
}

/**
 * For a design that puts the photo's subject in front of its text (the lock-screen look): once a photo is chosen, find the subject on the phone and keep
 * it beside the photo as `<param>_pop`. Runs again whenever the photo changes (a new pick, a filter).
 */
@Composable
fun DepthSubject(p: Param, values: MutableMap<String, String>) {
    val ctx = LocalContext.current
    val src = values[p.id]?.split("|")?.firstOrNull { it.isNotBlank() && File(it).isFile }
    var state by remember(src) { mutableStateOf(if (src == null) "none" else if (values[p.id + "_popsrc"] == src && values[p.id + "_pop"]?.let { File(it).isFile } == true) "done" else "busy") }
    LaunchedEffect(src) {
        if (src == null) { values.remove(p.id + "_pop"); values.remove(p.id + "_popsrc"); state = "none"; return@LaunchedEffect }
        if (state == "done") return@LaunchedEffect
        state = "busy"
        val out = withContext(Dispatchers.Default) {
            val b = load(src, 1600) ?: return@withContext null
            val cut = runCatching { app.plait.forge.engine.segment.Cutout.cut(ctx, b) }.getOrNull() ?: return@withContext null
            val f = File(File(ctx.filesDir, "photos").apply { mkdirs() }, "pop-" + UUID.randomUUID().toString().take(8) + ".png")
            f.outputStream().use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }; f.path
        }
        if (values[p.id]?.split("|")?.firstOrNull() == src) {
            values[p.id + "_pop"]?.let { if (it != out) File(it).delete() }
            if (out != null) { values[p.id + "_pop"] = out; values[p.id + "_popsrc"] = src; state = "done" } else { values.remove(p.id + "_pop"); state = "failed" }
        }
    }
    val msg = when (state) {
        "busy" -> "Finding the subject in your photo… (on your phone, a few seconds)"
        "done" -> "Subject found: it sits in front of the time."
        "failed" -> "Couldn't find a clear subject in this photo, so the time shows over it. Try a photo of a person or a pet."
        else -> "Choose a photo and the subject will come forward."
    }
    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
