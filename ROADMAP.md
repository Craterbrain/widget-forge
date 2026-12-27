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
- **M0 (done 2026-12-26)** prototype -> engine/app split; clock/date/battery/year templates; pin flow; 9 JVM tests.
- **M1 Solid widgets.** Tap action (open the app / edit); picker previews (`previewLayout` + `setWidgetPreview`); autosize for
  native text (long dates clip today); midnight/boot redraw (`BOOT_COMPLETED`); verify battery redraw on a real device;
  measure bitmap memory limit and cap by it; emulator screenshot test of every template at 3 sizes.
- **M2 Your own designs.** Design store (JSON files in app storage), duplicate/rename/delete, per-widget overrides (colors, text),
  Compose editor on the same renderer: layer list, drag/resize on canvas, color/size/format panel, undo.
- **M3 Content layers.** Icon layer (SVG path from Iconoir/Tabler/Lucide, tinted), image layer (Photo Picker, persisted URI, crop,
  rounded), photo slideshow/flip widget, fonts (bundled OFL set, not 123 MB), gradients, shadows.
- **M4 Data sources (each opt-in).** Countdown/anniversary (user entries, native chronometer where possible), calendar/schedule
  (READ_CALENDAR), music (MediaSessionManager + notification listener, transport buttons), steps (Health Connect), weather
  (Open-Meteo, coarse location; the only INTERNET user, decide on a separate flavor).
- **M5 Share.** `.forge` pack = zip(spec + assets); import/export; git-hosted catalog index with signed packs; in-app browse.
- **M6 Extras.** Icon-pack/themed shortcuts (Arcticons-style, pinned shortcuts), video live wallpaper, Dynamic-Island-style overlay (maybe never: needs accessibility).
- **Release.** Own signing key, GitHub release APK, F-Droid metadata.

## Known gaps today
Native text cannot auto-shrink; no tap action; previews in the widget picker are the app icon; redraw only via a 15 min
inexact alarm and the 30 min system update (no boot re-arm yet); no editor; templates are the six bundled ones.
