package app.plait.forge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Spacer
import app.plait.design.*
import app.plait.forge.engine.icons.JellyStyle
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.render.Assets
import app.plait.forge.engine.spec.*

/** A labelled slider. Every move is one undo step per second, not one per pixel. */
@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, display: (Float) -> String = { "%.2f".format(it) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(84.dp), style = MaterialTheme.typography.labelLarge)
        PlaitSlider(value.coerceIn(range), onChange, Modifier.weight(1f), range)
        Text(display(value), Modifier.width(44.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Colour choices: the template's palette roles first (they follow colourways), then white, black and a custom colour. */
@Composable
fun ColorRow(label: String, ink: Ink, t: Template, onPick: (Ink) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val roles = listOf("bg1", "bg2", "ink", "accent", "card", "oncard").filter { it in t.palette }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            roles.forEach { r -> Dot(Color(t.palette[r]!!), ink == "@$r") { onPick("@$r") } }
            Dot(Color.White, ink.equals("#ffffff", true)) { onPick("#ffffff") }
            Dot(Color.Black, ink.equals("#000000", true)) { onPick("#000000") }
            val isCustom = !ink.startsWith("@") && !ink.equals("#ffffff", true) && !ink.equals("#000000", true)
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(if (isCustom) Brush.linearGradient(listOf(Color(t.color(ink)), Color(t.color(ink)))) else Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                    .border(BorderStroke(if (isCustom) 3.dp else 1.dp, if (isCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), CircleShape)
                    .clickable { custom = true },
            )
        }
    }
    if (custom) ColorSheet(if (ink.startsWith("@")) t.color(ink) else t.color(ink), { custom = false }) { onPick(it) }
}

@Composable
private fun Dot(c: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(c)
            .border(BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), CircleShape)
            .clickable(onClick = onClick),
    )
}

/** Hue, saturation and brightness sliders with a live swatch, for any colour not in the palette. */
@Composable
fun ColorSheet(start: Int, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }; var s by remember { mutableFloatStateOf(hsv[1]) }; var v by remember { mutableFloatStateOf(hsv[2]) }
    val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
    PlaitSheet(onDismiss, "Colour") {
        Box(Modifier.fillMaxWidth().height(56.dp).clip(MaterialTheme.shapes.medium).background(Color(argb)))
        SliderRow("Hue", h, 0f..360f, { h = it; onPick(TemplateJson.hex(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))) }) { "${it.toInt()}" }
        SliderRow("Softness", s, 0f..1f, { s = it; onPick(TemplateJson.hex(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))) })
        SliderRow("Light", v, 0f..1f, { v = it; onPick(TemplateJson.hex(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))) })
        PlaitFilledButton(onDismiss, Modifier.fillMaxWidth()) { Text("Done") }
    }
}

