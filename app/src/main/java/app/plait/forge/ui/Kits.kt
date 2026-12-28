package app.plait.forge.ui

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.plait.design.*
import app.plait.forge.*
import app.plait.forge.engine.Library
import app.plait.forge.engine.icons.Icons
import app.plait.forge.engine.icons.Backdrop
import app.plait.forge.engine.icons.Jelly
import app.plait.forge.engine.icons.JellyStyle
import app.plait.forge.engine.render.Assets
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.ShapeKind
import app.plait.forge.engine.spec.WidgetSize
import app.plait.forge.engine.theme.Theming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** One widget of a kit: which design, in which colorway, and where it sits on the mock phone (center x, top y, width; fractions). */
class KitWidget(val template: String, val colorway: String?, val x: Float, val y: Float, val w: Float, val values: Map<String, String>)

/**
 * A theme kit: a wallpaper, widgets placed on a screen, and an icon style that were made to go together, so a whole home screen is one tap.
 * (`assets/kits.json`, written by `tools/make_kits.py`.)
 */
class Kit(val id: String, val name: String, val styles: List<String>, val wallpaper: String?, val gradient: List<Int>, val accent: Int, val icons: String, val widgets: List<KitWidget>, val rows: List<Float>,
          /** A soft fade behind the icon area (color, 0..1 strength) so icons stay readable on a busy or mid-tone wallpaper; null for none. */
          val scrim: Pair<Int, Float>? = null,
          /** How the kit's icons are put together (background, glyph finish, shape, patterns, emoji glyphs); null keeps the older `icons` look. */
          val recipe: KitRecipe? = null)

class KitRecipe(val bg: app.plait.forge.engine.icons.Bg, val finish: app.plait.forge.engine.icons.Finish, val pattern: String, val shape: ShapeKind, val emoji: Boolean) {
    val asRecipe get() = app.plait.forge.engine.icons.IconRecipe(bg, finish, pattern, emoji)
    fun encode() = listOf(bg.name, finish.name, pattern, shape.name, emoji.toString()).joinToString(";")
    companion object {
        fun decode(s: String?): KitRecipe? = runCatching { s!!.split(";").let { KitRecipe(app.plait.forge.engine.icons.Bg.valueOf(it[0]), app.plait.forge.engine.icons.Finish.valueOf(it[1]), it[2], ShapeKind.valueOf(it[3]), it[4].toBoolean()) } }.getOrNull()
    }
}

object Kits {
    val STYLES = listOf("All", "Cute", "Coquette", "Dreamy", "Sweet", "Y2K", "Neon", "Dark")
    val GLYPHS = listOf("chat-circle", "camera", "music-notes", "image", "envelope", "map-pin", "calendar", "heart")
    private var cache: List<Kit>? = null

