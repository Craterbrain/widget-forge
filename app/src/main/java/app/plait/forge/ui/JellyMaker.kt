package app.plait.forge.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.icons.JellyStyle
import app.plait.forge.engine.icons.Backdrop
import app.plait.forge.engine.icons.Icons
import app.plait.forge.engine.icons.Jelly
import app.plait.forge.engine.icons.JellyPack
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.ThemeSettings
import app.plait.forge.engine.theme.Theming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun JellyControls(style: JellyStyle, change: (JellyStyle) -> Unit) {
    PlaitSwitchRow("Jelly glyph", style.glossyGlyph) { change(style.copy(glossyGlyph = it)) }
    Text("Background", style = MaterialTheme.typography.labelLarge)
    PlaitSegmented(listOf("None", "Flat", "Jelly"), style.background.ordinal, {
        change(style.copy(background = Backdrop.entries[it]))
    })
}

@Composable
private fun SetRow(selected: String, change: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icons.SET_IDS.forEach { id -> PlaitFilterChip(Icons.LABELS.getValue(id), selected == id, { change(id) }) }
    }
}

@Composable
fun JellyMakerSheet(seed: Int?, initial: JellyStyle, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    var glyph by remember { mutableStateOf("phosphor-fill:heart") }
    var pkg by remember { mutableStateOf<String?>(null) }
    var style by remember { mutableStateOf(initial) }
    val set = Icons.split(glyph).first
    var family by remember { mutableIntStateOf(Monet.A1) }
    var pickGlyph by remember { mutableStateOf(false) }
    var pickApp by remember { mutableStateOf(false) }
    val tones = remember(seed, themeVersion) { seed?.let { Monet.fromSeed(it) } ?: Theming.tones(ctx, Monet.WALLPAPER, ThemeSettings(ctx))!! }
    val color = tones.at(family, 66f)
    val bmp by key(glyph, color, style) {
        produceState<Bitmap?>(null) { value = withContext(Dispatchers.Default) { Jelly.bitmap(ctx, glyph, color, 320, style) } }
    }
    val label = remember(pkg) { pkg?.let { runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(it, 0)).toString() }.getOrNull() } }

    if (pickGlyph) IconPickerSheet({ pickGlyph = false }, set) { glyph = it; pickGlyph = false }
    if (pickApp) AppPickerSheet({ pickApp = false }) { pkg = it; pickApp = false }
    var pack by remember { mutableStateOf(false) }
    if (pack) { JellyPackSheet(tones, set, style, family) { pack = false }; return }
    PlaitScrollSheet(onDismiss, "Jelly icon") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) { bmp?.let { Image(it.asImageBitmap(), "Preview", Modifier.fillMaxSize()) } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Monet.A1, Monet.A2, Monet.A3).forEach { f ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(tones.at(f, 66f))).clickable { family = f }, contentAlignment = Alignment.Center) { if (family == f) Text("✓", color = Color.White) }
                }
            }
            Text("${Icons.LABELS[set]} · ${Icons.split(glyph).second}", style = MaterialTheme.typography.labelLarge)
            SetRow(set) { id -> Icons.inSet(ctx, glyph, id)?.let { glyph = it } }
            PlaitTonalButton({ pickGlyph = true }, Modifier.fillMaxWidth()) { Text("Choose glyph") }
            JellyControls(style) { style = it }
            if (style.background != Backdrop.NONE) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                app.plait.forge.engine.icons.IconMaker.SHAPES.forEach { (k, n) -> PlaitFilterChip(n, style.shape == k, { style = style.copy(shape = k) }) }
            }
            PlaitTonalButton({ pickApp = true }, Modifier.fillMaxWidth()) { Text(label?.let { "Opens: $it" } ?: "Choose the app it opens") }
            PlaitFilledButton({ bmp?.let { b -> if (pinIcon(ctx, pkg!!, b, label ?: pkg!!, "forge-jelly-$pkg-${glyph.hashCode()}")) onDismiss() } }, Modifier.fillMaxWidth(), enabled = pkg != null && bmp != null) { Text("Add to home screen") }
            PlaitTextButton("Export icon set…", { pack = true }, Modifier.fillMaxWidth())
        }
    }
}

/** Turn a whole glyph set into jelly PNGs and share the zip. */
@Composable
private fun JellyPackSheet(tones: app.plait.forge.engine.theme.Tones, initialSet: String, style: JellyStyle, family: Int, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var set by remember { mutableStateOf(initialSet) }
    var mode by remember { mutableIntStateOf(family) } // 0..2 one accent, 3 mixed
    var done by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val count = remember(set) { JellyPack.count(ctx, set) }
    PlaitSheet({ cancel = true; onDismiss() }, "Jelly icon set") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text("Every glyph in a set, made as jelly PNGs in your colours, in one zip you can share.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SetRow(set) { if (!running) set = it }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Monet.A1, Monet.A2, Monet.A3).forEachIndexed { i, f ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(tones.at(f, 66f))).clickable { if (!running) mode = i }, contentAlignment = Alignment.Center) { if (mode == i) Text("✓", color = Color.White) }
                }
                PlaitFilterChip("Mixed", mode == 3, { if (!running) mode = 3 })
            }
            PlaitFilledButton({
                running = true; cancel = false; done = 0; total = count
                val colors = if (mode == 3) listOf(Monet.A1, Monet.A2, Monet.A3).map { tones.at(it, 66f) } else listOf(tones.at(listOf(Monet.A1, Monet.A2, Monet.A3)[mode], 66f))
                scope.launch {
                    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
                    val f = java.io.File(dir, "jelly-$set.zip")
                    withContext(Dispatchers.Default) { JellyPack.export(ctx, set, colors, 256, f, style, { d, t -> done = d; total = t }, { !cancel }) }
                    running = false
                    if (f.exists()) runCatching {
                        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/zip").putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        ctx.startActivity(android.content.Intent.createChooser(send, "Share jelly icons").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure { Toast.makeText(ctx, "That couldn't be shared", Toast.LENGTH_LONG).show() }
                }
            }, Modifier.fillMaxWidth(), enabled = !running && count > 0) { Text(if (running) "Making $done of $total…" else "Make $count icons") }
            if (running) PlaitTonalButton({ cancel = true }, Modifier.fillMaxWidth()) { Text("Stop") }
        }
    }
}
