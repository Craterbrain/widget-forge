# Wallpaper sources

**Chosen: The Met Open Access (CC0).** ~490,000 public-domain artworks, no attribution required (credits are kept anyway in
`assets/wallpapers/CREDITS.json`). The API is `collectionapi.metmuseum.org/public/collection/v1.1/search` (the old `v1/search`
was retired 2026-10-01) plus `/v1/objects/<id>`; filter `isPublicDomain=true`. `tools/met_candidates.py` lists candidates for a
search term, `tools/wallpaper_picks.json` is the curated list, `tools/fetch_wallpapers.py` crops them to 1080x2340 and writes the assets.
Current set (12): Van Gogh Roses and Irises, Manet Peonies, La Farge Wild Roses and Irises, Kitagawa/Hiroshige/Kiitsu woodblocks and
scrolls (moon rabbit, peonies and iris, swallow and wisteria, irises), a peony textile, Korin wisteria fan, butterflies on loquats.

Other sources checked (2026-12-26, from search summaries; confirm per file before use):
| Source | Licence | Verdict |
|---|---|---|
| Arch Linux wallpapers | CC0 | usable, but tech-looking |
| GNU Project wallpapers | CC0 / CC BY-SA, per image | per-image check |
| System76 (Pop!_OS) | CC BY-SA 4.0 | usable with attribution + share-alike |
| KDE Plasma "Next" (on this machine) | CC-BY-SA-4.0 | same |
| CachyOS wallpapers (on this machine) | package says GPL-1.0-only | not for redistribution in an app; dark, techy |
| Linux distro sets generally | mixed | landscapes and logos; few that suit pastel/girly, so only as filler |
| Wikimedia Commons | per file | usable per file, slow to curate |
| Unsplash/Pexels | their own licences (not CC0), no redistribution as a collection | do not bundle |

Also planned (no licence question at all): **generated wallpapers**, soft mesh/aura gradients drawn from the colourways.

## Also checked (2026-12-26, on the user's suggestion)
- **Noctax/Noctax-Wallpapers**: repo licence is MIT, 181 images (589 MB) of anime, games, landscapes the owner "regularly uses". MIT on the repo does
  not clear the copyright of the artwork inside it (no per-image author or source), so **not bundled**. Fine to browse for ideas.
- **rt2yrru/linux_mint_wallpaper**: shell scripts and URL lists that fetch Linux Mint's own artwork packages (`linux_mint_10`...). Mint's
  backgrounds carry per-image licences (mostly CC BY / CC BY-SA photographs) in each package's `copyright` file. Usable only after reading those, with
  attribution; mostly nature photos, not this app's look. Not bundled.
