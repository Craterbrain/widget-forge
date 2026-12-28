# Icon and art sources (for template art, icon packs)

App UI icons come only from `../plait-design/design/icons.txt`. These are for widget art and icon-pack features.
Licenses below are from search summaries on 2026-12-26: **read each repo's LICENSE file before bundling anything.**

| Source | License (to confirm) | Use |
|---|---|---|
| Iconoir (iconoir.com) | MIT | stroke icons, good widget glyphs; keep the notice |
| Tabler Icons | MIT | 5,500+ stroke icons |
| Lucide | ISC | Feather successor |
| Phosphor | MIT (one listing says Apache-2.0) | six weights |
| Simple Icons | CC0 | brand logos only |
| Material Symbols | Apache-2.0 | already our UI set |
| Arcticons (arcticons.com) | icons CC BY-SA 4.0, app GPL-3.0 (the user's brief said nothing on NC; one listing may differ) | line-art app icons: attribution + share-alike apply to anything derived |
| Flaticon free icons | attribution required on the free tier; per-icon author licenses; app redistribution terms unclear | **do not bundle**: link out or skip |
| Blueprint / Kuper | CC BY-SA 4.0 | structure ideas only |

Plan: a build-time script (like `plait-design/tools/icons.py`) fetches chosen SVGs into the app as vector paths, records the
license per file in `assets/art/LICENSES.json`, and fails on an unlisted file.

## Bundled in the app (2026-12-27)
Iconoir, Phosphor, Material Symbols, Lucide (ISC), Tabler (MIT), Bootstrap Icons (MIT), Heroicons (MIT), Fluent UI System Icons (MIT): 15 sets in `content/src/main/assets/icons`, built by `tools/make_icons.py`; licenses read from each repo's LICENSE file.
Left out on purpose: **Remix Icon**. Its Remix Icon License v1.0 (Jan 2026) is custom, bans use for a "competing icon library" and as an app icon/identity, and Widget Forge makes icon packs and app icons from glyphs. **Arcticons** (CC BY-SA 4.0) would force share-alike on every derived icon. **Flaticon**: attribution and unclear redistribution.
