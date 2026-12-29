package app.plait.forge.ui

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.render.layerBounds
import app.plait.forge.engine.spec.*

/**
 * The design editor. The canvas is the real renderer, live; drag, pinch and twist the selected layer on it.
 * Edits go through [change], which keeps the undo stack and folds quick repeated changes (a slider, typing) into one step.
 */
@Composable
fun EditorScreen(template: Template, onClose: () -> Unit, onSave: (Template) -> Unit) {
    val ctx = LocalContext.current
    var t by remember { mutableStateOf(if (template.id.startsWith("u:") || template.id == "new") template else template.copy(name = template.name + " (mine)")) }
    val undo = remember { mutableStateListOf<Template>() }
    val redo = remember { mutableStateListOf<Template>() }
    var sel by remember { mutableIntStateOf(if (template.layers.isEmpty()) -1 else template.layers.lastIndex) }
    var tab by remember { mutableIntStateOf(if (template.id == "new") 1 else 0) }
    var lastKey by remember { mutableStateOf("") }
    var lastAt by remember { mutableLongStateOf(0L) }
    var leaving by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Int?>(null) } // -1 = a new icon, otherwise the layer whose icon changes
    val dirty = undo.isNotEmpty()

    fun change(new: Template, key: String = "") {
        val now = System.currentTimeMillis()
        val merge = key.isNotEmpty() && key == lastKey && now - lastAt < 1000 && undo.isNotEmpty()
        if (!merge) { undo.add(t); if (undo.size > 100) undo.removeAt(0) }
        redo.clear(); lastKey = key; lastAt = now; t = new
    }
    fun editLayer(i: Int, key: String, f: (Layer) -> Layer) {
        if (i !in t.layers.indices) return
        change(t.copy(layers = t.layers.toMutableList().also { it[i] = f(it[i]) }), "$i:$key")
    }
    fun addLayer(l: Layer, extra: (Template) -> Template = { it }) {
        change(extra(t).let { it.copy(layers = it.layers + l) }); sel = t.layers.lastIndex; tab = 0
    }

    val fontPicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) addFont(ctx, uri, t, ::change) }

    // a design with something moving is drawn as a short looping set of pictures: give it frames when the first motion is added, none when the last is removed
    val moving = t.layers.any { it.moves }
    LaunchedEffect(moving) {
        val want = if (moving) maxOf(t.animFrames, 12) else 0
        if (t.animFrames != want) change(t.copy(animFrames = want))
    }

    BackHandlerCompat { if (dirty) leaving = true else onClose() }

    Scaffold2(
        top = {
            PlaitAppBar(t.name, onBack = { if (dirty) leaving = true else onClose() }, actions = {
                PlaitIconButton(PlaitIcon.Undo, "Undo", { if (undo.isNotEmpty()) { redo.add(t); t = undo.removeAt(undo.lastIndex); lastKey = "" } })
                PlaitIconButton(PlaitIcon.Redo, "Redo", { if (redo.isNotEmpty()) { undo.add(t); t = redo.removeAt(redo.lastIndex); lastKey = "" } })
                PlaitIconButton(PlaitIcon.Check, "Save", { onSave(t) })
            })
        },
        bottom = {
            PlaitNavigationBar {
                PlaitNavItem(tab == 0, { tab = 0 }, PlaitIcon.Tune, "Edit")
                PlaitNavItem(tab == 1, { tab = 1 }, PlaitIcon.Add, "Add")
                PlaitNavItem(tab == 2, { tab = 2 }, PlaitIcon.List, "Layers")
                PlaitNavItem(tab == 3, { tab = 3 }, PlaitIcon.Palette, "Design")
            }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            // the picture takes a third of the screen at most, so a small phone still has room for the controls under it
            val canvasMax = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .3f).coerceIn(150f, 330f).dp
            Box(Modifier.fillMaxWidth().heightIn(max = canvasMax).padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                EditorCanvas(t, sel, { sel = it }, { i, f -> editLayer(i, "drag", f) })
            }
            if (sel in t.layers.indices) QuickBar(
                t.layerTitle(sel), onTitle = { tab = 2 },
                onCopy = { change(t.copy(layers = t.layers.toMutableList().also { it.add(sel + 1, it[sel].moved(0.04f, 0.04f)) })); sel += 1 },
                onFront = { if (sel < t.layers.lastIndex) { change(t.copy(layers = t.layers.toMutableList().also { val x = it.removeAt(sel); it.add(x) })); sel = t.layers.lastIndex } },
                onBack = { if (sel > 0) { change(t.copy(layers = t.layers.toMutableList().also { val x = it.removeAt(sel); it.add(0, x) })); sel = 0 } },
                onCenterX = { editLayer(sel, "center") { it.at(.5f, it.y) } }, onCenterY = { editLayer(sel, "center") { it.at(it.x, .5f) } },
                onDelete = { change(t.copy(layers = t.layers.filterIndexed { n, _ -> n != sel })); sel = (sel - 1).coerceAtLeast(-1) },
            )
            Column(
                Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .verticalScroll(rememberScrollState()).padding(16.dp),
            ) {
                when (tab) {
                    0 -> if (sel !in t.layers.indices) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Tap a part of the widget to change it", style = MaterialTheme.typography.titleMedium)
                            Text("Its words, colors and size show up here. Drag to move it, pinch to resize, twist to turn.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PlaitTonalButton({ tab = 1 }) { Text("Add something") }
                                PlaitTonalButton({ tab = 3 }) { Text("Colors and size") }
                            }
                        }
                    } else LayerPanel(t, sel, { key, f -> editLayer(sel, key, f) }, changeIcon = { picking = sel }, addFont = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")) }, setGallery = { i, on ->
                        val l = t.layers[i] as Layer.Image
                        change(t.copy(params = t.params.map { if (it.id == l.param) it.copy(type = if (on) ParamType.GALLERY else ParamType.IMAGE, label = if (on) "Photos" else "Photo") else it },
                            layers = t.layers.toMutableList().also { it[i] = l.copy(cycleMin = if (on) 60 else 0) }))
                    }, addAudioParam = {
                        if (t.params.none { it.id == "clip" }) change(t.copy(params = t.params + Param("clip", ParamType.AUDIO, "Voice clip")))
                    }, addTextParam = { i ->
                        val l = t.layers[i] as Layer.Text
                        val id = nextParamId(t, "text")
                        change(t.copy(params = t.params + Param(id, ParamType.TEXT, "Words", l.text), layers = t.layers.toMutableList().also { it[i] = l.copy(text = "{$id}") }))
                    })
                    1 -> AddPanel(t, { l, ex -> addLayer(l, ex) }, onIcon = { picking = -1 }, onSticker = { picking = -2 })
                    2 -> LayersPanel(t, sel, { sel = it; tab = 0 }, ::change) { sel = it }
                    3 -> DesignPanel(t, ::change)
                }
            }
        }
    }
    picking?.let { target ->
        IconPickerSheet({ picking = null }, startTab = if (target == -2) "emoji" else null) { id ->
            val app = id.startsWith("app:")
            if (target == -2) addLayer(Layer.Icon(id, .5f, .5f, .26f, "@ink", style = "sticker"))
            else if (target < 0) addLayer(Layer.Icon(id, .5f, .5f, .24f, "@ink", tap = if (app) id else ""))
            else editLayer(target, "icon") { (it as Layer.Icon).copy(icon = id, tap = if (app && it.tap.isEmpty()) id else it.tap) }
            picking = null
        }
    }
    if (leaving) PlaitDialog("Leave without saving?", "Leave", { leaving = false; onClose() }, { leaving = false }, dismiss = "Keep editing", destructive = true) {
        Text("Your changes to this design will be lost.")
    }
}

