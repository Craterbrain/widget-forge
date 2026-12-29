# Widget Forge engine

The library under Widget Forge: it reads a widget **design** (a small JSON file), draws it, keeps it in step with live phone data, and packs it for sharing. The app is one user of it; any Android app can be another.

```kotlin
val forge = Forge(context)

val design = forge.library.get("b:soft_time")!!           // a built-in; forge.readDesign(json).value for your own
val themed = forge.themed(design, colorway = "Strawberry")  // or Monet.WALLPAPER to follow the wallpaper

val picture = forge.render(themed, 600, 600)                // a Bitmap, for a gallery or sharing
val views = forge.remoteViews(themed, values, sizes, tap)   // what an AppWidgetProvider hands to the launcher
val file = forge.exportPack(themed)                         // a .forge file; forge.readPack(bytes) reads one
// readDesign, readReply (an AI reply) and readPack all return Diagnosed: a value, or errors with sentences, and warnings
```

`Forge` (`Forge.kt`) is the front door and the only class most hosts need. The rest is public too, for hosts that want finer control.

## The pieces

| Package | What it is | Android? |
| --- | --- | --- |
| `spec` | The model (`Template`, `Layer`, `Fill`, `Param`) and its JSON (`TemplateJson`), the AI-reply parser (`WidgetReply`), per-widget background override | no (only `org.json`) |
| `pack` | `.forge` files: a zip of `design.json`, `meta.json` and the design's own fonts and pictures | no |
| `kwgt` | Importer for KWGT presets and its formula language | no |
| `catalog` | The community catalog index | no |
| `theme` | Colorways, Material You colors from the wallpaper, palette generation | a little |
| `data` | Live data: the `DataSource` registry and the built-in sources (calendar, weather, music, steps, YouTube, phone health, per-widget counts, Do Not Disturb, brightness, screen time) | yes |
| `render` | `CanvasRenderer` (one drawing path for gallery, editor and widget), `WidgetViews` (RemoteViews with invisible tap buttons and native clocks), `RemoteSpin` (Android 16 spinning records), photo filters | yes |
| `icons` | 15 icon sets, color emoji, jelly and sticker looks, icon recipes, tap actions | yes |
| `segment` | Subject cut-out for photos (ONNX Runtime, on the device) | yes |

## Designs

A design is JSON: a size (`small` 2x2, `medium` 4x2, `large` 4x4), a palette of roles (`bg1 bg2 ink accent card oncard`), an optional list of colorways, parameters the person fills in (text, date, photo, photos, audio) and 1 to 40 layers drawn back to front: `text`, `clock`, `rect`/`ellipse`/`heart`/... shapes, `icon`, `image`, `ring`, `ticks`, `calendar`. Positions and sizes are fractions of the widget, so a design scales to any widget size. `content/src/main/assets/widget-prompt.txt` is the complete field list in the form an AI assistant is given; `content/src/main/assets/templates/` has 200+ working examples.

`{name}` in text, icon names, tap specs and ring values is replaced with a variable: a parameter, a built-in (`{battery_pct}`) or live data from a source.

## Live data: `DataSource`

Every kind of phone data is a `DataSource` in the `DataSources` registry. A host adds its own and every design that names one of its variables gets it, with the permission card, sample values and refresh:

```kotlin
object Garden : PrefixSource(listOf("garden")) {          // provides {garden}, {garden_water}...
    override val id = "garden"
    override val label = "Garden"
    override val why = "shows how thirsty your plants are."   // shown after "This "
    override val access = Access.Permission("com.example.PLANTS")
    override fun isReady(ctx: Context) = ctx.checkSelfPermission("com.example.PLANTS") == PERMISSION_GRANTED
    override fun variables(ctx: Context, used: Set<String>, known: Map<String, String>) = mapOf("garden_water" to read(ctx))
    override val sample = mapOf("garden_water" to "Fine")     // the gallery uses this before anything is allowed
}
Forge.register(Garden)
```

