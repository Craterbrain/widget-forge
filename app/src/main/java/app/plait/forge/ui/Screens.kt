package app.plait.forge.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.*
import app.plait.forge.engine.Forge
import app.plait.forge.engine.Library
import app.plait.forge.engine.kwgt.KwgtImport
import app.plait.forge.engine.pack.Pack
import app.plait.forge.engine.icons.Icons
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.spec.*
import app.plait.forge.engine.theme.ColorSource
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.ThemeSettings
import app.plait.forge.engine.theme.Theming
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What an import brought in, whatever it was: a pack from a friend or a KWGT widget. */
private class Imported(val name: String, val layers: Int, val notes: List<KwgtImport.Note>, val kind: String)

private sealed interface Screen {
    data object Home : Screen
    data class Detail(val templateId: String, val start: Instance?) : Screen
    data class Edit(val template: Template, val keepPalette: Boolean = false) : Screen
    data object Credits : Screen
    data class KitView(val id: String) : Screen
}

/**
 * The whole app. [widgetId] is set when the launcher asked for a design for a new widget ([configuring]) or the person
 * tapped a placed widget; then "Add to home screen" becomes "Use this" / "Save".
 */
@Composable
fun ForgeApp(widgetId: Int?, configuring: Boolean, onDone: () -> Unit, importUri: android.net.Uri? = null, onImportUsed: () -> Unit = {}) {
    val ctx = LocalContext.current
    val lib = remember { Library(ctx) }
    val store = remember { WidgetStore(ctx) }
    var screen by remember {
        mutableStateOf<Screen>(
            if (widgetId != null && !configuring) store.get(widgetId)?.let { Screen.Detail(it.template, it) } ?: Screen.Home else Screen.Home,
        )
    }
    var mineVersion by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<Imported?>(null) }
    var reportId by remember { mutableStateOf<String?>(null) }
    fun doImport(uri: android.net.Uri) = scope.launch {
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                if (Pack.looksLikePack(bytes)) Forge.shared(ctx).readPack(bytes).let { d ->
                    val r = d.value ?: throw Pack.Failure(d.message ?: "That isn't a Widget Forge pack.")
                    Imported(r.template.name, r.template.layers.size, d.warnings.map { KwgtImport.Note(KwgtImport.Level.APPROXIMATED, it.text) }, "pack") to lib.saveImported(r)
                } else KwgtImport.import(bytes, hasIcon = { Icons.exists(ctx, it) }).let { r ->
                    Imported(r.template.name, r.template.layers.size, r.notes, "KWGT widget") to lib.saveImported(r)
                }
            }
        }
        r.onSuccess { (res, id) -> mineVersion++; report = res; reportId = id }
            .onFailure { Toast.makeText(ctx, (it as? KwgtImport.Failure)?.message ?: (it as? Pack.Failure)?.message ?: "That file couldn't be imported", Toast.LENGTH_LONG).show() }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) doImport(uri) }
    // a link to a file is used once: otherwise opening the app again (or turning the phone) would import it again
    LaunchedEffect(importUri) { if (importUri != null) { doImport(importUri); onImportUsed() } }

    report?.let { r -> ImportReport(r) { report = null; reportId?.let { screen = Screen.Detail(it, null) } } }
    when (val s = screen) {
        Screen.Home -> {
            BackHandler(enabled = widgetId != null) { onDone() }
            HomeScreen(lib, mineVersion, onOpen = { screen = Screen.Detail(it, null) }, onKit = { screen = Screen.KitView(it) }, onNew = {
                screen = Screen.Edit(Starter.blank(lib.builtIn()))
            }, onDraft = { screen = Screen.Edit(it, keepPalette = true) }, onImport = { importer.launch(arrayOf("*/*")) }, onCredits = { screen = Screen.Credits }, onAdded = { mineVersion++ })
        }
        is Screen.Detail -> {
            val t = remember(s.templateId, mineVersion) { lib.get(s.templateId) }
            if (t == null) { screen = Screen.Home; return }
            BackHandler { if (widgetId != null && !configuring) onDone() else screen = Screen.Home }
            DetailScreen(
                t, s.start, mode = when { widgetId == null -> Mode.PIN; configuring -> Mode.USE; else -> Mode.SAVE },
                onBack = { if (widgetId != null && !configuring) onDone() else screen = Screen.Home },
                onCommit = { inst ->
                    if (widgetId != null) { store.put(widgetId, inst); onDone() } else pin(ctx, t, inst)
                },
                onEdit = { themed -> screen = Screen.Edit(themed) },
            )
        }
        is Screen.KitView -> {
            val k = remember(s.id) { Kits.get(ctx, s.id) }
            BackHandler { screen = Screen.Home }
            if (k == null) screen = Screen.Home else KitDetailScreen(k, lib, onBack = { screen = Screen.Home }, onIcons = { HomeNav.icons = true; screen = Screen.Home })
        }
        Screen.Credits -> {
            BackHandler { screen = Screen.Home }
            CreditsScreen(onBack = { screen = Screen.Home })
        }
        is Screen.Edit -> {
            BackHandler { screen = Screen.Home }
            EditorScreen(
                s.template, onClose = { screen = Screen.Home },
                onSave = { saved ->
                    val id = lib.save(saved)
                    mineVersion++
                    screen = Screen.Detail(id, if (s.keepPalette) Instance(id, null, emptyMap()) else null)
                },
            )
        }
    }
}