/** Bring a .ttf or .otf into the design: checked to be a real font, kept in the design's own folder (a scratch one until it is saved). */
private fun addFont(ctx: android.content.Context, uri: android.net.Uri, t: Template, change: (Template, String) -> Unit) {
    runCatching {
        val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        require(bytes.size in 1000..6_000_000) { "size" }
        val name = (ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "font.ttf")
            .replace(Regex("[^A-Za-z0-9._-]"), "_").let { if (it.endsWith(".ttf", true) || it.endsWith(".otf", true)) it else "$it.ttf" }
        val dir = t.dir?.let { java.io.File(it) } ?: java.io.File(ctx.cacheDir, "editor-" + java.util.UUID.randomUUID().toString().take(8))
        val f = java.io.File(dir, "fonts/$name").also { it.parentFile?.mkdirs(); it.writeBytes(bytes) }
        android.graphics.fonts.Font.Builder(f).build() // throws if it is not a font
        change(t.copy(dir = dir.path), "")
    }.onFailure { android.widget.Toast.makeText(ctx, "That file isn't a font Widget Forge can use", android.widget.Toast.LENGTH_LONG).show() }
}

@Composable
private fun BackHandlerCompat(onBack: () -> Unit) = androidx.activity.compose.BackHandler(onBack = onBack)

