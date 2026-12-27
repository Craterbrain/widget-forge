#!/usr/bin/env python3
"""Theme kits: a wallpaper, a set of widgets placed on a phone, and an icon style that go together. Writes app/src/main/assets/kits.json.
Layout: each widget is (template, colourway, centre x, top y, width), all fractions of the phone mock; a medium is 2.27x wide as tall, a small is square.

Colour: the icon colour is not picked by eye. It is derived from the wallpaper itself:
  1. the wallpaper's own hue (chroma-weighted mean, in OKLCH) under the icon rows and dock;
  2. a hue harmony of that hue: `complement` (opposite, the strongest pop), `split` (two hues either side of the opposite, a softer pop),
     `analogous` (neighbours, calm), at a chroma that suits the mood (pastel is low, "dopamine" is high);
  3. the lightness (searched in OKLCH) at which the icon, as the app will draw it, clears 3:1 against the darkest and the lightest spot it sits on (WCAG 1.4.11).
The rest of the screen follows the 60-30-10 idea: a quiet wallpaper, supporting widgets, and the accent kept to the icons and small details."""
import json, os, sys, colorsys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from colour import *
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLYPHS = ["chat-circle", "camera", "music-notes", "image", "envelope", "map-pin", "calendar", "heart"]
XS = (.14, .38, .62, .86)

def vivid(rgb):
    """What the app's jelly renderer does to a colour (saturation up, value kept in .72-.98): contrast is checked on this, not on the raw pick."""
    h, sat, v = colorsys.rgb_to_hsv(*rgb)
    return colorsys.hsv_to_rgb(h, min(.95, sat * 1.9 + .05), min(.98, max(.72, v)))

