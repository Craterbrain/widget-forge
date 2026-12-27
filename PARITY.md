# Widget Club parity

Source: Widget Club 3.14.36's own catalogue (`~/Projects/widgetclub-teardown/unz/assets/widget_catalog`: 20 kinds, 151 designs) and `FINDINGS.md`.
Widget Club itself would not run for me: it enforces Google Play licensing (`com.pairip.licensecheck`), so it needs a signed-in Google account that got it from Play.
The comparison is from the catalogue and the 27 previews inside the APK, not from using the app.

| Widget Club kind | Widget Forge | Status |
|---|---|---|
| clock, time, date, calendar | Clocks, Dates, month grids, analog, native + drawn fonts | have, more designs + editor |
| flip clock | `flip_*` (soft, wide, heart, page, photo, neon) | **added 2026-12-27**, static cards (no flip animation) |
| photo, play (photo), slideshow | Photos, galleries, slideshow cycle, Unsplash search | have, exceeds |
| weather | Weather designs (Open-Meteo, no location permission) | have |
| countdown, anniversary | Countdown designs, days together | have |
| memo, reminder, schedule | Notes, `reminder`, `reminder_check`, Up next (calendar) | have (reminders added 2026-12-27) |
| battery | Battery designs, rings, ticks | have |
| music (iPod skins) | Now playing, vinyl, iPod photo | have (3 designs; not device-tested) |
| fortune | `fortune_cookie/card/moon/tarot`, daily `{fortune}` `{lucky_number}` `{lucky_color}` `{mood}` | **added 2026-12-27** |
| steps | Steps designs | have |
| aquarium, animate | `fish_tank`, `fish_tank_wide`, `fish_night`, `lily_pond`, `heartbeat`, `star_sky`, `balloons`, `petals`, `spinning_sun`, `love_rain` (category Animated) | **added 2026-12-27**: 8 frames looped by a ViewFlipper in the widget, layer `motion` (bob, sway, swim, rise, fall, pulse, twinkle, spin); verified looping on the emulator home screen |
| gif | `gif_square`, `gif_wide`, `gif_heart`, `gif_arch`: pick a GIF, it is cut into 8 frames (`Photos.importGif`, `Movie`) and looped | **added 2026-12-27**, verified looping on the emulator; 8 frames, long side 480 px |
| audio (voice widget: tap to play a recording or clip) | `voice_bubble/wave/photo/heart/record` (category Voice); tap action `sound:` on any layer (Editor: When tapped > Play a sound); record up to 30 s or choose a file | **added 2026-12-27**; widget tap verified on the emulator (starts a short foreground service, plays, stops itself; a second tap stops it); recording itself untested (no mic on the emulator) |
| icon picker / icon sets (pair art with an app, edit, place) | Explore > Icons: a pairing list (picture → app, checkboxes), tap a picture to edit its words, glyph or your own photo (zoom and position), add your own pictures, then place as **icon widgets** (a 1×1 widget, no badge) or **shortcuts** (badged), with the dock and badge caveats stated | **added 2026-12-27**; widget placement and tap-to-open verified on the emulator; shortcut placement unchanged and not re-tried; no ready-made icon packs to browse (ours are generated from the apps and the glyph catalogue) |
| icon packs for third-party launchers | Icons > "Icon pack": one pack holding every paired icon plus a fallback tile for the rest, built and signed on the phone from `assets/iconpack-template.apk`, installed with Android's installer (package `app.plait.forge.iconpack`); Nova, Lawnchair, Niagara, Smart Launcher, Action and ADW apply it to all apps at once | **added 2026-12-27**, verified with Lawnchair 16 on the emulator (it lists "Widget Forge icons" and themes the dock from the pack); the stock Pixel launcher cannot use packs; Nova and the others not tried |
| icon widget | icon layers, dock/quick-grid designs, tap actions on every layer | exceeds |
| video live wallpaper | Walls > Video wallpaper: pick a video, sound on/off, set as live wallpaper (`LiveWall.kt`, `VideoWallpaperService`); no video = slow drifting Monet colour | **added 2026-12-27**, verified playing behind the home screen on the emulator (fill-and-crop, loops, pauses when hidden by design); fallback gradient untested |
| youtube | `yt_small`, `yt_wide`, `yt_card` (category YouTube): paste a video link or a channel link (newest video); thumbnail + title, tap opens the video | **added 2026-12-27**, verified live on the emulator with a real video; no account or key (oEmbed, image server, channel feed); a channel needs its `UC…` id link |
| camera + LUT filters | every photo field: Take a photo (the phone's camera app) and Filters (12 looks with strength, or your own `.cube` 3D LUT file; undo to the original) | **added 2026-12-27**, verified on the emulator (camera capture into a design, vintage look applied); `.cube` loading covered by unit tests, not tried in the UI |
| Live Memo (dynamic-island pill) | Walls > Live memo: your note in a pill at the top of the screen over every app (Island / Monet / Blush / Lilac / Butter), tap to open out, Hide; uses the "display over other apps" permission, no accessibility service | **added 2026-12-27**, verified over another app on the emulator; Android's Settings app hides overlays by design |
| subject cutout (WC: DeepLab v3 tflite) | every photo field: Cut out the subject (IS-Net 1024 px on the phone via ONNX Runtime 1.22, specks removed, guided-filter edge refinement, optional white sticker edge, put the background back); `popout_name/time/card` designs put the subject in front of big text | **added 2026-12-27**, verified on the emulator with a person (astronaut), a cat and a dog; re-tested after replacing DeepLab: whole astronaut incl. legs, clean cat and dog edges; about 5.5 s on the emulator CPU. A first-run self-test tries the phone's NNAPI accelerator against the CPU and keeps whichever is faster and agrees; this 8-bit model mostly falls back to CPU, so the Pixel 7's chip is probably not used yet and is untested |

Where Forge goes beyond: own editor with layers, Monet recolouring everywhere, KWGT import, `.forge` packs and community catalogs, tap actions on every layer, icon changer and jelly icon sets, Unsplash search, no ads, no account, no tracking.
