package app.plait.forge

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import app.plait.forge.engine.Library
import app.plait.forge.engine.data.Need
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.render.RemoteSpin
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.render.WidgetViews
import app.plait.forge.engine.spec.ParamType
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.WidgetSize
import java.io.File

/** Debug only: every built-in widget through the real widget pipeline (RemoteViews applied to real views) at several sizes, as PNGs in files/sheet. */
class DebugSheet : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        RemoteSpin.setEnabled(this, false) // the Remote Compose document cannot be applied in this process
        Thread {
            val native = intent.getBooleanExtra("native", false)
            val dir = File(filesDir, if (native) "sheet_native" else "sheet").apply { deleteRecursively(); mkdirs() }
            if (intent.getBooleanExtra("recipes", false)) {
                // every background against several glyphs and finishes, on the blossom wallpaper: rows are backgrounds, columns are glyph + finish
                val kit = app.plait.forge.ui.Kits.get(this, "cherry_blossom")!!
                val cols = listOf<Triple<String?, String?, app.plait.forge.engine.icons.Finish>>(
                    Triple("phosphor-fill:heart", null, app.plait.forge.engine.icons.Finish.JELLY), Triple("lucide:camera", null, app.plait.forge.engine.icons.Finish.FLAT),
                    Triple("emoji:strawberry", null, app.plait.forge.engine.icons.Finish.ORIGINAL), Triple("material-fill:star", null, app.plait.forge.engine.icons.Finish.PALE),
                    Triple("tabler:music", null, app.plait.forge.engine.icons.Finish.JELLY), Triple(null, "com.android.settings", app.plait.forge.engine.icons.Finish.JELLY))
                val rows = app.plait.forge.engine.icons.Bg.entries
                val cell = 150; val bmp = android.graphics.Bitmap.createBitmap(cols.size * cell, rows.size * cell, android.graphics.Bitmap.Config.ARGB_8888)
                val cv = android.graphics.Canvas(bmp)
                app.plait.forge.engine.render.Assets.photo(kit.wallpaper, 1600, this)?.let { cv.drawBitmap(it, null, android.graphics.Rect(0, 0, bmp.width, bmp.height), null) }
                rows.forEachIndexed { r, bgKind ->
                    cols.forEachIndexed { c, (glyph, pkg, fin) ->
                        val rec = app.plait.forge.engine.icons.IconRecipe(bgKind, fin, "asset:wallpapers/forge_gingham_pink.jpg")
                        val st = app.plait.forge.ui.buildStyle(this, 0xFFE0508A.toInt(), app.plait.forge.engine.spec.ShapeKind.RECT, app.plait.forge.engine.icons.IconMaker.Look.CUSTOM, false, 1f, app.plait.forge.engine.icons.JellyStyle(), rec)
                        val ic = if (glyph != null) app.plait.forge.engine.icons.IconMaker.renderGlyph(this, glyph, st, 120, c) else app.plait.forge.engine.icons.IconMaker.render(this, pkg!!, st, 120)
                        if (ic != null) cv.drawBitmap(ic, c * cell + 15f, r * cell + 15f, null)
                    }
                }
                dir.mkdirs(); java.io.FileOutputStream(File(dir, "recipes.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                File(dir, "DONE").writeText("ok"); finish(); return@Thread
            }
            if (intent.getBooleanExtra("reply", false)) {
                // a pasted AI reply (files/reply.json), drawn with the sample live values
                val t = app.plait.forge.engine.spec.WidgetReply.parse(File(filesDir, "reply.json").readText())
                val w = 1000; val h = (w / t.shapeAspect).toInt()
                val bmp = app.plait.forge.engine.render.CanvasRenderer.render(this, t, app.plait.forge.engine.render.RenderInput(app.plait.forge.engine.data.Vars.collect(this, t.params, emptyMap(), sample = true)), w, h, nativeClocks = false)
                dir.mkdirs(); java.io.FileOutputStream(File(dir, "reply.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                File(dir, "DONE").writeText("ok"); finish(); return@Thread
            }
            if (intent.getBooleanExtra("pack", false)) {
                // the icon pack a theme kit would build, at launcher size on the kit's wallpaper
                val kit = app.plait.forge.ui.Kits.get(this, "cherry_blossom")!!
                val style = app.plait.forge.ui.kitIconStyle(this, kit.icons, kit.accent)
                val apps = app.plait.forge.ui.InstalledApps.list(this)
                if (intent.getBooleanExtra("archive", false)) {
                    val entries = apps.map { app.plait.forge.ui.IconEntry(it.pkg, it.label) }
                    val apk = checkNotNull(app.plait.forge.ui.buildIconPackFile(this, entries, style) { style })
                    apk.copyTo(File(dir, "pack.apk"), overwrite = true)
                }
                val cols = 5; val cell = 200; val rows = (apps.size + cols - 1) / cols
                val bmp = android.graphics.Bitmap.createBitmap(cols * cell, rows * cell, android.graphics.Bitmap.Config.ARGB_8888)
                val cv = android.graphics.Canvas(bmp)
                app.plait.forge.engine.render.Assets.photo(kit.wallpaper, 1600, this)?.let { cv.drawBitmap(it, null, android.graphics.Rect(0, 0, bmp.width, bmp.height), null) }
                val lab = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 24f; textAlign = android.graphics.Paint.Align.CENTER; setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK) }
                apps.forEachIndexed { n, a ->
                    val ic = app.plait.forge.engine.icons.IconMaker.render(this, a.pkg, style, 126)
                    val x = (n % cols) * cell + cell / 2f; val y = (n / cols) * cell + 20f
                    if (ic != null) cv.drawBitmap(ic, x - 63, y, null)
                    cv.drawText(a.label.take(12), x, y + 126 + 30, lab)
                }
                dir.mkdirs(); java.io.FileOutputStream(File(dir, "pack.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                File(dir, "DONE").writeText("ok"); finish(); return@Thread
            }
            if (intent.getBooleanExtra("icons", false)) {
                // one row per icon set: the same few motifs, to see every set draws (strokes, fills, evenodd holes)
                val names = listOf("heart", "camera", "cloud", "star", "music", "calendar", "bell", "home", "gift", "align-start")
                val ids = app.plait.forge.engine.icons.Icons.SET_IDS
                val cell = 96; val bmp = android.graphics.Bitmap.createBitmap(cell * names.size, cell * ids.size, android.graphics.Bitmap.Config.ARGB_8888)
                val cv = android.graphics.Canvas(bmp); cv.drawColor(android.graphics.Color.WHITE)
                ids.forEachIndexed { r, id ->
                    val set = app.plait.forge.engine.icons.Icons.set(this, id)
                    names.forEachIndexed { c, n ->
                        val hit = set?.names?.firstOrNull { it == n } ?: set?.names?.firstOrNull { it.startsWith(n) }
                        if (hit != null) app.plait.forge.engine.icons.Icons.draw(this, cv, "$id:$hit", c * cell + cell / 2f, r * cell + cell / 2f, cell * .7f, android.graphics.Color.rgb(120, 30, 70))
                    }
                }
                dir.mkdirs(); java.io.FileOutputStream(File(dir, "icons.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                File(dir, "DONE").writeText("ok"); finish(); return@Thread
            }
            val only = intent.getStringExtra("only")
            val lib = Library(this)
            for (t0 in lib.builtIn().filter { only == null || it.id.removePrefix("b:") in only.split(",") }) {
                // forced phone font: every clock becomes a native TextClock, to check where those are placed
                val forced = intent.getStringExtra("font")
                val t1 = if (forced == null) t0 else t0.copy(layers = t0.layers.map { when (it) {
                    is app.plait.forge.engine.spec.Layer.Clock -> it.copy(font = forced)
                    is app.plait.forge.engine.spec.Layer.Text -> it.copy(font = forced)
                    else -> it } })
                val t = if (native) t1.copy(layers = t1.layers.map { if (it is app.plait.forge.engine.spec.Layer.Clock) it.copy(font = "sys_sans") else it }) else t1
                val sizes = when (t.size) {
                    WidgetSize.SMALL -> listOf(110 to 110, 160 to 160, 250 to 250, 250 to 110, 110 to 250, 70 to 70)
                    WidgetSize.MEDIUM -> listOf(250 to 110, 180 to 110, 320 to 110, 250 to 160, 160 to 250, 400 to 200)
                    WidgetSize.LARGE -> listOf(250 to 250, 160 to 160, 400 to 400, 320 to 250, 250 to 400, 400 to 160)
                }
                for ((w, h) in sizes) runCatching { render(t, w, h)?.let { bmp -> File(dir, "${t.id.removePrefix("b:")}__${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) } } }
                    .onFailure { android.util.Log.e("DebugSheet", "${t.id} ${w}x$h", it) }
            }
            File(dir, "DONE").writeText("ok"); android.util.Log.i("DebugSheet", "done")
            runOnUiThread { finish() }
        }.start()
    }

    private fun render(t: Template, wDp: Int, hDp: Int): Bitmap? {
        val photos = t.params.filter { it.type == ParamType.IMAGE || it.type == ParamType.GALLERY }.associate { it.id to (app.plait.forge.engine.render.SamplePhotos.assetFor(it.id) ?: "asset:wallpapers/mint_ajilden_blossom.jpg") } +
            mapOf("sys_music_art" to "asset:wallpapers/met_436534.jpg", "sys_youtube_thumb" to "asset:wallpapers/mint_ajilden_blossom.jpg")
        val input = RenderInput(Vars.collect(this, t.params, emptyMap(), sample = true, needs = Need.of(t)), photos)
        val rv = WidgetViews.build(this, t, input, listOf(SizeF(wDp.toFloat(), hDp.toFloat())), null)
        val d = resources.displayMetrics.density
        val w = (wDp * d).toInt(); val h = (hDp * d).toInt()
        var out: Bitmap? = null
        runOnUiThread {
            val root = FrameLayout(this)
            val v = rv.apply(this, root)
            root.addView(v, FrameLayout.LayoutParams(w, h))
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, w, h)
            out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        val deadline = System.currentTimeMillis() + 5000
        while (out == null && System.currentTimeMillis() < deadline) Thread.sleep(10)
        return out
    }
}
