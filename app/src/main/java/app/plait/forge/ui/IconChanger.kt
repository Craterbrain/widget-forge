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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.plait.design.*
import app.plait.forge.engine.icons.JellyStyle
import app.plait.forge.engine.icons.IconMaker
import app.plait.forge.engine.spec.ShapeKind
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.Theming
import app.plait.forge.engine.theme.ThemeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SEEDS = listOf(0xFFE0508A, 0xFF8B5CF6, 0xFF3A9E5B, 0xFF3B82F6, 0xFFF59E0B, 0xFFFF6B4A).map { it.toInt() }

/**
 * Replace the look of the phone's app icons: pick apps, a shape and a look, and each becomes a home-screen shortcut with a generated icon
 * (it works with any launcher). Colours come from Monet, or from one of a few colours.
 */
@Composable
fun IconChangerScreen() {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    var shape by remember { mutableStateOf(ShapeKind.RECT) }
    // a theme kit that was just applied asks for its icon style; the person still picks which apps change
    val kit = remember { Kits.pendingIconStyle(ctx) }
    LaunchedEffect(Unit) { if (kit != null) Kits.clearIconStyle(ctx) }
    var finish by remember { mutableStateOf(if (kit?.first == "tile") JellyStyle(true, app.plait.forge.engine.icons.Backdrop.JELLY) else JellyStyle()) }
    var look by remember { mutableStateOf(if (kit?.first == "jelly" || kit?.first == "tile") IconMaker.Look.JELLY else IconMaker.Look.GLYPH) }
    var seed by remember { mutableStateOf<Int?>(kit?.second?.takeIf { it != 0 }) } // null: Monet from the app-wide setting
    var choosing by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    if (choosing) PaletteSheet(seed ?: ThemeSettings(ctx).seed, { choosing = false }) { seed = it }
    val selected = remember { mutableStateListOf<String>() }
    val apps by produceState(emptyList<AppEntry>()) { value = withContext(Dispatchers.IO) { InstalledApps.list(ctx) } }
    val dark = Monet.isDark(ctx)
    val style = remember(shape, look, seed, themeVersion, dark, scale, finish) {
        val tones = seed?.let { Monet.fromSeed(it) } ?: Theming.tones(ctx, Monet.WALLPAPER, ThemeSettings(ctx))!!
        IconMaker.Style(shape, look, tones.at(Monet.A1, if (dark) 25f else 90f), tones.at(Monet.A1, if (dark) 85f else 35f), tones.at(Monet.A1, if (dark) 70f else 45f), tones.at(Monet.A1, if (dark) 12f else 98f), listOf(Monet.A1, Monet.A2, Monet.A3).map { tones.at(it, 66f) }, scale, finish)
    }
    var queue by remember { mutableStateOf(emptyList<String>()) }
    var jellyMaker by remember { mutableStateOf(false) }
    if (jellyMaker) JellyMakerSheet(seed, finish.copy(shape = shape)) { jellyMaker = false }

    fun pinNext() {
        val pkg = queue.firstOrNull() ?: return
        queue = queue.drop(1)
        val bitmap = IconMaker.render(ctx, pkg, style, 288)
        val label = apps.firstOrNull { it.pkg == pkg }?.label ?: pkg
        if (bitmap == null || !pinIcon(ctx, pkg, bitmap, label, "forge-icon-$pkg")) queue = emptyList()
    }
    // the system asks about each shortcut in turn; when the person comes back, ask about the next
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (queue.isNotEmpty()) pinNext() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Give your apps a new look. Each one you choose becomes a shortcut on the home screen.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconMaker.SHAPES.forEach { (k, n) -> PlaitFilterChip(n, shape == k, { shape = k }) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconMaker.Look.entries.forEach { l -> PlaitFilterChip(l.label, look == l, { look = l }) }
            }
            if (look == IconMaker.Look.JELLY) JellyControls(finish) { finish = it }
            if (look != IconMaker.Look.ORIGINAL && look != IconMaker.Look.JELLY)
                SliderRow("Glyph size", scale, .7f..1.25f, { scale = it }) { "${(it * 100).toInt()}%" }
            PlaitTonalButton({ jellyMaker = true }, Modifier.fillMaxWidth()) { Text("Make a jelly icon from a glyph…") }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PlaitFilterChip("Monet", seed == null, { seed = null })
                PlaitFilterChip(if (seed == null) "Custom…" else "#%06X".format(seed!! and 0xffffff), seed != null, { choosing = true })
                SEEDS.forEach { c -> Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c)).clickable { seed = c }.then(if (seed == c) Modifier.background(Color.White.copy(alpha = .35f)) else Modifier)) {
                    if (seed == c) Text("✓", Modifier.align(Alignment.Center), color = Color.White) } }
            }
        }
        LazyVerticalGrid(GridCells.Adaptive(84.dp), Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(apps, key = { it.pkg }) { a ->
                val on = a.pkg in selected
                Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { if (on) selected.remove(a.pkg) else selected.add(a.pkg) }
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val bmp by produceState<Bitmap?>(null, a.pkg, style) { value = withContext(Dispatchers.Default) { IconMaker.render(ctx, a.pkg, style, 192) } }
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) { bmp?.let { Image(it.asImageBitmap(), a.label, Modifier.fillMaxSize()) } }
                    Text(a.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
        Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            PlaitBottomStrip {
                PlaitTonalButton({ if (selected.size == apps.size) selected.clear() else { selected.clear(); selected.addAll(apps.map { it.pkg }) } }, Modifier.weight(1f)) {
                    Text(if (selected.size == apps.size && apps.isNotEmpty()) "Clear" else "All")
                }
                PlaitFilledButton({ queue = selected.toList(); selected.clear(); pinNext() }, Modifier.weight(2f), enabled = selected.isNotEmpty()) {
                    Text(if (queue.isNotEmpty()) "Adding… ${queue.size} left" else "Add ${selected.size} to home screen")
                }
            }
        }
    }
}

internal fun pinIcon(ctx: Context, pkg: String, bmp: Bitmap, label: String, shortcutId: String): Boolean {
    val sm = ctx.getSystemService(ShortcutManager::class.java)
    if (!sm.isRequestPinShortcutSupported) { Toast.makeText(ctx, "Your launcher can't add shortcuts from here.", Toast.LENGTH_LONG).show(); return false }
    val launch = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: run { Toast.makeText(ctx, "That app can't be opened.", Toast.LENGTH_LONG).show(); return false }
    val info = ShortcutInfo.Builder(ctx, shortcutId).setShortLabel(label).setIcon(GIcon.createWithBitmap(bmp)).setIntent(launch.setAction(android.content.Intent.ACTION_MAIN)).build()
    return sm.requestPinShortcut(info, null)
}
