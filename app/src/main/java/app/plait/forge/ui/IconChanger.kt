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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.plait.forge.Photos
import app.plait.forge.IconWidgets
import app.plait.forge.IconPack
import app.plait.forge.IconPackStatus
import android.content.Intent
import kotlinx.coroutines.launch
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

/** What an icon's picture is made from. */
sealed interface IconSrc {
    /** The app's own glyph, lifted out and restyled. */
    data object App : IconSrc
    /** A glyph from the catalogue. */
    data class Glyph(val id: String) : IconSrc
    /** One of the person's own pictures, cropped to a square: [zoom] 1 and up, [dx] and [dy] -1..1 slide the window. */
    data class Photo(val path: String, val zoom: Float = 1f, val dx: Float = 0f, val dy: Float = 0f) : IconSrc
}

/** One row of the pairing screen: a picture on the left, the app it opens on the right. */
class IconEntry(pkg: String, val appLabel: String) {
    var pkg by mutableStateOf(pkg)
    var label by mutableStateOf(appLabel)
    var showLabel by mutableStateOf(true)
    var src by mutableStateOf<IconSrc>(IconSrc.App)
    var checked by mutableStateOf(false)
    /** Mix and match: a look, shape or colour of this icon's own; null follows the whole set. */
    var look by mutableStateOf<IconMaker.Look?>(null)
    var shape by mutableStateOf<ShapeKind?>(null)
    var color by mutableStateOf<Int?>(null)
    val mixed get() = look != null || shape != null || color != null
    fun resetMix() { look = null; shape = null; color = null }
}

/** The icon style for a look, shape and colour: tile and glyph colours come from the colour's Monet tones, or the wallpaper's when [seed] is null. */
internal fun buildStyle(ctx: Context, seed: Int?, shape: ShapeKind, look: IconMaker.Look, dark: Boolean, scale: Float, finish: JellyStyle): IconMaker.Style {
    val tones = seed?.let { Monet.fromSeed(it) } ?: Theming.tones(ctx, Monet.WALLPAPER, ThemeSettings(ctx))!!
    return IconMaker.Style(shape, look, tones.at(Monet.A1, if (dark) 25f else 90f), tones.at(Monet.A1, if (dark) 85f else 35f), tones.at(Monet.A1, if (dark) 70f else 45f), tones.at(Monet.A1, if (dark) 12f else 98f),
        listOf(Monet.A1, Monet.A2, Monet.A3).map { tones.at(it, 66f) }, scale, finish)
}

private fun loadPhoto(path: String, max: Int = 1024): Bitmap? = runCatching {
    val b = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; android.graphics.BitmapFactory.decodeFile(path, b)
    var sample = 1; while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= max) sample *= 2
    android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

internal fun renderEntry(ctx: Context, e: IconEntry, style: IconMaker.Style, size: Int): Bitmap? = when (val s = e.src) {
    IconSrc.App -> if (e.pkg.isNotEmpty()) IconMaker.render(ctx, e.pkg, style, size) else null
    is IconSrc.Glyph -> IconMaker.renderGlyph(ctx, s.id, style, size, e.pkg.hashCode() and 0x7fffffff)
    is IconSrc.Photo -> loadPhoto(s.path)?.let { IconMaker.renderPhoto(it, s.zoom, s.dx, s.dy, style, size) }
}

/** What is queued to be placed: everything rendered up front so editing while the system asks does not change it. */
private class Placed(val pkg: String, val label: String, val showLabel: Boolean, val bitmap: Bitmap)

/**
 * Replace the look of the phone's app icons, in two steps. First pair each picture with an app (and tweak a picture: its words, its glyph or your own photo);
 * then choose how they are placed: as icon widgets (no badge, but some launchers keep widgets out of the dock) or as shortcuts (placed automatically, with a small badge).
 */
