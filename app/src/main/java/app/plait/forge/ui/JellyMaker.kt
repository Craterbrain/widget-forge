package app.plait.forge.ui

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon as GIcon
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
import app.plait.forge.engine.icons.Icons
import app.plait.forge.engine.icons.Jelly
import app.plait.forge.engine.icons.JellyPack
import app.plait.forge.engine.spec.ShapeKind
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.ThemeSettings
import app.plait.forge.engine.theme.Theming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Make one jelly icon: a glyph from the catalogue (any of the six styles) on a glossy tile in a Monet colour, that opens an app of your
 * choice from the home screen. [seed] is the Icons tab's chosen colour (null: Monet from the wallpaper).
 */
@Composable
fun JellyMakerSheet(seed: Int?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    var glyph by remember { mutableStateOf("phosphor-fill:heart") }
    var pkg by remember { mutableStateOf<String?>(null) }
    var shape by remember { mutableStateOf(ShapeKind.RECT) }
    var tile by remember { mutableStateOf(false) }
    var family by remember { mutableIntStateOf(Monet.A1) }
    var pickGlyph by remember { mutableStateOf(false) }
    var pickApp by remember { mutableStateOf(false) }
    val dark = Monet.isDark(ctx)
    val tones = remember(seed, themeVersion) { seed?.let { Monet.fromSeed(it) } ?: Theming.tones(ctx, Monet.WALLPAPER, ThemeSettings(ctx))!! }
    val color = tones.at(family, 66f)
    val bmp by produceState<Bitmap?>(null, glyph, color, shape, tile) { value = withContext(Dispatchers.Default) { Jelly.bitmap(ctx, glyph, color, 320, shape, tile) } }
    val label = remember(pkg) { pkg?.let { runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(it, 0)).toString() }.getOrNull() } }

    if (pickGlyph) IconPickerSheet({ pickGlyph = false }) { if (!it.startsWith("app:")) glyph = it; pickGlyph = false }
    if (pickApp) AppPickerSheet({ pickApp = false }) { pkg = it; pickApp = false }
    var pack by remember { mutableStateOf(false) }
    if (pack) { JellyPackSheet(tones) { pack = false }; return }
    PlaitSheet(onDismiss, "Jelly icon") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) { bmp?.let { Image(it.asImageBitmap(), "Preview", Modifier.fillMaxSize()) } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Monet.A1, Monet.A2, Monet.A3).forEach { f ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(tones.at(f, 62f))).clickable { family = f }, contentAlignment = Alignment.Center) { if (family == f) Text("✓", color = Color.White) }
                }
            }
            PlaitSegmented(listOf("Jelly glyph", "On a tile"), if (tile) 1 else 0, { tile = it == 1 })
            if (tile) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                app.plait.forge.engine.icons.IconMaker.SHAPES.forEach { (k, n) -> PlaitFilterChip(n, shape == k, { shape = k }) }
            }
            PlaitTonalButton({ pickGlyph = true }, Modifier.fillMaxWidth()) { Text("Choose the glyph") }
            PlaitTonalButton({ pickApp = true }, Modifier.fillMaxWidth()) { Text(label?.let { "Opens: $it" } ?: "Choose the app it opens") }
            PlaitFilledButton({ bmp?.let { b -> if (pin(ctx, pkg!!, b, label ?: pkg!!, glyph)) onDismiss() } }, Modifier.fillMaxWidth(), enabled = pkg != null && bmp != null) { Text("Add to home screen") }
            PlaitTextButton("Export a whole icon set as jelly…", { pack = true }, Modifier.fillMaxWidth())
        }
    }
}

private fun pin(ctx: Context, pkg: String, bmp: Bitmap, label: String, glyph: String): Boolean {
    val sm = ctx.getSystemService(ShortcutManager::class.java)
    if (!sm.isRequestPinShortcutSupported) { Toast.makeText(ctx, "Your launcher can't add shortcuts from here.", Toast.LENGTH_LONG).show(); return false }
    val launch = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: run { Toast.makeText(ctx, "That app can't be opened.", Toast.LENGTH_LONG).show(); return false }
    val info = ShortcutInfo.Builder(ctx, "forge-jelly-$pkg-${glyph.hashCode()}").setShortLabel(label).setIcon(GIcon.createWithBitmap(bmp)).setIntent(launch.setAction(android.content.Intent.ACTION_MAIN)).build()
    sm.requestPinShortcut(info, null)
    return true
}

/** Turn a whole glyph set into jelly PNGs and share the zip. */
@Composable
private fun JellyPackSheet(tones: app.plait.forge.engine.theme.Tones, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var set by remember { mutableStateOf("phosphor-fill") }
    var mode by remember { mutableIntStateOf(3) } // 0..2 one accent, 3 mixed
    var done by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val count = remember(set) { JellyPack.count(ctx, set) }
    PlaitSheet({ cancel = true; onDismiss() }, "Jelly icon set") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text("Every glyph in a set, made as jelly PNGs in your colours, in one zip you can share.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icons.SET_IDS.forEach { id -> PlaitFilterChip(Icons.LABELS[id] ?: id, set == id, { if (!running) set = id }) }
            }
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
                    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                    val f = java.io.File(dir, "jelly-$set.zip")
                    withContext(Dispatchers.Default) { JellyPack.export(ctx, set, colors, 256, f, { d, t -> done = d; total = t }, { !cancel }) }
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