/** Share a design as a `.forge` pack: one file a friend can open with Widget Forge. Their own photos never go in it. */
private fun sharePack(ctx: Context, t: Template) {
    runCatching {
        val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = java.io.File(dir, Pack.fileName(t.name)); f.writeBytes(Pack.export(t))
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType(Pack.MIME).putExtra(android.content.Intent.EXTRA_STREAM, uri)
            .putExtra(android.content.Intent.EXTRA_SUBJECT, t.name).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = android.content.Intent.createChooser(send, "Share “${t.name}”")
        if (ctx !is android.app.Activity) chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
    }.onFailure { Toast.makeText(ctx, "That design couldn't be shared", Toast.LENGTH_LONG).show() }
}

/** Where the app's and the widgets' colors come from: the wallpaper, or a color of the person's own. */
@Composable
private fun ColorSettings(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val v = ForgeTheme.version
    val s = remember(v) { ThemeSettings(ctx) }
    var pick by remember { mutableStateOf(false) }
    var applied by remember { mutableStateOf(false) }
    PlaitScrollSheet(onDismiss, "Colors") {
        Text("The app and every “Monet” widget use these colors.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PlaitSegmented(listOf("Own colors", "Wallpaper", "My color"), s.source.ordinal, { i ->
            ForgeTheme.change(ctx) { it.source = ColorSource.entries[i] }
        })
        val tones = Theming.tones(ctx, Monet.WALLPAPER, s) ?: Monet.system(ctx)
        if (s.source != ColorSource.OFF) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
                listOf(95f, 85f, 70f, 50f, 30f, 15f).forEach { tone -> Box(Modifier.weight(1f).height(36.dp).background(Color(tones.at(Monet.A1, tone)))) }
            }
        }
        if (s.source == ColorSource.CUSTOM) PlaitTonalButton({ pick = true }, Modifier.fillMaxWidth()) { Text("Choose my color") }
        if (pick) PaletteSheet(s.seed, { pick = false }) { c -> ForgeTheme.change(ctx) { it.seed = c } }
        PlaitFilledButton({
            val store = WidgetStore(ctx)
            Widgets.ids(ctx).forEach { id -> store.get(id)?.let { store.put(id, it.copy(colorway = Monet.WALLPAPER)) } }
            Widgets.updateAll(ctx); Redraw.schedule(ctx); applied = true
        }, Modifier.fillMaxWidth()) { Text(if (applied) "Done" else "Use Monet on all my widgets") }
    }
}