    @Synchronized fun all(ctx: Context): List<Kit> = cache ?: runCatching {
        val a = JSONArray(ctx.assets.open("kits.json").bufferedReader().use { it.readText() })
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            fun strs(k: String) = o.optJSONArray(k)?.let { j -> (0 until j.length()).map { j.getString(it) } }.orEmpty()
            Kit(o.getString("id"), o.getString("name"), strs("styles"), o.optString("wallpaper").ifBlank { null },
                strs("gradient").map { android.graphics.Color.parseColor(it) }, android.graphics.Color.parseColor(o.getString("accent")), o.optString("icons", "jelly"),
                o.getJSONArray("widgets").let { w -> (0 until w.length()).map { j -> w.getJSONObject(j).let { x ->
                    KitWidget(x.getString("t").let { if (it.contains(":")) it else "b:$it" }, if (x.isNull("cw")) null else x.optString("cw").ifBlank { null }, x.getDouble("x").toFloat(), x.getDouble("y").toFloat(), x.getDouble("w").toFloat(),
                        x.optJSONObject("v")?.let { v -> v.keys().asSequence().associateWith { k -> v.getString(k) } }.orEmpty())
                } } },
                o.getJSONArray("rows").let { r -> (0 until r.length()).map { r.getDouble(it).toFloat() } },
                o.optJSONObject("scrim")?.let { android.graphics.Color.parseColor(it.getString("color")) to it.getDouble("alpha").toFloat() },
                o.optJSONObject("recipe")?.let { r -> runCatching { KitRecipe(app.plait.forge.engine.icons.Bg.valueOf(r.getString("bg")), app.plait.forge.engine.icons.Finish.valueOf(r.getString("finish")), r.optString("pattern"), ShapeKind.valueOf(r.optString("shape", "RECT")), r.optBoolean("emoji")) }.getOrNull() })
        }
    }.getOrDefault(emptyList()).also { cache = it }

    fun get(ctx: Context, id: String) = all(ctx).firstOrNull { it.id == id }

    /** "Title, by Artist (license)" for a photograph or artwork used as a wallpaper, from the bundled credits; null if there is none. */
    fun credit(ctx: Context, k: Kit): String? = runCatching {
        val key = k.wallpaper!!.substringAfterLast('/').removeSuffix(".jpg")
        val o = org.json.JSONObject(ctx.assets.open("wallpapers/CREDITS.json").bufferedReader().use { it.readText() }).getJSONObject(key)
        listOf(o.optString("title"), o.optString("artist").takeIf { it.isNotBlank() }?.let { "by $it" }, o.optString("license").takeIf { it.isNotBlank() }?.let { "($it)" }).filterNotNull().joinToString(" ")
    }.getOrNull()

    /** The icon style a kit asks for, kept for the Icons screen to start from (it is the person who picks which apps change). */
    fun rememberIconStyle(ctx: Context, k: Kit) = ctx.getSharedPreferences("kit", 0).edit().putString("icons", k.icons).putInt("accent", k.accent).putString("recipe", k.recipe?.encode()).apply()
    fun pendingRecipe(ctx: Context): KitRecipe? = KitRecipe.decode(ctx.getSharedPreferences("kit", 0).getString("recipe", null))
    fun pendingIconStyle(ctx: Context): Pair<String, Int>? = ctx.getSharedPreferences("kit", 0).let { p -> p.getString("icons", null)?.let { it to p.getInt("accent", 0) } }
    fun clearIconStyle(ctx: Context) = ctx.getSharedPreferences("kit", 0).edit().clear().apply()

    /** Set the kit's wallpaper as home and lock screen: the photo cropped to the screen's shape, or the kit's colors as a soft gradient. Blocking. */
    fun setWallpaper(ctx: Context, k: Kit): Boolean = runCatching {
        val dm = ctx.resources.displayMetrics; val w = dm.widthPixels; val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val src = k.wallpaper?.let { Assets.photo(it, 2400, ctx) }
        if (src != null) {
            val s = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
            val dw = src.width * s; val dh = src.height * s
            Canvas(bmp).drawBitmap(src, null, android.graphics.RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        } else if (k.gradient.size >= 2) {
            Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), k.gradient.toIntArray(), null, Shader.TileMode.CLAMP) })
        } else return false
        k.scrim?.let { (c, a) ->
            Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, h * .42f, 0f, h * .62f, android.graphics.Color.argb(0, android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c)), android.graphics.Color.argb((a * 255).toInt(), android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c)), Shader.TileMode.CLAMP) })
            Canvas(bmp).drawRect(0f, h * .62f, w.toFloat(), h.toFloat(), Paint().apply { color = android.graphics.Color.argb((a * 255).toInt(), android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c)) })
        }
        WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        true
    }.getOrDefault(false)

    fun instances(k: Kit): List<Instance> = k.widgets.map { Instance(it.template, it.colorway, it.values) }
}