@Composable
private fun Scaffold2(top: @Composable () -> Unit, bottom: @Composable () -> Unit, content: @Composable () -> Unit) =
    androidx.compose.material3.Scaffold(topBar = top, bottomBar = bottom) { pad -> Box(Modifier.padding(pad)) { content() } }

@Composable
private fun EditorCanvas(t: Template, sel: Int, onSelect: (Int) -> Unit, onEdit: (Int, (Layer) -> Layer) -> Unit) {
    val ctx = LocalContext.current
    val vars = remember(t.params) { Vars.collect(ctx, t.params, emptyMap(), sample = true) }
    val photos = remember { mapOf("sys_music_art" to "asset:wallpapers/met_436534.jpg", "sys_youtube_thumb" to "asset:wallpapers/mint_ajilden_blossom.jpg") }
    // it moves as the widget will; while a layer is selected it holds still, so the outline sits on what is being edited
    val phase = rememberLoopPhase(t, enabled = sel !in t.layers.indices)
    val input = remember(vars, phase) { RenderInput(vars, photos, java.util.Calendar.getInstance(), phase) }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val accent = MaterialTheme.colorScheme.primary
    val slop = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    Canvas(
        Modifier.aspectRatio(t.aspect(), matchHeightConstraintsFirst = t.aspect() < 1.2f).onSizeChanged { size = it }
            .pointerInput(t.layers.size, sel, t.size) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    val w = size.width; val h = size.height
                    do {
                        val ev = awaitPointerEvent()
                        val pan = ev.calculatePan(); val zoom = ev.calculateZoom(); val rot = ev.calculateRotation()
                        if (sel in t.layers.indices && (pan != Offset.Zero || zoom != 1f || rot != 0f) &&
                            (moved || (ev.changes.first().position - down.position).getDistance() > viewConfiguration.touchSlop)) {
                            moved = true
                            onEdit(sel) { l -> l.moved(pan.x / w, pan.y / h).let { if (zoom != 1f) it.scaled(zoom) else it }.let { if (rot != 0f) it.rotatedBy(rot) else it } }
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                    if (!moved) {
                        // a tap: pick the top-most layer under the finger, or nothing
                        onSelect(pickLayer(ctx, t, vars, w, h, down.position.x, down.position.y, slop))
                    }
                }
            },
    ) {
        val w = this.size.width.toInt(); val h = this.size.height.toInt()
        drawIntoCanvas { c ->
            CanvasRenderer.draw(ctx, c.nativeCanvas, t, input, w, h, nativeClocks = false)
            t.layers.getOrNull(sel)?.let { l ->
                val b = layerBounds(ctx, t, l, vars, w, h).apply { inset(-8f, -8f) }
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = accent.toArgb(); pathEffect = android.graphics.DashPathEffect(floatArrayOf(18f, 12f), 0f) }
                c.nativeCanvas.save()
                if (l.rotate != 0f) c.nativeCanvas.rotate(l.rotate, l.x * w, l.y * h)
                c.nativeCanvas.drawRect(b, p)
                // center guides: a line appears when the layer sits exactly on the middle of the widget
                val g = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0xFFFF4FA0.toInt(); pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 10f), 0f) }
                c.nativeCanvas.restore(); c.nativeCanvas.save()
                if (kotlin.math.abs(l.x - .5f) < .004f) c.nativeCanvas.drawLine(w / 2f, 0f, w / 2f, h.toFloat(), g)
                if (kotlin.math.abs(l.y - .5f) < .004f) c.nativeCanvas.drawLine(0f, h / 2f, w.toFloat(), h / 2f, g)
                if (l.rotate != 0f) c.nativeCanvas.rotate(l.rotate, l.x * w, l.y * h)
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent.toArgb() }
                listOf(b.left to b.top, b.right to b.top, b.left to b.bottom, b.right to b.bottom).forEach { (x, y) -> c.nativeCanvas.drawCircle(x, y, 9f, dot) }
                c.nativeCanvas.restore()
            }
        }
    }
}

