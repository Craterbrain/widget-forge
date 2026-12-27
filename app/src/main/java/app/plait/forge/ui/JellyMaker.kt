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
import app.plait.forge.engine.icons.Jelly
import app.plait.forge.engine.spec.ShapeKind
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.ThemeSettings
import app.plait.forge.engine.theme.Theming
import kotlinx.coroutines.Dispatchers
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