@Composable
fun IconChangerScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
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
    var styleOpen by remember { mutableStateOf(false) }
    if (choosing) PaletteSheet(seed ?: ThemeSettings(ctx).seed, { choosing = false }) { seed = it }
    val apps by produceState(emptyList<AppEntry>()) { value = withContext(Dispatchers.IO) { InstalledApps.list(ctx) } }
    val entries = remember { mutableStateListOf<IconEntry>() }
    LaunchedEffect(apps) { if (entries.isEmpty()) apps.forEach { entries += IconEntry(it.pkg, it.label) } }
    val dark = Monet.isDark(ctx)
    val style = remember(shape, look, seed, themeVersion, dark, scale, finish) { buildStyle(ctx, seed, shape, look, dark, scale, finish) }
    // an icon that was mixed gets its own style (cached, since a list row asks for it on every redraw)
    val mixCache = remember(shape, look, seed, themeVersion, dark, scale, finish) { HashMap<Triple<ShapeKind, IconMaker.Look, Int?>, IconMaker.Style>() }
    val styleOf = { e: IconEntry ->
        if (!e.mixed) style else synchronized(mixCache) { mixCache.getOrPut(Triple(e.shape ?: shape, e.look ?: look, e.color ?: seed)) { buildStyle(ctx, e.color ?: seed, e.shape ?: shape, e.look ?: look, dark, scale,
            // a jelly icon picked for just this one (or dealt by Mix) gets a jelly tile, so it sits with the tiles beside it
            if (e.look == IconMaker.Look.JELLY && finish.background == app.plait.forge.engine.icons.Backdrop.NONE) finish.copy(background = app.plait.forge.engine.icons.Backdrop.JELLY) else finish) } }
    }
    var mixOpen by remember { mutableStateOf(false) }
    var jellyMaker by remember { mutableStateOf(false) }
    if (jellyMaker) JellyMakerSheet(seed, finish.copy(shape = shape)) { jellyMaker = false }
    if (mixOpen) MixSheet(entries, apps, seed) { mixOpen = false }
    if (styleOpen) PlaitScrollSheet({ styleOpen = false }, "Style for the whole set") {
        Text("Shape", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { IconMaker.SHAPES.forEach { (k, n) -> PlaitFilterChip(n, shape == k, { shape = k }) } }
        if (look == IconMaker.Look.JELLY) JellyControls(finish) { finish = it }
        if (look != IconMaker.Look.ORIGINAL && look != IconMaker.Look.JELLY) SliderRow("Glyph size", scale, .7f..1.25f, { scale = it }) { "${(it * 100).toInt()}%" }
        Text("Colour", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PlaitFilterChip("Monet", seed == null, { seed = null })
            PlaitFilterChip(if (seed == null) "Custom…" else "#%06X".format(seed!! and 0xffffff), seed != null, { choosing = true })
            SEEDS.forEach { c -> Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c)).clickable { seed = c }.then(if (seed == c) Modifier.background(Color.White.copy(alpha = .35f)) else Modifier)) {
                if (seed == c) Text("✓", Modifier.align(Alignment.Center), color = Color.White) } }
        }
        PlaitTonalButton({ styleOpen = false; jellyMaker = true }, Modifier.fillMaxWidth()) { Text("Make a jelly icon from a glyph…") }
    }
    var editing by remember { mutableStateOf<IconEntry?>(null) }
    var binding by remember { mutableStateOf<IconEntry?>(null) }
    var placing by remember { mutableStateOf(false) }
    var queue by remember { mutableStateOf(emptyList<Placed>()) }
    var asWidgets by remember { mutableStateOf(false) }
    var packSheet by remember { mutableStateOf(false) }

    val addPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) { Photos.import(ctx, uri) }
            if (path == null) { Toast.makeText(ctx, "That photo couldn't be opened", Toast.LENGTH_SHORT).show(); return@launch }
            val e = IconEntry("", "").also { it.src = IconSrc.Photo(path); it.showLabel = false }
            entries.add(0, e); binding = e
        }
    }

    fun pinNext() {
        val p = queue.firstOrNull() ?: return
        queue = queue.drop(1)
        val ok = if (asWidgets) IconWidgets.requestPin(ctx, p.pkg, p.label, p.showLabel, p.bitmap)
        else pinIcon(ctx, p.pkg, p.bitmap, p.label.ifBlank { " " }.let { if (p.showLabel) it else " " }, "forge-icon-${p.pkg}-${p.hashCode()}")
        if (!ok) { queue = emptyList(); Toast.makeText(ctx, "Your launcher can't add that from here. See Help.", Toast.LENGTH_LONG).show() }
    }
    // the system asks about each icon in turn; when the person comes back, ask about the next
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (queue.isNotEmpty()) pinNext() }

    if (packSheet) IconPackSheet(entries.toList(), style, styleOf) { packSheet = false }
    editing?.let { e -> EditIconSheet(e, styleOf, style, onDismiss = { editing = null }, onRemove = { entries.remove(e); editing = null }, onBind = { binding = e }) }
    binding?.let { e -> AppPickerSheet({ binding = null }) { pkg -> e.pkg = pkg; e.label = e.label.ifBlank { apps.firstOrNull { it.pkg == pkg }?.label ?: "" }; e.checked = true; binding = null } }
    if (placing) PlaceIconsSheet(entries.count { it.checked && it.pkg.isNotEmpty() }, onDismiss = { placing = false }) { widgets ->
        placing = false; asWidgets = widgets
        val chosen = entries.filter { it.checked && it.pkg.isNotEmpty() }
        scope.launch {
            val items = withContext(Dispatchers.Default) { chosen.mapNotNull { e -> renderEntry(ctx, e, styleOf(e), 288)?.let { Placed(e.pkg, e.label, e.showLabel, it) } } }
            chosen.forEach { it.checked = false }
            queue = items; pinNext()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Pair each picture with the app it opens. Tap a picture to change it, then choose how to place them.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconMaker.Look.entries.forEach { l -> PlaitFilterChip(l.label, look == l, { look = l }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PlaitTonalButton({ styleOpen = true }, Modifier.weight(1f)) { Text("Style…") }
                PlaitTonalButton({ mixOpen = true }, Modifier.weight(1f)) { Text("Mix & match") }
                PlaitTonalButton({ addPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f)) { Text("+ Picture") }
            }
            val allOn = entries.isNotEmpty() && entries.all { it.checked || it.pkg.isEmpty() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${entries.count { it.checked && it.pkg.isNotEmpty() }} of ${entries.count { it.pkg.isNotEmpty() }} chosen", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PlaitTextButton(if (allOn) "Clear all" else "Select all", { entries.forEach { if (it.pkg.isNotEmpty()) it.checked = !allOn } })
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(entries, key = { System.identityHashCode(it) }) { e ->
                val appName = apps.firstOrNull { it.pkg == e.pkg }?.label
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(if (e.checked) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlaitCheckbox(e.checked, { e.checked = it && e.pkg.isNotEmpty(); if (it && e.pkg.isEmpty()) binding = e })
                    val bmp by produceState<Bitmap?>(null, e.pkg, e.src, style, e.look, e.shape, e.color) { value = withContext(Dispatchers.Default) { renderEntry(ctx, e, styleOf(e), 160) } }
                    Box(Modifier.size(60.dp).clip(MaterialTheme.shapes.medium).clickable { editing = e }, contentAlignment = Alignment.Center) {
                        bmp?.let { Image(it.asImageBitmap(), "Edit this icon", Modifier.fillMaxSize()) } ?: Text("?", style = MaterialTheme.typography.titleLarge)
                    }
                    Text("→", Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable { binding = e }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (e.pkg.isNotEmpty()) IconGlyph("app:${e.pkg}", Color.Unspecified, Modifier.size(32.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(appName ?: if (e.pkg.isEmpty()) "Choose an app" else e.pkg, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (!e.showLabel) "no label" else e.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            PlaitBottomStrip {
                val n = entries.count { it.checked && it.pkg.isNotEmpty() }
                PlaitTonalButton({ packSheet = true }, Modifier.weight(1f)) { Text("Icon pack") }
                PlaitFilledButton({ placing = true }, Modifier.weight(1.4f), enabled = n > 0 && queue.isEmpty()) {
                    Text(if (queue.isNotEmpty()) "Adding… ${queue.size} left" else "Set $n icon${if (n == 1) "" else "s"}")
                }
            }
        }
    }
}

/** Change one icon: its words, whether it has any, what picture it uses, and which app it opens. */
@Composable
private fun EditIconSheet(e: IconEntry, styleOf: (IconEntry) -> IconMaker.Style, setStyle: IconMaker.Style, onDismiss: () -> Unit, onRemove: () -> Unit, onBind: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var glyphs by remember { mutableStateOf(false) }
    if (glyphs) IconPickerSheet({ glyphs = false }) { id -> if (!id.startsWith("app:")) e.src = IconSrc.Glyph(id); glyphs = false }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { Photos.import(ctx, uri) }?.let { e.src = IconSrc.Photo(it) } }
    }
    val bmp by produceState<Bitmap?>(null, e.src, setStyle, e.look, e.shape, e.color) { value = withContext(Dispatchers.Default) { renderEntry(ctx, e, styleOf(e), 240) } }
    PlaitScrollSheet(onDismiss, "Edit this icon") {
        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(112.dp)) } }
        PlaitTextField(e.label, { e.label = it.take(20) }, "Words under the icon")
        PlaitSwitchRow("Show the words", e.showLabel) { e.showLabel = it }
        PlaitSegmented(listOf("App's own", "A glyph", "My picture"), when (e.src) { IconSrc.App -> 0; is IconSrc.Glyph -> 1; is IconSrc.Photo -> 2 }, { i ->
            when (i) { 0 -> e.src = IconSrc.App; 1 -> glyphs = true; else -> pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        })
        (e.src as? IconSrc.Photo)?.let { ph ->
            SliderRow("Zoom", ph.zoom, 1f..3f, { e.src = ph.copy(zoom = it) }) { "%.1fx".format(it) }
            SliderRow("Left / right", ph.dx, -1f..1f, { e.src = ph.copy(dx = it) }) { "" }
            SliderRow("Up / down", ph.dy, -1f..1f, { e.src = ph.copy(dy = it) }) { "" }
        }
        Text("Just this icon", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaitFilterChip("Like the set", !e.mixed, { e.resetMix() })
            IconMaker.Look.entries.forEach { l -> PlaitFilterChip(l.label, e.look == l, { e.look = if (e.look == l) null else l }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconMaker.SHAPES.forEach { (k, n) -> PlaitFilterChip(n, e.shape == k, { e.shape = if (e.shape == k) null else k }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SEEDS.forEach { c -> Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c)).clickable { e.color = if (e.color == c) null else c }) { if (e.color == c) Text("✓", Modifier.align(Alignment.Center), color = Color.White) } }
        }
        PlaitTonalButton(onBind, Modifier.fillMaxWidth()) { Text(if (e.pkg.isEmpty()) "Choose the app it opens" else "Change the app it opens") }
        PlaitTextButton("Remove this icon from the list", onRemove, Modifier.fillMaxWidth())
    }
}

/**
 * The whole set at once, for launchers that apply icon packs: every app's icon (as paired above) goes into one pack that Android installs, and the launcher
 * re-themes everything from it. No badge and no prompt per icon; the stock Pixel launcher cannot use packs, Nova, Lawnchair, Niagara and Smart Launcher can.
 */
@Composable
private fun IconPackSheet(entries: List<IconEntry>, style: IconMaker.Style, styleOf: (IconEntry) -> IconMaker.Style, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val installed = tick >= 0 && IconPack.installed(ctx)
    val allowed = tick >= 0 && IconPack.mayInstall(ctx)
    val msg = tick.let { IconPackStatus.message }
    PlaitScrollSheet(onDismiss, "Icon pack for your launcher") {
        Text("Some launchers (Nova, Lawnchair, Niagara, Smart Launcher, Action) can use an icon pack: one install, and every icon on your phone changes at once, with no badges and no prompt for each. The Pixel launcher can't.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("The pack holds the pictures you paired (${entries.count { it.pkg.isNotEmpty() }} apps) in the style you chose. Apps you add later get the same tile shape.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!allowed) {
            Text("Android needs you to allow Widget Forge to install this one pack first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            PlaitTonalButton({ ctx.startActivity(IconPack.allowIntent(ctx)) }, Modifier.fillMaxWidth()) { Text("Allow installing the icon pack") }
        }
        PlaitFilledButton({
            busy = true; IconPackStatus.message = null
            scope.launch {
                val ok = withContext(Dispatchers.Default) { buildIconPackFile(ctx, entries, style, styleOf) }
                busy = false
                if (ok != null) IconPack.install(ctx, ok) else Toast.makeText(ctx, "Couldn't build the icon pack", Toast.LENGTH_LONG).show()
            }
        }, Modifier.fillMaxWidth(), enabled = !busy && allowed) { Text(if (busy) "Building…" else if (installed) "Update the icon pack" else "Build and install the icon pack") }
        if (msg != null) Text(msg, style = MaterialTheme.typography.bodySmall)
        if (installed) {
            Text("Installed. Now tell your launcher to use it:", style = MaterialTheme.typography.titleSmall)
            Text("• Nova: Settings → Look & feel → Icon style → Icon theme.\n• Lawnchair: Home settings → General → Icon pack.\n• Niagara: Settings → Icons → Icon pack.\n• Smart Launcher: Settings → Theme → Icon pack.\nIf you change your icons here, tap Update, and your launcher will refresh them.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlaitTonalButton({ runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }, Modifier.fillMaxWidth()) { Text("Open home app settings") }
        }
    }
}

/** How the icons get onto the home screen, and what each way costs. */
@Composable
private fun PlaceIconsSheet(count: Int, onDismiss: () -> Unit, onPick: (widgets: Boolean) -> Unit) {
    PlaitScrollSheet(onDismiss, "Place $count icon${if (count == 1) "" else "s"}") {
        Text("Android doesn't let one app replace another app's icon, so these are new icons you place yourself. There are two ways:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PlaitCard(Modifier.fillMaxWidth(), onClick = { onPick(true) }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Icon widgets", style = MaterialTheme.typography.titleMedium)
                Text("Clean: no badge on the icon. Android asks about each one, and some home apps won't let a widget sit in the bottom dock.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PlaitCard(Modifier.fillMaxWidth(), onClick = { onPick(false) }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Shortcuts", style = MaterialTheme.typography.titleMedium)
                Text("Work anywhere, dock included, but Android puts a small Widget Forge badge on each one and asks about each.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Good to know", style = MaterialTheme.typography.titleSmall)
        Text("• The original icons stay until you long-press them and choose Remove (not Uninstall).\n• Replacement icons don't show notification dots.\n• A 4 × 6 home screen grid fits them best. If your home app blocks the dock or the grid, Lawnchair and Nova Launcher don't.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun pinIcon(ctx: Context, pkg: String, bmp: Bitmap, label: String, shortcutId: String): Boolean {
    val sm = ctx.getSystemService(ShortcutManager::class.java)
    if (!sm.isRequestPinShortcutSupported) { Toast.makeText(ctx, "Your launcher can't add shortcuts from here.", Toast.LENGTH_LONG).show(); return false }
    val launch = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: run { Toast.makeText(ctx, "That app can't be opened.", Toast.LENGTH_LONG).show(); return false }
    val info = ShortcutInfo.Builder(ctx, shortcutId).setShortLabel(label).setIcon(GIcon.createWithBitmap(bmp)).setIntent(launch.setAction(android.content.Intent.ACTION_MAIN)).build()
    return sm.requestPinShortcut(info, null)
}

/**
 * Mix and match: pick a few shapes, looks and colours, then shuffle them across the icons (the ticked ones, or all of them). Each icon keeps its
 * own mix until it is reset; tap an icon in the list to change just that one.
 */
@Composable
private fun MixSheet(entries: List<IconEntry>, apps: List<AppEntry>, seed: Int?, onDismiss: () -> Unit) {
    var shapes by remember { mutableStateOf(setOf(ShapeKind.RECT, ShapeKind.ELLIPSE, ShapeKind.SCALLOP)) }
    var looks by remember { mutableStateOf(setOf(IconMaker.Look.JELLY, IconMaker.Look.GLYPH)) }
    var colours by remember { mutableStateOf(SEEDS.take(4).toSet()) }
    var round by remember { mutableStateOf(false) }
    val targets = entries.filter { it.pkg.isNotEmpty() && it.checked }.ifEmpty { entries.filter { it.pkg.isNotEmpty() } }
    fun <T> toggle(set: Set<T>, v: T) = if (v in set) (set - v).takeIf { it.isNotEmpty() } ?: set else set + v
    PlaitScrollSheet(onDismiss, "Mix & match") {
        Text("Choose a few shapes, looks and colours. Shuffle deals them out across ${if (entries.any { it.checked && it.pkg.isNotEmpty() }) "the ticked icons" else "all ${targets.size} icons"}, so each one is different but they still belong together.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Shapes", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { IconMaker.SHAPES.forEach { (k, n) -> PlaitFilterChip(n, k in shapes, { shapes = toggle(shapes, k) }) } }
        Text("Looks", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { IconMaker.Look.entries.filter { it != IconMaker.Look.ORIGINAL }.forEach { l -> PlaitFilterChip(l.label, l in looks, { looks = toggle(looks, l) }) } }
        Text("Colours", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            SEEDS.forEach { c -> Box(Modifier.size(36.dp).clip(CircleShape).background(Color(c)).clickable { colours = toggle(colours, c) }) { if (c in colours) Text("✓", Modifier.align(Alignment.Center), color = Color.White) } }
        }
        PlaitSwitchRow("In order, not random", round) { round = it }
        PlaitFilledButton({
            val r = kotlin.random.Random(System.nanoTime()); val sh = shapes.toList(); val lk = looks.toList(); val co = colours.toList()
            targets.forEachIndexed { i, e ->
                e.shape = if (round) sh[i % sh.size] else sh.random(r)
                e.look = if (round) lk[(i / sh.size.coerceAtLeast(1)) % lk.size] else lk.random(r)
                e.color = if (round) co[i % co.size] else co.random(r)
            }
        }, Modifier.fillMaxWidth()) { Text("Shuffle") }
        PlaitTextButton("Put them all back to the set's look", { entries.forEach { it.resetMix() } }, Modifier.fillMaxWidth())
    }
}

/** Build the signed icon-pack APK for [entries] (each in its own style), or null if it can't be made. Blocking: call it off the main thread. */
internal fun buildIconPackFile(ctx: Context, entries: List<IconEntry>, style: IconMaker.Style, styleOf: (IconEntry) -> IconMaker.Style): java.io.File? = runCatching {
    val comps = IconPack.launchables(ctx)
    val items = entries.filter { it.pkg.isNotEmpty() }.flatMap { e ->
        val b = renderEntry(ctx, e, styleOf(e), 192) ?: return@flatMap emptyList()
        comps[e.pkg].orEmpty().map { IconPack.Item(it, b) }
    }.take(IconPack.SLOTS)
    val shape = app.plait.forge.engine.render.CanvasRenderer.shapePath(style.shape, android.graphics.RectF(8f, 8f, 184f, 184f), 48f)
    fun fill(color: Int) = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).drawPath(shape, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color }) }
    val dir = java.io.File(ctx.cacheDir, "iconpack").apply { mkdirs() }
    val raw = java.io.File(dir, "raw.apk"); val signed = java.io.File(dir, "pack.apk")
    IconPack.assemble(ctx, items, fill(style.tile), fill(android.graphics.Color.WHITE), 0.62f, raw)
    IconPack.sign(raw, signed); signed
}.onFailure { android.util.Log.e("IconPack", "build failed", it) }.getOrNull()

/** The icon style a theme kit asks for (its icon kind and accent colour), the way the icon changer builds it. */
internal fun kitIconStyle(ctx: Context, kind: String, accent: Int): IconMaker.Style {
    val jelly = kind == "jelly" || kind == "tile"
    // on a real home screen (a busy photo, small icons) a bare glyph is hard to read, so a pack always gets a glossy tile behind the glyph
    val finish = JellyStyle(true, app.plait.forge.engine.icons.Backdrop.JELLY, pale = true)
    val base = buildStyle(ctx, accent.takeIf { it != 0 }, ShapeKind.RECT, if (jelly) IconMaker.Look.JELLY else IconMaker.Look.GLYPH, Monet.isDark(ctx), 1f, finish)
    // one colour, the kit's own accent, as the theme's preview shows it (not three tones of it)
    return if (jelly && accent != 0) IconMaker.Style(base.shape, base.look, base.tile, base.glyph, base.boldTile, base.boldGlyph, listOf(accent), base.scale, base.finish) else base
}
