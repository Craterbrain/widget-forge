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
- **M2 Your own designs (done 2026-12-26).** Library of 28 templates x 10 colourways, detail screen (colourway, name/date/photo fields), Mine tab, Compose editor
  (drag/pinch/twist on the live canvas, Edit/Add/Layers/Design tabs, fonts shown in themselves, colour sheet, stickers, undo/redo, leave-without-saving guard).
  Next: caps and spacing controls in the editor, text-ask toggle polish, colourway editing, reorder by drag.
- **M2.5 KWGT import (first pass 2026-12-26).** `.kwgt` -> template: text, date/time (live), battery, shapes, battery ring, pictures and fonts inside the file,
  stacks, root scale, caps and spacing; opens from Files (VIEW intent) or Mine > Import. Formula-driven things (weather, music, conditions) are left out and listed.
  Known gaps: stack heights are estimated, so tall strips sit off-centre (kuper strip); curved text is straight; FontIcon modules (icon fonts), gradients,
  rotation and `paint_mode` are skipped; very tall designs make a huge preview. Verify against more presets before trusting positions.
- **M3 Content layers.** Icon layer (Iconoir/Tabler SVG paths), photo slideshow/flip, gradients on text, more fonts, imported-font picker.
- **M4 Data sources (each opt-in).** Countdown done as params; calendar/schedule (READ_CALENDAR), music (MediaSession), steps (Health Connect), weather (Open-Meteo).
- **M5 Share.** `.forge` pack = zip(spec + assets); git-hosted catalog; export of your own designs.
- **M6 Extras.** Generated + Met CC0 wallpapers (`WALLPAPERS.md`), themed shortcuts, video wallpaper.
- **Release.** Own signing key, GitHub release APK, F-Droid metadata. Not tried on a phone yet.

## Known gaps today
Pinned widgets on the emulator launcher drop on every app update (reinstall, re-pin: `tools/emu-pin.sh`). No widget-picker previews. Photo widgets untested with a real photo.
Imported-design previews can be very tall. Designs scale to the widget's *height*, so an odd launcher cell shape (a very tall 2x2) stretches their spacing.