/** The kit as it would look on a phone: wallpaper, widgets where they would sit, and the icon style on a few apps and the dock. */
@Composable
fun KitPhone(kit: Kit, lib: Library, modifier: Modifier = Modifier, corner: Int = 20) {
    val ctx = LocalContext.current
    val themeVersion = ForgeTheme.version
    BoxWithConstraints(modifier.aspectRatio(0.5f).clip(RoundedCornerShape(corner.dp)).background(Color(0xFF111111))) {
        val pw = maxWidth; val ph = maxHeight
        if (kit.wallpaper != null) {
            val bmp by produceState<Bitmap?>(null, kit.wallpaper) { value = withContext(Dispatchers.IO) { Assets.photo(kit.wallpaper, 700, ctx) } }
            bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        } else Box(Modifier.fillMaxSize().background(Brush.linearGradient(kit.gradient.map { Color(it) })))
        kit.scrim?.let { (c, a) -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, .42f to Color.Transparent, .62f to Color(c).copy(alpha = a), 1f to Color(c).copy(alpha = a)))) }
        kit.widgets.forEach { w ->
            val t = remember(w.template, w.colorway, themeVersion) { lib.get(w.template)?.let { Theming.apply(ctx, it, w.colorway) } }
            if (t != null) Box(Modifier.offset(x = pw * (w.x - w.w / 2), y = ph * w.y).width(pw * w.w)) {
                TemplatePreview(t, w.values, Modifier.fillMaxWidth(), widthPx = if (t.size == WidgetSize.SMALL) 300 else 520)
            }
        }
        val glyphs = remember(kit.id) { Kits.GLYPHS.filter { Icons.exists(ctx, "phosphor-fill:$it") } }
        // a kit with a recipe is previewed with the very style the icon pack will use
        val recipeStyle = remember(kit.id, themeVersion) { if (kit.recipe != null) kitIconStyle(ctx, kit) else null }
        val xs = listOf(.14f, .38f, .62f, .86f)
        kit.rows.forEachIndexed { r, y -> xs.forEachIndexed { c, x -> glyphs.getOrNull(r * 4 + c)?.let { g -> KitIcon(g, kit, recipeStyle, Modifier.offset(x = pw * (x - .08f), y = ph * y).size(pw * .16f)) } } }
        listOf("phone", "chat-circle", "camera", "music-notes").forEachIndexed { c, g -> KitIcon(g, kit, recipeStyle, Modifier.offset(x = pw * (xs[c] - .08f), y = ph * .90f).size(pw * .16f)) }
    }
}

@Composable
private fun KitIcon(glyph: String, kit: Kit, recipeStyle: app.plait.forge.engine.icons.IconMaker.Style?, modifier: Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, glyph, kit.id, recipeStyle) {
        value = withContext(Dispatchers.Default) {
            if (recipeStyle != null) {
                val id = "phosphor-fill:" + when (glyph) { "chat-circle" -> "chat-circle-dots"; "image" -> "images"; else -> glyph }
                val g = if (kit.recipe?.emoji == true) app.plait.forge.engine.icons.GlyphGuess.emoji(id) ?: id else id
                return@withContext app.plait.forge.engine.icons.IconMaker.renderGlyph(ctx, g, recipeStyle, 120, glyph.hashCode() and Int.MAX_VALUE)
            }
            when (kit.icons) {
                "tile" -> Jelly.bitmap(ctx, "phosphor-fill:$glyph", kit.accent, 120, JellyStyle(true, Backdrop.JELLY, ShapeKind.RECT))
                "outline" -> Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).also { b ->
                    val c = Canvas(b); c.drawCircle(60f, 60f, 56f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8CFFFFFF.toInt() }) // the plate the contrast check assumed: 55% white
                    Icons.draw(ctx, c, "phosphor-fill:$glyph", 60f, 60f, 64f, kit.accent, 1f)
                }
                else -> Jelly.bitmap(ctx, "phosphor-fill:$glyph", kit.accent, 120)
            }
        }
    }
    bmp?.let { Image(it.asImageBitmap(), null, modifier) }
}