@Composable
private fun ImportReport(r: Imported, onOpen: () -> Unit) {
    PlaitScrollSheet(onOpen, "Imported “${r.name}”") {
        val skipped = r.notes.filter { it.level == KwgtImport.Level.SKIPPED }
        Text("${r.layers} layers came across." + if (skipped.isEmpty() && r.notes.isEmpty()) " Nothing was left out." else "", style = MaterialTheme.typography.bodyLarge)
        if (r.notes.isNotEmpty()) {
            Text("What changed", style = MaterialTheme.typography.titleSmall)
            r.notes.forEach { n ->
                Text((if (n.level == KwgtImport.Level.SKIPPED) "Left out: " else "Approximate: ") + n.text + if (n.count > 1) " (${n.count}×)" else "",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PlaitFilledButton(onOpen, Modifier.fillMaxWidth()) { Text("Open it") }
    }
}

private fun pin(ctx: Context, t: Template, inst: Instance) {
    val mgr = AppWidgetManager.getInstance(ctx)
    if (!mgr.isRequestPinAppWidgetSupported) {
        Toast.makeText(ctx, "Your launcher can't add widgets from here. Long-press the home screen, Widgets, Widget Forge.", Toast.LENGTH_LONG).show()
        return
    }
    WidgetStore(ctx).setPending(inst)
    val cls = when (t.size) { WidgetSize.MEDIUM -> MediumWidget::class.java; WidgetSize.LARGE -> LargeWidget::class.java; else -> SmallWidget::class.java }
    mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null)
}

private val CATEGORIES = listOf("All", "Clocks", "Photos", "Search", "Stickers", "Art", "Icons", "Data", "Dates", "Countdown", "Notes", "Battery", "Tools", "Animated", "Voice", "YouTube", "Community")

/** The three places: Explore (themes, widgets, icons, wallpapers to browse), Create (make something), Mine (your things, settings, help). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(lib: Library, mineVersion: Int, onOpen: (String) -> Unit, onKit: (String) -> Unit, onNew: () -> Unit, onDraft: (Template) -> Unit, onImport: () -> Unit, onCredits: () -> Unit, onAdded: () -> Unit) {
    val ctx = LocalContext.current
    var settings by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }       // 0 Explore, 1 Create, 2 Mine
    var section by rememberSaveable { mutableIntStateOf(0) }   // Explore: 0 Themes, 1 Widgets, 2 Icons, 3 Wallpapers
    var showColors by rememberSaveable { mutableStateOf(true) } // the color row under Widgets; tapping the Widgets chip again hides or shows it
    // "Set the icons one by one" on a theme page lands here, on the Icons tab
    LaunchedEffect(HomeNav.icons) { if (HomeNav.icons) { tab = 0; section = 2; HomeNav.icons = false } }
    if (settings) ColorSettings(onDismiss = { settings = false })
    if (help) HelpSheet { help = false }
    // Scrolling down tucks everything away but the title bar and the categories; scrolling up brings it back.
    var chrome by remember { mutableStateOf(true) }
    LaunchedEffect(tab, section) { chrome = true }
    val hideOnScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (available.y < -12f) chrome = false else if (available.y > 12f) chrome = true
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    Scaffold(
        topBar = { PlaitAppBar("Widget Forge", root = true, actions = {
            PlaitIconButton(PlaitIcon.Info, "About and credits", onCredits)
        }) },
        bottomBar = {
            androidx.compose.animation.AnimatedVisibility(chrome, enter = androidx.compose.animation.expandVertically(), exit = androidx.compose.animation.shrinkVertically()) {
                PlaitNavigationBar {
                    PlaitNavItem(tab == 0, { tab = 0 }, PlaitIcon.Widgets, "Explore")
                    PlaitNavItem(tab == 1, { tab = 1 }, PlaitIcon.Add, "Create")
                    PlaitNavItem(tab == 2, { tab = 2 }, PlaitIcon.Favorite, "Mine")
                }
            }
        },
    ) { pad ->
      androidx.compose.runtime.CompositionLocalProvider(LocalChrome provides chrome, LocalShowChrome provides { chrome = true }) {
        Column(Modifier.padding(pad).nestedScroll(hideOnScroll)) {
            when (tab) {
                0 -> {
                    androidx.compose.animation.AnimatedVisibility(chrome && section != 2, enter = androidx.compose.animation.expandVertically(), exit = androidx.compose.animation.shrinkVertically()) {
                        Column { LauncherBar(onHelp = { help = true }); MusicAccessBar(lib); UpdateBar() }
                    }
                    androidx.compose.animation.AnimatedVisibility(chrome, enter = androidx.compose.animation.expandVertically(), exit = androidx.compose.animation.shrinkVertically()) { PlaitChipStrip(40.dp) { listOf("Themes", "Widgets", "Icons", "Wallpapers").forEachIndexed { i, n -> PlaitStripChip(if (i == 1 && section == 1) (if (showColors) "Widgets ●" else "Widgets ○") else n, section == i) { if (i == 1 && section == 1) showColors = !showColors else section = i } } } }
                    when (section) {
                        0 -> KitsScreen(lib, onKit)
                        1 -> WidgetsFeed(lib, showColors, onOpen, onAdded)
                        2 -> IconChangerScreen()
                        else -> WallpapersScreen()
                    }
                }
                1 -> CreateScreen(lib, onOpen, onNew, onDraft)
                else -> MineScreen(lib, mineVersion, onOpen, onNew, onImport, onHelp = { help = true }, onColors = { settings = true }, onCredits = onCredits)
            }
        }
      }
    }
}

/** False while the person scrolls down a feed: the search box, color strip and other extras fold away, leaving the categories and the list. */
val LocalChrome = androidx.compose.runtime.compositionLocalOf { true }
/** Brings the folded-away search and tabs back (a feed calls it when its search or category changes, so a short list never strands the person without the search box). */
val LocalShowChrome = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/**
 * A bar when a widget on the home screen shows what is playing (album art, a spinning record) but Android has not been told this app may read it.
 * Music is only visible to apps with notification access; nothing in the notifications is read, only the media session.
 */
@Composable
private fun MusicAccessBar(lib: Library) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { tick++ }
    val uses = remember(tick) { Widgets.ids(ctx).any { id -> WidgetStore(ctx).get(id)?.let { inst -> lib.get(inst.template)?.let { t -> app.plait.forge.engine.data.DataSources.byId("music") in app.plait.forge.engine.data.DataSources.needed(t) } } == true } }
    val on = tick >= 0 && androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    if (!uses || on) return
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer).clickable {
        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, MusicListener::class.java).flattenToString()).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Your music widget can't see what's playing yet. Tap to allow notification access for Widget Forge.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
        Text("If the switch is grayed out: Settings → Apps → Widget Forge → ⋮ → Allow restricted settings, then try again.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = .8f))
    }
}

