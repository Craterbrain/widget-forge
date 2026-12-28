package app.plait.forge.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.unit.dp
import app.plait.design.*
import app.plait.forge.Photos
import app.plait.forge.engine.spec.BackgroundOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SOLIDS = listOf("#ffffff", "#fff6e6", "#ffe3ec", "#ffe0cc", "#fff3b8", "#d9f2e0", "#d6ebff", "#e6dcff", "#4a2a5c", "#8a1230", "#202024")
private val GRADIENTS = listOf("#ffd1e8,#d9c8ff", "#ffe3d1,#fff0b3", "#c9f0ff,#d9ffe8", "#fff1f5,#ffc2d6", "#ffb8a0,#ff9fbc", "#ff9de0,#a98bff", "#bfd8a8,#e8f1dd", "#2a1f5c,#0f0b26", "#8a1230,#4a0816", "#202024,#0b0b0c")

/**
 * "Background" on a widget's page: the quickest way to change what a widget sits on, with no editor. Colours, gradients, your own colour or a photo;
 * the text turns light or dark to match. Everything is kept with this widget only (see [BackgroundOverride]).
 */
@Composable
fun BackgroundSection(values: MutableMap<String, String>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val spec = values[BackgroundOverride.KEY].orEmpty()
    var custom by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) { Photos.import(ctx, uri) }
            if (path != null) { values[BackgroundOverride.PHOTO] = path; values[BackgroundOverride.KEY] = "photo" } else Toast.makeText(ctx, "That photo couldn't be opened", Toast.LENGTH_SHORT).show()
        }
    }
    fun set(s: String) { if (s.isEmpty()) values.remove(BackgroundOverride.KEY) else values[BackgroundOverride.KEY] = s }
    SectionLabel("Background")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        PlaitFilterChip("Original", spec.isEmpty(), { set("") })
        SOLIDS.forEach { c -> Dot(Brush.linearGradient(listOf(Color(android.graphics.Color.parseColor(c)), Color(android.graphics.Color.parseColor(c)))), spec == c) { set(c) } }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        GRADIENTS.forEach { g ->
            val cols = g.split(",").map { Color(android.graphics.Color.parseColor(it)) }
            val s = "$g@135"
            Dot(Brush.linearGradient(cols), spec == s) { set(s) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlaitFilterChip("Photo…", spec == "photo", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        PlaitFilterChip("My colour…", spec.startsWith("#") && !spec.contains(",") && spec !in SOLIDS, { custom = true })
    }
    if (spec.isNotEmpty() || values[BackgroundOverride.INK] != null) {
        Text("Text", style = MaterialTheme.typography.labelLarge)
        PlaitSegmented(listOf("Automatic", "Light", "Dark"), when (values[BackgroundOverride.INK]) { "light" -> 1; "dark" -> 2; else -> 0 }, { i ->
            if (i == 0) values.remove(BackgroundOverride.INK) else values[BackgroundOverride.INK] = if (i == 1) "light" else "dark"
        })
    }
    if (custom) PaletteSheet(android.graphics.Color.parseColor(if (spec.startsWith("#") && !spec.contains(",")) spec.take(7) else "#ffc2d6"), { custom = false }) { c -> set("#%06x".format(c and 0xffffff)) }
}

@Composable
private fun Dot(brush: Brush, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(brush)
        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape).clickable(onClick = onClick))
}