/** The font in use, shown in itself; tapping opens a searchable sheet with every font: this design's own, the bundled ones, and the phone's. */
@Composable
fun FontRow(current: String, t: Template, onPick: (String) -> Unit, onAdd: () -> Unit) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val own = remember(t.dir, current) { java.io.File(t.dir ?: "", "fonts").listFiles { f -> f.name.endsWith(".ttf", true) || f.name.endsWith(".otf", true) }.orEmpty().map { Triple("file:fonts/" + it.name, it.name.substringBeforeLast('.'), "Yours") } }
    val all = remember(own) { own + Fonts.faces.map { Triple(it.id, it.label, if (it.system != null) "Phone (built in)" else "Bundled") } + app.plait.forge.engine.render.PhoneFonts.list().map { Triple(it.id, it.label, "On this phone") } }
    val label = all.firstOrNull { it.first == current }?.second ?: current.substringAfterLast('/').substringBeforeLast('.')
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Font", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = TextStyle(fontFamily = FontFamily(Assets.typeface(ctx, current, t.dir)), fontSize = 20.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text("Change ▸", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
    if (open) PlaitSheet({ open = false }, "Choose a font") {
        var q by remember { mutableStateOf("") }
        var sample by remember { mutableStateOf("Hello 12:34") }
        PlaitTextField(q, { q = it }, null, placeholder = "Search ${all.size} fonts")
        PlaitTextField(sample, { sample = it.take(24) }, "Preview words")
        PlaitTonalButton({ open = false; onAdd() }, Modifier.fillMaxWidth()) { Text("+ Add a font file (.ttf or .otf)") }
        val shown = all.filter { q.isBlank() || q.trim().lowercase() in it.second.lowercase() }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
            var last = ""
            shown.forEach { (id, name, group) ->
                if (group != last) { last = group; item(key = "h$group") { Text(group, Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) } }
                item(key = id) {
                    val sel = id == current
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).clickable { onPick(id); open = false }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sample.ifBlank { name }, style = TextStyle(fontFamily = FontFamily(Assets.typeface(ctx, id, t.dir)), fontSize = 24.sp), maxLines = 1)
                            Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (sel) Text("✓", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun AlignRow(current: Align, onPick: (Align) -> Unit) =
    PlaitSegmented(listOf("Left", "Centre", "Right"), current.ordinal, { onPick(Align.entries[it]) })

/** The controls for the selected layer. [edit] replaces layer [index] with what the lambda returns, merging fast changes into one undo step. */
@Composable
fun LayerPanel(t: Template, index: Int, edit: (String, (Layer) -> Layer) -> Unit, addTextParam: (Int) -> Unit, changeIcon: () -> Unit = {}, addFont: () -> Unit = {}, setGallery: (Int, Boolean) -> Unit = { _, _ -> }, addAudioParam: () -> Unit = {}) {
    val l = t.layers.getOrNull(index)
    if (l == null) { Text("Tap something on the widget to edit it, or add a layer.", color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (l) {
            is Layer.Text -> {
                PlaitTextField(l.text, { v -> edit("text") { (it as Layer.Text).copy(text = v) } }, "Words", singleLine = false, minLines = 1, maxLines = 4,
                    help = "Use {battery_pct}, {year_pct} or a name you ask for")
                val param = Template.VARIABLE.matchEntire(l.text)?.groupValues?.get(1)?.let { id -> t.params.firstOrNull { it.id == id && it.type == ParamType.TEXT } }
                PlaitSwitchRow("Ask when adding the widget", param != null) { on -> if (on) addTextParam(index) }
                FontRow(l.font, t, { f -> edit("font") { (it as Layer.Text).copy(font = f) } }, addFont)
                SliderRow("Size", l.size, 0.03f..0.8f, { v -> edit("size") { (it as Layer.Text).copy(size = v) } })
                ColorRow("Colour", l.color, t) { c -> edit("color") { (it as Layer.Text).copy(color = c) } }
                PlaitSwitchRow("Fade to a second colour", l.color2 != null) { v -> edit("color2") { (it as Layer.Text).copy(color2 = if (v) "@accent" else null) } }
                l.color2?.let { c2 -> ColorRow("Second colour", c2, t) { c -> edit("color2c") { (it as Layer.Text).copy(color2 = c) } } }
                AlignRow(l.align) { a -> edit("align") { (it as Layer.Text).copy(align = a) } }
                SliderRow("Glow", l.shadow, 0f..0.05f, { v -> edit("shadow") { (it as Layer.Text).copy(shadow = v) } })
                PlaitSwitchRow("CAPITAL LETTERS", l.caps) { v -> edit("caps") { (it as Layer.Text).copy(caps = v) } }
                SliderRow("Spacing", l.spacing, -0.05f..0.5f, { v -> edit("spacing") { (it as Layer.Text).copy(spacing = v) } })
                SliderRow("Tilt", l.rotate, -45f..45f, { v -> edit("rotate") { (it as Layer.Text).copy(rotate = v) } }) { "${it.toInt()}°" }
                SliderRow("Fade", l.alpha, 0.1f..1f, { v -> edit("alpha") { (it as Layer.Text).copy(alpha = v) } })
            }
            is Layer.Clock -> {
                Text("Shows live time. Pick a style or type a pattern.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DATE_PRESETS.forEach { p -> PlaitFilterChip(Vars.clockText(p), l.format == p, { edit("format") { (it as Layer.Clock).copy(format = p, format24 = TemplateJson.derive24(p)) } }) }
                }
                PlaitTextField(l.format, { v -> edit("format") { (it as Layer.Clock).copy(format = v, format24 = TemplateJson.derive24(v)) } }, "Pattern",
                    error = if (Vars.validFormat(l.format)) null else "Not a valid pattern", help = "h hour, mm minute, EEEE weekday, MMMM month, d day")
                FontRow(l.font, t, { f -> edit("font") { (it as Layer.Clock).copy(font = f) } }, addFont)
                SliderRow("Size", l.size, 0.03f..0.8f, { v -> edit("size") { (it as Layer.Clock).copy(size = v) } })
                ColorRow("Colour", l.color, t) { c -> edit("color") { (it as Layer.Clock).copy(color = c) } }
                PlaitSwitchRow("Fade to a second colour", l.color2 != null) { v -> edit("color2") { (it as Layer.Clock).copy(color2 = if (v) "@accent" else null) } }
                l.color2?.let { c2 -> ColorRow("Second colour", c2, t) { c -> edit("color2c") { (it as Layer.Clock).copy(color2 = c) } } }
                AlignRow(l.align) { a -> edit("align") { (it as Layer.Clock).copy(align = a) } }
                PlaitSwitchRow("CAPITAL LETTERS", l.caps) { v -> edit("caps") { (it as Layer.Clock).copy(caps = v) } }
                SliderRow("Spacing", l.spacing, -0.05f..0.5f, { v -> edit("spacing") { (it as Layer.Clock).copy(spacing = v) } })
                // a clock set hours ahead or behind shows another time zone (a world clock)
                SliderRow("Hours ahead", l.shiftMin / 60f, -12f..14f, { v -> edit("shift") { (it as Layer.Clock).copy(shiftMin = (Math.round(v * 2) * 30)) } }) { "%+.1f h".format(Math.round(it * 2) / 2f) }
                SliderRow("Fade", l.alpha, 0.1f..1f, { v -> edit("alpha") { (it as Layer.Clock).copy(alpha = v) } })
            }
            is Layer.Shape -> {
                ShapeKindRow(l.kind) { k -> edit("kind") { (it as Layer.Shape).copy(kind = k) } }
                ColorRow("Fill", l.fill.inks().first(), t) { c -> edit("fill") { s -> (s as Layer.Shape).copy(fill = when (val f = s.fill) { is Fill.Linear -> f.copy(colors = listOf(c) + f.colors.drop(1)); else -> Fill.Solid(c) }) } }
                if (l.kind == ShapeKind.ARC || l.kind == ShapeKind.SLICE) SliderRow("Sweep", l.sweep, 10f..360f, { v -> edit("sweep") { (it as Layer.Shape).copy(sweep = v) } }) { "${it.toInt()}°" }
                SliderRow("Width", l.w, 0.05f..1.5f, { v -> edit("w") { (it as Layer.Shape).copy(w = v) } })
                SliderRow("Height", l.h, 0.05f..1.5f, { v -> edit("h") { (it as Layer.Shape).copy(h = v) } })
                if (l.kind == ShapeKind.RECT) SliderRow("Corners", l.radius, 0f..0.5f, { v -> edit("radius") { (it as Layer.Shape).copy(radius = v) } })
                ColorRow("Outline", l.stroke ?: "@accent", t) { c -> edit("stroke") { s -> (s as Layer.Shape).copy(stroke = c, strokeWidth = if (s.strokeWidth == 0f) 0.012f else s.strokeWidth) } }
                SliderRow("Outline size", l.strokeWidth, 0f..0.05f, { v -> edit("sw") { (it as Layer.Shape).copy(strokeWidth = v) } })
                SliderRow("Shadow", l.shadow, 0f..0.05f, { v -> edit("shadow") { (it as Layer.Shape).copy(shadow = v) } })
                SliderRow("Tilt", l.rotate, -180f..180f, { v -> edit("rotate") { (it as Layer.Shape).copy(rotate = v) } }) { "${it.toInt()}°" }
                SliderRow("Fade", l.alpha, 0.1f..1f, { v -> edit("alpha") { (it as Layer.Shape).copy(alpha = v) } })
                Text("Turns with the clock (an analog hand)", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "No", "hour" to "Hour hand", "minute" to "Minute hand").forEach { (v, n) ->
                        PlaitFilterChip(n, l.spin == v, { edit("spin") { (it as Layer.Shape).copy(spin = v, pivotX = if (v.isEmpty()) -1f else 0.5f, pivotY = if (v.isEmpty()) -1f else 0.5f) } })
                    }
                }
                if (l.spin.isNotEmpty()) Text("Make it point up from the middle of the widget; it turns about the middle.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is Layer.Icon -> {
                val isApp = l.icon.startsWith("app:")
                PlaitTonalButton(changeIcon, Modifier.fillMaxWidth()) {
                    IconGlyph(l.icon, MaterialTheme.colorScheme.onSecondaryContainer, Modifier.size(24.dp)); Spacer(Modifier.width(10.dp)); Text("Change icon")
                }
                if (!isApp) PlaitSwitchRow("Sticker edge", l.style == "sticker") { on -> edit("style") { (it as Layer.Icon).copy(style = if (on) "sticker" else "") } }
                if (!isApp && l.style != "sticker" && !l.icon.startsWith("emoji:")) JellyControls(JellyStyle.parse(l.style)) { finish ->
                    edit("jelly") {
                        val icon = it as Layer.Icon
                        icon.copy(style = finish.key, color = if (finish.key.isNotEmpty() && icon.color == "@ink") "@accent" else icon.color)
                    }
                }
                SliderRow("Size", l.size, 0.05f..0.9f, { v -> edit("size") { (it as Layer.Icon).copy(size = v) } })
                if (!isApp && !l.icon.startsWith("emoji:")) ColorRow(if (l.style.startsWith("jelly")) "Jelly colour" else "Colour", l.color, t) { c -> edit("color") { (it as Layer.Icon).copy(color = c) } }
                if (l.icon.substringBefore(':') in setOf("iconoir")) SliderRow("Line weight", l.weight, 0.5f..2.5f, { v -> edit("weight") { (it as Layer.Icon).copy(weight = v) } })
                SliderRow("Tilt", l.rotate, -45f..45f, { v -> edit("rotate") { (it as Layer.Icon).copy(rotate = v) } }) { "${it.toInt()}°" }
                SliderRow("Fade", l.alpha, 0.1f..1f, { v -> edit("alpha") { (it as Layer.Icon).copy(alpha = v) } })
            }
            is Layer.Ticks -> {
                Text("A ring of marks: clock ticks, or a meter that fills as the battery does.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                SliderRow("Marks", l.count.toFloat(), 4f..72f, { v -> edit("count") { (it as Layer.Ticks).copy(count = v.toInt()) } }) { "${it.toInt()}" }
                SliderRow("Size", l.size, 0.2f..1.4f, { v -> edit("size") { (it as Layer.Ticks).copy(size = v) } })
                SliderRow("Mark width", l.w, 0.004f..0.06f, { v -> edit("w") { (it as Layer.Ticks).copy(w = v) } })
                SliderRow("Mark length", l.h, 0.01f..0.15f, { v -> edit("h") { (it as Layer.Ticks).copy(h = v) } })
                ColorRow("Colour", l.color, t) { c -> edit("color") { (it as Layer.Ticks).copy(color = c) } }
                PlaitSwitchRow("Round ends", l.round) { v -> edit("round") { (it as Layer.Ticks).copy(round = v) } }
                PlaitSwitchRow("Fill with the battery", l.value == "battery") { v -> edit("value") { (it as Layer.Ticks).copy(value = if (v) "battery" else "") } }
            }
            is Layer.Calendar -> {
                Text("This month, with today in a bubble.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                FontRow(l.font, t, { f -> edit("font") { (it as Layer.Calendar).copy(font = f) } }, addFont)
                ColorRow("Numbers", l.color, t) { c -> edit("color") { (it as Layer.Calendar).copy(color = c) } }
                ColorRow("Today", l.accent, t) { c -> edit("accent") { (it as Layer.Calendar).copy(accent = c) } }
                ColorRow("Today's number", l.onAccent, t) { c -> edit("onAccent") { (it as Layer.Calendar).copy(onAccent = c) } }
                PlaitSwitchRow("Show weekday letters", l.weekdays) { v -> edit("weekdays") { (it as Layer.Calendar).copy(weekdays = v) } }
                SliderRow("Width", l.w, 0.2f..1.5f, { v -> edit("w") { (it as Layer.Calendar).copy(w = v) } })
                SliderRow("Height", l.h, 0.2f..1.5f, { v -> edit("h") { (it as Layer.Calendar).copy(h = v) } })
                SliderRow("Fade", l.alpha, 0.1f..1f, { v -> edit("alpha") { (it as Layer.Calendar).copy(alpha = v) } })
            }
            is Layer.Ring -> {
                Text("Fills as the value goes up.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("battery" to "Battery", "year_pct" to "Year") .plus(t.params.filter { it.type == ParamType.DATE }.map { "${it.id}_ring" to it.label })
                        .forEach { (v, n) -> PlaitFilterChip(n, l.value == v, { edit("value") { (it as Layer.Ring).copy(value = v) } }) }
                }
                ColorRow("Colour", l.color, t) { c -> edit("color") { (it as Layer.Ring).copy(color = c) } }
                SliderRow("Size", l.w, 0.1f..1.5f, { v -> edit("size") { (it as Layer.Ring).copy(w = v, h = v) } })
                SliderRow("Thickness", l.stroke, 0.03f..0.3f, { v -> edit("stroke") { (it as Layer.Ring).copy(stroke = v) } })
            }
            is Layer.Image -> {
                Text("The photo is chosen when the widget is added.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                val gallery = t.params.firstOrNull { it.id == l.param }?.type == ParamType.GALLERY
                PlaitSwitchRow("Slideshow of several photos", gallery) { v -> setGallery(index, v) }
                if (gallery) {
                    Text("Change photo every", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Never", 15 to "15 min", 60 to "Hour", 360 to "6 hours", 1440 to "Day").forEach { (m, n) -> PlaitFilterChip(n, l.cycleMin == m, { edit("cycle") { (it as Layer.Image).copy(cycleMin = m) } }) }
                    }
                }
                ShapeKindRow(l.kind) { k -> edit("kind") { (it as Layer.Image).copy(kind = k) } }
                SliderRow("Width", l.w, 0.1f..1.5f, { v -> edit("w") { (it as Layer.Image).copy(w = v) } })
                SliderRow("Height", l.h, 0.1f..1.5f, { v -> edit("h") { (it as Layer.Image).copy(h = v) } })
                if (l.kind == ShapeKind.RECT) SliderRow("Corners", l.radius, 0f..0.5f, { v -> edit("radius") { (it as Layer.Image).copy(radius = v) } })
                ColorRow("Border", l.border ?: "#ffffff", t) { c -> edit("border") { s -> (s as Layer.Image).copy(border = c, borderWidth = if (s.borderWidth == 0f) 0.012f else s.borderWidth) } }
                SliderRow("Border size", l.borderWidth, 0f..0.05f, { v -> edit("bw") { (it as Layer.Image).copy(borderWidth = v) } })
                SliderRow("Shadow", l.shadow, 0f..0.05f, { v -> edit("shadow") { (it as Layer.Image).copy(shadow = v) } })
                PlaitSwitchRow("Show the whole picture (don't crop)", l.fit == "contain") { v -> edit("fit") { (it as Layer.Image).copy(fit = if (v) "contain" else "") } }
                SliderRow("Tilt", l.rotate, -45f..45f, { v -> edit("rotate") { (it as Layer.Image).copy(rotate = v) } }) { "${it.toInt()}°" }
            }
        }
        if (l is Layer.Text || l is Layer.Shape || l is Layer.Icon || l is Layer.Image) MotionRow(l.motion) { m -> edit("motion") { it.withMotion(m) } }
        if (l !is Layer.Ticks) TapEditor(l.tap, onSound = addAudioParam) { spec -> edit("tap") { it.withTap(spec) } }
    }
}

/** Looping movement for a layer (the widget then redraws a few times a second). The spinning records are made differently and are not offered here. */
@Composable
fun MotionRow(current: String, onPick: (String) -> Unit) {
    val kinds = listOf("" to "Still", "bob" to "Bob", "sway" to "Rock", "pulse" to "Pulse", "twinkle" to "Twinkle", "rise" to "Float up", "fall" to "Fall", "swim" to "Swim")
    val name = current.substringBefore(':').substringBefore('@')
    Text("Motion", style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        kinds.forEach { (k, label) -> PlaitFilterChip(label, name == k || (k.isEmpty() && name.isEmpty()), { onPick(k) }) }
    }
    if (name.isNotEmpty() && name != "spin") Text("A moving widget is redrawn a few times a second, which uses a little more battery.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun ShapeKindRow(current: ShapeKind, onPick: (ShapeKind) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ShapeKind.entries.forEach { k -> PlaitFilterChip(if (k == ShapeKind.RECT) "Rounded" else k.label, current == k, { onPick(k) }) }
    }

@Composable
fun PlaitSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        PlaitSwitch(checked, onChange)
    }
