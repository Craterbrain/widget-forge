# Third-party material in Widget Forge

| What | Where | Licence |
|---|---|---|
| Iconoir icons (outline, solid) | `engine/src/main/assets/icons/iconoir*.json` | MIT, (c) 2021 Luca Burgio, https://github.com/iconoir-icons/iconoir |
| Phosphor icons (regular, fill) | `.../phosphor*.json` | MIT, (c) 2023 Phosphor Icons, https://github.com/phosphor-icons/core |
| Material Symbols Rounded | `.../material*.json` | Apache-2.0, (c) Google, https://github.com/google/material-design-icons |
| Fonts (14 faces) | `engine/src/main/res/font`, `assets/fonts/LICENSES.json` | SIL OFL 1.1, from https://fontsource.org |
| Wallpapers (12 artworks) | `engine/src/main/assets/wallpapers`, `CREDITS.json` | CC0, The Metropolitan Museum of Art Open Access |
| Photographs (12) | `engine/src/main/assets/wallpapers/mint_*.jpg`, `CREDITS.json` | CC0 (11) and CC BY 4.0 (Maldives, Alessandro Caproni), by the photographers named in Linux Mint's `Credits` files; see `WALLPAPERS.md` |
| Subject cut-out model | `engine/src/main/assets/models/deeplab_v3.tflite` | Apache-2.0, DeepLab v3 as published with Google's MediaPipe models |
| TensorFlow Lite runtime | Gradle dependency `org.tensorflow:tensorflow-lite` | Apache-2.0 |
| Emoji in designs | drawn by the phone's own emoji font | not bundled |

The MIT, Apache and CC BY terms require these notices to ship with the app: the in-app **About and credits** screen (header, info button) lists all of them, built from the licence files in `assets/`.
Per-set counts and sources are in `assets/icons/LICENSES.json`. Reference projects read for ideas but not copied: Kuper and Blueprint (CC BY-SA 4.0),
the unofficial KWGT docs (MIT), and the KWGT collections used only as local test data (`refs/`, git-ignored, never bundled).
