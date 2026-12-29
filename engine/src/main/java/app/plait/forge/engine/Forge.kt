package app.plait.forge.engine

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.SizeF
import android.widget.RemoteViews
import app.plait.forge.engine.data.DataSource
import app.plait.forge.engine.data.DataSourceRegistry
import app.plait.forge.engine.data.MusicState
import app.plait.forge.engine.data.Vars
import app.plait.forge.engine.data.YouTubeData
import app.plait.forge.engine.icons.TapRegistry
import app.plait.forge.engine.icons.TapHandler
import app.plait.forge.engine.pack.Pack
import app.plait.forge.engine.render.AnimationInfo
import app.plait.forge.engine.render.CanvasRenderer
import app.plait.forge.engine.render.WidgetUpdater
import app.plait.forge.engine.render.RemoteSpin
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.render.WidgetViews
import app.plait.forge.engine.icons.Icons
import app.plait.forge.engine.spec.BackgroundOverride
import app.plait.forge.engine.spec.Diagnosed
import app.plait.forge.engine.spec.Diagnostics
import app.plait.forge.engine.spec.ParamType
import app.plait.forge.engine.spec.Template
import app.plait.forge.engine.spec.TemplateJson
import app.plait.forge.engine.theme.Theming

/**
 * The front door to the widget engine: everything a host app does with a design, in one place.
 *
 * ```
 * val forge = Forge(context)
 * val design = forge.parse(json).template!!                  // or forge.library.get("b:soft_time")
 * val bitmap = forge.render(design, 600, 600)                // a picture, for a gallery or a share sheet
 * val views = forge.remoteViews(design, values, sizes, tap)  // what an app widget shows
 * ```
 *
 * A *design* is a [Template] (JSON, see `spec/`). Its *values* are what a person filled in when adding it: text parameters, the chosen photos
 * (as file paths), a background override. The live data in it (`{temp}`, `{steps}`) comes from [DataSources]; see [dataNeeded] and [register].
 * Nothing here touches the network, a permission or storage unless a design names data that needs it, and then only that data.
 */