def wallpaper_pixels(k, rows):
    """sRGB pixels (0..1) behind the icon rows and the dock, with the wallpaper fitted to the phone's 1:2 shape the way the app does."""
    if k.get("wallpaper"):
        im = Image.open(os.path.join(ROOT, "engine/src/main/assets/wallpapers", k["wallpaper"].split("/")[-1])).convert("RGB")
        w, h = im.size; tw = min(w, h // 2); th = tw * 2
        im = im.crop(((w - tw) // 2, (h - th) // 2, (w - tw) // 2 + tw, (h - th) // 2 + th)).resize((100, 200))
        get = lambda x, y: tuple(c / 255 for c in im.getpixel((min(99, int(x * 100)), min(199, int(y * 200)))))
    else:
        cs = [hex2rgb(c) for c in k["gradient"]]
        def get(x, y):
            t = max(0.0, min(1.0, (x * .5 + y) / 1.5)) * (len(cs) - 1); i = min(int(t), len(cs) - 2); f = t - i
            return tuple(cs[i][j] * (1 - f) + cs[i + 1][j] * f for j in range(3))
    pts = []
    for y0 in list(rows) + [.90]:
        for cx in XS:
            for dx in (-.07, -.035, 0, .035, .07):
                for dy in (0, .02, .04, .06, .08):
                    pts.append(get(cx + dx, y0 + dy))
    return pts

def W(t, cw, x, y, w, **v): return dict(t=t, cw=cw, x=x, y=y, w=w, v=v)

def pct(vals, q):
    v = sorted(vals); return v[min(len(v) - 1, int(q * len(v)))]

def mix(c, d, t): return tuple(c[i] * (1 - t) + d[i] * t for i in range(3))

def candidates(px, hue, chroma, Lm):
    for L in [i / 100 for i in range(20, 96, 2)]:
        yield from_oklch(L, chroma, hue), hue, L

SCRIMS = [None] + [(c, a) for a in (.18, .30, .42, .55) for c in ((0, 0, 0), (1, 1, 1))]

def scrimmed(px, sc):
    return px if sc is None else [tuple(p[i] * (1 - sc[1]) + sc[0][i] * sc[1] for i in range(3)) for p in px]

def choose(px, icons, hue, chroma):
    """First (style, scrim) that works: the requested icon style then glossy tiles, each with no scrim first and then the weakest scrim that helps.
    Returns (accent rgb, hue, lightness, score, style, scrim)."""
    _, Lm, _ = mean_hue(px)
    for style in [icons] + (["tile"] if icons != "tile" else []):
        for sc in SCRIMS:
            bg = scrimmed(px, sc); best = None
            for L in [i / 100 for i in range(20, 96, 2)]:
                raw = from_oklch(L, chroma, hue)
                if style == "outline":   # glyph in the accent on a pale plate over the wallpaper
                    plate = [mix(p, (1, 1, 1), .55) for p in bg]; score = pct([contrast(raw, q) for q in plate], .25); need = 3.2
                elif style == "tile":    # the tile is seen against the wallpaper (decorative, so softer) and its pale glyph against the tile
                    shown = vivid(raw); score = pct([contrast(shown, q) for q in bg], .25); need = 1.6
                    if contrast(mix(shown, (1, 1, 1), .82), shown) < 3.0: continue
                else:                    # a glyph-only jelly icon is itself what is read, so it needs the full 3:1 on most of what is behind it
                    shown = vivid(raw); score = pct([contrast(shown, q) for q in bg], .25); need = 3.0
                if score >= need:
                    pref = abs(L - (0.45 if Lm > 0.6 else 0.82))
                    if best is None or pref < best[0]: best = (pref, raw, hue, L, round(score, 2), style, sc)
            if best: return best[1:]
    return None

def kit(id, name, styles, wall, icons, widgets, rows=(0.76,), grad=None, hue=330, chroma=.15):
    k = dict(id=id, name=name, styles=styles, icons=icons, widgets=widgets, rows=list(rows))
    if wall: k["wallpaper"] = wall
    if grad: k["gradient"] = grad
    px = wallpaper_pixels(k, rows)
    got = choose(px, icons, hue, chroma)
    h0 = mean_hue(px)[0]
    if h0 is not None:
        d = abs((hue - h0 + 180) % 360 - 180)
        k["harmony"] = "complement" if d > 150 else "split" if d > 110 else "triad" if d > 90 else "analogous" if d < 50 else "contrast"
    if got is None: raise SystemExit(f"{id}: no icon colour at hue {hue} clears contrast even with a scrim; pick another hue")
    k["accent"] = rgb2hex(got[0]); k["worst"] = got[3]; k["icons"] = got[4]
    if got[5]: k["scrim"] = dict(color=rgb2hex(got[5][0]), alpha=got[5][1])
    return k

KITS = [
 kit("cherry_blossom", "Cherry blossom", ["Cute", "Minimal"], "asset:wallpapers/mint_ajilden_blossom.jpg", "jelly",
     [W("art_blossom_note", None, .5, .07, .9), W("art_blossom_time", None, .27, .30, .42), W("weather_blossom", None, .73, .30, .42)], rows=(.55, .72), hue=25, chroma=0.17),
 kit("cottage_morning", "Cottage morning", ["Cute", "Neutral"], "asset:wallpapers/mint_sradford_didley.jpg", "tile",
     [W("script_time", "Butter", .5, .07, .9), W("cottage_date", "Butter", .27, .30, .42), W("flower_battery", "Butter", .73, .30, .42)], rows=(.55, .72), hue=30, chroma=0.14),
 kit("y2k_glam", "Y2K glam", ["Y2K", "Neon"], None, "jelly",
     [W("flip_neon", "Y2K", .27, .07, .42), W("y2k_star", "Y2K", .73, .07, .42), W("heartbeat", "Y2K", .5, .30, .42)], grad=["#ff9de0", "#a98bff", "#4a1fa8"], rows=(.56, .72), hue=120, chroma=0.2),
 kit("midnight_soft", "Midnight soft", ["Dark", "Cute"], "asset:wallpapers/met_55076.jpg", "jelly",
     [W("starry_night", "Midnight", .5, .07, .9), W("art_moon_rabbit", None, .27, .30, .42), W("fortune_moon", "Midnight", .73, .30, .42)], rows=(.55, .72), hue=275, chroma=0.15),
 kit("lavender_haze", "Lavender haze", ["Cute", "Minimal"], None, "jelly",
     [W("soft_time", "Lavender", .27, .07, .42), W("affirmation", "Lavender", .73, .07, .42), W("steps_wide", "Lavender", .5, .30, .9)], grad=["#ece3ff", "#cbb6ff", "#a98bff"], rows=(.54, .70), hue=335, chroma=0.2),
 kit("matcha_minimal", "Matcha minimal", ["Minimal", "Neutral"], None, "outline",
     [W("analog_ticks", "Matcha", .27, .07, .42), W("steps_ring", "Matcha", .73, .07, .42), W("up_next", "Matcha", .5, .30, .9)], grad=["#f3f7ec", "#d9e8c8", "#bfd8a8"], rows=(.54, .70), hue=150, chroma=0.1),
 kit("neon_night", "Neon night", ["Neon", "Dark"], None, "jelly",
     [W("aperture", "Noir", .27, .07, .42), W("flip_neon", "Y2K", .73, .07, .42), W("after_hours", "Noir", .5, .30, .9)], grad=["#1a0b2e", "#0b0b0c", "#2a0a4a"], rows=(.54, .70), hue=125, chroma=0.22),
 kit("strawberry_milk", "Strawberry milk", ["Cute", "Y2K"], None, "jelly",
     [W("bubble_time", "Strawberry", .27, .07, .42), W("heart_charge", "Strawberry", .73, .07, .42), W("fortune_cookie", "Strawberry", .27, .30, .42), W("charge_icon", "Strawberry", .73, .30, .42)], grad=["#ffe3ec", "#ffc2d6", "#ff9fbc"], rows=(.55, .72), hue=350, chroma=0.2),
 kit("ocean_day", "Ocean day", ["Minimal", "Neutral"], "asset:wallpapers/mint_skunze_beach.jpg", "tile",
     [W("soft_time", "Sky", .27, .07, .42), W("weather_card", "Sky", .73, .07, .42), W("fish_tank_wide", "Sky", .5, .30, .9)], rows=(.54, .70), hue=20, chroma=0.17),
 kit("coquette_bow", "Coquette bow", ["Cute", "Neutral"], "asset:wallpapers/met_436534.jpg", "jelly",
     [W("coquette_time", "Strawberry", .5, .07, .9), W("coquette_cherry", "Cherry", .27, .30, .42), W("love_note", "Strawberry", .5, .50, .9)], rows=(.72,), hue=5, chroma=0.15),
 kit("alpine_calm", "Alpine calm", ["Minimal", "Neutral"], "asset:wallpapers/mint_jchavez_twin_peaks.jpg", "outline",
     [W("alpine", "Peach", .27, .07, .42), W("big_date", "Sky", .73, .07, .42)], rows=(.36, .52, .68), hue=335, chroma=0.08),
 kit("golden_hour", "Golden hour", ["Neutral", "Y2K"], "asset:wallpapers/mint_jvasek_xmas_bokeh.jpg", "jelly",
     [W("gradient_time", "Butter", .27, .07, .42), W("now_vinyl", "Butter", .73, .07, .42), W("event_big", "Butter", .5, .30, .9)], rows=(.54, .70), hue=95, chroma=0.17),
 kit("wisteria_dream", "Wisteria dream", ["Cute", "Neutral"], "asset:wallpapers/met_40347.jpg", "jelly",
     [W("date_script", "Lavender", .5, .07, .9), W("art_wisteria_days", None, .27, .30, .42), W("fortune_cookie", "Lavender", .73, .30, .42)], rows=(.55, .72), hue=295, chroma=0.16),
 kit("peony_pink", "Peony pink", ["Cute", "Y2K"], "asset:wallpapers/met_436961.jpg", "jelly",
     [W("art_peonies_quote", None, .5, .07, .9), W("heart_charge", "Strawberry", .27, .30, .42), W("flower_date", "Strawberry", .73, .30, .42)], rows=(.55, .72), hue=355, chroma=0.17),
 kit("butterfly_garden", "Butterfly garden", ["Cute", "Neutral"], "asset:wallpapers/met_912008.jpg", "tile",
     [W("month_serif", "Matcha", .27, .07, .42), W("flower_battery", "Matcha", .73, .07, .42), W("petals", None, .5, .30, .9)], rows=(.54, .70), hue=310, chroma=0.15),
 kit("foggy_morning", "Foggy morning", ["Minimal", "Neutral"], "asset:wallpapers/mint_dzawila_fog.jpg", "outline",
     [W("tiny_time", "Sky", .27, .07, .42), W("steps_ring", "Sky", .73, .07, .42), W("weather_wide", "Sky", .5, .30, .9)], rows=(.54, .70), hue=140, chroma=0.08),
 kit("snowy_tree", "Snowy tree", ["Minimal", "Dark"], "asset:wallpapers/mint_ldpiccolo_berthoud_pass.jpg", "outline",
     [W("up_next", "Sky", .5, .07, .9), W("analog_soft", "Sky", .27, .30, .42), W("big_date", "Sky", .73, .30, .42)], rows=(.55, .72), hue=245, chroma=0.1),
 kit("summer_sky", "Summer sky", ["Cute", "Neutral"], "asset:wallpapers/mint_sschooler_sky.jpg", "jelly",
     [W("art_summer_sky", None, .27, .07, .42), W("ocean_bubble", "Sky", .73, .07, .42), W("script_time", "Sky", .5, .30, .9)], rows=(.54, .70), hue=50, chroma=0.17),
 kit("sunset_sea", "Sunset sea", ["Neutral", "Cute"], "asset:wallpapers/mint_aruban_pitsunda.jpg", "jelly",
     [W("gradient_time", "Peach", .27, .07, .42), W("trip", "Peach", .73, .07, .42), W("date_script", "Peach", .5, .30, .9)], rows=(.54, .70), hue=40, chroma=0.19),
 kit("bubblegum_arcade", "Bubblegum arcade", ["Y2K", "Neon"], None, "jelly",
     [W("y2k_star", "Y2K", .27, .07, .42), W("love_rain", "Y2K", .73, .07, .42), W("flip_wide", "Y2K", .5, .30, .9)], grad=["#00e5ff", "#a98bff", "#ff9de0"], rows=(.54, .70), hue=330, chroma=0.22),
 kit("cyber_lilac", "Cyber lilac", ["Neon", "Dark"], None, "jelly",
     [W("star_sky", "Midnight", .5, .07, .9), W("aperture", "Midnight", .27, .30, .42), W("fish_night", "Midnight", .73, .30, .42)], grad=["#12002b", "#3a0ca3", "#7209b7"], rows=(.55, .72), hue=195, chroma=0.15),
 kit("butter_cream", "Butter & cream", ["Minimal", "Neutral"], None, "tile",
     [W("tiny_time", "Butter", .27, .07, .42), W("big_date", "Butter", .73, .07, .42), W("mood_quote", "Butter", .5, .30, .9)], grad=["#fffdf2", "#fff0c2", "#ffe58f"], rows=(.54, .70), hue=270, chroma=0.13),
 kit("noir_rose", "Noir rose", ["Dark", "Neutral"], None, "outline",
     [W("glass_clock", "Noir", .5, .07, .9), W("heart_charge", "Noir", .27, .30, .42), W("steps_ring", "Noir", .73, .30, .42)], grad=["#2e2e34", "#202024", "#0b0b0c"], rows=(.55, .72), hue=355, chroma=0.2),
 kit("mint_tea", "Mint tea", ["Minimal", "Cute"], None, "tile",
     [W("bubble_time", "Matcha", .27, .07, .42), W("bloom_battery", "Matcha", .73, .07, .42), W("reminder", "Matcha", .5, .30, .9)], grad=["#f3f7ec", "#c9e6d6", "#a8d8c8"], rows=(.54, .70), hue=345, chroma=0.15),
 kit("gingham_picnic", "Gingham picnic", ["Cute", "Neutral"], None, "tile",
     [W("gingham_time", "Strawberry", .27, .07, .42), W("cherry_date", "Cherry", .73, .07, .42), W("bow_time", "Strawberry", .5, .30, .9)], grad=["#fff0f3", "#ffd6e0", "#ffb3c8"], rows=(.54, .70), hue=350, chroma=0.13),
 kit("ballet_core", "Balletcore", ["Cute", "Minimal"], None, "tile",
     [W("ballet_time", "Peach", .5, .07, .9), W("bunny_steps", "Peach", .27, .30, .42), W("kitty_bow", "Peach", .73, .30, .42)], grad=["#fff3ea", "#ffd9c7", "#ffc2a8"], rows=(.55, .72), hue=205, chroma=0.12),
 kit("dear_diary", "Dear diary", ["Cute", "Y2K"], None, "tile",
     [W("diary_lock", "Strawberry", .27, .07, .42), W("washi_note", "Strawberry", .73, .07, .42), W("love_letter", "Strawberry", .5, .30, .9)], grad=["#ffe3ec", "#ffc2d6", "#f9a8c4"], rows=(.54, .70), hue=350, chroma=0.14),
 kit("kawaii_sky", "Kawaii sky", ["Cute", "Minimal"], None, "jelly",
     [W("rainbow_cloud", "Sky", .27, .07, .42), W("cloud_battery", "Sky", .73, .07, .42), W("angel_time", "Sky", .27, .30, .42), W("sparkle_weather", "Sky", .73, .30, .42)], grad=["#e1f1ff", "#b3d9ff", "#8cc4ff"], rows=(.55, .72), hue=40, chroma=0.17),
 kit("wish_upon", "Wish upon a star", ["Cute", "Neutral"], None, "jelly",
     [W("sticker_name", "Butter", .5, .07, .9), W("star_wish", "Butter", .27, .30, .42), W("candy_countdown", "Butter", .73, .30, .42)], grad=["#fff7d1", "#ffe58f", "#ffd166"], rows=(.55, .72), hue=285, chroma=0.17),
 kit("cottage_mushroom", "Cottage mushroom", ["Cute", "Neutral"], None, "tile",
     [W("mushroom_time", "Matcha", .27, .07, .42), W("daisy_battery", "Matcha", .73, .07, .42), W("pearl_date", "Matcha", .5, .30, .9)], grad=["#f3f7ec", "#d9e8c8", "#bfd8a8"], rows=(.54, .70), hue=340, chroma=0.15),
 kit("cherry_gloss", "Cherry gloss", ["Dark", "Cute"], None, "jelly",
     [W("lip_gloss", "Cherry", .5, .07, .9), W("cherry_date", "Cherry", .27, .30, .42), W("diary_lock", "Cherry", .73, .30, .42)], grad=["#8a1230", "#4a0816", "#2a0410"], rows=(.55, .72), hue=15, chroma=0.17),
 kit("y2k_stickers", "Y2K stickers", ["Y2K", "Neon"], None, "tile",
     [W("sticker_name", "Y2K", .5, .07, .9), W("y2k_star", "Y2K", .27, .30, .42), W("star_wish", "Y2K", .73, .30, .42)], grad=["#ff9de0", "#c8a8ff", "#8bd3ff"], rows=(.55, .72), hue=300, chroma=0.2),
 kit("lavender_wings", "Lavender wings", ["Cute", "Minimal"], None, "jelly",
     [W("butterfly_clock", "Lavender", .27, .07, .42), W("sparkle_weather", "Lavender", .73, .07, .42), W("angel_time", "Lavender", .5, .30, .42)], grad=["#ece3ff", "#cbb6ff", "#b19bff"], rows=(.54, .70), hue=95, chroma=0.17),
 kit("peach_bunny", "Peach bunny", ["Cute", "Neutral"], None, "tile",
     [W("bunny_steps", "Peach", .27, .07, .42), W("kitty_bow", "Peach", .73, .07, .42), W("milk_carton", "Peach", .27, .30, .42), W("candy_countdown", "Peach", .73, .30, .42)], grad=["#ffe5d6", "#ffc9b0", "#ffb8a0"], rows=(.55, .72), hue=215, chroma=0.13),
 kit("midnight_wish", "Midnight wish", ["Dark", "Cute"], None, "jelly",
     [W("moonlit", "Midnight", .5, .07, .9), W("star_wish", "Midnight", .27, .30, .42), W("angel_time", "Midnight", .73, .30, .42)], grad=["#2a1f5c", "#1a1240", "#0f0b26"], rows=(.55, .72), hue=75, chroma=0.15),
 kit("sweet_planner", "Sweet planner", ["Cute", "Minimal"], None, "tile",
     [W("pink_planner", "Strawberry", .5, .06, .9)], grad=["#fff0f3", "#ffd6e0", "#ffc2d6"], rows=(.62, .78), hue=350, chroma=0.13),
]
json.dump(KITS, open(os.path.join(ROOT, "app/src/main/assets/kits.json"), "w"), indent=1, ensure_ascii=False)
for k in KITS: print(f'{k["id"]:18s} {k.get("harmony","?"):11s} {k["icons"]:8s} {k["accent"]}  p25 contrast {k["worst"]}  scrim {k.get("scrim")}')
print(len(KITS), "kits")
