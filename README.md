<p align="center"><img src="docs/splash.jpg" alt="Widget Forge: cute, private, free widgets, themes and icons for Android" width="100%"></p>

# Widget Forge

Cute, private, free home-screen widgets, themes and icons for Android. No ads, no sign-up, no tracking, nothing locked behind a subscription.

Widget Forge started as an open alternative to apps like Widget Club: pick a design, make it yours, and put it on your home screen. It is built to be easy for anyone to use and to edit, with a pastel, girly, scrapbook look.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01-themes.jpg" width="220"><br><sub><b>66 themes</b><br>wallpaper, widgets and icons together</sub></td>
    <td align="center"><img src="docs/screenshots/02-widgets.jpg" width="220"><br><sub><b>188 widgets</b><br>in ten colorways</sub></td>
    <td align="center"><img src="docs/screenshots/03-depth.jpg" width="220"><br><sub><b>Depth clock</b><br>the subject comes in front of the time</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04-theme.jpg" width="220"><br><sub><b>One-tap theme</b><br>wallpaper, widgets, icon pack</sub></td>
    <td align="center"><img src="docs/screenshots/05-editor.jpg" width="220"><br><sub><b>The editor</b><br>stickers, fonts, taps, quick actions</sub></td>
    <td align="center"><img src="docs/screenshots/06-more-themes.jpg" width="220"><br><sub><b>Patterns and gradients</b><br>gingham, polka dots, glitter and more</sub></td>
  </tr>
</table>

## What is in it