class Forge(
    context: Context,
    /** The kinds of live data this engine knows; its own, so a host can add some without touching another engine in the process. */
    val sources: DataSourceRegistry = DataSourceRegistry.default,
    /** The kinds of tap this engine knows. */
    val taps: TapRegistry = TapRegistry.default,
) {
    private val ctx = context.applicationContext
    /** What this engine has sent the launcher, per widget. State, so hold on to one engine (see [shared]) rather than making one per call. */
    private val updater = WidgetUpdater()

    /** The built-in designs and the person's own. */
    val library: Library by lazy { Library(ctx) }

    // ---- designs ----

    /** Reads a design from its JSON. The [Diagnosed.value] is null if nothing usable is left; [Diagnosed.warnings] are what was wrong or ignored in one that opens. */
    fun readDesign(json: String, id: String = "design"): Diagnosed<Template> = Diagnostics.design(json, id)

    /**
     * Reads what an AI assistant sent back for the design prompt (see [AiFeatures]). Strict: anything outside what the prompt allows, a loop that would jump, or an icon this app does
     * not have is an error with a sentence to send back to the assistant.
     */
    fun readReply(text: String): Diagnosed<Template> = Diagnostics.reply(text) { Icons.exists(ctx, it) }

    fun toJson(t: Template): String = TemplateJson.toJson(t)

    /** [t] in the colors of [colorway] (a palette name, or the wallpaper's colors; null keeps the design's own) and with the per-widget background in [values] applied. */
    fun themed(t: Template, colorway: String? = null, values: Map<String, String> = emptyMap()): Template =
        BackgroundOverride.apply(Theming.apply(ctx, t, colorway), values)

    // ---- data ----

    /** The data sources a design draws on: ask the person about each one before the widget is placed. */
    fun dataNeeded(t: Template): Set<DataSource> = sources.needed(t)

    /** What `{name}` stands for in [t] right now. With [sample] it is made-up pretty values, so nothing is read and no permission is needed. */
    fun variables(t: Template, values: Map<String, String> = emptyMap(), widgetId: Int = 0, sample: Boolean = false): Map<String, String> =
        Vars.forTemplate(ctx, t, values, widgetId, sample, sources)

    /** Everything a render needs: the variables and the pictures (a person's photos, the cut-out, the cover of what is playing). */
    fun input(t: Template, values: Map<String, String> = emptyMap(), widgetId: Int = 0, sample: Boolean = false): RenderInput {
        val photos = t.params.filter { it.type == ParamType.IMAGE || it.type == ParamType.GALLERY }.mapNotNull { p -> values[p.id]?.let { p.id to it } }.toMap().toMutableMap()
        // the subject cut out of a photo (found when the photo was chosen), for designs that put it in front of their text
        t.params.filter { it.type == ParamType.IMAGE }.forEach { p -> values[p.id + "_pop"]?.let { photos["sys_${p.id}_pop"] = it } }
        values[BackgroundOverride.PHOTO]?.let { photos["sys_bgphoto"] = it }
        if (sample) {
            photos["sys_music_art"] = "asset:wallpapers/met_436534.jpg"; photos["sys_youtube_thumb"] = "asset:wallpapers/mint_ajilden_blossom.jpg"
        } else {
            // the cover of whatever is playing is not something a person picks: the music listener keeps it as a file
            MusicState.artFile(ctx).takeIf { it.isFile }?.let { photos["sys_music_art"] = it.path }
            values["link"]?.let { l -> YouTubeData.thumb(ctx, l) }?.let { photos["sys_youtube_thumb"] = it }
        }
        return RenderInput(variables(t, values, widgetId, sample), photos)
    }

    // ---- pictures and widgets ----

    /** Draws [t] onto [canvas], [width] by [height] px. */
    fun draw(canvas: Canvas, t: Template, width: Int, height: Int, input: RenderInput = input(t, sample = true)) =
        CanvasRenderer.draw(ctx, canvas, t, input, width, height, nativeClocks = false)

    /** A picture of [t]: for galleries, previews and sharing. Clocks are drawn into it, so it is not live. */
    fun render(t: Template, width: Int, height: Int, values: Map<String, String> = emptyMap(), widgetId: Int = 0, sample: Boolean = false): Bitmap =
        Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { draw(Canvas(it), t, it.width, it.height, input(t, values, widgetId, sample)) }

    /** What an app widget shows: a picture with invisible buttons over the tappable layers, and native clocks where a clock is in a system font. One size per entry of [sizes]. */
    fun remoteViews(t: Template, values: Map<String, String>, sizes: List<SizeF>, onTap: PendingIntent? = null, widgetId: Int = 0): RemoteViews =
        WidgetViews.build(ctx, t, input(t, values, widgetId), sizes, onTap, taps)

    /**
     * Sends a widget to the launcher, as little of it as will do: everything, only the clock over an animation, or nothing when what shows has not changed
     * ([WidgetUpdater]). Call it for every update; it keeps track of what was sent. [values] are the widget's own (what the person filled in), [id] its app widget id.
     */
    fun push(mgr: AppWidgetManager, id: Int, t: Template, values: Map<String, String>, sizes: List<SizeF>, onTap: PendingIntent? = null): WidgetUpdater.Sent =
        updater.push(ctx, mgr, id, t, input(t, values, id), sizes, onTap, taps)

    /** Drop what is remembered of a widget that was removed. */
    fun forget(id: Int) = updater.forget(id)

    // ---- animation ----

    /**
     * What an animated design will do, for a gallery label ("Animated, 4.4 s loop") or a check before saving: null for a still. A design with [AnimationInfo.problems]
     * would jump or not fit; `Parsed.problems` carries the same per-layer findings when a design is read.
     */
    fun animation(t: Template): AnimationInfo? = AnimationInfo.of(t)?.withSmooth(RemoteSpin.enabled(ctx) && RemoteSpin.documentable(t))

    // ---- sharing ----

    /** A `.forge` file: the design and its own fonts and pictures. Built-in assets are named, never packed. */
    fun exportPack(t: Template, author: String = ""): ByteArray = Pack.export(t, author)

    /** Reads a `.forge` file. Save the value with [Library.saveImported]; [Diagnosed.warnings] are the notes that came with it. */
    fun readPack(bytes: ByteArray): Diagnosed<Pack.Result> = Diagnostics.pack(bytes)

    /** Adds a kind of live data to this engine's designs (replaces a built-in one with the same id). */
    fun register(source: DataSource) = sources.register(source)

    /** Adds a kind of tap (`wave:hello`) to this engine. */
    fun register(handler: TapHandler) = taps.register(handler)

    companion object {
        @Volatile private var shared: Forge? = null

        /** One engine for the whole app, with the default registries: what a host that does not need its own configuration should use, so what was sent to the launcher is remembered. */
        fun shared(context: Context): Forge = shared ?: synchronized(this) { shared ?: Forge(context).also { shared = it } }
    }
}
