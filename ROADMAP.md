# Widget Forge roadmap

Goal: what Widget Club does (designer-made widgets, a big catalog, a editor), but open, ad-free, private, and with widgets
that behave like real widgets. Reference teardown: `../widgetclub-teardown/FINDINGS.md`. Dashboard shape: Kuper/Blueprint
(`refs/`, CC BY-SA 4.0: read for ideas, copy no code).

## Decisions (and why)
1. **Hybrid rendering.** Art is one bitmap; clock/date layers are native `TextClock`s placed with the API 31 layout setters.
   Native views tick with no alarm and no battery cost; a bitmap clock needs a wakeup per minute and lags. (Built, M0.)
2. **Real sizes.** Render for every size in `OPTION_APPWIDGET_SIZES` and hand the launcher a `RemoteViews(Map<SizeF,...>)`.
   Bitmaps made for a guessed size stretch (the prototype did). (Built, M0.)
3. **Template = versioned JSON** (`schema`), fractions of the canvas, so one design fits any size. Unknown layers are reported
   and skipped; a newer schema is refused with a clear message. Catalog = static files in a git repo, no backend. (Built, M0.)
4. **One renderer** (`CanvasRenderer`) for gallery, editor and widget bitmaps, so a preview cannot disagree with the widget.
5. **Modules:** `:engine` (spec, data, render; no UI) and `:app` (Compose UI, providers, alarms). A third module only if something earns it.
6. **No tracking, no ads, no account.** Permissions only when a module needs one, each asked in context.
7. **Icons:** UI chrome only from `plait-design` (`icons.txt`). Template art may use the sets in `ICONS.md` (license-checked).

## Milestones
- **M0 (done)** prototype -> `:engine` / `:app` split.
- **M1 Solid widgets (mostly done 2026-12-26).** Real per-size rendering, tap-to-customize, boot re-arm, previews, shrink-to-fit text, 18 JVM tests.
  Found on the emulator: **a launcher does not load an app's bundled fonts** into a native TextClock (system families work, `res/font` does not).
  So: clocks in system faces are native (no wakeups); clocks in bundled fonts are drawn into the picture and redrawn every minute on an exact
  alarm (`USE_EXACT_ALARM`; verified 9:19 -> 9:20 on the emulator). Still to do: picker previews (`setWidgetPreview`), verify battery/redraw on a real phone,
  measure the RemoteViews bitmap memory limit, screenshot test of every template at 3 sizes.
- **M2 Your own designs (done 2026-12-26).** Library of 28 templates x 10 colorways, detail screen (colorway, name/date/photo fields), Mine tab, Compose editor
  (drag/pinch/twist on the live canvas, Edit/Add/Layers/Design tabs, fonts shown in themselves, color sheet, stickers, undo/redo, leave-without-saving guard).
  Next: caps and spacing controls in the editor, text-ask toggle polish, colorway editing, reorder by drag.
- **M2.5 KWGT import (first pass 2026-12-26).** `.kwgt` -> template: text, date/time (live), battery, shapes, battery ring, pictures and fonts inside the file,
  stacks, root scale, caps and spacing; opens from Files (VIEW intent) or Mine > Import. Formula-driven things (weather, music, conditions) are left out and listed.
  Calibrated against the samples' own thumbnails (`tools/kwgt-compare.sh`): one Kustom unit = 2.225 px (within 0.2% on two presets);
  a group's content is placed as a block by its middle; icon fonts and their names come from the file; stacks honor padding; outer shadows are one soft shadow.
  `kuper type` and `kuper strip` now match their thumbnails in layout and fonts. Known gaps: formula-driven parts (weather icons, the calendar grid of `kuper calendar`,
  music) are dropped and reported; `position_anchor`, gradients, rotation, `paint_mode`, curved text (drawn straight) are not handled; the unit constant was
  measured on one author's presets, so check a preset from another author.