/** The feed: complete home screens to browse by style. Nothing to sign up for and nothing locked. */
@Composable
fun KitsScreen(lib: Library, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val all = remember { Kits.all(ctx) }
    var style by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    val showChrome = LocalShowChrome.current
    LaunchedEffect(query, style) { showChrome() }
    Column(Modifier.fillMaxSize()) {
        androidx.compose.animation.AnimatedVisibility(LocalChrome.current, enter = androidx.compose.animation.expandVertically(), exit = androidx.compose.animation.shrinkVertically()) { SearchField(query, { query = it }, "Search ${all.size} themes: pink, dark, kitty…") }
        PlaitChipStrip(40.dp) { Kits.STYLES.forEach { PlaitStripChip(it, style == it) { style = it } } }
        val q = query.trim().lowercase()
        val list = all.filter { (style == "All" || style in it.styles) && (q.isEmpty() || q in it.name.lowercase() || it.styles.any { s -> q in s.lowercase() } || it.widgets.any { w -> q in w.template.lowercase().replace('_', ' ') }) }
        LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            items(list, key = { it.id }) { k ->
                Column(Modifier.clip(RoundedCornerShape(22.dp)).clickable { onOpen(k.id) }) {
                    KitPhone(k, lib, Modifier.fillMaxWidth(), corner = 22)
                    Text(k.name, Modifier.padding(horizontal = 4.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                    Text(k.styles.joinToString(" · "), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** One kit, full size on a phone, with what is in it and one button to apply it. */
@Composable
fun KitDetailScreen(kit: Kit, lib: Library, onBack: () -> Unit, onIcons: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var queue by remember { mutableStateOf(emptyList<Instance>()) }
    var wallDone by remember { mutableStateOf(false) }
    // The wallpaper goes on last: it changes the phone's colors, which restarts this app and would forget the widgets still waiting to be added.
    var wallPending by remember { mutableStateOf(false) }
    // Icons come after the widgets and before the wallpaper: one more system prompt (installing the icon pack), only on launchers that can use a pack.
    var packPending by remember { mutableStateOf(false) }
    var withIcons by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    val packLauncher = remember { IconPackSupport.launcher(ctx) }
    val allowed = tick >= 0 && IconPack.mayInstall(ctx)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val titles = remember(kit.id) { kit.widgets.mapNotNull { w -> lib.get(w.template)?.name } }

    fun wallpaper() = scope.launch {
        val ok = withContext(Dispatchers.IO) { Kits.setWallpaper(ctx, kit) }
        wallDone = ok; Toast.makeText(ctx, if (ok) "Wallpaper set" else "Couldn't set the wallpaper", Toast.LENGTH_SHORT).show()
    }

    fun pinNext() {
        val inst = queue.firstOrNull() ?: return
        queue = queue.drop(1)
        val t = lib.get(inst.template) ?: return pinNext()
        val mgr = AppWidgetManager.getInstance(ctx)
        if (!mgr.isRequestPinAppWidgetSupported) { Toast.makeText(ctx, "Your launcher can't add widgets from here. Long-press the home screen, Widgets, Widget Forge.", Toast.LENGTH_LONG).show(); queue = emptyList(); return }
        WidgetStore(ctx).setPending(inst)
        val cls = when (t.size) { WidgetSize.MEDIUM -> MediumWidget::class.java; WidgetSize.LARGE -> LargeWidget::class.java; else -> SmallWidget::class.java }
        mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null)
    }
    // the system asks about each widget in turn; coming back from one, ask about the next
    fun installPack() = scope.launch {
        val style = kitIconStyle(ctx, kit)
        val entries = withContext(Dispatchers.IO) { InstalledApps.list(ctx).map { IconEntry(it.pkg, it.label) } }
        val apk = withContext(Dispatchers.Default) { buildIconPackFile(ctx, entries, style) { style } }
        if (apk != null) IconPack.install(ctx, apk) else Toast.makeText(ctx, "Couldn't build the icon pack", Toast.LENGTH_LONG).show()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (queue.isNotEmpty()) pinNext()
        else if (packPending) { packPending = false; installPack() }
        else if (wallPending) { wallPending = false; wallpaper() }
    }
    Scaffold(topBar = { PlaitAppBar(kit.name, onBack = onBack) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            KitPhone(kit, lib, Modifier.fillMaxWidth(0.72f).border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(30.dp)), corner = 30)
            Text(kit.styles.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PlaitCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("In this kit", style = MaterialTheme.typography.titleSmall)
                    Text("Wallpaper: " + if (kit.wallpaper != null) "set on home and lock screen" else "soft colors", style = MaterialTheme.typography.bodyMedium)
                    Kits.credit(ctx, kit)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text("Widgets: " + titles.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                    Text("Icons: " + describeIcons(kit) + if (packLauncher != null) ", for every app, as an icon pack ($packLauncher uses it)" else " (you choose which apps)", style = MaterialTheme.typography.bodyMedium)
                }
            }
            DataNeedsCards(remember(kit.id) { kit.widgets.mapNotNull { w -> lib.get(w.template) }.flatMap { app.plait.forge.engine.data.DataSources.needed(it) }.toSet() }, "This kit uses")
            if (packLauncher != null) {
                PlaitSwitchRow("Also change my app icons ($packLauncher can use an icon pack)", withIcons) { withIcons = it }
                if (withIcons && !allowed) {
                    Text("Android needs you to allow Widget Forge to install the icon pack once.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    PlaitTonalButton({ ctx.startActivity(IconPack.allowIntent(ctx)) }, Modifier.fillMaxWidth()) { Text("Allow installing the icon pack") }
                }
                if (IconPack.installed(ctx)) Text("The icon pack is installed. Last step: in your launcher, choose it as the icon pack (Lawnchair: Home settings → General → Icon pack).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PlaitFilledButton({
                Kits.rememberIconStyle(ctx, kit); wallPending = true; packPending = withIcons && packLauncher != null && allowed; queue = Kits.instances(kit); pinNext()
            }, Modifier.fillMaxWidth(), enabled = queue.isEmpty()) { Text(if (queue.isNotEmpty()) "Adding widgets… ${queue.size} left" else "Use this kit") }
            // the icons on their own, for any launcher: an icon pack where the home app can use one, else a way to set them one by one
            if (packLauncher != null) {
                PlaitTonalButton({ if (allowed) installPack() else ctx.startActivity(IconPack.allowIntent(ctx)) }, Modifier.fillMaxWidth()) { Text(if (allowed) "Install the icons" else "Allow, then install the icons") }
                Text("Makes an icon pack with this theme's icons for every app on your phone. Android asks once to confirm; then choose it in $packLauncher's settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                PlaitTonalButton({ Kits.rememberIconStyle(ctx, kit); onIcons() }, Modifier.fillMaxWidth()) { Text("Set the icons one by one") }
                Text("Your home app can't use icon packs, so pick which apps change in the Icons tab, started with this theme's style. (Lawnchair, Nova, Niagara and Smart Launcher can change every icon at once.)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Android asks you to confirm each widget. Nothing is locked, and nothing is sent anywhere.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PlaitTonalButton({ wallpaper() }, Modifier.weight(1f)) { Text(if (wallDone) "Wallpaper ✓" else "Wallpaper only") }
                PlaitTonalButton({ queue = Kits.instances(kit); pinNext() }, Modifier.weight(1f), enabled = queue.isEmpty()) { Text("Widgets only") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Which home app this phone uses, if it is one that can apply an icon pack. */
object IconPackSupport {
    private val NAMES = mapOf("app.lawnchair" to "Lawnchair", "app.lawnchair.play" to "Lawnchair", "com.teslacoilsw.launcher" to "Nova", "bitpit.launcher" to "Niagara",
        "ginlemon.flowerfree" to "Smart Launcher", "ginlemon.flowerpro" to "Smart Launcher", "com.actionlauncher.playstore" to "Action Launcher", "org.lineageos.trebuchet" to "Trebuchet")
    fun launcher(ctx: Context): String? {
        val home = ctx.packageManager.resolveActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        return NAMES[home]
    }
}

/** The kit's icons in plain words: from its recipe, or the older tile or jelly look. */
private fun describeIcons(kit: Kit): String {
    val r = kit.recipe ?: return when (kit.icons) { "tile" -> "glossy jelly tiles"; "outline" -> "soft outline circles"; else -> "jelly glyphs" }
    val shape = when (r.shape) { ShapeKind.ELLIPSE -> "round "; ShapeKind.HEART -> "heart "; ShapeKind.SCALLOP -> "flower "; ShapeKind.HEXAGON -> "hexagon "; ShapeKind.ARCH -> "arch "; else -> "" }
    val tile = when (r.bg) {
        app.plait.forge.engine.icons.Bg.NONE -> "bare "; app.plait.forge.engine.icons.Bg.FLAT -> "flat ${shape}tiles"; app.plait.forge.engine.icons.Bg.JELLY -> "jelly ${shape}tiles"
        app.plait.forge.engine.icons.Bg.GLASS -> "glass ${shape}tiles"; app.plait.forge.engine.icons.Bg.GRADIENT -> "gradient ${shape}tiles"; app.plait.forge.engine.icons.Bg.PATTERN -> "patterned ${shape}tiles"
    }
    val glyph = if (r.emoji) "with emoji" else when (r.finish) { app.plait.forge.engine.icons.Finish.JELLY -> "with jelly glyphs"; app.plait.forge.engine.icons.Finish.FLAT -> "with solid glyphs"; app.plait.forge.engine.icons.Finish.PALE -> "with pale glyphs"; app.plait.forge.engine.icons.Finish.ORIGINAL -> "with colorful glyphs" }
    return "$tile $glyph".trim()
}
