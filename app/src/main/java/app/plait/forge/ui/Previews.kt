package app.plait.forge.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.spec.AnimLimits
import app.plait.forge.engine.spec.ParamType
import app.plait.forge.engine.spec.Template
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }

fun Template.aspect(): Float = designAspect ?: (size.defaultWidthDp.toFloat() / size.defaultHeightDp)

/** A template drawn by the same renderer a widget uses, off the main thread, with the values the person typed so far. */
@Composable
fun TemplatePreview(t: Template, values: Map<String, String>, modifier: Modifier = Modifier, widthPx: Int = 720) {
    val ctx = LocalContext.current
    val photos = t.params.filter { it.type == ParamType.IMAGE || it.type == ParamType.GALLERY }.mapNotNull { p -> (values[p.id] ?: app.plait.forge.engine.render.SamplePhotos.assetFor(p.id))?.let { p.id to it } }.toMap().toMutableMap()
    // a design with the subject in front of its text: the photo's cut-out, or (before a photo is chosen) a sample pair
    t.params.filter { it.type == ParamType.IMAGE && t.layers.any { l -> l is app.plait.forge.engine.spec.Layer.Image && l.param == "sys_${it.id}_pop" } }.forEach { p ->
        if (values[p.id] == null) { photos[p.id] = "asset:samples/depth_photo.jpg"; photos["sys_${p.id}_pop"] = "asset:samples/depth_cut.webp" }
        else values[p.id + "_pop"]?.let { photos["sys_${p.id}_pop"] = it }
    }
    values[app.plait.forge.engine.spec.BackgroundOverride.PHOTO]?.let { photos["sys_bgphoto"] = it }
    val extra = mapOf("sys_music_art" to "asset:wallpapers/met_436534.jpg", "sys_youtube_thumb" to "asset:wallpapers/mint_ajilden_blossom.jpg")
    // a design that moves is drawn live, so it moves here as it will on the home screen; a still one is a picture, drawn once and kept
    val live = t.animated && animationsAllowed()
    val clear0 = (t.bg as? app.plait.forge.engine.spec.Fill.Solid)?.let { t.color(it.color) ushr 24 == 0 } == true
    if (live) {
        val liveKey = "${t.id}|${t.layers.hashCode()}|${t.palette.hashCode()}|${values.entries.sortedBy { it.key }}"
        val input = remember(liveKey) { RenderInput(Vars.collect(ctx, t.params, values, sample = true), photos + extra) }
        val frame = if (clear0) modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF2B2150), androidx.compose.ui.graphics.Color(0xFF0F0B26)))) else modifier
        if (t.animatingNow(input.vars)) { LiveTemplate(t, input, frame.aspectRatio(t.aspect())); return }
    }
    val key = "${t.id}|${t.palette.hashCode()}|${t.layers.hashCode()}|${t.bg.hashCode()}|${values.entries.sortedBy { it.key }}|$widthPx"
    val bmp by produceState(cache.get(key), key) {
        // A new key keeps the old value until we replace it, so always look again.
        value = cache.get(key) ?: withContext(Dispatchers.Default) {
            val h = (widthPx / t.aspect()).toInt()
            CanvasRenderer.render(ctx, t, RenderInput(Vars.collect(ctx, t.params, values, sample = true), photos + extra), widthPx, h, nativeClocks = false).also { cache.put(key, it) }
        }
    }
    // A design with no background (an imported KWGT widget) is made for a wallpaper: show it on a dark one.
    val clear = (t.bg as? app.plait.forge.engine.spec.Fill.Solid)?.let { t.color(it.color) ushr 24 == 0 } == true
    val back = if (clear) modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF2B2150), androidx.compose.ui.graphics.Color(0xFF0F0B26)))) else modifier
    bmp?.let { Image(it.asImageBitmap(), t.name, back.aspectRatio(t.aspect()), contentScale = ContentScale.FillBounds) }
        ?: androidx.compose.foundation.layout.Box(back.aspectRatio(t.aspect()))
}


/** Does the phone allow animation? Turning off "remove animations" or setting the animation scale to 0 means it does not, and neither do we. */
@Composable
fun animationsAllowed(): Boolean {
    val ctx = LocalContext.current
    return remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
}

/**
 * Where an animated design is in its loop, 0 up to 1, moving with the screen's clock at about 30 steps a second: what a widget on the home screen does, so what is shown in the
 * app is what the widget will do. A loop takes as long as the design's frames say ([AnimLimits.loopSeconds]). 0 for a still design, when [enabled] is false, or when the phone asks for no animation.
 * Only runs while the screen is showing it (a frame clock that stops with the app).
 */
@Composable
fun rememberLoopPhase(t: Template, enabled: Boolean = true): Float {
    val on = enabled && t.animated && animationsAllowed()
    var phase by remember(t.id) { mutableFloatStateOf(0f) }
    val loop = AnimLimits.loopSeconds(t.animFrames.coerceIn(2, AnimLimits.MAX_FRAMES))
    LaunchedEffect(on, loop) {
        if (!on) { phase = 0f; return@LaunchedEffect }
        var last = 0L
        while (true) withFrameNanos { n -> if (n - last >= 30_000_000L) { last = n; phase = ((n / 1e9) % loop / loop).toFloat() } }
    }
    return if (on) phase else 0f
}

/** An animated design drawn live, straight to the screen, by the renderer a widget uses. */
@Composable
private fun LiveTemplate(t: Template, input: RenderInput, modifier: Modifier) {
    val ctx = LocalContext.current
    val phase = rememberLoopPhase(t)
    androidx.compose.foundation.Canvas(modifier) {
        // the clock in the picture shows the time as it is now
        val frame = RenderInput(input.vars, input.photos, java.util.Calendar.getInstance(), phase)
        drawIntoCanvas { c -> CanvasRenderer.draw(ctx, c.nativeCanvas, t, frame, size.width.toInt(), size.height.toInt(), nativeClocks = false) }
    }
}