/** The update check on app open: at most once every six hours (and only if the person has not switched it off on the About screen); a bar offers the new version once. */
object UpdateCheck {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)
    fun auto(ctx: Context) = prefs(ctx).getBoolean("auto", true)
    fun setAuto(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("auto", on).apply()
    fun dismiss(ctx: Context, version: String) = prefs(ctx).edit().putString("dismissed", version).apply()
    /** The newer release to tell the person about, or null. Asks GitHub only when it is time to. Blocking. */
    fun newer(ctx: Context, current: String): app.plait.forge.engine.data.Updates.Release? {
        val p = prefs(ctx)
        if (auto(ctx) && System.currentTimeMillis() - p.getLong("last", 0L) > 6 * 3_600_000L) {
            p.edit().putLong("last", System.currentTimeMillis()).apply()
            app.plait.forge.engine.data.Updates.latest()?.let { p.edit().putString("latest", it.version).putString("page", it.page).putString("notes", it.notes).apply() }
        }
        val v = p.getString("latest", null) ?: return null
        if (!app.plait.forge.engine.data.Updates.isNewer(v, current) || p.getString("dismissed", null) == v) return null
        return app.plait.forge.engine.data.Updates.Release(v, p.getString("page", null) ?: app.plait.forge.engine.data.Updates.RELEASES_PAGE, p.getString("notes", "") ?: "")
    }
}

@Composable
private fun UpdateBar() {
    val ctx = LocalContext.current
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val current = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty() }
    var found by remember { mutableStateOf<app.plait.forge.engine.data.Updates.Release?>(null) }
    LaunchedEffect(Unit) { found = withContext(Dispatchers.IO) { UpdateCheck.newer(ctx, current) } }
    val r = found ?: return
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Widget Forge ${r.version} is out.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        PlaitTextButton("Get it", { uri.openUri(r.page) })
        PlaitTextButton("Not now", { UpdateCheck.dismiss(ctx, r.version); found = null })
    }
}

