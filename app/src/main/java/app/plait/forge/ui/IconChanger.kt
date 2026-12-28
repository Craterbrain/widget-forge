package app.plait.forge.ui

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon as GIcon
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.plait.forge.engine.icons.Backdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import app.plait.forge.engine.icons.IconMix
import app.plait.forge.engine.icons.Bg
import app.plait.forge.engine.icons.Finish
import app.plait.forge.engine.icons.IconRecipe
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
    /** Background and glyph finish are chosen separately from the glyph, so any glyph can sit on any background. */
    var bg by mutableStateOf<Bg?>(null)
    var finish by mutableStateOf<Finish?>(null)
    var pattern by mutableStateOf<String?>(null)
    val mixed get() = look != null || shape != null || color != null || bg != null || finish != null || pattern != null
    fun resetMix() { look = null; shape = null; color = null; bg = null; finish = null; pattern = null }
}

private data class StyleKey(val shape: ShapeKind, val look: IconMaker.Look, val seed: Int?, val finish: JellyStyle, val recipe: IconRecipe)

/** The icon style for a look, shape and colour: tile and glyph colours come from the colour's Monet tones, or the wallpaper's when [seed] is null. */
internal fun buildStyle(ctx: Context, seed: Int?, shape: ShapeKind, look: IconMaker.Look, dark: Boolean, scale: Float, finish: JellyStyle, recipe: IconRecipe = IconRecipe()): IconMaker.Style {
    val tones = seed?.let { Monet.fromSeed(it) } ?: Theming.tones(ctx, Monet.WALLPAPER, ThemeSettings(ctx))!!
    return IconMaker.Style(shape, look, tones.at(Monet.A1, if (dark) 25f else 90f), tones.at(Monet.A1, if (dark) 85f else 35f), tones.at(Monet.A1, if (dark) 70f else 45f), tones.at(Monet.A1, if (dark) 12f else 98f),
        listOf(Monet.A1, Monet.A2, Monet.A3).map { tones.at(it, 66f) }, scale, finish, recipe)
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
    var shape by remember { mutableStateOf(Kits.pendingRecipe(ctx)?.shape ?: ShapeKind.RECT) }
    // a theme kit that was just applied asks for its icon style; the person still picks which apps change
    val kit = remember { Kits.pendingIconStyle(ctx) }
    LaunchedEffect(Unit) { if (kit != null) Kits.clearIconStyle(ctx) }
    var finish by remember { mutableStateOf(if (kit?.first == "tile") JellyStyle(true, app.plait.forge.engine.icons.Backdrop.JELLY) else JellyStyle()) }
    val kitRecipe = remember { Kits.pendingRecipe(ctx) }
    var look by remember { mutableStateOf(if (kitRecipe != null) IconMaker.Look.CUSTOM else if (kit?.first == "jelly" || kit?.first == "tile") IconMaker.Look.JELLY else IconMaker.Look.GLYPH) }
    var seed by remember { mutableStateOf<Int?>(kit?.second?.takeIf { it != 0 }) } // null: Monet from the app-wide setting
    var choosing by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var recipe by remember { mutableStateOf(kitRecipe?.asRecipe ?: IconRecipe()) }
    var styleOpen by remember { mutableStateOf(false) }
    if (choosing) PaletteSheet(seed ?: ThemeSettings(ctx).seed, { choosing = false }) { seed = it }
    val apps by produceState(emptyList<AppEntry>()) { value = withContext(Dispatchers.IO) { InstalledApps.list(ctx) } }
    val entries = remember { mutableStateListOf<IconEntry>() }
    LaunchedEffect(apps) { if (entries.isEmpty()) apps.forEach { entries += IconEntry(it.pkg, it.label) } }
    val dark = Monet.isDark(ctx)
    val style = remember(shape, look, seed, themeVersion, dark, scale, finish, recipe) { buildStyle(ctx, seed, shape, look, dark, scale, finish, recipe) }
    // Explicit jelly overrides get a tile. Inherited jelly keeps the set background.
    // Cache by the resolved finish too, so row order cannot decide which one wins.
    val cache = remember(style) { HashMap<StyleKey, IconMaker.Style>() }
    val styleOf = { e: IconEntry ->
        if (!e.mixed) style else {
            val resolvedFinish = if (e.look == IconMaker.Look.JELLY && finish.background == Backdrop.NONE)
                finish.copy(background = Backdrop.JELLY) else finish
            // choosing a background, a glyph finish or a pattern for one icon makes it a Custom icon
            val rec = IconRecipe(e.bg ?: recipe.bg, e.finish ?: recipe.finish, e.pattern ?: recipe.pattern)
            val custom = e.bg != null || e.finish != null || e.pattern != null
            val key = StyleKey(e.shape ?: shape, if (custom) IconMaker.Look.CUSTOM else e.look ?: look, e.color ?: seed, resolvedFinish, rec)
            synchronized(cache) {
                cache.getOrPut(key) { buildStyle(ctx, key.seed, key.shape, key.look, dark, scale, key.finish, key.recipe) }
            }
        }
    }
    var mixOpen by remember { mutableStateOf(false) }
    var jellyMaker by remember { mutableStateOf(false) }
    if (jellyMaker) JellyMakerSheet(seed, finish.copy(shape = shape)) { jellyMaker = false }
    if (mixOpen) MixSheet(entries) { mixOpen = false }
    if (styleOpen) PlaitSheet({ styleOpen = false }, "Set style") {
        val samples = entries.filter { it.pkg.isNotEmpty() && it.src !is IconSrc.Photo }.sortedByDescending { it.checked }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            samples.take(4).forEach { EntryPreview(it, style, Modifier.size(64.dp)) }
            if (samples.isEmpty()) Text("Photos use the selected shape.", style = MaterialTheme.typography.bodySmall)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (entries.any { it.mixed }) Text("Individual styles take priority. Reset them in Mix & match.",
                style = MaterialTheme.typography.bodySmall)
            Text("Look", style = MaterialTheme.typography.labelLarge)
            StyleChoices(IconMaker.Look.entries.map { it.label }, look.ordinal) { look = IconMaker.Look.entries[it] }
            if (look == IconMaker.Look.JELLY) JellyControls(finish) { finish = it }
            if (look == IconMaker.Look.CUSTOM) {
                Text("Background", style = MaterialTheme.typography.labelLarge)
                StyleChoices(Bg.entries.map { it.label }, recipe.bg.ordinal) { recipe = recipe.copy(bg = Bg.entries[it]) }
                if (recipe.bg == Bg.PATTERN) PatternRow(recipe.pattern) { recipe = recipe.copy(pattern = it) }
                Text("Glyph", style = MaterialTheme.typography.labelLarge)
                StyleChoices(Finish.entries.map { it.label }, recipe.finish.ordinal) { recipe = recipe.copy(finish = Finish.entries[it]) }
            }
            if (look != IconMaker.Look.JELLY || finish.background != Backdrop.NONE) {
                Text("Shape", style = MaterialTheme.typography.labelLarge)
                StyleChoices(IconMaker.SHAPES.map { it.second }, IconMaker.SHAPES.indexOfFirst { it.first == shape }) {
                    shape = IconMaker.SHAPES[it].first
                }
            }
            if (look != IconMaker.Look.ORIGINAL && look != IconMaker.Look.JELLY)
                SliderRow("Glyph size", scale, .7f..1.25f, { scale = it }) { "${(it * 100).toInt()}%" }
            Text("Colour", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaitFilterChip("Monet", seed == null, { seed = null })
                PlaitFilterChip(seed?.let { "#%06X".format(it and 0xffffff) } ?: "Custom…", seed != null, { choosing = true })
            }
            Swatches({ seed == it }) { seed = it }
        }
        PlaitFilledButton({ styleOpen = false }, Modifier.fillMaxWidth()) { Text("Done") }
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
    editing?.let { e -> EditIconSheet(e, styleOf, onDismiss = { editing = null }, onRemove = { entries.remove(e); editing = null }, onBind = { binding = e }) }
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

    var query by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    if (creating) PlaitScrollSheet({ creating = false }, "Create an icon") {
        PlaitTonalButton({
            creating = false
            query = ""
            addPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }, Modifier.fillMaxWidth()) { Text("Use a photo") }
        PlaitTonalButton({ creating = false; jellyMaker = true }, Modifier.fillMaxWidth()) {
            Text("Jelly icon or PNG set")
        }
    }

    val labels = remember(apps) { apps.associate { it.pkg to it.label } }
    val search = query.trim()
    val visible = entries.filter { e ->
        search.isEmpty() || e.label.contains(search, true) || labels[e.pkg]?.contains(search, true) == true
    }
    val selectable = visible.filter { it.pkg.isNotEmpty() }
    val allOn = selectable.isNotEmpty() && selectable.all { it.checked }
    val n = entries.count { it.checked && it.pkg.isNotEmpty() }
    val mixed = entries.count { it.mixed }
    val shapeName = IconMaker.SHAPES.first { it.first == shape }.second
    val summary = listOfNotNull(look.label,
        shapeName.takeUnless { look == IconMaker.Look.JELLY && finish.background == Backdrop.NONE },
        seed?.let { "#%06X".format(it and 0xffffff) } ?: "Monet"
    ).joinToString(" · ")

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { styleOpen = true }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PlaitIcon(PlaitIcon.Tune, null)
            Column(Modifier.weight(1f)) {
                Text("Set style", style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PlaitTextButton(if (mixed == 0) "Mix & match" else "Mixed ($mixed)", { mixOpen = true })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PlaitSearchField(query, { query = it }, "Search apps") }
            PlaitIconButton(PlaitIcon.Add, "Create an icon", { creating = true })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (n == 0) "Choose apps" else "$n selected", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            PlaitTextButton(when {
                query.isBlank() -> if (allOn) "Clear all" else "Select all"
                allOn -> "Clear matches"
                else -> "Select matches"
            }, { selectable.forEach { it.checked = !allOn } }, enabled = selectable.isNotEmpty())
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (visible.isEmpty() && query.isNotBlank()) item {
                Text("No matching apps", Modifier.fillMaxWidth().padding(20.dp), textAlign = TextAlign.Center)
            }
            items(visible, key = { System.identityHashCode(it) }) { e ->
                val name = labels[e.pkg] ?: e.pkg.ifEmpty { "Choose an app" }
                val details = listOfNotNull(
                    if (!e.showLabel) "No label" else e.label.takeIf { it.isNotBlank() && it != name },
                    if (e.mixed) "Custom style" else null
                ).joinToString(" · ")
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(if (e.checked) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .toggleable(e.checked, role = Role.Checkbox) { if (e.pkg.isEmpty()) binding = e else e.checked = it }
                    .padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlaitCheckbox(e.checked, null)
                    EntryPreview(e, styleOf(e), Modifier.size(56.dp).clickable(onClickLabel = "Edit $name") { editing = e })
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PlaitIconButton(PlaitIcon.Edit, "Edit $name", { editing = e })
                }
            }
        }
        Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            PlaitBottomStrip {
                PlaitTonalButton({ packSheet = true }, Modifier.weight(1f)) { Text("Pack all apps") }
                PlaitFilledButton({ placing = true }, Modifier.weight(1.4f), enabled = n > 0 && queue.isEmpty()) {
                    Text(when {
                        queue.isNotEmpty() -> "Adding… ${queue.size} left"
                        n == 0 -> "Place icons"
                        n == 1 -> "Place 1 icon"
                        else -> "Place $n icons"
                    })
                }
            }
        }
    }
}