- **M2.6 Monet color (2026-12-26).** `engine/.../theme/Monet.kt`: five tonal families from the wallpaper (Android's own `system_*` colors) or from one picked color
  (OKLCH, no library); six standard roles for the library designs; `Recolor` maps an imported design's arbitrary colors onto the palette by lightness and hue
  (grays to neutrals, most-used hue to accent 1, then 3, then 2; transparency kept). Settings (palette icon): Own colors / Wallpaper / My color, and "Use Monet on all my widgets".
  Per widget: a Monet swatch, a Pick swatch (any color) and the design's own colorways. The app UI follows a custom color through a new optional
  `colorScheme` parameter on `PlaitTheme` (**uncommitted change in `~/Projects/plait-design`**). Widgets in Monet redraw every 15 min so they follow the wallpaper and light/dark;
  opening the app refreshes them at once. The launcher icon is adaptive with a monochrome layer (themed icons). Not yet: icon packs / shortcuts in Monet.
- **M2.7 Icons, KWGT depth, icon changer (2026-12-26).**
  *Icons:* 4,700 icons in six styles (Iconoir outline/solid, Phosphor rounded/bubbly, Material rounded/solid; `tools/make_icons.py`), an `icon` layer (stroke or fill,
  line weight, tint, tilt), any installed app's own icon, icons that follow the battery (`{battery_icon}`, `{charge_icon}`), and **tap actions** on icons, images and shapes:
  open an app, call or message a number (`tel:{phone}` reads a field filled in when adding the widget), a website, or camera, alarms, calendar, maps, settings...
  Editor: picker with search and a My apps tab; "when tapped" chooser. A tap on the camera icon of a placed widget opens the camera (emulator).
  *KWGT:* numeric formula evaluator (`gv`, `si`, `if`, `mu`, arithmetic) so presets that size everything from a `side` global import correctly; colors from globals and `ce(alpha)`;
  analog hands (rotating containers, pivot, hour/minute; second hands are left out), tick rings, triangles/hexagons/arcs/slices, `df(x, r1m)` time offsets, merged live
  date patterns, caps and spacing, anchors, padding shift, Material icon names mapped to our catalog, `colorize` tint, a text with no expression = the time.
  Corpus (54 presets, 3 authors): 52 import. Left out and reported: weather/music (no data yet), formula-chosen pictures/icons, PATH shapes, second hands.
  *Icon changer* (Icons tab): pick apps, a shape (rounded, circle, flower, hexagon, heart, arch), a look (original, glyph from the app's themed/monochrome layer, bold) and Monet or a color;
  each becomes a pinned shortcut with a generated icon (works on any launcher; the system asks about each, and the app asks the next on return).
  *Not done:* exporting a real icon-pack APK (Blueprint-style, for launchers that apply packs), applying packs to all apps at once, a credits screen for `NOTICE.md`.
- **M3 Content layers (done 2026-12-27).** Icons (above); photo **slideshows** (a `gallery` parameter, up to 8 photos, change every 15 min to a day); **gradient text**;
  **import your own font** (.ttf/.otf, kept in the design's folder and carried in packs); 22 bundled OFL fonts; museum and Mint photographs as design backgrounds (`asset:`).
- **M4 Data sources (done 2026-12-27, each opt-in).** A design declares what it reads from its variables (`Need`): the Detail screen then shows "This widget uses" cards that
  explain it in plain words and ask only then. *Calendar*: next 3 events (READ_CALENDAR), verified with real events on the emulator. *Weather*: Open-Meteo, a city picked by name
  (no location permission, only coordinates sent), cached 30 min, verified live (Osaka). *Music*: a notification listener reads title, artist, cover, state; play/pause/next/previous
  buttons use media keys and need no permission; not verifiable on the emulator (no player). *Steps*: the phone's step counter with a daily baseline (ACTIVITY_RECOGNITION); the emulator has no sensor.
  Gallery previews use sample values so a design is judged before anything is allowed. INTERNET is used only for weather and catalogs.
- **M5 Share (done 2026-12-27).** `.forge` pack (design + its fonts and pictures, never your photos): Share button on every design (FileProvider + chooser), open/share-to-us import, size and
- **Unsplash search (done 2026-12-26).** Photo params and the Walls tab can search Unsplash (own Access Key, entered once, stored on the device, sent only to Unsplash). Safe-content filter on, photographer credit + link with UTM kept, download tracked when a photo is used. Tested against `tools/fake_unsplash.py`; live Unsplash untested. Shipping widely needs production approval and a key proxy.
- **Tap on anything + jelly icons (done 2026-12-26).** Every layer (text, time, photo, ring, calendar, shape, icon) can have a tap action, chosen in the layer panel; up to 8 per widget. Jelly icons (`icons/Jelly.kt`, reworked from the user's jelly photo references: the glyph itself is the jelly, with a pale clear rim, deep edge, glowing core, edge highlights, bubbles and a colored shadow; `jelly-tile` is the older glossy tile; `JellyPack` exports a whole set as a zip of jelly PNGs, 778 glyphs in about 30 s on the emulator); an Icon layer `style: jelly`, an app look in the Icons tab, and a glyph maker that pins a shortcut. Tap boxes on text/time and the layer-panel flows are not yet tried on a placed widget.
  path limits. **Community catalog**: any folder with an `index.json` and `.forge` packs (`tools/make_catalog.py`); the app lists it, downloads a pack and checks its SHA-256 and size first.
  Verified end to end against a local server. Integrity, not authenticity: packs are not signed, so only add catalogs you trust. Not done: signed packs, previews in the catalog list, search.
- **Parity pass (2026-12-27).** See `PARITY.md`: flip clocks, daily fortunes, reminders and animated widgets (layer `motion`, `frames`, ViewFlipper) added; GIF widgets and voice (tap-to-play) widgets added too; video wallpaper and YouTube widgets, camera + filters, the live memo pill and subject cut-out added too: every Widget Club kind is now covered (`PARITY.md`).
- **Mood-board home (2026-12-27).** Guided by how Widget Club feels to use: the app opens on a feed of complete home screens (**theme kits**: wallpaper + widgets + icon style, 24 of them, filtered by Cute / Minimal / Y2K / Neutral / Neon / Dark, `tools/make_kits.py` -> `assets/kits.json`), a full-phone preview, and one "Use this kit" button (wallpaper set, widgets confirmed one by one, icon style carried to the Icons screen). Three tabs: **Explore** (Themes, Widgets, Icons, Wallpapers), **Create** (widget by size then kind, icon set, wallpaper), **Mine** (your designs, colors, import, help, about). A gray bar appears when the home app can't take widgets or shortcuts. No ads, no premium, no sign-up, by decision. Not copied: numbered slots, the shared drawing widget (needs a server), the chat bot (written help instead).
- **Color pass (2026-12-27).** Contrast is measured, not eyeballed. `tools/contrast_audit.py` checks every colorway's role pairs (text 4.5:1, icons and shapes 3:1, WCAG 1.4.3 / 1.4.11): 16 pairs failed, mostly `accent`, so seven colorways got a same-hue accent that clears 3:1 (Strawberry `#dc286a`, Lavender `#7946df`, Butter `#c46900`, Matcha `#448020`, Peach `#cb3916`, Sky `#2a71e4`, Y2K electric cobalt `#0a2fd6`); now 0 failing. Kit icon colors come from `tools/make_kits.py` + `tools/color.py` (OKLCH): the wallpaper's own hue behind the icons, a hand-picked hue by harmony (complement for pop, split for a softer pop, analogous for calm), lightness searched until the icon, as the app draws it, clears 3:1 on most (25th percentile) of the pixels behind it; if a glyph-only icon cannot, the kit moves to glossy tiles, and if a mid-tone wallpaper still cannot, a soft scrim (dark or light fade behind the icon area, `scrim` in `kits.json`, applied to the preview and to the real wallpaper) is added at the weakest strength that works. 60-30-10: quiet wallpaper, supporting widgets, accent kept to icons and small details.
- **Icon pairing + icon widgets (2026-12-27).** From Widget Club's icon picker: Explore > Icons is now a pairing list (picture → the app it opens, checkboxes, tap a picture to edit words / glyph / own photo with zoom and position, `+ My picture` for photos), and "Set icons" asks how to place them: `IconWidget` (`app/.../IconWidget.kt`, a 1×1 provider, no badge, may not fit a launcher's dock) or pinned shortcuts (badge, anywhere). Help explains the badge, originals staying until Removed, and no notification dots.
- **Icon packs for third-party launchers (2026-12-27).** `IconPack.kt`: the template pack (`tools/iconpack/make_template.sh`: aapt2 + javac + d8, 400 placeholder slots, activity with the launchers' pack intent filters, targetSdk 28 so resources need no alignment) is filled on the phone (real icons into the slots, `assets/appfilter.xml` mapping every launcher activity, a fallback `iconback`/`iconmask` for unmapped apps), signed with apksig (v2+v3) using an Android Keystore key, and installed through `PackageInstaller` (needs "install unknown apps" allowed once). Same package every time, so Update replaces it. Not done: previews of the pack inside the app, the Pixel launcher (no pack support), more than 400 apps.
- **Color strip on Widgets (2026-12-27).** Explore > Widgets has a row of swatches (Monet, Original, the ten colorways, Pick…): one tap re-colors every preview in the feed; tapping the Widgets button again hides or shows the row (the dot on it shows which). The choice (`BrowseColor`) is kept, and Create, Mine and a design's detail page start in it.
- **Spinning records (2026-12-27).** After hours, Vinyl, CD and Vinyl player show the cover of what is playing in the middle of the record (`sys_music_art`, nothing drawn when there is none), turn while music plays (`spin` motion, 10 frames, new template field `animateWhen: music_playing` so a paused record is a still picture), and open the app that is playing when tapped (`{music_open}`: `app:<package>` of the media session, else the phone's music app). Vinyl and CD keep your own photo until music plays. Frames now get up to 2.4 million pixels in total instead of a fraction of the screen, so covers stay sharp; and an update now clears and hides the frame flipper explicitly, because launchers re-apply updates on top of the old view (paused widgets kept spinning before). Tested with a faked now-playing state on the emulator (no media player there).
- **Smooth spinning with Remote Compose (2026-12-27).** On Android 16+ a spinning record is now one small document the launcher plays itself (`render/RemoteSpin.kt`, `androidx.compose.remote:remote-creation-android:1.0.0-alpha26` pinned): the still scene as a picture, each spinner (the cover) as its own picture turned by the launcher's clock (`FLOAT_CONTINUOUS_SEC * 120` degrees), taps as layout click actions (`onClick(HostAction(id))` plus `setOnClickPendingIntent(id)`). Nothing wakes the app between frames. Switch in Colors ("Smooth spinning on widgets (Android 16+)", default on); any failure, the setting off, or Android 15 and older falls back to the 24-frame cross-faded flipper (`forge_widget_spin.xml`). **The bug that took an afternoon:** `RemoteComposeWriter.buffer()` returns the writer's whole 1 MB backing array, zero-padded; the platform reads every byte as an operation and stops at 20,000 with "Too many operations executed", even for an empty document. Hand the platform `buffer().copyOf(bufferSize())`. Also: `addClickArea` makes the player outline and label the area on debug builds; the layout `onClick` modifier does not. Verified on the Android 16 emulator in Lawnchair 16 and the AOSP launcher: spins continuously, pauses to a still picture, resumes, taps open the playing app. Only spin motion is converted; bob, sway, swim, rise and pulse designs (fish, balloons, petals) still use frames and could move to expressions the same way. Not tried on a real Android 16 phone or the Pixel launcher.
- **M6 Extras.** Generated + Met CC0 wallpapers (`WALLPAPERS.md`), themed shortcuts, video wallpaper.
- **Release.** Own signing key, GitHub release APK, F-Droid metadata. Not tried on a phone yet.

## Widget Club look (from its Play screenshots and the bundled previews)
Photo-first designs, glass cards over photos, polaroid stacks, heart/arch/flower photo crops, CD and vinyl discs, retro TV, iPod, serif month calendars, themed packs
(coquette cherries, ocean, cottage, kawaii, starry night). 59 designs now (icons, analog clocks, docks); the photo ones need a photo param (placeholder heart until chosen). Not yet: music players
(need M4), animated GIF/aquarium widgets, 3D glossy stickers, weather.

## Known gaps today
Pinned widgets on the emulator launcher drop on every app update (reinstall, re-pin: `tools/emu-pin.sh`). No widget-picker previews. Photo widgets untested with a real photo.
Imported-design previews can be very tall. Designs scale to the widget's *height*, so an odd launcher cell shape (a very tall 2x2) stretches their spacing.

## Polish pass (2026-12-27)
- Designs always letterbox to their own shape (`Template.shapeAspect`), never stretch; stale pictures use `fitCenter`; native clocks sit inside the design box.
- Text keeps a 4% edge margin and a floor of 8.8 dp (`tools/make_library.py` `floor_text`).
- Providers declare min/max resize sizes (`app/src/main/res/xml/*_provider.xml`).
- Remote Compose root uses `SCALE_FIT`, so a resized spinning record scales, not stretches.
- Debug harness: `DebugSheet` (debug builds) renders every template at 6 sizes; `tools/sheet.py` makes contact sheets. Run `adb shell am start -n app.plait.forge/.DebugSheet [-e only a,b]`, pull `files/sheet` with `run-as`.

## Cutesy pass (2026-12-27)
26 new designs (library now 149): gingham, bow, cherries, butterflies, strawberry milk, dear diary, love letter, ballet pearls, daisy, rainbow, sticker name, washi note, scrapbook, kitty, wish star, lip gloss, sparkle weather, bunny steps, angel, planner, cottage mushroom, cloud battery, bow frame, candy countdown, ribbon photo. Source: `tools/make_library.py`, section "Cutesy & girly". Inspired by Widget Club's girly/kawaii/Y2K/coquette galleries (themes only, no assets copied).

## More designs and kits (2026-12-27)
- Phone fonts: every font file the system lists (`SystemFonts`) is offered in the font row as "Phone: <name>", id `sys:<file>`; engine `render/PhoneFonts.kt`. Drawn into the picture (not native clocks), so they work on every launcher. Debug sheet takes `-e font sys:ComingSoon.ttf`.
- 25 more designs (library now 174): donut, boba, ice cream, cupcake, matcha, frog, duck, panda, bear, sunflower, tulips, moon phase, zodiac, water tracker, mood, habit dots, study countdown, heart calendar, bow polaroid, heart-frame photo, kawaii weather, sakura, rainbow date, disco ball, notes app.
- 12 more kits (36 total, `tools/make_kits.py`): gingham picnic, balletcore, dear diary, kawaii sky, wish upon a star, cottage mushroom, cherry gloss, Y2K stickers, lavender wings, peach bunny, midnight wish, sweet planner.

## Icon editor: mix and match, more icon sets (2026-12-27)
- Icon sets: 13 now (added Lucide, Tabler + solid, Bootstrap + solid, Heroicons + solid). Data starting `e:` was drawn with fill-rule evenodd. Remix, Arcticons and Flaticon deliberately not used (see `ICONS.md`).
- Icon picker has an "All styles" tab: type a word, see it in every set.
- Icon changer: "Mix & match" sheet (pick shapes, looks, colors; Shuffle deals them across the ticked or all icons; "in order" option; reset). Each icon can also override look, shape and color in its own edit sheet (`IconEntry.look/shape/color`, `styleOf(e)` in `IconChanger.kt`). Icon pack and shortcuts use each icon's own style.
- Debug: `am start -n app.plait.forge/.DebugSheet --ez icons true` draws a motif row per icon set into files/sheet/icons.png.
- Fluent UI System Icons (MIT, Microsoft) added as "Fluent" and "Fluent solid" (15 sets). Fluent *Emoji* (multi-color art) is not in; it would need a colored-SVG path, a separate feature.

## Emoji and stickers (2026-12-27)
- Fluent Emoji (MIT), 748 in 3D style, bundled as 160 px WebP (`content/src/main/assets/emoji`, `tools/make_emoji.py`, ~3.3 MB). Icon id `emoji:<slug>`, drawn by `Icons.draw` as a colored bitmap (layer color ignored). Picker has an "Emoji" tab (searchable by words) and "All styles" includes them. In the icon changer an emoji sits on the style's tile (jelly tile for the jelly look).
- Stickers: Icon layer with `style: "sticker"` draws any icon (emoji best) with a white die-cut edge and soft shadow (`icons/Stickers.kt`). Editor: Add > Sticker opens the emoji picker; "Sticker edge" switch on any icon layer. 8 sticker designs in the library (182 total).
- Other Fluent emoji styles (Flat/Color SVG, High Contrast) not bundled: they need a colored-SVG renderer.

## Interface polish (2026-12-27)
- Editor: tapping the canvas skips clear layers and prefers something smaller than a full-widget background (`pickLayer` in `EditorModel.kt`); before, widgets with an invisible full-size tap layer could not select anything. Quick bar under the picture (duplicate, front, back, center across/down, delete); pink center guides when a layer sits on the middle; with nothing selected the panel offers the Add tiles; canvas capped at 330 dp so the settings panel gets the rest of the screen; Customize keeps the chosen colorway; font row is one button opening a searchable sheet (yours, bundled, built-in phone, files on the phone) with editable preview words.
- Browse: search boxes on Widgets (names, kinds, icons) and Themes; "Stickers" category was missing from the chips.

## Kit icons and music access (2026-12-27)
- Theme kits can set icons: on icon-pack launchers (`IconPackSupport`: Lawnchair, Nova, Niagara, Smart, Action) "Use this kit" builds a pack for every app in the kit's style (`kitIconStyle`, one accent color, glossy tile, pale glyph via `JellyStyle.pale`) and installs it (needs "install unknown apps" once, then the launcher's icon-pack setting; Lawnchair picked it up on the user's phone). "Icons only" button. Order: widgets, icon pack, wallpaper last (the wallpaper changes system colors and restarts the app).
- `GlyphGuess`: apps without a themed (monochrome) layer get a clean catalog glyph chosen from their name (phone, chat, camera...) instead of a blobby silhouette.
- Home screen shows a bar when a placed widget uses Music and notification access is off (Widget Forge's listener was NOT enabled on the user's phone: no album art until it is). Sideloaded apps may need Settings > Apps > Widget Forge > Allow restricted settings first.

## Themes reworked (2026-12-27)
- 66 kits (was 36), all built from the cute widgets (stickers, ballet, gingham, kawaii animals, planners). Mix of photographs and paintings (every bundled wallpaper is now used), 18 drawn wallpapers (`tools/make_wallpapers.py`: gingham x3, polka x2, hearts, starry night, candy stripes, clouds, watercolor, pastel mesh, glitter x2, daisies, Y2K checker, satin, peach and cotton-candy meshes; they also appear in the Wallpapers tab) and soft gradients.
- `tools/make_kits.py`: `K(...)` + `LAY` layouts (A: 2 small + wide, B: wide + 2 small, C: 4 small, D: large, E: 2 wide); icon color hues lean pink/berry and fall back through other hues until contrast passes. Style chips: Cute, Coquette, Dreamy, Sweet, Y2K, Neon, Dark.

## Records: smooth only (2026-12-27)
- Spinning records (CD, vinyl, After hours, Now vinyl...) turn only through the Remote Compose document (Android 16+). No frame fallback: on an older phone, or if the document cannot be built, the record is drawn still. The "Smooth spinning" switch is gone.
- Bug: the CD showed cropped to its top-left quarter, "until resized larger". The player does NOT scale a document to the box it lands in (the `setRootContentBehavior` SCALE_FIT call does nothing on the emulator's player): a document built for another size is shown at its own pixel size. Animated widgets were drawn for the largest size only. Records now get one document per size the launcher lists.
- Bug: the CD's shine, ring and hub (layers above the record) were covered by the spinning art, because the still scene was drawn under all spinners. The still layers are now split into one bitmap below and one above the spinners.
- Verified on the plait36 emulator (API 36, Lawnchair): CD placed, spins, hub on top, shrunk to one cell wide and enlarged by dragging the handles, never cropped or stretched. A fake song for testing: `shared_prefs/music.xml` + `files/music_art.png` under run-as.

## Cut-out on the phone (2026-12-27)
- First try on the Pixel 8 Pro crashed (SIGABRT in `GetMethodID` from ONNX Runtime's native `convertToTensorInfo`): the release build's R8 stripped Java members that ORT's native code looks up by name. Fixed with `app/proguard-rules.pro` (keep `ai.onnxruntime.**`, and `androidx.compose.remote.**` for the spinning widgets). **Always smoke-test the release build, not only debug.**
- Second try never finished: the first-use NNAPI probe (compiling the 8-bit IS-Net for the accelerator) ran for minutes. NNAPI is gone; `Cutout` runs on the CPU only. On the phone the CPU run takes a few seconds and the labrador test photo came out clean. 0.1.8 (versionCode 9).

## Depth widgets: the subject in front of the time (2026-12-27)
- Five designs in Photos (depth_big, depth_time, depth_wide, depth_script, depth_name): the whole photo as the background, the time drawn over it, then the photo's cut-out subject drawn on top, so part of the subject overlaps the time like the iPhone lock screen. Layer order is photo, scrim, clock, `sys_photo_pop` (the cut-out).
- How: a design with an image layer `param: "sys_<id>_pop"` opts in. After a photo is chosen the Detail screen runs `DepthSubject` (`ui/PhotoTools.kt`): IS-Net on the phone, saved as `<id>_pop` + `<id>_popsrc` in the widget's values; `Widgets.inputFor` and `TemplatePreview` hand it to the renderer as `sys_<id>_pop`. It re-runs when the photo changes (new pick, a filter). The manual "Cut out the subject" button is hidden for these (it would throw the background away).
- Preview before a photo is chosen: `samples/depth_photo.jpg` + `depth_cut.webp` (same canvas, the astronaut). Tested on the emulator with the original astronaut photo. Not tried on the phone with a person yet.
- Gallery/slideshow photo params and bitmap fonts only: clocks must be bundled fonts, since a native system-font clock would sit above the subject.

## Update check (2026-12-28)
- About screen: "Check for updates" asks the GitHub releases API for the newest published release (`engine/.../data/Updates.kt`, compares `v0.2.0` style tags with the app's versionName) and says whether a newer one exists; "Latest release" / "Get x.y.z" opens the release page in the browser. Manual only, so the "nothing is sent unless you switch it on" promise holds; the app never downloads or installs an update itself.
- Credits list names Lucide, Tabler, Bootstrap, Heroicons, Fluent icons properly and credits Fluent Emoji.

## Automatic update check, and the icon / AI-design work (2026-12-28)
- Update check when the app opens: at most every six hours, off-switch on the About screen, a bar on Explore offers the new version once ("Get it" opens the release page, "Not now" hides that version). `UpdateCheck` in `ui/Screens.kt`.
- Included in this release from the other session's working tree: the icon pack with its own `pack_icon`, `IconMix` (mix-and-match for icons), the AI-assisted widget design sheet (`AiWidgetSheet`, `WidgetReply`, `widget-prompt.txt`), the `night_crossing` widget.

## AI designs can be live (2026-12-28)
- Problem: a pasted "day forecast" came out static because the paste format only allowed battery and year values and had no icon layer, and the app had no forecast data.
- Weather now has the next six hours (`{h1_time}` `{h1_temp}` `{h1_icon}` ... `h6`) and the next five days (`{d1_name}` `{d1_hi}` `{d1_lo}` `{d1_icon}` `{d1_text}` `{d1_rain}`, d1 = tomorrow), `{rain}` (chance today), `{sunrise}`, `{sunset}`; one Open-Meteo request (hourly + daily, 6 days). Older cached answers still read (forecast values show `--` until the next refresh). The forecast names count as the Weather need.
- `WidgetReply` accepts every live value (weather, steps, calendar, music) and a new `icon` layer (`material-fill:name`, or `material-fill:{weather_icon}` / `{h1_icon}` / `{d1_icon}`); rings may use `steps_pct`. The prompt (`widget-prompt.txt`, written by `tools/make_library.py`) lists all of them and tells the assistant never to type forecasts, temperatures or counts. Debug: `am start -n app.plait.forge/.DebugSheet --ez reply true` draws `files/reply.json` with the sample values.

## Any background with any glyph (2026-12-28)
- Icons are now two choices: a background (`Bg`: none, flat, jelly, glass, gradient, pattern/picture) and a glyph finish (`Finish`: jelly, solid, pale, original colors), set on the glyph of any set, any emoji or an app's own. `IconRecipe` + `IconRecipes.render` (engine/icons/IconRecipe.kt), `Look.CUSTOM`. Patterns are the drawn `forge_*` wallpapers or the person's own picture.
- Icon changer: Set style > Look > Custom shows Background, Glyph (finish) and pattern pickers; each icon's Style tab can override background, finish and pattern (any of them turns that icon Custom); Mix & match has Backgrounds and Glyph finishes, and "Shuffle the glyphs too" (every set, emoji, outline or solid sets). All of it flows into pins, icon widgets and the icon pack.
- Debug: `am start -n app.plait.forge/.DebugSheet --ez recipes true` draws every background against several glyphs and finishes.

## Themes use the new icon recipes, and search widgets (2026-12-28)
- Kits can carry an icon `recipe` (background, glyph finish, shape, pattern picture, emoji glyphs; `tools/make_kits.py` `R(...)`, `Kit.recipe` in `ui/Kits.kt`). 20 themes were redone with one: patterned tiles (gingham, polka dots, hearts, candy stripes, daisies, glitter, satin), glass, gradient, jelly and flat tiles; heart, circle and flower shapes; Sugar rush, Strawberry milk, Unicorn dreams, Teddy picnic and Kawaii sky use emoji glyphs (`GlyphGuess.emoji`: phone -> telephone, camera -> camera ...). The preview, the icon pack and the Icons tab all start from the same style (`kitIconStyle(ctx, kit)`); colorful glyphs get a pale tile with the accent as a rim (`soft` in `IconRecipes`). Recipe kits steer the accent to pinks and berries.
- 27 more emoji (gear, folder, magnifier, shopping, battery, shield, play, memo, automobile...) so apps map to fitting emoji.
- Search widgets (category Search): Search bar, Glass search, Cute search, Search and shortcuts (maps, videos, images, assistant), Search button. New tap actions `act:search` (the phone's search; a browser start page if nothing handles it), `act:voice`, `act:assistant`. The words in the bar are an editable parameter. A pasted-on text box is not possible in a widget, so a tap opens the phone's own search.

## Less chrome (2026-12-28)
- The palette (Colors) button left the top bar; app colors are still under Mine. On Themes and Widgets, scrolling down folds away the notices, the section tabs, the search box, the color strip and the bottom navigation, leaving the title bar and the category chips; scrolling up brings them back (`LocalChrome` and a nested-scroll connection in `HomeScreen`, `ui/Screens.kt`).

## Audit: dead code and things not wired in (2026-12-28)
- Method: a scan for declarations nothing refers to (`/tmp`-style script, comments and strings handled), Android lint on both modules, an unused-resources and fonts check, a manifest-components check, an editor-fields check (which layer fields no control could set) and a data audit of all 193 built-in templates (variables, icons, emoji, fonts, taps, wallpapers).
- Fixed, real bugs: five network or file reads used `readNBytes(int)` and three calls used the typed `getParcelableExtra` / `getParcelableArrayList` (Android 13+ APIs) with minSdk 31: they would have crashed on Android 12 (now `readUpTo` in `engine/util/Streams.kt`, `IntentCompat`, `BundleCompat`). The `.forge` / `.kwgt` open-with filters had no host (lint AppLinkUrlError). The boot/update receiver now checks its action. Lint is at 0 errors in both modules (the Remote Compose "restricted API" and the exact-alarm warnings are deliberate and documented where they are silenced).
- Fixed, not wired: text and clock layers had CAPITAL LETTERS, letter spacing and (clock) a time offset in the engine and no controls (now there: "Hours ahead" makes a world clock); layers could have a looping motion (bob, rock, pulse, twinkle, float, fall, swim) but only the built-in designs used it (now a Motion row for text, shapes, icons and pictures, which also sets the design's frame count); pictures had a "show the whole picture" (contain) mode with no switch.
- Removed: `LiveWall.isActive`, `Library.addFile`, the `defaults()` stub that always returned an empty map, an Android-version check in `Sounds.kt` that was always true. Help text updated (icon pack now via a theme's Install the icons; the update check is listed under what uses the internet).
- Checked and fine: every manifest component is used, every Fonts entry has a file and the reverse, no unused resources, every icon set and wallpaper is used, no settings written but never read. Left alone on purpose: `RemoteSpin.setEnabled` (only the debug harness uses it), `allowBackup`, which is already `false` in the manifest (an earlier note here wrongly called backup the default): Android's backup never copies designs or photos; the README says so.

## Background on the widget page (2026-12-28)
- Widget page: a Background section under Colors (original, 11 colors, 10 gradients, My color, Photo) and a Text choice (Automatic, Light, Dark). It is kept in that widget's own values (`_bg`, `_bgphoto`, `_ink`), so the design is untouched and each placed widget can differ (`engine/.../spec/BackgroundOverride.kt`, `ui/BackgroundPicker.kt`). `Widgets.templateOf`, `Widgets.inputFor` and `TemplatePreview` apply it, so previews, pinned widgets and refreshes agree.
- What counts as the background: the design's own background plus any big card or panel (a centered rectangle or circle covering most of the widget). Smaller cards stay. A photo replaces those cards too and gets a soft veil. Text (`ink`, `oncard`) and the accent flip light or dark by the new background's luminance, so words stay readable. Customize opens the editor with the color or gradient already applied (a photo background is not carried into the editor).
- Home feeds: the folded-away search and tabs return whenever the search or category changes, so a short result list cannot leave them hidden.

## American spelling (2026-12-28)
- All user-facing text, comments, code names, docs and tools use US spelling: color, center(ed), catalog, license, gray, cozy, favorite, Mom, neighbors, honor. The copied design library (`plait-design/`) was converted too, so carry that back to the original if you keep the two in sync. Skipped on purpose: names that come from other projects' data (Fluent emoji names like `grey-heart`, icon names). Screenshots in `docs/` were retaken where British words showed.

## Tools widgets (2026-12-28)
- New category Tools, 12 designs: Flashlight, Do Not Disturb, Quick switches (light, sound, quiet, brightness, Wi-Fi), Water counter (small and wide), Tally counter, Habit week, Daily checklist, Phone health (storage, memory, battery, network, uptime, temperature), Storage, Next alarm, Screen time.
- Counts that live on the widget: tap specs `state:<name>:<+N|-N|toggle|reset>:<widget id>[:day|:week]` (`engine/.../data/WidgetState.kt`, kept per widget id in the private `forge_state` prefs, dropped when the widget is deleted). A `day` or `week` period starts over on its own. Designs read `{s_<name>}`, `{s_<name>_pct}`, `{s_<name>_left}` and `{s_<name>_icon}`; the goal is a `goal` parameter. `{_id}` is the widget's own id, filled in by `Widgets.inputFor`.
- Switches: `sys:torch`, `sys:ringer` (sound or vibrate), `sys:dnd`, `sys:brightness` (`engine/.../icons/SysActions.kt`). Both kinds of tap go to `ToolReceiver` (app), which runs them and redraws. While a switch is missing its permission, its tap opens the Settings screen where it is given, so it never fails silently.
- Permissions, each asked only by the card of a widget that uses it (`Need.DND`, `Need.BRIGHTNESS`, `Need.USAGE` in `DataNeedsCards`): Do Not Disturb access (`ACCESS_NOTIFICATION_POLICY`), modify system settings (`WRITE_SETTINGS`), usage access (`PACKAGE_USAGE_STATS`). `ACCESS_NETWORK_STATE` (a normal permission) tells Wi-Fi from mobile data. A `sys:` tap counts as a use of that need.
- Phone vitals variables, no permission: `storage_pct/free/total`, `ram_pct/free`, `uptime`, `battery_temp`, `net`, `net_icon`, `next_alarm`, `alarm_in`, `torch_icon/state`, `ringer_icon/state` (`PhoneVitals.kt`). Needing consent: `dnd_state/icon`, `brightness_pct/text`, `screen_time/pct/hours`. The AI prompt lists them.
- Also: an icon layer whose name is an empty variable (a tick not ticked yet) draws nothing; ring values are now seen by `Need.variablesUsed`.
- Checked on the emulator: counts persist across an app reinstall, the ring fills, Do Not Disturb really flips (`zen_mode` 0 to 1 to 0) and the widget redraws, Allow opens Do Not Disturb access with the app listed. Not tried: the flashlight (the emulator has no flash), brightness, screen time, a real phone.

## Editor made calmer for phones (2026-12-28)
- Problem: a layer's panel was one long wall (a shape had 13 controls, a text 13), with 0.00 to 1.00 numbers, a duplicate of the Add tab when nothing was selected, and 17 tiny add tiles in one strip.
- Layer panel (`LayerPanel` in `ui/EditorPanels.kt`): the few things people change most are open (words, font, color, size, alignment; for a shape: kind, fill, width, height, corners) and everything else sits in folded `EditSection`s with a line saying what is inside: Style, Outline and shadow, Position and effects, Motion and taps, Slideshow, Border, Your own pattern, Clock hand. Open or folded is remembered while editing. Every layer got Left to right and Up and down sliders for moves too fine for a finger. "Fade" became "See-through" (more of it is more see-through).
- Sliders (`SliderRow`): name and value on one line, the slider full width under it, value as a percentage of the widget (a 50% size is half of it).
- Frame (`ui/Editor.kt`): the picture takes at most 30% of the screen height (150 to 330 dp) so small phones keep room for controls; nothing selected shows a short how-to with two buttons (Add something, Colors and size) in place of a second copy of the Add tab; the selected layer's name in the bar under the picture is a button that opens the layer list (the way to reach a layer hidden under another); Delete sits next to Duplicate; a big background shape is called "Background panel"; clocks are just "Time"; Add tab is four named groups of four tiles; Layers rows carry a color swatch; Design tab's palette is a folded section with plain names (Text, Accent, Cards...).
- Shared library: `PlaitChipStrip` and `PlaitStripChip` grow with the phone's font size (they cut the words off at 130% text). Carry this back to the original `plait-design` if you keep the two in sync.
- Checked on the emulator at 720x1280 with 130% text and at normal size: text, clock, shape and image layers, Add, Layers and Design tabs.

## Engine as a library (2026-12-28)
- Front door: `Forge` (`engine/.../Forge.kt`): parse, theme, variables, render to a Bitmap, RemoteViews, `.forge` export and import, registering extensions. The app's `Widgets.templateOf` and `inputFor` now go through it, so there is one path from a design to pixels.
- Extension points, replacing hard-coded lists: `DataSource` + `DataSources` registry (`data/DataSource.kt`, built-ins in `BuiltInSources.kt`) replaces the `Need` enum, the `when` in `Vars.collect`, the three-way `DataRefresh` and the per-need switch in `DataNeedsCards`. A source says what it provides, what the person must grant (`Access`), its sample values and how to refresh. `TapHandler` registry in `icons/TapActions.kt` replaces the prefix `when`s in label, valid, intent and pending.
- Phone vitals are read only for the variables a design uses (`PhoneVitals.basics(ctx, used)`); sources get `used` and `known` so they can skip work.
- Public surface trimmed: helpers nobody outside the engine used are `internal` (Fortune, FaceLayouts, PhotoChoice, CalendarData, YouTubeData, PhoneVitals, Torch, IconRecipes, Recolor, interpolate).
- `./gradlew :engine:publishToMavenLocal` produces `app.plait.forge:forge-engine` (AAR plus sources, about 47 MB with its assets). `engine/README.md` documents the pieces, both extension points with examples, packs and versions, threading and what the host must declare.
- Tests: `ExtensionTest` (register a source and a tap, replace by id, every built-in source has samples, every variable a shipped design uses that a source claims has a sample value); `ToolsTest` and `DataTest` use the registry.
- Not done, on purpose: splitting the pure-Kotlin parts (`spec`, `pack`, `kwgt`, `catalog`) into a JVM module (they only need `org.json`; Android's copy is a stub on the JVM, so it means choosing an org.json dependency), a layer-type registry (`Layer` is a sealed class the renderer, editor and JSON all switch over), and splitting assets from code in the artifact.

## Content split from the engine (2026-12-28)
- Everything under `engine/src/main/assets` moved to a new code-free module `content/` (`git mv`, history kept): templates, icon sets, emoji, wallpapers, the cut-out model, samples, font licenses, `widget-prompt.txt`. The app depends on both. The engine now builds to a 1.1 MB AAR (`forge-engine`); `forge-content` carries the 47 MB.
- The engine only reads assets by name from the merged assets, so no engine code changed except `Cutout.available(ctx)`. Engine tests and `tools/*.py` use the new paths. The app's release APK is the same size as before (94 MB); a `noCompress` for the model that I tried in the app made it 107 MB, so it is not set (the model is copied out of the assets before it is used).
- Checked on the emulator: themes with wallpapers and jelly icons, emoji designs, widget gallery.