/** A gray bar when this phone's launcher cannot take widgets or shortcuts from an app, with the way out. */
@Composable
private fun LauncherBar(onHelp: () -> Unit) {
    val ctx = LocalContext.current
    var hidden by rememberSaveable { mutableStateOf(false) }
    val problem = remember {
        val widgets = AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported
        val shortcuts = ctx.getSystemService(android.content.pm.ShortcutManager::class.java)?.isRequestPinShortcutSupported == true
        when { !widgets && !shortcuts -> "Your home app can't add widgets or icons from here."; !widgets -> "Your home app can't add widgets from here."; !shortcuts -> "Your home app can't add icon shortcuts from here."; else -> null }
    }
    if (problem == null || hidden) return
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$problem Tap for what to do.", Modifier.weight(1f).clickable { onHelp() }, style = MaterialTheme.typography.bodySmall)
        Text("Hide", Modifier.clickable { hidden = true }.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}


/** What colors the widget previews are shown in, kept so Detail, Create and Mine follow: `default` (Monet if switched on), `original`, a colorway name, or `seed:#rrggbb`. */
object BrowseColor {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("browse", Context.MODE_PRIVATE)
    fun choice(ctx: Context): String = prefs(ctx).getString("way", "default")!!
    fun set(ctx: Context, v: String) = prefs(ctx).edit().putString("way", v).apply()
    fun resolve(ctx: Context, choice: String = choice(ctx)): String? = when (choice) { "default" -> ThemeSettings(ctx).defaultColorway; "original" -> null; else -> choice }
}

/** Every widget design, by kind, in the colors chosen on the strip (every preview changes at once). */
@Composable
private fun WidgetsFeed(lib: Library, showColors: Boolean, onOpen: (String) -> Unit, onAdded: () -> Unit) {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    var choice by remember { mutableStateOf(BrowseColor.choice(ctx)) }
    val way = remember(choice, themeVersion) { BrowseColor.resolve(ctx, choice) }
    var category by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    val builtIn = remember { lib.builtIn() }
    val showChrome = LocalShowChrome.current
    LaunchedEffect(query, category) { showChrome() }
    Column {
        androidx.compose.animation.AnimatedVisibility(LocalChrome.current, enter = androidx.compose.animation.expandVertically(), exit = androidx.compose.animation.shrinkVertically()) {
            Column {
                SearchField(query, { query = it }, "Search ${builtIn.size} widgets: cherry, clock, cat…")
                if (showColors) ColorStrip(builtIn.firstOrNull(), choice) { choice = it; BrowseColor.set(ctx, it) }
            }
        }
        if (query.isBlank()) PlaitChipStrip(40.dp) { CATEGORIES.forEach { PlaitStripChip(it, category == it) { category = it } } }
        if (category == "Community" && query.isBlank()) { CommunityScreen(lib, onAdded = onAdded); return@Column }
        val q = query.trim().lowercase()
        val shown = if (q.isEmpty()) builtIn.filter { category == "All" || it.category == category }
            else builtIn.filter { q in it.name.lowercase() || q in it.id.lowercase().replace('_', ' ') || q in it.category.lowercase() || it.layers.any { l -> l is Layer.Icon && q in l.icon.lowercase() } }
        if (shown.isEmpty()) Text("Nothing called “$query”. Try a color, an animal or a mood.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        DesignGrid(shown, way, onOpen)
    }
}

/** One tap re-colors every widget preview: the phone's Monet colors, each design's own, one of the ten colorways, or a color of your own. */
@Composable
private fun ColorStrip(sample: Template?, choice: String, onChoose: (String) -> Unit) {
    val ctx = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    if (picking) PaletteSheet(ThemeSettings(ctx).seed, { picking = false }) { onChoose(Monet.seedId(it)) }
    val monet = remember { Theming.tones(ctx, Monet.WALLPAPER, ThemeSettings(ctx)) ?: Monet.system(ctx) }
    val monetSwatch = mapOf("bg1" to monet.at(Monet.A1, 95f), "bg2" to monet.at(Monet.A1, 82f), "accent" to monet.at(Monet.A1, 48f))
    val seeded = choice.startsWith(Monet.SEED_PREFIX)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Swatch(if (ThemeSettings(ctx).source == ColorSource.OFF) "Default" else "Monet", monetSwatch, choice == "default") { onChoose("default") }
        Swatch("Original", mapOf("bg1" to 0xFFEDEDF2.toInt(), "bg2" to 0xFF9A9AA8.toInt(), "accent" to 0xFF55556A.toInt()), choice == "original") { onChoose("original") }
        sample?.colorways?.forEach { (name, c) -> Swatch(name, sample.palette + c, choice == name) { onChoose(name) } }
        Swatch("Pick…", mapOf("bg1" to 0xFFFFE3EC.toInt(), "bg2" to 0xFFCBB6FF.toInt(), "accent" to (if (seeded) Monet.parseSeed(choice) ?: 0xFFFF4F86.toInt() else 0xFFFF4F86.toInt())), seeded) { picking = true }
    }
}

@Composable
private fun DesignGrid(list: List<Template>, way: String?, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    LazyVerticalGrid(
        GridCells.Fixed(2), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(list, key = { it.id }, span = { GridItemSpan(if (it.size == WidgetSize.SMALL) 1 else 2) }) { t ->
            Column(Modifier.clip(RoundedCornerShape(20.dp)).clickable { onOpen(t.id) }) {
                TemplatePreview(remember(t, way, themeVersion, Monet.isDark(ctx)) { Theming.apply(ctx, t, way) }, emptyMap(), Modifier.fillMaxWidth(), widthPx = if (t.size == WidgetSize.SMALL) 480 else 900)
                Spacer(Modifier.height(6.dp))
                Text(t.name, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** What do you want to make? A widget (pick a size, then a kind), an icon set, or a wallpaper. */
@Composable
private fun CreateScreen(lib: Library, onOpen: (String) -> Unit, onBlank: () -> Unit, onDraft: (Template) -> Unit) {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    val defaultWay = remember(themeVersion) { BrowseColor.resolve(ctx) }
    val builtIn = remember { lib.builtIn() }
    var open by rememberSaveable { mutableStateOf("") } // "", widget, icons, wall
    var size by rememberSaveable { mutableStateOf(WidgetSize.SMALL.name) }
    var kind by rememberSaveable { mutableStateOf("") }
    var jelly by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf(false) }
    var memo by remember { mutableStateOf(false) }
    if (jelly) JellyMakerSheet(null, app.plait.forge.engine.icons.JellyStyle()) { jelly = false }
    if (video) VideoWallpaperSheet { video = false }
    if (memo) LiveMemoSheet { memo = false }
    val sz = WidgetSize.valueOf(size)
    var ai by rememberSaveable { mutableStateOf(false) }
    if (ai) AiWidgetSheet(sz, { ai = false }, onDraft)
    val kinds = remember(sz) { builtIn.filter { it.size == sz }.map { it.category }.distinct() }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("What do you want to make?", style = MaterialTheme.typography.headlineSmall)
        CreateCard("Widget", "Clocks, photos, countdowns, notes, voice clips, animations, or your own from scratch.", open == "widget") { open = if (open == "widget") "" else "widget" }
        if (open == "widget") {
            Text("Size", style = MaterialTheme.typography.labelLarge)
            PlaitSegmented(listOf("Small", "Medium", "Large"), WidgetSize.entries.indexOf(sz).coerceAtLeast(0), { size = WidgetSize.entries[it].name; kind = "" })
            PlaitTonalButton(onBlank, Modifier.fillMaxWidth()) { Text("Start from a blank design") }
            PlaitFilledButton({ ai = true }, Modifier.fillMaxWidth()) { Text("Design with AI") }
            Text("Or start from a kind", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEach { k -> PlaitFilterChip(k, kind == k, { kind = if (kind == k) "" else k }) }
            }
            if (kind.isNotEmpty()) Box(Modifier.fillMaxWidth().height(520.dp)) { DesignGrid(builtIn.filter { it.size == sz && it.category == kind }, defaultWay, onOpen) }
        }
        CreateCard("Icon set", "Make jelly icons from any glyph, or restyle your apps' icons.", open == "icons") { open = if (open == "icons") "" else "icons" }
        if (open == "icons") {
            PlaitTonalButton({ jelly = true }, Modifier.fillMaxWidth()) { Text("Make a jelly icon, or a whole set") }
            Text("To restyle your apps: Explore, then Icons.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        CreateCard("Wallpaper", "A video that plays on your home screen, a note pill over every app, or photographs to set.", open == "wall") { open = if (open == "wall") "" else "wall" }
        if (open == "wall") {
            PlaitTonalButton({ video = true }, Modifier.fillMaxWidth()) { Text("Video wallpaper") }
            PlaitTonalButton({ memo = true }, Modifier.fillMaxWidth()) { Text("Live memo over every app") }
            Text("Still wallpapers and Unsplash: Explore, then Wallpapers.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CreateCard(title: String, text: String, open: Boolean, onClick: () -> Unit) =
    PlaitCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

/** Your designs, plus the things around them: colors, import, help, credits. */
@Composable
private fun MineScreen(lib: Library, mineVersion: Int, onOpen: (String) -> Unit, onNew: () -> Unit, onImport: () -> Unit, onHelp: () -> Unit, onColors: () -> Unit, onCredits: () -> Unit) {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    val defaultWay = remember(themeVersion) { BrowseColor.resolve(ctx) }
    val mine = remember(mineVersion) { lib.mine() }
    Column {
        PlaitChipStrip(40.dp) {
            PlaitStripNewChip("New design", onNew)
            PlaitStripNewChip("Import a KWGT widget or pack", onImport)
            PlaitStripChip("Colors", false, onColors)
            PlaitStripChip("Help", false, onHelp)
            PlaitStripChip("About", false, onCredits)
        }
        if (mine.isEmpty()) PlaitEmptyState(PlaitIcon.Palette, "Nothing here yet", text = "Make your own widget from scratch, or open any design and tap Customize.", action = "New design", onAction = onNew)
        else DesignGrid(mine, defaultWay, onOpen)
    }
}

/** Plain-words answers to the things that trip people up, in the app, with nothing to look up elsewhere. */
@Composable
private fun HelpSheet(onDismiss: () -> Unit) {
    PlaitScrollSheet(onDismiss, "Help") {
        listOf(
            "Why does Android ask me every time?" to "Apps cannot place widgets or icons on your home screen by themselves. Android asks you to confirm each one, so a theme kit with four widgets asks four times. Nothing is saved until you confirm.",
            "My home app can't add widgets from here" to "Some home apps (certain Xiaomi, Sony and LG ones) don't allow it. Long-press an empty spot on your home screen, choose Widgets, find Widget Forge and drag one out. Or switch to a home app like Lawnchair or Nova Launcher.",
            "Icons I made don't look like my other icons" to "New icons are placed next to your apps, not over them. Hide the originals by long-pressing them and choosing Remove (not Uninstall), so only the new ones show.",
            "What is the small badge on my icon?" to "That is Android marking a shortcut as coming from Widget Forge, and apps cannot remove it. Choose \"Icon widgets\" when you place icons and there is no badge. The trade-off: some home apps won't let a widget sit in the bottom dock.",
            "Can I change every icon at once?" to "Yes, with a home app that supports icon packs (Nova, Lawnchair, Niagara, Smart Launcher). Open a theme and tap Install the icons, or in Explore, Icons, tap Pack all apps: Widget Forge builds a pack and Android installs it. Then choose it in that home app's settings. The Pixel home app can't use packs.",
            "Do new icons show notification dots?" to "No. A replacement icon is only a picture that opens the app, so Android cannot put the app's notification dot on it.",
            "A widget shows an old photo or time" to "Open Widget Forge once: it refreshes every widget. If it still looks old, remove the widget and add it again.",
            "Is anything sent anywhere?" to "No account, no ads, no tracking. Only the things you turn on use the internet: weather for your city, a YouTube link you paste, Unsplash search with your own key, and the check for a new version of Widget Forge (switch it off in About).",
        ).forEach { (q, a) ->
            Text(q, style = MaterialTheme.typography.titleSmall)
            Text(a, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
        }
    }
}

enum class Mode { PIN, USE, SAVE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailScreen(t0: Template, start: Instance?, mode: Mode, onBack: () -> Unit, onCommit: (Instance) -> Unit, onEdit: (Template) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeVersion = ForgeTheme.version
    val settings = remember(themeVersion) { ThemeSettings(ctx) }
    var colorway by remember { mutableStateOf(if (start != null) start.colorway else BrowseColor.resolve(ctx)) }
    var customWay by remember { mutableStateOf(false) }
    val values = remember { mutableStateMapOf<String, String>().apply { start?.values?.let { putAll(it) } } }
    val t = remember(t0, colorway, themeVersion, Monet.isDark(ctx)) { Theming.apply(ctx, t0, colorway) }
    var picking by remember { mutableStateOf<String?>(null) }
    var dateFor by remember { mutableStateOf<Param?>(null) }
    var searching by remember { mutableStateOf<Param?>(null) }
    val pickMany = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(8)) { uris ->
        val target = picking; picking = null
        if (uris.isNotEmpty() && target != null) scope.launch {
            val paths = withContext(Dispatchers.IO) { uris.mapNotNull { Photos.import(ctx, it) } }
            if (paths.isNotEmpty()) { values[target] = paths.joinToString("|"); values.remove(target + "_credit"); values.remove(target + "_creditUrl"); values.remove(target + "_orig"); values.remove(target + "_cut") } else Toast.makeText(ctx, "Those photos couldn't be opened", Toast.LENGTH_SHORT).show()
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = picking; picking = null
        if (uri != null && target != null) scope.launch {
            val path = withContext(Dispatchers.IO) { (if (target.startsWith("gif")) Photos.importGif(ctx, uri) else null) ?: Photos.import(ctx, uri) }
            if (path != null) { values[target] = path; values.remove(target + "_credit"); values.remove(target + "_creditUrl"); values.remove(target + "_orig"); values.remove(target + "_cut") } else Toast.makeText(ctx, "That photo couldn't be opened", Toast.LENGTH_SHORT).show()
        }
    }
    Scaffold(
        topBar = { PlaitAppBar(t0.name, onBack = onBack, actions = { PlaitIconButton(PlaitIcon.Share, "Share this design", { sharePack(ctx, t0) }) }) },
        bottomBar = {
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow).navigationBarsPadding()) {
                PlaitBottomStrip {
                    PlaitTonalButton({ onEdit(app.plait.forge.engine.spec.BackgroundOverride.apply(t, if (values[app.plait.forge.engine.spec.BackgroundOverride.KEY] == "photo") values.toMap() - app.plait.forge.engine.spec.BackgroundOverride.KEY else values)) }, Modifier.weight(1f)) { Text("Customize") }
                    PlaitFilledButton({ onCommit(Instance(t0.id, colorway, values.toMap())) }, Modifier.weight(1f)) {
                        Text(when (mode) { Mode.PIN -> "Add to home screen"; Mode.USE -> "Use this"; Mode.SAVE -> "Save" })
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.height(4.dp))
            // a tall design (a strip) must not push everything else off the screen: cap the preview's height
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val w = minOf(maxWidth * (if (t.size == WidgetSize.SMALL) 0.7f else 1f), 380.dp * t.aspect())
                TemplatePreview(app.plait.forge.engine.spec.BackgroundOverride.apply(t, values), values, Modifier.width(w).align(Alignment.Center), widthPx = 900)
            }
            SectionLabel("Colors")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val dark = Monet.isDark(ctx)
                Swatch("Monet", Monet.roles(Theming.tones(ctx, Monet.WALLPAPER, settings)!!, dark), colorway == Monet.WALLPAPER) { colorway = Monet.WALLPAPER }
                val seedNow = colorway?.takeIf { it.startsWith(Monet.SEED_PREFIX) }
                Swatch("Custom", seedNow?.let { Monet.roles(Monet.tonesFor(ctx, it)!!, dark) } ?: mapOf("bg1" to 0xFFF3E6FF.toInt(), "bg2" to 0xFFFFE0EC.toInt(), "accent" to 0xFF8B5CF6.toInt()), seedNow != null) { customWay = true }
                if (t0.recolor != "auto") {
                    Swatch(null, t0.palette, colorway == null) { colorway = null }
                    t0.colorways.forEach { (name, c) -> Swatch(name, t0.palette + c, colorway == name) { colorway = name } }
                } else Swatch("Original", mapOf("bg1" to 0xFF2B2150.toInt(), "bg2" to 0xFF0F0B26.toInt(), "accent" to (t0.palette.values.firstOrNull() ?: 0xFFFFFFFF.toInt())), colorway == null) { colorway = null }
            }
            BackgroundSection(values)
            if (customWay) PaletteSheet(colorway?.takeIf { it.startsWith(Monet.SEED_PREFIX) }?.let(Monet::parseSeed) ?: settings.seed, { customWay = false }, t0, values) { colorway = Monet.seedId(it) }
            t0.params.forEach { p ->
                when (p.type) {
                    ParamType.TEXT -> PlaitTextField(values[p.id] ?: p.default, { values[p.id] = it }, p.label, singleLine = !p.default.contains("\n"),
                        minLines = if (p.default.contains("\n")) 3 else 1)
                    ParamType.DATE -> {
                        val d = Vars.parseDate(values[p.id] ?: p.default, LocalDate.now())
                        PlaitCard(Modifier.fillMaxWidth(), onClick = { dateFor = p }) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(d?.toString() ?: "Choose a date", style = MaterialTheme.typography.titleMedium)
                                }
                                PlaitIcon(PlaitIcon.Calendar, null)
                            }
                        }
                    }
                    ParamType.AUDIO -> VoiceClipCard(p, values)
                    ParamType.GALLERY -> PlaitCard(Modifier.fillMaxWidth(), onClick = { picking = p.id; pickMany.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val n = values[p.id]?.split("|")?.count { it.isNotBlank() } ?: 0
                                Text(if (n > 0) "$n photos, tap to change" else "Choose up to 8 photos", style = MaterialTheme.typography.titleMedium)
                            }
                            PlaitIcon(PlaitIcon.Image, null)
                        }
                    }
                    ParamType.IMAGE -> PlaitCard(Modifier.fillMaxWidth(), onClick = { picking = p.id; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (values[p.id] != null) "Change" else if (p.id.startsWith("gif")) "Choose a GIF" else "Choose a photo", style = MaterialTheme.typography.titleMedium)
                            }
                            PlaitIcon(PlaitIcon.Image, null)
                        }
                    }
                }
            }
            t0.params.filter { (it.type == ParamType.IMAGE || it.type == ParamType.GALLERY) && !it.id.startsWith("gif") }.forEach { p ->
                val depth = t0.layers.any { it is Layer.Image && it.param == "sys_${p.id}_pop" }
                PhotoTools(p, values, several = t0.params.count { (it.type == ParamType.IMAGE || it.type == ParamType.GALLERY) && !it.id.startsWith("gif") } > 1, cutOut = !depth)
                if (depth) DepthSubject(p, values)
                PlaitTonalButton({ searching = p }, Modifier.fillMaxWidth()) { Text("Search Unsplash for “${p.label}”") }
                values[p.id + "_credit"]?.let { credit ->
                    val handler = androidx.compose.ui.platform.LocalUriHandler.current
                    Text(credit, Modifier.clickable { values[p.id + "_creditUrl"]?.let { u -> handler.openUri(u) } }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            DataNeedsCards(t0)
            Spacer(Modifier.height(8.dp))
        }
    }
    searching?.let { p ->
        UnsplashSheet({ searching = null }, multi = p.type == ParamType.GALLERY, orientation = if (t0.size == WidgetSize.MEDIUM) "landscape" else "squarish") { picks ->
            values[p.id] = picks.joinToString("|") { it.path }
            values[p.id + "_credit"] = picks.map { it.credit }.distinct().joinToString(" · ")
            values[p.id + "_creditUrl"] = picks.first().authorUrl
            values.remove(p.id + "_orig"); values.remove(p.id + "_cut")
        }
    }
    dateFor?.let { p ->
        val init = Vars.parseDate(values[p.id] ?: p.default, LocalDate.now()) ?: LocalDate.now()
        val st = rememberDatePickerState(initialSelectedDateMillis = init.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { dateFor = null },
            confirmButton = { TextButton({ st.selectedDateMillis?.let { values[p.id] = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }; dateFor = null }) { Text("OK") } },
            dismissButton = { TextButton({ dateFor = null }) { Text("Cancel") } },
        ) { DatePicker(st) }
    }
}

@Composable
private fun Swatch(name: String?, colors: Map<String, Int>, selected: Boolean, onClick: () -> Unit) {
    val bg1 = Color(colors["bg1"] ?: 0xFFFFFFFF.toInt()); val bg2 = Color(colors["bg2"] ?: 0xFFCCCCCC.toInt()); val accent = Color(colors["accent"] ?: 0xFFFF4F86.toInt())
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(4.dp)) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(bg1, bg2)))
                .border(if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(16.dp).clip(CircleShape).background(accent)) }
        Spacer(Modifier.height(4.dp))
        Text(name ?: "Original", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

/** A compact search pill above a feed (the shared design's search field). */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String) {
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { PlaitSearchField(value, onChange, hint) }
}

/** One-shot requests from other screens to the home screen. */
object HomeNav { var icons by mutableStateOf(false) }