`variables` must be fast (use what `refresh` cached; `refresh` is blocking and runs off the main thread, only while a placed widget uses the source). `used` is every variable the design names, so a source can skip work. `showsCard = false` hides the permission card for data that is not private. `Access` says what the person must grant: a runtime permission, a Settings screen, or `Custom` (the host has its own screen; it finds the source by `id`).

## Taps: `TapHandler`

A layer's `tap` is one string; its prefix picks the handler: `app:` `tel:` `sms:` `url:` `act:` `media:` `sound:` `sys:` `state:`. Add a kind:

```kotlin
object Wave : TapHandler {
    override val prefix = "wave:"
    override fun valid(spec: String) = spec.length > 5
    override fun label(spec: String) = "Wave at " + spec.drop(5)
    override fun pending(ctx: Context, spec: String): PendingIntent? = /* a PendingIntent */
}
Forge.register(Wave)
```

`ActivityTap` is a shortcut for taps that open an Activity (give it an `Intent`). A spec nobody handles is ignored, never run.

## Animation

Anything that moves is described, not coded, and a widget plays by itself: no code runs while it moves.

- **Describing it.** A layer's `motion` is a named loop (`bob`, `sway`, `pulse`, `twinkle`, `rise`, `fall`, `swim`). Anything else is an `anim` (`spec/Anim.kt` has the grammar and the math; plain Kotlin, tested on the JVM): tracks that move one property over the loop (`dx dy rotate scale sx sy alpha`, with easing), staggered `repeat` copies with `step` and `jitter`, and a `pause` to rest between plays. It is a typed `AnimSpec` on the layer, read and written as JSON. The design's `frames` count is the loop.
- **Playing it: smooth by default.** On Android 16 and later a design is built as a small *document* (`RemoteSpin`, using Remote Compose) that the launcher plays by its own clock at the screen's frame rate, with nothing running in the app between frames. Each still run of layers is a picture and each moving layer is a small picture of itself, moved by expressions of the clock (`MotionExpr`: the same math as the frame renderer, tested against it on the JVM), all clipped to the rounded corners. A loop lasts `AnimLimits.loopSeconds(frames)`, the same as the frame version. About 30 to 65 KB, so re-sending it each minute (it has the clock in it) is nothing. Where a document cannot be played (before Android 16), or cannot be built (a picture that steps through photos, more than 8 moving layers), the fallback is *frames*: the loop drawn as that many pictures (frames that look the same, such as a pause, share one) that a `ViewFlipper` steps through, 110 ms with a short cross-fade above 12 frames, 450 ms in steps at 12 or fewer. `AnimLimits` holds these numbers (and a test checks the layouts agree); limits are 60 frames and 24 different pictures. A spinning record turns at a steady speed in the document, and is a still picture on a phone that cannot play one.
- **Closed loops.** A loop that jumps where it starts over is a bug, so it is checked: `Anim.problem` follows every copy through the loop (it may only leap while it cannot be seen) and compares what shows at the end with what shows at the start, as a set (staggered copies hand over to each other). A design with a jump reports it in `Parsed.problems` when read, and `WidgetReply` refuses it with the fix in the sentence.
- **Sending it.** `Forge.push(...)` is the one call a host makes for every update. It sends the whole widget, only the clock drawn over a frame animation, or nothing when what shows has not changed (`WidgetUpdater`, a pure `decide` plus the sending; a frame set is built once and kept in `FrameCache`). `Forge.animation(design)` says what a design will do (loop length, rest, whether it plays smoothly on this phone, problems) for a gallery label or a check before saving.

## Designs from an AI assistant

`AiFeatures` builds the prompt that asks an assistant for a design and `WidgetReply` checks what comes back. The prompt is a short base plus a few lines per feature the host picks (`AiFeatures.ALL`), and the reply validator accepts exactly what the features offer, so a new `DataSource` variable is added to the AI side by adding it to a feature (the tests fail until a variable has a data source and a sample).

## Packs and versions

A `.forge` file is a zip (deflated) with `design.json`, `meta.json` and only the design's own fonts and pictures. Built-in assets (bundled fonts, wallpapers, emoji, icons) are referenced by name and never packed. Two numbers version it: `meta.json` `format` (the container, `Pack.FORMAT`) and `design.json` `schema` (the design language, `SCHEMA_VERSION`). A newer number than the engine knows is refused with a sentence for the person. When a design language change is not backward compatible, raise the number; when it only adds fields, do not.

