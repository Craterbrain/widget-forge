package app.plait.forge.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.plait.design.PlaitTheme
import app.plait.forge.engine.theme.ColorSource
import app.plait.forge.engine.theme.Monet
import app.plait.forge.engine.theme.ThemeSettings
import app.plait.forge.engine.theme.Tones

/** The colour choice, shared by every screen: change it and the app and the previews follow at once. */
object ForgeTheme {
    var version by mutableIntStateOf(0)
        private set

    fun settings(ctx: Context) = ThemeSettings(ctx)

    fun change(ctx: Context, f: (ThemeSettings) -> Unit) { f(ThemeSettings(ctx)); version++ }
}

/** The app's colours: the wallpaper's (the Plait default) or, when the person picked one, a scheme made from their colour. */
@Composable
fun ForgeRoot(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val v = ForgeTheme.version
    val s = remember(v) { ThemeSettings(ctx) }
    val scheme = remember(v, dark) { if (s.source == ColorSource.CUSTOM) schemeFor(Monet.fromSeed(s.seed), dark) else null }
    PlaitTheme(dark = dark, dynamicColor = true, colorScheme = scheme, content = content)
}

/** Material colour roles from five tonal families, the way Material You assigns them. */
fun schemeFor(t: Tones, dark: Boolean): ColorScheme {
    fun a(f: Int, tone: Int) = Color(t.at(f, tone.toFloat()))
    return if (!dark) lightColorScheme(
        primary = a(0, 40), onPrimary = a(0, 100), primaryContainer = a(0, 90), onPrimaryContainer = a(0, 10),
        secondary = a(1, 40), onSecondary = a(1, 100), secondaryContainer = a(1, 90), onSecondaryContainer = a(1, 10),
        tertiary = a(2, 40), onTertiary = a(2, 100), tertiaryContainer = a(2, 90), onTertiaryContainer = a(2, 10),
        background = a(3, 98), onBackground = a(3, 10), surface = a(3, 98), onSurface = a(3, 10),
        surfaceVariant = a(4, 90), onSurfaceVariant = a(4, 30), outline = a(4, 50), outlineVariant = a(4, 80),
        surfaceBright = a(3, 98), surfaceDim = a(3, 87), surfaceContainerLowest = a(3, 100), surfaceContainerLow = a(3, 96),
        surfaceContainer = a(3, 94), surfaceContainerHigh = a(3, 92), surfaceContainerHighest = a(3, 90),
        inverseSurface = a(3, 20), inverseOnSurface = a(3, 95), inversePrimary = a(0, 80), surfaceTint = a(0, 40),
    ) else darkColorScheme(
        primary = a(0, 80), onPrimary = a(0, 20), primaryContainer = a(0, 30), onPrimaryContainer = a(0, 90),
        secondary = a(1, 80), onSecondary = a(1, 20), secondaryContainer = a(1, 30), onSecondaryContainer = a(1, 90),
        tertiary = a(2, 80), onTertiary = a(2, 20), tertiaryContainer = a(2, 30), onTertiaryContainer = a(2, 90),
        background = a(3, 6), onBackground = a(3, 90), surface = a(3, 6), onSurface = a(3, 90),
        surfaceVariant = a(4, 30), onSurfaceVariant = a(4, 80), outline = a(4, 60), outlineVariant = a(4, 30),
        surfaceBright = a(3, 24), surfaceDim = a(3, 6), surfaceContainerLowest = a(3, 4), surfaceContainerLow = a(3, 10),
        surfaceContainer = a(3, 12), surfaceContainerHigh = a(3, 17), surfaceContainerHighest = a(3, 22),
        inverseSurface = a(3, 90), inverseOnSurface = a(3, 20), inversePrimary = a(0, 40), surfaceTint = a(0, 80),
    )
}