private fun Color.toArgb() = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AddPanel(t: Template, add: (Layer, (Template) -> Template) -> Unit, onIcon: () -> Unit, onSticker: () -> Unit = {}) {
    val none: (Template) -> Template = { it }
    // the things to add, in groups with a name each, so "what do I want?" is a choice of a few words and not a strip of seventeen icons
    @Composable fun group(title: String, content: @Composable () -> Unit) {
        SectionLabel(title)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    }
    @Composable fun tile(label: String, icon: Int, onClick: () -> Unit) = PlaitLabelTile(label, icon, onClick, width = 56.dp, height = 44.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        group("Words and time") {
            tile("Text", PlaitIcon.TextFields) { add(Layer.Text("hello", .5f, .5f, .14f, "@ink", "quicksand_bold"), none) }
            tile("Time", PlaitIcon.Clock) { add(Layer.Clock("h:mm", "HH:mm", .5f, .5f, .28f, "@ink", "playfair_bold"), none) }
            tile("Date", PlaitIcon.Calendar) { add(Layer.Clock("EEE, MMM d", "EEE, MMM d", .5f, .5f, .1f, "@accent", "quicksand_bold"), none) }
            tile("Month", PlaitIcon.Today) { add(Layer.Calendar(.5f, .55f, .8f, .65f, "quicksand", "@ink", "@accent", "#ffffff"), none) }
        }
        group("Pictures and icons") {
            tile("Photo", PlaitIcon.Image) {
                val id = nextParamId(t, "photo")
                add(Layer.Image(id, .5f, .5f, .6f, .6f, ShapeKind.RECT, .1f)) { it.copy(params = it.params + Param(id, ParamType.IMAGE, "Photo")) }
            }
            tile("Slideshow", PlaitIcon.Slideshow) {
                val id = nextParamId(t, "photos")
                add(Layer.Image(id, .5f, .5f, .7f, .7f, ShapeKind.RECT, .1f, cycleMin = 60)) { it.copy(params = it.params + Param(id, ParamType.GALLERY, "Photos")) }
            }
            tile("Icon", PlaitIcon.Spark, onIcon)
            tile("Sticker", PlaitIcon.Favorite, onSticker)
        }
        group("Shapes") {
            tile("Box", PlaitIcon.Category) { add(Layer.Shape(ShapeKind.RECT, .5f, .5f, .6f, .4f, .2f, Fill.Solid("@card")), none) }
            tile("Circle", PlaitIcon.FiberManualRecord) { add(Layer.Shape(ShapeKind.ELLIPSE, .5f, .5f, .5f, .5f, 0f, Fill.Solid("@accent"), alpha = .5f), none) }
            tile("Heart", PlaitIcon.Favorite) { add(Layer.Shape(ShapeKind.HEART, .5f, .5f, .5f, .5f, 0f, Fill.Solid("@accent")), none) }
            tile("Arch", PlaitIcon.CropSquare) { add(Layer.Shape(ShapeKind.ARCH, .5f, .5f, .4f, .6f, 0f, Fill.Solid("@card")), none) }
        }
        group("Flowers, meters and clock parts") {
            tile("Flower", PlaitIcon.Spark) { add(Layer.Shape(ShapeKind.SCALLOP, .5f, .5f, .5f, .5f, 0f, Fill.Solid("@accent"), alpha = .6f), none) }
            tile("Battery", PlaitIcon.Battery) { add(Layer.Ring(.5f, .5f, .7f, .7f, .1f, "@accent", "battery"), none) }
            tile("Ticks", PlaitIcon.Timelapse) { add(Layer.Ticks(.5f, .5f, .8f, 12, .012f, .05f, "@ink"), none) }
            tile("Hand", PlaitIcon.Timer) { add(Layer.Shape(ShapeKind.RECT, .5f, .36f, .03f, .28f, .5f, Fill.Solid("@ink"), spin = "minute", pivotX = .5f, pivotY = .5f), none) }
        }
        SectionLabel("Emoji")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            STICKERS.forEach { e ->
                Box(Modifier.size(52.dp).clickable { add(Layer.Text(e, .5f, .5f, .25f, "@ink", "quicksand"), none) }, contentAlignment = Alignment.Center) {
                    Text(e, style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
    }
}

@Composable
private fun LayersPanel(t: Template, sel: Int, onPick: (Int) -> Unit, change: (Template, String) -> Unit, select: (Int) -> Unit) {
    fun swap(i: Int, j: Int) {
        if (j !in t.layers.indices) return
        change(t.copy(layers = t.layers.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x }), ""); select(j)
    }
    Column {
        if (t.layers.isEmpty()) Text("Nothing here yet. Add a layer.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        t.layers.indices.reversed().forEach { i ->
            val l = t.layers[i]
            Row(Modifier.fillMaxWidth().clickable { onPick(i) }.background(if (i == sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // the layer's own color, so six "Circle"s can be told apart
                val ink = when (l) { is Layer.Text -> l.color; is Layer.Clock -> l.color; is Layer.Shape -> l.fill.inks().first(); is Layer.Icon -> l.color; is Layer.Ring -> l.color; is Layer.Ticks -> l.color; is Layer.Calendar -> l.color; is Layer.Image -> null }
                Box(Modifier.padding(start = 10.dp).size(20.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(ink?.let { Color(t.color(it)) } ?: MaterialTheme.colorScheme.outlineVariant)
                    .border(androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), androidx.compose.foundation.shape.CircleShape))
                Text(t.layerTitle(i), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                PlaitIconButton(PlaitIcon.KeyboardArrowUp, "Bring forward", { swap(i, i + 1) })
                PlaitIconButton(PlaitIcon.KeyboardArrowDown, "Send back", { swap(i, i - 1) })
                PlaitIconButton(PlaitIcon.Copy, "Duplicate", {
                    change(t.copy(layers = t.layers.toMutableList().also { it.add(i + 1, l.moved(0.04f, 0.04f)) }), ""); select(i + 1)
                })
                PlaitIconButton(PlaitIcon.Delete, "Delete", { change(t.copy(layers = t.layers.filterIndexed { n, _ -> n != i }), ""); select((i - 1).coerceAtLeast(-1)) })
            }
        }
    }
}

@Composable
private fun DesignPanel(t: Template, change: (Template, String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PlaitTextField(t.name, { change(t.copy(name = it), "name") }, "Name")
        Text("Size on the home screen", style = MaterialTheme.typography.labelLarge)
        PlaitSegmented(listOf("Small", "Wide", "Large"), t.size.ordinal, { change(t.copy(size = WidgetSize.entries[it]), "") })
        SliderRow("Corners", t.radius, 0f..0.5f, { change(t.copy(radius = it), "radius") })
        val lin = t.bg as? Fill.Linear
        PlaitSwitchRow("Gradient background", lin != null) { on ->
            val c = t.bg.inks().first()
            change(t.copy(bg = if (on) Fill.Linear(listOf(c, "@bg2"), 135f) else Fill.Solid(c)), "")
        }
        ColorRow(if (lin != null) "Background, from" else "Background", t.bg.inks().first(), t) { c ->
            change(t.copy(bg = when (val b = t.bg) { is Fill.Linear -> b.copy(colors = listOf(c) + b.colors.drop(1)); else -> Fill.Solid(c) }), "bg1")
        }
        if (lin != null) {
            ColorRow("Background, to", lin.colors.getOrElse(1) { "@bg2" }, t) { c -> change(t.copy(bg = lin.copy(colors = listOf(lin.colors.first(), c))), "bg2") }
            SliderRow("Angle", lin.angle, 0f..360f, { change(t.copy(bg = lin.copy(angle = it)), "angle") }) { "${it.toInt()}°" }
        }
        if (t.palette.isNotEmpty()) EditSection("Palette", "The colors this design is built from, and a generator") {
            Text("Every color choice in this design points at one of these. Change one here and everything using it follows.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var generating by remember { mutableStateOf(false) }
            PlaitTonalButton({ generating = true }, Modifier.fillMaxWidth()) { Text("Make a palette from one color") }
            if (generating) PaletteSheet(t.palette["accent"] ?: 0xFF8855DD.toInt(), { generating = false }, t,
                saveVariant = { variant -> change(variant, "") })
            val names = mapOf("bg1" to "Background 1", "bg2" to "Background 2", "ink" to "Text", "accent" to "Accent", "card" to "Cards", "oncard" to "Text on cards")
            t.palette.keys.sorted().forEach { role ->
                ColorRow(names[role] ?: role, "#" + "%06x".format(t.palette[role]!! and 0xFFFFFF), t) { c ->
                    TemplateJson.parseColor(c)?.let { change(t.copy(palette = t.palette + (role to it)), "pal$role") }
                }
            }
        }
    }
}

/** What most edits need in one tap, right under the picture: duplicate, front, back, center, delete. */
@Composable
private fun QuickBar(title: String, onTitle: () -> Unit, onCopy: () -> Unit, onFront: () -> Unit, onBack: () -> Unit, onCenterX: () -> Unit, onCenterY: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        // what is selected; a tap opens the list of every layer, which is the way to reach one that is hidden under another
        Row(Modifier.padding(end = 6.dp).clip(MaterialTheme.shapes.small).clickable(onClick = onTitle).heightIn(min = 48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title.removeSuffix(" ↗"), Modifier.widthIn(max = 150.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, color = MaterialTheme.colorScheme.primary)
            PlaitIcon(PlaitIcon.KeyboardArrowDown, "All layers", Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
        }
        PlaitIconButton(PlaitIcon.Copy, "Duplicate", onCopy)
        PlaitIconButton(PlaitIcon.Delete, "Delete", onDelete)
        PlaitIconButton(PlaitIcon.KeyboardArrowUp, "Bring to front", onFront)
        PlaitIconButton(PlaitIcon.KeyboardArrowDown, "Send to back", onBack)
        PlaitFilterChip("Center ↔", false, onCenterX)
        Spacer(Modifier.width(6.dp))
        PlaitFilterChip("Center ↕", false, onCenterY)
    }
}
