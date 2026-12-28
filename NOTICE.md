# Third-party material in Widget Forge

| What | Where | License |
|---|---|---|
| Iconoir icons (outline, solid) | `content/src/main/assets/icons/iconoir*.json` | MIT, (c) 2021 Luca Burgio, https://github.com/iconoir-icons/iconoir |
| Phosphor icons (regular, fill) | `.../phosphor*.json` | MIT, (c) 2023 Phosphor Icons, https://github.com/phosphor-icons/core |
| Lucide icons | `.../lucide.json` | ISC, (c) Lucide Icons and Contributors, https://github.com/lucide-icons/lucide |
| Tabler icons (outline, filled; curated) | `.../tabler*.json` | MIT, (c) 2020-2026 Pawel Kuna, https://github.com/tabler/tabler-icons |
| Bootstrap Icons (regular, fill; curated) | `.../bootstrap*.json` | MIT, (c) 2019-2024 The Bootstrap Authors, https://github.com/twbs/icons |
| Heroicons (outline, solid) | `.../heroicons*.json` | MIT, (c) Tailwind Labs, Inc., https://github.com/tailwindlabs/heroicons |
| Fluent UI System Icons (regular, filled; curated) | `.../fluent*.json` | MIT, (c) 2020 Microsoft Corporation, https://github.com/microsoft/fluentui-system-icons |
| Fluent Emoji (3D style, curated, 160 px WebP) | `content/src/main/assets/emoji/` | MIT, (c) Microsoft Corporation, https://github.com/microsoft/fluentui-emoji |
| Material Symbols Rounded | `.../material*.json` | Apache-2.0, (c) Google, https://github.com/google/material-design-icons |
| Fonts (14 faces) | `engine/src/main/res/font`, `assets/fonts/LICENSES.json` | SIL OFL 1.1, from https://fontsource.org |
| Wallpapers (12 artworks) | `content/src/main/assets/wallpapers`, `CREDITS.json` | CC0, The Metropolitan Museum of Art Open Access |
| Photographs (12) | `content/src/main/assets/wallpapers/mint_*.jpg`, `CREDITS.json` | CC0 (11) and CC BY 4.0 (Maldives, Alessandro Caproni), by the photographers named in Linux Mint's `Credits` files; see `WALLPAPERS.md` |
| Subject cut-out model | `content/src/main/assets/models/isnet_quint8.onnx` | Apache-2.0, IS-Net (Qin et al., "Highly Accurate Dichotomous Image Segmentation", ECCV 2022), 8-bit ONNX conversion from onnx-community |
| ONNX Runtime | Gradle dependency `onnxruntime-android` **1.22.0, kept on purpose**: 1.32 starts a telemetry client at launch | MIT |
| Edge refinement | `engine/.../segment/Cutout.kt` | the guided filter of He, Sun and Tang (TPAMI 2013), written from the paper |
| APK signer | Gradle dependency `com.android.tools.build:apksig` | Apache-2.0 (the Android build tools' own signing library; signs the icon pack on the phone) |
| Pop-out sample cut-out | `content/src/main/assets/samples/cutout.png` | public domain: NASA's photograph of Buzz Aldrin on the Moon (Apollo 11), cut out with the app's own model |
| Emoji in designs | drawn by the phone's own emoji font | not bundled |

The MIT, Apache and CC BY terms require these notices to ship with the app: the in-app **About and credits** screen (header, info button) lists all of them, built from the license files in `assets/`.
Per-set counts and sources are in `assets/icons/LICENSES.json`. Reference projects read for ideas but not copied: Kuper and Blueprint (CC BY-SA 4.0),
the unofficial KWGT docs (MIT), and the KWGT collections used only as local test data (`refs/`, git-ignored, never bundled).