@Composable
private fun EntryPreview(entry: IconEntry, style: IconMaker.Style, modifier: Modifier) {
    val ctx = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, entry.pkg, entry.src, style) {
        value = withContext(Dispatchers.Default) { renderEntry(ctx, entry, style, 192) }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
    }
}

@Composable
private fun StyleChoices(labels: List<String>, selected: Int, choose: (Int) -> Unit) {
    ChoiceGrid(labels, { it == selected }, choose)
}

/** The patterns drawn for Widget Forge (gingham, polka dots, hearts, glitter...) and "My picture", as small tiles to choose a background from. */
@Composable
private fun PatternRow(selected: String, choose: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val patterns = remember { (ctx.assets.list("wallpapers") ?: emptyArray()).filter { it.startsWith("forge_") }.sorted().map { "asset:wallpapers/$it" } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { Photos.import(ctx, uri) }?.let(choose) }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PlaitFilterChip("My picture", selected.isNotEmpty() && !selected.startsWith("asset:"), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        patterns.forEach { path ->
            val bmp by produceState<Bitmap?>(null, path) { value = withContext(Dispatchers.IO) { app.plait.forge.engine.render.Assets.photo(path, 120, ctx) } }
            Box(Modifier.size(52.dp).clip(MaterialTheme.shapes.medium).clickable { choose(path) }
                .then(if (path == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier)) {
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
            }
        }
    }
}

@Composable
private fun ChoiceGrid(labels: List<String>, selected: (Int) -> Boolean, choose: (Int) -> Unit) {
    labels.indices.chunked(3).forEach { indices ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            indices.forEach { i ->
                PlaitFilterChip(labels[i], selected(i), { choose(i) }, Modifier.weight(1f))
            }
            repeat(3 - indices.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Swatches(selected: (Int) -> Boolean, choose: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        SEEDS.forEach { c ->
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                .toggleable(selected(c), role = Role.Checkbox) { choose(c) }
                .semantics { contentDescription = "#%06X".format(c and 0xffffff) }, contentAlignment = Alignment.Center) {
                if (selected(c)) Text("✓", color = Color.White)
            }
        }
    }
}

@Composable
private fun EditIconSheet(e: IconEntry, styleOf: (IconEntry) -> IconMaker.Style, onDismiss: () -> Unit, onRemove: () -> Unit, onBind: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var glyphs by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    if (glyphs) IconPickerSheet({ glyphs = false }, startTab = (e.src as? IconSrc.Glyph)?.id?.substringBefore(':'), showApps = false) {
        e.src = IconSrc.Glyph(it)
        glyphs = false
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { Photos.import(ctx, uri) }?.let { e.src = IconSrc.Photo(it) } }
    }
    val app = remember(e.pkg) {
        runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(e.pkg, 0)).toString() }.getOrNull()
    }
    PlaitSheet(onDismiss, "Edit icon") {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            EntryPreview(e, styleOf(e), Modifier.size(96.dp))
            if (e.showLabel) Text(e.label, style = MaterialTheme.typography.labelMedium)
        }
        PlaitSegmented(listOf("Picture", "Style", "Details"), tab, { tab = it })
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                0 -> {
                    PlaitSegmented(listOf("App icon", "Glyph", "Photo"), when (e.src) {
                        IconSrc.App -> 0
                        is IconSrc.Glyph -> 1
                        is IconSrc.Photo -> 2
                    }, { i ->
                        when (i) {
                            0 -> e.src = IconSrc.App
                            1 -> glyphs = true
                            else -> pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    })
                    (e.src as? IconSrc.Photo)?.let { ph ->
                        SliderRow("Zoom", ph.zoom, 1f..3f, { e.src = ph.copy(zoom = it) }) { "%.1fx".format(it) }
                        SliderRow("Left / right", ph.dx, -1f..1f, { e.src = ph.copy(dx = it) }) { "" }
                        SliderRow("Up / down", ph.dy, -1f..1f, { e.src = ph.copy(dy = it) }) { "" }
                    }
                }
                1 -> {
                    if (e.src !is IconSrc.Photo) {
                        Text("Look", style = MaterialTheme.typography.labelLarge)
                        StyleChoices(IconMaker.Look.entries.map { it.label }, e.look?.ordinal ?: -1) {
                            val look = IconMaker.Look.entries[it]
                            e.look = look.takeUnless { it == e.look }
                        }
                    }
                    if (e.src !is IconSrc.Photo) {
                        // the two halves of an icon, picked separately: any background with any glyph
                        Text("Background", style = MaterialTheme.typography.labelLarge)
                        StyleChoices(Bg.entries.map { it.label }, e.bg?.ordinal ?: -1) { val b = Bg.entries[it]; e.bg = b.takeUnless { x -> x == e.bg } }
                        if (e.bg == Bg.PATTERN) PatternRow(e.pattern.orEmpty()) { e.pattern = it }
                        Text("Glyph finish", style = MaterialTheme.typography.labelLarge)
                        StyleChoices(Finish.entries.map { it.label }, e.finish?.ordinal ?: -1) { val f = Finish.entries[it]; e.finish = f.takeUnless { x -> x == e.finish } }
                    }
                    Text("Shape", style = MaterialTheme.typography.labelLarge)
                    StyleChoices(IconMaker.SHAPES.map { it.second }, IconMaker.SHAPES.indexOfFirst { it.first == e.shape }) {
                        val shape = IconMaker.SHAPES[it].first
                        e.shape = shape.takeUnless { it == e.shape }
                    }
                    if (e.src !is IconSrc.Photo) Swatches({ e.color == it }) { c -> e.color = c.takeUnless { it == e.color } }
                    PlaitTextButton("Use set style", { e.resetMix() }, Modifier.fillMaxWidth(), enabled = e.mixed)
                }
                else -> {
                    PlaitTonalButton(onBind, Modifier.fillMaxWidth()) { Text(app?.let { "Opens $it · Change" } ?: "Choose app") }
                    PlaitSwitchRow("Show label", e.showLabel) { e.showLabel = it }
                    if (e.showLabel) PlaitTextField(e.label, { e.label = it.take(20) }, "Label")
                    PlaitTextButton("Remove from list", onRemove, Modifier.fillMaxWidth())
                }
            }
        }
        PlaitFilledButton(onDismiss, Modifier.fillMaxWidth()) { Text("Done") }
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
private fun MixSheet(entries: List<IconEntry>, onDismiss: () -> Unit) {
    var shapes by remember { mutableStateOf(setOf(ShapeKind.RECT, ShapeKind.ELLIPSE, ShapeKind.SCALLOP)) }
    var looks by remember { mutableStateOf(setOf(IconMaker.Look.JELLY, IconMaker.Look.GLYPH)) }
    var colours by remember { mutableStateOf(SEEDS.take(4).toSet()) }
    var round by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    // backgrounds and glyph finishes may be left empty: then each icon keeps what it has
    var bgs by remember { mutableStateOf(emptySet<Bg>()) }
    var finishes by remember { mutableStateOf(emptySet<Finish>()) }
    var shuffleGlyphs by remember { mutableStateOf(false) }
    var pool by remember { mutableIntStateOf(0) }
    val targets = entries.filter { it.pkg.isNotEmpty() && it.checked }.ifEmpty { entries.filter { it.pkg.isNotEmpty() } }
    fun <T> toggle(set: Set<T>, v: T) = if (v in set) (set - v).takeIf { it.isNotEmpty() } ?: set else set + v
    PlaitScrollSheet(onDismiss, "Mix & match") {
        val cycle = IconMix.combinations(shapes, looks, colours)
        val choices = IconMaker.Look.entries.filter { it != IconMaker.Look.ORIGINAL }
        val targetLabel = if (targets.any { it.checked }) "${targets.size} selected" else "all ${targets.size}"
        Text("${cycle.size} ${if (cycle.size == 1) "combination" else "combinations"} for $targetLabel ${if (targets.size == 1) "icon" else "icons"}", style = MaterialTheme.typography.bodyMedium)
        Text("Shapes", style = MaterialTheme.typography.labelLarge)
        ChoiceGrid(IconMaker.SHAPES.map { it.second }, { IconMaker.SHAPES[it].first in shapes }) {
            shapes = toggle(shapes, IconMaker.SHAPES[it].first)
        }
        Text("Looks", style = MaterialTheme.typography.labelLarge)
        ChoiceGrid(choices.map { it.label }, { choices[it] in looks }) { looks = toggle(looks, choices[it]) }
        Text("Backgrounds (any glyph on any background)", style = MaterialTheme.typography.labelLarge)
        ChoiceGrid(Bg.entries.map { it.label }, { Bg.entries[it] in bgs }) { val b = Bg.entries[it]; bgs = if (b in bgs) bgs - b else bgs + b }
        Text("Glyph finishes", style = MaterialTheme.typography.labelLarge)
        ChoiceGrid(Finish.entries.map { it.label }, { Finish.entries[it] in finishes }) { val f = Finish.entries[it]; finishes = if (f in finishes) finishes - f else finishes + f }
        Text("Colours", style = MaterialTheme.typography.labelLarge)
        Swatches({ it in colours }) { colours = toggle(colours, it) }
        PlaitSwitchRow("Shuffle the glyphs too", shuffleGlyphs) { shuffleGlyphs = it }
        if (shuffleGlyphs) StyleChoices(listOf("Every set", "Emoji", "Outline sets", "Solid sets"), pool) { pool = it }
        PlaitSwitchRow("Apply in order", round) { round = it }
        PlaitFilledButton({
            val order = if (round) cycle else cycle.shuffled()
            targets.forEachIndexed { i, e ->
                val mix = order[i % order.size]
                e.shape = mix.shape
                e.look = mix.look
                e.color = mix.color
                if (bgs.isNotEmpty()) e.bg = bgs.toList().let { if (round) it[i % it.size] else it.random() }
                if (finishes.isNotEmpty()) e.finish = finishes.toList().let { if (round) it[i % it.size] else it.random() }
                if (e.bg == Bg.PATTERN) { val pats = (ctx.assets.list("wallpapers") ?: emptyArray()).filter { it.startsWith("forge_") }; if (pats.isNotEmpty()) e.pattern = "asset:wallpapers/" + pats.random() }
                if (shuffleGlyphs) randomGlyph(ctx, pool)?.let { e.src = IconSrc.Glyph(it) }
            }
            onDismiss()
        }, Modifier.fillMaxWidth()) { Text(if (round) "Apply in order" else "Shuffle") }
        PlaitTextButton("Reset all individual styles", { entries.forEach { it.resetMix() }; onDismiss() }, Modifier.fillMaxWidth())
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
    val packIcon = IconMaker.renderGlyph(ctx, IconPack.GLYPH, style, 192, IconPack.PKG.hashCode() and Int.MAX_VALUE)
    IconPack.assemble(ctx, items, packIcon, fill(style.tile), fill(android.graphics.Color.WHITE), 0.62f, raw)
    IconPack.sign(raw, signed); signed
}.onFailure { android.util.Log.e("IconPack", "build failed", it) }.getOrNull()

/** The icon style a theme kit asks for: its own recipe (background, glyph finish, shape) when it has one, else the older tile or jelly look, in the kit's accent colour. */
internal fun kitIconStyle(ctx: Context, kit: Kit): IconMaker.Style {
    val accent = kit.accent
    val r = kit.recipe
    if (r != null) {
        val base = buildStyle(ctx, accent.takeIf { it != 0 }, r.shape, IconMaker.Look.CUSTOM, Monet.isDark(ctx), 1f, JellyStyle(), r.asRecipe)
        return IconMaker.Style(base.shape, base.look, base.tile, base.glyph, base.boldTile, base.boldGlyph, listOf(accent), base.scale, base.finish, base.recipe)
    }
    val kind = kit.icons
    val jelly = kind == "jelly" || kind == "tile"
    // on a real home screen (a busy photo, small icons) a bare glyph is hard to read, so a pack always gets a glossy tile behind the glyph
    val finish = JellyStyle(true, app.plait.forge.engine.icons.Backdrop.JELLY, pale = true)
    val base = buildStyle(ctx, accent.takeIf { it != 0 }, ShapeKind.RECT, if (jelly) IconMaker.Look.JELLY else IconMaker.Look.GLYPH, Monet.isDark(ctx), 1f, finish)
    // one colour, the kit's own accent, as the theme's preview shows it (not three tones of it)
    return if (jelly && accent != 0) IconMaker.Style(base.shape, base.look, base.tile, base.glyph, base.boldTile, base.boldGlyph, listOf(accent), base.scale, base.finish) else base
}

/** An everyday glyph (heart, camera, cake...) from the chosen pool of icon sets, or any emoji. */
private fun randomGlyph(ctx: Context, pool: Int): String? {
    val ids = when (pool) { 1 -> listOf(app.plait.forge.engine.icons.Icons.EMOJI); 2 -> app.plait.forge.engine.icons.Icons.SET_IDS.filter { "fill" !in it && "solid" !in it }
        3 -> app.plait.forge.engine.icons.Icons.SET_IDS.filter { "fill" in it || "solid" in it }; else -> app.plait.forge.engine.icons.Icons.SET_IDS + app.plait.forge.engine.icons.Icons.EMOJI }
    repeat(6) {
        val id = ids.random(); val set = app.plait.forge.engine.icons.Icons.set(ctx, id) ?: return@repeat
        val names = if (id == app.plait.forge.engine.icons.Icons.EMOJI) set.names else set.names.filter { n -> n.removeSuffix("-fill").removeSuffix("_fill").replace('_', '-') in POPULAR }.ifEmpty { set.names }
        names.randomOrNull()?.let { return "$id:$it" }
    }
    return null
}
