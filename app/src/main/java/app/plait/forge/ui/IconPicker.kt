package app.plait.forge.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.engine.icons.Icons
import app.plait.forge.engine.icons.TapActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val POPULAR = listOf("heart", "star", "sparkle", "sparkles", "sun", "moon", "cloud", "flower", "butterfly", "camera", "phone", "chat-circle", "chat", "envelope", "music-notes", "music-note", "play", "home", "house", "calendar", "clock", "alarm", "bell", "gift", "cake", "coffee", "balloon", "crown", "heart-straight", "smiley", "cat", "dog", "paw-print", "leaf", "rainbow", "umbrella", "map-pin", "airplane", "car", "bicycle", "book", "pencil", "palette", "image", "video", "headphones", "microphone", "game-controller", "shopping-bag", "lock", "settings", "search", "wifi", "bluetooth", "battery")

/** An app a person can put on a widget. */
class AppEntry(val label: String, val pkg: String)

object InstalledApps {
    fun list(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val i = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0).map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.pkg != ctx.packageName }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
    }
}

/** An icon from the catalogue (or an app's own icon, for `app:<package>`) in [color], drawn by the same code a widget uses. */
@Composable
fun IconGlyph(icon: String, color: Color, modifier: Modifier = Modifier, weight: Float = 1f) {
    val ctx = LocalContext.current
    Canvas(modifier) {
        drawIntoCanvas { c ->
            val b = size.minDimension
            if (icon.startsWith("app:")) Icons.drawApp(ctx, c.nativeCanvas, icon.drop(4), size.width / 2, size.height / 2, b)
            else Icons.draw(ctx, c.nativeCanvas, icon, size.width / 2, size.height / 2, b * 0.86f, color.toArgb(), weight)
        }
    }
}

/** Pick an icon: six styles with a search box, or one of the phone's apps. */
@Composable
fun IconPickerSheet(onDismiss: () -> Unit, initialSet: String? = null, startTab: String? = null, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(initialSet ?: startTab ?: "iconoir") }
    var query by remember { mutableStateOf("") }
    PlaitSheet(onDismiss, "Choose an icon") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (initialSet == null) PlaitFilterChip("All styles", tab == "all", { tab = "all" })
            if (initialSet == null) PlaitFilterChip("Emoji", tab == Icons.EMOJI, { tab = Icons.EMOJI })
            Icons.SET_IDS.forEach { id -> PlaitFilterChip(Icons.LABELS[id] ?: id, tab == id, { tab = id }) }
            if (initialSet == null) PlaitFilterChip("My apps", tab == "apps", { tab = "apps" })
        }
        if (tab == "apps") AppList(onPick = { onPick("app:$it") })
        else {
            PlaitTextField(query, { query = it }, null, placeholder = "Search: heart, cake, camera, cloud…")
            val names by key(tab) { produceState(emptyList<String>(), tab, query) {
                value = withContext(Dispatchers.Default) {
                    val q = query.trim().lowercase().replace(' ', '-')
                    if (tab == "all") {
                        // mix and match: the same word from every style side by side, so one set can use a heart from here and a camera from there
                        if (q.isEmpty()) emptyList() else (Icons.SET_IDS + Icons.EMOJI).flatMap { id ->
                            Icons.set(ctx, id)?.let { st -> st.names.filter { it.replace('_', '-').contains(q) || (id == Icons.EMOJI && st.paths[it]?.contains(q.replace('-', ' '), true) == true) } }.orEmpty().sortedBy { it.length }.take(40).map { "$id:$it" }
                        }.sortedBy { Icons.split(it).second.length }.take(420)
                    } else {
                    val st = Icons.set(ctx, tab); val all = st?.names.orEmpty()
                    if (tab == Icons.EMOJI) {
                        if (q.isEmpty()) all else all.filter { it.contains(q) || st?.paths?.get(it)?.contains(q.replace('-', ' '), true) == true }.sortedBy { it.length }
                    } else if (q.isEmpty()) {
                        // the everyday ones first, then the rest of the alphabet
                        val core = { n: String -> n.removeSuffix("-fill").removeSuffix("_fill").replace('_', '-') }
                        val rank = POPULAR.withIndex().associate { it.value to it.index }
                        all.sortedWith(compareBy({ rank[core(it)] ?: 999 }, { it })).take(420)
                    } else all.filter { it.replace('_', '-').contains(q) }.sortedBy { it.length }.take(420) }
                }
            } }
            val ink = MaterialTheme.colorScheme.onSurface
            LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.fillMaxWidth().height(380.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(names, key = { it }) { n ->
                    Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).clickable { onPick(if (tab == "all") n else "$tab:$n") }, contentAlignment = Alignment.Center) {
                        IconGlyph(if (tab == "all") n else "$tab:$n", ink, Modifier.size(34.dp))
                    }
                }
            }
            if (names.isEmpty()) Text(if (tab == "all") "Type a word to see it in every style at once." else "No icon with that name in this style.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The phone's launcher apps, each with its own icon. */
@Composable
fun AppList(onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    val apps by produceState(emptyList<AppEntry>()) { value = withContext(Dispatchers.IO) { InstalledApps.list(ctx) } }
    var q by remember { mutableStateOf("") }
    PlaitTextField(q, { q = it }, null, placeholder = "Search apps")
    LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
        items(apps.filter { it.label.contains(q, true) }, key = { it.pkg }) { a ->
            Row(Modifier.fillMaxWidth().clickable { onPick(a.pkg) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconGlyph("app:${a.pkg}", Color.Unspecified, Modifier.size(40.dp))
                Spacer(Modifier.width(14.dp))
                Text(a.label, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun AppPickerSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) =
    PlaitSheet(onDismiss, "Choose an app") { AppList(onPick) }

/** What tapping the icon does on the home screen. */
@Composable
fun TapEditor(spec: String, onSound: () -> Unit = {}, onChange: (String) -> Unit) {
    var app by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("When tapped: " + TapActions.label(spec), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaitFilterChip("Nothing", spec.isEmpty(), { onChange("") })
            TapActions.ACTIONS.forEach { a -> PlaitFilterChip(a.label, spec == "act:${a.id}", { onChange("act:${a.id}") }) }
            PlaitFilterChip("An app…", spec.startsWith("app:"), { app = true })
            PlaitFilterChip("Call a number", spec.startsWith("tel:"), { onChange("tel:+") })
            PlaitFilterChip("Message a number", spec.startsWith("sms:"), { onChange("sms:+") })
            PlaitFilterChip("A website", spec.startsWith("url:"), { onChange("url:https://") })
            PlaitFilterChip("Play a sound", spec.startsWith("sound:"), { onChange("sound:{clip}"); onSound() })
        }
        if (spec.startsWith("tel:") || spec.startsWith("sms:")) {
            val kind = spec.substringBefore(':')
            PlaitTextField(spec.drop(4), { onChange("$kind:$it") }, "Phone number", error = if (TapActions.valid(spec)) null else "Digits, + and spaces only")
        }
        if (spec.startsWith("url:")) PlaitTextField(spec.drop(4), { onChange("url:$it") }, "Link", error = if (TapActions.valid(spec)) null else "Starts with https://")
        if (spec.startsWith("sound:")) Text("You record or choose the clip when you add the widget.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (spec.startsWith("app:")) Text(spec.drop(4), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (app) AppPickerSheet({ app = false }) { onChange("app:$it"); app = false }
}