- **205 widget designs** across clocks, dates, photos, notes, countdowns, battery, weather, steps, music, animated and voice widgets, YouTube, stickers, and tools (flashlight and quick switches, water and habit trackers, a tally counter, a daily checklist, phone health, next alarm, screen time). Every design comes in ten colorways, and can follow your wallpaper's colors (Material You).
- **66 themes**: a wallpaper, a set of widgets and an icon style that go together. One tap sets them up. 18 of the wallpapers are drawn by this project (gingham, polka dots, hearts, glitter, clouds and more); the rest are public-domain paintings and photographs.
- **Change the background in one tap**: on any widget's page, a Background row offers colors, gradients, your own color or a photo (with light or dark text to match), without opening the editor.
- **A full editor**: add and move text, times, shapes, icons, photos, rings, calendars and stickers; fonts (bundled, the phone's own, or your own file); tap actions on every layer; undo and redo; a quick bar for duplicate, front, back and center.
- **Depth widgets**: a photo with its subject in front of the time, like the iPhone lock screen.
- **Subject cut-out**: finds the person or pet in a photo on your phone (an 8-bit IS-Net model through ONNX Runtime) for pop-out designs.
- **Spinning records**: a CD, vinyl or iPod that shows the playing song's album art and turns smoothly (Android 16+; the launcher plays a small Remote Compose document, so the app is not woken for every frame). Tapping it opens the app that is playing.
- **Icons**: jelly, glyph and tile icon sets in 15 open icon libraries plus 748 Fluent emoji, with true mix and match (any background (flat, jelly, glass, gradient, or a pattern or your own picture) with any glyph and any glyph finish, shuffled across your apps if you like), applied as shortcuts or as a real icon pack on launchers that support one (Lawnchair, Nova, Niagara, Smart Launcher, Action).
- **Design with an AI assistant**: copy the app's prompt into any assistant, describe the widget you want, paste its reply back, and it opens as an editable design. The app itself sends nothing anywhere.
- **Imports**: KWGT presets, and `.forge` packs shared by friends.
- **Extras**: video wallpapers, a Live Memo overlay, a voice widget (tap to hear a clip), camera and photo filters (including `.cube` color tables).

Works on Android 12 (API 31) and newer. Tested on a Pixel 8 Pro and on emulators.

## Privacy

Everything is drawn on your phone. The app has no account, no analytics and no ads. It only uses the network for things you switch on:

- weather, from [Open-Meteo](https://open-meteo.com/) (only the coordinates of the city you pick are sent),
- a YouTube video or channel title and thumbnail, if you add a YouTube widget (only the video or channel id is sent),
- Unsplash photo search, if you paste your own access key,
- the community pack list, if you open it,
- the update check: when the app opens (at most every six hours; switch it off on the About screen) and when you tap "Check for updates". One request to the public GitHub releases page; nothing about you or your phone is sent. The app never downloads or installs an update itself.

Android's own backup is switched off for this app (`android:allowBackup="false"`), so your designs, photos and settings are never copied to Google Drive or another device by the system. (Whether Google's backup would even include an app that is installed from a file and not from Google Play is not documented; switching it off removes the question.)

Permissions are asked for only when a feature needs them: calendar (calendar widgets), activity recognition (steps), microphone (voice widgets), notification access (to see what music is playing, for album-art widgets; the notifications themselves are not read), Do Not Disturb access (only for a widget that switches it), "modify system settings" (only for a brightness widget), usage access (only for the screen-time widget; it adds up today's total and never keeps or shows which apps), and "install unknown apps" (only to install the icon pack it builds for you). Each tool widget shows a card that says what it uses and opens the right Settings screen; the flashlight, ringer, counters and phone-health widgets need no permission. A widget's own counts (glasses of water, ticks) stay on the phone, in the app's private storage.

## Install

Download the latest APK from [Releases](../../releases). Once installed, the About screen has a **Check for updates** button and a link to the latest release. Each release is built by GitHub Actions from the tagged source and signed with the project's release key; the file's SHA-256 is published beside it. Android will ask you to allow installs from your browser or file manager the first time.

## Build it yourself

You need JDK 21 and the Android SDK (platform `android-37.1`, build-tools 37). `ANDROID_HOME` must point at the SDK.

```sh
./gradlew :engine:testDebugUnitTest :app:assembleDebug     # tests and a debug build
./gradlew :app:assembleRelease                             # an unsigned release build
```

Layout:

| Path | What |
|---|---|
| `content/` | What the engine draws with, no code: the built-in designs, icon sets, emoji, wallpapers, the cut-out model, the AI prompt (about 47 MB). Kept apart so the engine is a 1 MB library |
| `engine/` | The widget engine, usable as a library on its own: template format, renderer, pluggable data sources and tap actions, themes and colors, icons, `.forge` packs, KWGT import, subject cut-out. See [`engine/README.md`](engine/README.md) |
| `app/` | The Compose app, widget providers, icon pack builder |
| `plait-design/` | The shared UI library the app is built on (a copy of [Plait Design](plait-design/README.md)) |
| `tools/` | Python scripts that generate the widget library (`make_library.py`), themes (`make_kits.py`), wallpapers, icon catalogs and emoji |
| `ROADMAP.md`, `PARITY.md` | What exists, what was learned, what is left |

Widget designs are small JSON files, generated by `tools/make_library.py`. Edit that script and run `python3 tools/make_library.py` to change the library.

### Debug helper

A debug build includes `DebugSheet`, which renders every design at six sizes into contact sheets (see `tools/sheet.py`), so layout problems show up without placing widgets.

## Releases

Releases are automatic. Update `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then push a matching tag:

```sh
git tag v0.2.0 && git push origin v0.2.0
```

The **Release** workflow checks that the tag matches `versionName`, runs the unit tests, builds and signs the APK, verifies the signature, and publishes a GitHub release with the APK and its checksum. It needs two repository secrets:

| Secret | What |
|---|---|
| `FORGE_KEYSTORE_BASE64` | the release keystore (PKCS12), base64-encoded |
| `FORGE_KEYSTORE_PASSWORD` | its password (the key uses the same one) |

The key alias is `forge`. Keep the same key forever: Android only installs an update over an app signed with the same key.

## Credits and licenses

Widget Forge is released under the [Apache License 2.0](LICENSE).

It bundles open icons (Iconoir, Phosphor, Material Symbols, Lucide, Tabler, Bootstrap Icons, Heroicons, Fluent UI System Icons), Fluent Emoji, open-source fonts, public-domain artworks and photographs, and the IS-Net model. Each source, its license and its notice are listed in [NOTICE.md](NOTICE.md), [ICONS.md](ICONS.md) and [WALLPAPERS.md](WALLPAPERS.md), and inside the app on the About screen.