## State, errors and versions

- **What an engine owns.** A `Forge` has its own data sources (`DataSourceRegistry`), its own kinds of tap (`TapRegistry`) and the memory of what it sent the launcher (`WidgetUpdater`), so two engines in a process do not see each other. `Forge.shared(context)` is the one engine for an app that needs no special setup; hold on to it, because the update memory lives in it. Content-addressed caches (frames, photos, icon paths, fonts) are shared on purpose: a key made of the content cannot be wrong for another engine. `DataSources` and `TapActions` remain as the shared defaults for code with no engine to ask.
- **Errors.** `readDesign`, `readReply` (an AI assistant's reply) and `readPack` all return `Diagnosed<T>`: a value or errors, and warnings. A `Problem` is an English sentence plus a stable `code` (`loop-not-closed`, `newer-app`, `unknown-icon`...), so a host in another language maps the code to its own text.
- **Versions.** The schema number changes only when an old reader would misread a design, and `DesignMigrations` brings older designs up to date. What a design merely *adds* is a feature it lists in `requires` (`anim`, `anim.pause`, `tools`): a reader that does not know one refuses the design and says what it needs, instead of showing a quietly different widget.
- **Layers.** `LayerCodec` reads and writes each kind of layer side by side, and `LayerCodecTest` fails by name if a field of any kind is not saved. A tap is a `TapSpec` (`kind:arg`), a named motion a `NamedMotion`; each has one parser. The motion math has one definition (`MotionExpr`) that the frame renderer evaluates and the launcher document carries.

## Threading

Widget updates run on receiver threads, so the shared caches (fonts, photos, icon paths) are synchronized and rendering can be called from any thread. `DataSource.refresh`, `Pack` reading of big files and the cut-out are blocking: call them off the main thread. `Forge.remoteViews` and `render` are quick enough for a widget update.

## What it asks of the host

The engine's manifest declares `ACCESS_NETWORK_STATE`, the `MediaKeyReceiver` (music buttons) and the sound service. Everything else a source needs is the host's to declare (calendar, activity recognition, notification policy, write settings, usage stats), and only for the sources you ship. The host's manifest must also have a receiver named by `TapActions.TOOL_RECEIVER` if designs use `sys:` or `state:` taps (it calls `SysActions.run` / `WidgetState.tap` and redraws; see `ToolReceiver` in the app).

## Content is a separate module

The engine is code: about 1 MB. The things it draws with live in `content/` (`:content`, artifact `forge-content`, about 47 MB): the 200+ built-in designs, the 15 icon sets, 750 color emoji, the bundled wallpapers, the subject cut-out model and the AI prompt. The engine finds them in the app's merged assets (`templates/`, `icons/`, `emoji/`, `wallpapers/`, `models/`), so any app that includes the content module has them, and an app that leaves it out has an engine with nothing built in:

- `Library.builtIn()` is empty, `forge.library.get("b:...")` is null; the host's own designs (`forge.readDesign`) work as before.
- An icon whose set is missing draws the small "missing icon" square; `Cutout.available(ctx)` is false and `Cutout.cut` throws.
- A host can ship its own content by putting files with the same layout in its own assets.

## Using it from another project

```
./gradlew :engine:publishToMavenLocal :content:publishToMavenLocal
```

```kotlin
implementation("app.plait.forge:forge-engine:0.3.2")
implementation("app.plait.forge:forge-content:0.3.2")   // optional: the built-in designs, icons, emoji, wallpapers and cut-out model
```

Both are Android libraries (minSdk 31). The engine also brings ONNX Runtime (the cut-out) and Remote Compose (spinning records on Android 16).

## Tests

`./gradlew :engine:testDebugUnitTest` (JVM, no emulator; the audits of the shipped designs read `../content/src/main/assets`): the format, packs, formulas, data parsing, the registries (`ExtensionTest` is the worked example of both extension points) and an audit of every shipped design.
