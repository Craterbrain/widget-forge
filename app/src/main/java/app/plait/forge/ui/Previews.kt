package app.plait.forge.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.render.RenderInput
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
    val key = "${t.id}|${t.palette.hashCode()}|${t.layers.hashCode()}|${t.bg.hashCode()}|${values.entries.sortedBy { it.key }}|$widthPx"
    val bmp by produceState(cache.get(key), key) {
        // A new key keeps the old value until we replace it, so always look again.
        value = cache.get(key) ?: withContext(Dispatchers.Default) {
            val h = (widthPx / t.aspect()).toInt()
            CanvasRenderer.render(ctx, t, RenderInput(Vars.collect(ctx, t.params, values, sample = true), photos + mapOf("sys_music_art" to "asset:wallpapers/met_436534.jpg", "sys_youtube_thumb" to "asset:wallpapers/mint_ajilden_blossom.jpg")), widthPx, h, nativeClocks = false).also { cache.put(key, it) }
        }
    }
    // A design with no background (an imported KWGT widget) is made for a wallpaper: show it on a dark one.
    val clear = (t.bg as? app.plait.forge.engine.spec.Fill.Solid)?.let { t.color(it.color) ushr 24 == 0 } == true
    val back = if (clear) modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF2B2150), androidx.compose.ui.graphics.Color(0xFF0F0B26)))) else modifier
    bmp?.let { Image(it.asImageBitmap(), t.name, back.aspectRatio(t.aspect()), contentScale = ContentScale.FillBounds) }
        ?: androidx.compose.foundation.layout.Box(back.aspectRatio(t.aspect()))
}
