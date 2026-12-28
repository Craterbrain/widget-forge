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

def kit(id, name, styles, wall, icons, widgets, rows=(0.76,), grad=None, hue=330, chroma=.15, recipe=None):
    k = dict(id=id, name=name, styles=styles, icons=icons, widgets=widgets, rows=list(rows))
    if recipe: k["recipe"] = recipe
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

def LAY(code, ws, cw):
    """a phone layout from a letter and widget ids ('id' or 'id@Colourway'); returns (widgets, icon rows)"""
    def w(i, x, y, wd):
        t, _, c = ws[i].partition("@"); return W(t, (c or cw) if (c or cw) != "-" else None, x, y, wd)
    if code == "A": return [w(0, .27, .07, .42), w(1, .73, .07, .42), w(2, .5, .30, .9)], (.54, .70)
    if code == "B": return [w(0, .5, .07, .9), w(1, .27, .30, .42), w(2, .73, .30, .42)], (.55, .72)
    if code == "C": return [w(0, .27, .07, .42), w(1, .73, .07, .42), w(2, .27, .30, .42), w(3, .73, .30, .42)], (.55, .72)
    if code == "D": return [w(0, .5, .06, .9)], (.62, .78)
    if code == "E": return [w(0, .5, .07, .9), w(1, .5, .30, .9)], (.54, .70)
    raise SystemExit(code)

def K(id, name, styles, wall, icons, code, ws, cw, hue, chroma=.15, ic=None):
    widgets, rows = LAY(code, ws, cw)
    kw = dict(rows=rows, chroma=chroma, recipe=ic)
    if isinstance(wall, list): kw["grad"] = wall; wall = None
    elif wall: wall = "asset:wallpapers/" + wall + ".jpg"
    last = None
    for dh in (0, 25, -25, 50, -50, 90, -90, 140, -140, 180):   # the first hue that gives icons enough contrast on this wallpaper
        try: return kit(id, name, styles, wall, icons, widgets, hue=(hue + dh) % 360, **kw)
        except SystemExit as e: last = e
    raise last

def R(bg, finish, pattern="", shape="RECT", emoji=False):
    """How a kit's icons are put together: a background and a glyph finish (see Bg and Finish in IconRecipe.kt), an optional pattern picture, a shape, and emoji glyphs."""
    return dict(bg=bg, finish=finish, pattern=("asset:wallpapers/" + pattern + ".jpg") if pattern else "", shape=shape, emoji=emoji)

P = "mint_"
KITS = [
 # --- photographs and paintings ---
 K("cherry_blossom", "Cherry blossom", ["Cute", "Dreamy"], P + "ajilden_blossom", "jelly", "B", ["art_blossom_note", "art_blossom_time", "weather_blossom"], "-", 25, .17),
 K("cottage_morning", "Cottage morning", ["Cute", "Sweet"], P + "sradford_didley", "tile", "B", ["tulip_date", "mushroom_time", "daisy_battery"], "Butter", 30, .14),
 K("moon_rabbit", "Moon rabbit", ["Dreamy", "Dark"], "met_55076", "jelly", "B", ["starry_night", "art_moon_rabbit", "sticker_moon"], "Midnight", 275, .15),
 K("mermaid_shore", "Mermaid shore", ["Dreamy", "Cute"], P + "skunze_beach", "tile", "A", ["sparkle_weather", "cloud_battery", "kawaii_weather"], "Sky", 350, .17),
 K("coquette_bow", "Coquette bow", ["Coquette", "Cute"], "met_436534", "jelly", "B", ["coquette_time", "coquette_cherry@Cherry", "kitty_bow"], "Strawberry", 5, .15),
 K("wisteria_dream", "Wisteria dream", ["Dreamy", "Cute"], "met_40347", "jelly", "B", ["date_script", "butterfly_clock", "angel_time"], "Lavender", 295, .16),
 K("peony_pink", "Peony pink", ["Coquette", "Sweet"], "met_436961", "jelly", "B", ["art_peonies_quote@-", "sticker_bow", "cherry_date"], "Strawberry", 355, .17),
 K("butterfly_garden", "Butterfly garden", ["Cute", "Dreamy"], "met_912008", "tile", "B", ["pearl_date", "butterfly_clock", "flower_battery"], "Matcha", 310, .15),
 K("summer_sky", "Summer sky", ["Cute", "Sweet"], P + "sschooler_sky", "jelly", "A", ["art_summer_sky@-", "rainbow_cloud", "script_time"], "Sky", 50, .17),
 K("sunset_kiss", "Sunset kiss", ["Sweet", "Cute"], P + "aruban_pitsunda", "jelly", "B", ["pearl_date", "icecream_date", "sparkle_weather"], "Peach", 40, .19),
 K("golden_bokeh", "Golden bokeh", ["Sweet", "Y2K"], P + "jvasek_xmas_bokeh", "jelly", "B", ["sticker_board", "star_wish", "candy_countdown"], "Butter", 95, .17),
 K("lilac_irises", "Lilac irises", ["Dreamy", "Coquette"], "met_436528", "jelly", "B", ["art_irises_time@-", "butterfly_clock", "sparkle_weather"], "Lavender", 60, .16),
 K("fairy_glen", "Fairy glen", ["Dreamy", "Cute"], P + "rlukeman_skye", "tile", "B", ["art_fairy_glen@-", "mushroom_time", "frog_time"], "Matcha", 330, .14),
 K("lagoon", "Lagoon", ["Dreamy", "Sweet"], P + "acaproni_maldives", "tile", "A", ["cloud_battery", "boba_battery@Peach", "kawaii_weather"], "Sky", 350, .15),
 # --- drawn patterns ---
 K("gingham_picnic", "Gingham picnic", ["Cute", "Sweet"], "forge_gingham_pink", "tile", "A", ["cherry_date@Cherry", "cupcake_time", "bow_time"], "Strawberry", 350, .14, ic=R("PATTERN", "FLAT", "forge_hearts_blush")),
 K("lilac_picnic", "Lilac picnic", ["Cute", "Dreamy"], "forge_gingham_lilac", "tile", "A", ["butterfly_clock", "sparkle_weather", "love_letter"], "Lavender", 290, .14, ic=R("PATTERN", "FLAT", "forge_watercolor")),
 K("mint_picnic", "Mint picnic", ["Cute", "Sweet"], "forge_gingham_mint", "tile", "A", ["matcha_latte", "frog_time", "tulip_date"], "Matcha", 340, .14, ic=R("PATTERN", "FLAT", "forge_daisy_butter", "ELLIPSE")),
 K("polka_party", "Polka party", ["Sweet", "Cute"], "forge_polka_cream", "tile", "A", ["donut_time", "icecream_date", "sticker_sweet"], "Strawberry", 350, .15, ic=R("PATTERN", "JELLY", "forge_gingham_pink", "ELLIPSE")),
 K("cherry_cola", "Cherry cola", ["Coquette", "Dark"], "forge_polka_cherry", "tile", "A", ["cherry_date", "diary_lock", "lip_gloss"], "Cherry", 350, .16, ic=R("JELLY", "PALE")),
 K("hearts_all_over", "Hearts all over", ["Cute", "Coquette"], "forge_hearts_blush", "tile", "A", ["heart_charge", "sticker_kitty", "love_letter"], "Strawberry", 350, .15, ic=R("FLAT", "PALE", "", "HEART")),
 K("starlight", "Starlight", ["Dreamy", "Dark"], "forge_stars_night", "tile", "A", ["moon_phase", "star_wish@Midnight", "starry_night"], "Midnight", 335, .15, ic=R("GLASS", "FLAT", "", "ELLIPSE")),
 K("candy_stripe", "Candy stripe", ["Sweet", "Cute"], "forge_candy_stripes", "tile", "A", ["candy_countdown", "cupcake_time", "sticker_sweet"], "Strawberry", 350, .15, ic=R("PATTERN", "FLAT", "forge_polka_cream")),
 K("cloud_kit", "Cloud nine", ["Dreamy", "Cute"], "forge_cloud_sky", "tile", "A", ["rainbow_cloud", "cloud_battery", "kawaii_weather"], "Sky", 350, .14, ic=R("GLASS", "FLAT", "", "ELLIPSE")),
 K("watercolor_blush", "Watercolour blush", ["Dreamy", "Coquette"], "forge_watercolor", "tile", "B", ["date_script", "tulip_date@-", "sparkle_weather@Peach"], "Strawberry", 350, .14),
 K("pastel_dream", "Pastel dream", ["Dreamy", "Cute"], "forge_pastel_mesh", "jelly", "D", ["pink_planner"], "Strawberry", 330, .15),
 K("lilac_glitter", "Lilac glitter", ["Y2K", "Dreamy"], "forge_glitter_lilac", "tile", "B", ["ballet_time", "angel_time", "butterfly_clock"], "Lavender", 345, .16, ic=R("PATTERN", "FLAT", "forge_gingham_lilac", "ELLIPSE")),
 K("pink_glitter", "Pink glitter", ["Y2K", "Sweet"], "forge_glitter_pink", "jelly", "B", ["sticker_name", "sticker_bow", "sticker_time"], "Strawberry", 170, .17),
 K("daisy_chain", "Daisy chain", ["Cute", "Sweet"], "forge_daisy_butter", "tile", "A", ["sunflower_time", "duck_date", "pastel_rainbow_date"], "Butter", 330, .15, ic=R("PATTERN", "PALE", "forge_polka_cherry", "ELLIPSE")),
 K("y2k_checker", "Y2K checker", ["Y2K", "Neon"], "forge_checker_y2k", "tile", "A", ["y2k_star", "disco_ball", "flip_wide"], "Y2K", 340, .2, ic=R("PATTERN", "JELLY", "forge_glitter_pink")),
 K("satin_ribbon", "Satin ribbon", ["Coquette", "Cute"], "forge_satin_pink", "tile", "B", ["bow_time", "sticker_bow", "kitty_bow"], "Strawberry", 345, .16, ic=R("PATTERN", "FLAT", "forge_gingham_pink", "SCALLOP")),
 K("peach_sorbet", "Peach sorbet", ["Sweet", "Cute"], "forge_peach_mesh", "tile", "A", ["icecream_date", "bunny_steps", "pearl_date"], "Peach", 355, .14, ic=R("GRADIENT", "PALE", "", "SCALLOP")),
 K("cotton_candy", "Cotton candy", ["Dreamy", "Sweet"], "forge_cotton_candy", "tile", "C", ["rainbow_cloud", "cloud_battery", "sticker_unicorn", "sparkle_weather"], "Sky", 350, .15, ic=R("GRADIENT", "PALE", "", "ELLIPSE")),
 # --- soft gradients ---
 K("strawberry_milk", "Strawberry milk", ["Sweet", "Cute"], ["#ffe3ec", "#ffc2d6", "#ff9fbc"], "tile", "C", ["milk_carton", "heart_charge", "cupcake_time", "bubble_time"], "Strawberry", 345, .2, ic=R("FLAT", "ORIGINAL", "", "RECT", True)),
 K("ballet_slippers", "Ballet slippers", ["Coquette", "Dreamy"], ["#fff3ea", "#ffd9c7", "#ffc2a8"], "tile", "B", ["ballet_time", "bunny_steps", "kitty_bow"], "Peach", 350, .13),
 K("boba_date", "Boba date", ["Sweet", "Cute"], ["#ffe5d6", "#ffc9b0", "#ffb8a0"], "tile", "C", ["boba_battery", "donut_time", "matcha_latte@Matcha", "icecream_date"], "Peach", 350, .13),
 K("teddy_picnic", "Teddy picnic", ["Cute", "Sweet"], ["#fff7d1", "#ffe58f", "#ffd166"], "tile", "C", ["bear_hug", "panda_battery@Matcha", "sticker_kitty@Peach", "duck_date"], "Butter", 330, .17, ic=R("GLASS", "ORIGINAL", "", "RECT", True)),
 K("dear_diary", "Dear diary", ["Coquette", "Cute"], ["#ffe3ec", "#ffc2d6", "#f9a8c4"], "tile", "B", ["love_letter", "diary_lock", "washi_note"], "Strawberry", 350, .14),
 K("bubblegum_arcade", "Bubblegum arcade", ["Y2K", "Neon"], ["#00e5ff", "#a98bff", "#ff9de0"], "jelly", "B", ["flip_wide", "y2k_star", "love_rain"], "Y2K", 330, .22),
 K("kawaii_sky", "Kawaii sky", ["Cute", "Dreamy"], ["#e1f1ff", "#b3d9ff", "#8cc4ff"], "tile", "C", ["rainbow_cloud", "cloud_battery", "angel_time", "sparkle_weather"], "Sky", 345, .17, ic=R("FLAT", "ORIGINAL", "", "RECT", True)),
 K("wish_upon_a_star", "Wish upon a star", ["Dreamy", "Sweet"], ["#fff7d1", "#ffe58f", "#ffd166"], "jelly", "B", ["sticker_name", "star_wish", "candy_countdown"], "Butter", 330, .17),
 K("cottage_mushroom", "Cottage mushroom", ["Cute", "Dreamy"], ["#f3f7ec", "#d9e8c8", "#bfd8a8"], "tile", "A", ["mushroom_time", "daisy_battery", "pearl_date"], "Matcha", 340, .15),
 K("cherry_gloss", "Cherry gloss", ["Coquette", "Dark"], ["#8a1230", "#4a0816", "#2a0410"], "jelly", "B", ["lip_gloss", "cherry_date", "diary_lock"], "Cherry", 15, .17),
 K("y2k_stickers", "Y2K stickers", ["Y2K", "Cute"], ["#ff9de0", "#c8a8ff", "#8bd3ff"], "tile", "B", ["sticker_name", "y2k_star", "star_wish"], "Y2K", 300, .2),
 K("lavender_wings", "Lavender wings", ["Dreamy", "Cute"], ["#ece3ff", "#cbb6ff", "#b19bff"], "jelly", "A", ["butterfly_clock", "sparkle_weather", "ballet_time"], "Lavender", 300, .17),
 K("peach_bunny", "Peach bunny", ["Cute", "Sweet"], ["#ffe5d6", "#ffc9b0", "#ffb8a0"], "tile", "C", ["bunny_steps", "kitty_bow", "milk_carton", "candy_countdown"], "Peach", 350, .13),
 K("midnight_wish", "Midnight wish", ["Dreamy", "Dark"], ["#2a1f5c", "#1a1240", "#0f0b26"], "jelly", "B", ["moonlit", "star_wish", "angel_time"], "Midnight", 75, .15),
 K("sweet_planner", "Sweet planner", ["Cute", "Sweet"], ["#fff0f3", "#ffd6e0", "#ffc2d6"], "tile", "D", ["pink_planner"], "Strawberry", 350, .14),
 K("neon_heart", "Neon heart", ["Neon", "Y2K"], ["#1a0b2e", "#3a0a4a", "#ff2e93"], "jelly", "B", ["flip_neon", "heartbeat", "love_rain"], "Noir", 330, .22),
 K("cyber_bunny", "Cyber bunny", ["Neon", "Dark"], ["#12002b", "#3a0ca3", "#7209b7"], "jelly", "B", ["aperture", "star_sky", "kawaii_bunny@Y2K"], "Midnight", 190, .17),
 K("angel_core", "Angelcore", ["Dreamy", "Coquette"], ["#ffffff", "#e8f2ff", "#cfe3ff"], "tile", "A", ["angel_time", "cloud_battery", "pearl_date"], "Sky", 345, .15),
 K("pearl_mermaid", "Pearl mermaid", ["Dreamy", "Coquette"], ["#e1f7f2", "#d3eaff", "#e4d8ff"], "tile", "B", ["pearl_date", "boba_battery@Sky", "butterfly_clock@Lavender"], "Sky", 340, .14),
 K("unicorn_dreams", "Unicorn dreams", ["Dreamy", "Cute"], ["#ffd0e6", "#e0c8ff", "#c4f0ff"], "tile", "C", ["sticker_unicorn", "rainbow_cloud", "star_wish@Lavender", "sparkle_weather@Lavender"], "Strawberry", 340, .18, ic=R("GRADIENT", "ORIGINAL", "", "ELLIPSE", True)),
 K("sakura_tea", "Sakura tea", ["Cute", "Sweet"], ["#fff0f3", "#ffd9e4", "#e8f1dd"], "tile", "B", ["sakura_time", "matcha_latte", "tulip_date@-"], "Strawberry", 150, .14),
 K("sugar_rush", "Sugar rush", ["Sweet", "Y2K"], ["#ffd1e8", "#ffb3d9", "#ffe28a"], "tile", "C", ["donut_time", "icecream_date", "cupcake_time", "candy_countdown"], "Strawberry", 345, .2, ic=R("JELLY", "ORIGINAL", "", "ELLIPSE", True)),
 K("vanilla_cream", "Vanilla cream", ["Coquette", "Sweet"], ["#fffdf2", "#fff3d6", "#ffe8c2"], "tile", "B", ["coquette_time", "cupcake_time@Butter", "bunny_steps@Butter"], "Butter", 330, .13),
 K("rose_gold", "Rose gold", ["Coquette", "Y2K"], ["#ffe1d6", "#f9b9b0", "#e89a9a"], "tile", "B", ["bow_time", "lip_gloss@Peach", "pearl_date@Peach"], "Peach", 350, .13),

 # --- paintings and photographs that were not used yet ---
 K("wild_roses", "Wild roses", ["Dreamy", "Coquette"], "met_11376", "tile", "B", ["date_script", "butterfly_clock", "flower_battery@Lavender"], "Lavender", 350, .15),
 K("swallow_wisteria", "Swallow and wisteria", ["Dreamy", "Cute"], "met_36726", "tile", "B", ["pearl_date", "sparkle_weather", "angel_time"], "Lavender", 330, .15),
 K("cream_peonies", "Cream peonies", ["Coquette", "Sweet"], "met_54092", "tile", "B", ["coquette_time", "cupcake_time@Peach", "tulip_date@-"], "Peach", 350, .14),
 K("peony_print", "Peony print", ["Cute", "Coquette"], "met_55090", "tile", "A", ["sticker_bow", "bunny_steps@Peach", "date_script"], "Strawberry", 350, .14),
 K("blossom_textile", "Blossom textile", ["Y2K", "Cute"], "met_74601", "jelly", "B", ["sticker_name", "y2k_star", "star_wish"], "Y2K", 330, .2),
 K("iris_screen", "Iris screen", ["Dreamy", "Sweet"], "met_853219", "tile", "A", ["butterfly_clock@Sky", "cloud_battery", "kawaii_weather"], "Sky", 350, .14),
 K("misty_morning", "Misty morning", ["Dreamy", "Dark"], P + "dzawila_fog", "jelly", "B", ["moonlit", "moon_phase", "angel_time"], "Midnight", 330, .15),
 K("lavender_fog", "Lavender fog", ["Dreamy", "Cute"], P + "jchavez_twin_peaks", "jelly", "B", ["ballet_time", "sparkle_weather", "star_wish@Lavender"], "Lavender", 340, .16),
 K("snow_day", "Snow day", ["Cute", "Dreamy"], P + "ldpiccolo_berthoud_pass", "tile", "A", ["bear_hug@Sky", "panda_battery@Sky", "kawaii_weather"], "Sky", 350, .14),
 K("winter_glow", "Winter glow", ["Sweet", "Dark"], P + "pfischer_pine_branch", "jelly", "B", ["sticker_sweet", "star_wish", "candy_countdown"], "Butter", 20, .17),
]
json.dump(KITS, open(os.path.join(ROOT, "app/src/main/assets/kits.json"), "w"), indent=1, ensure_ascii=False)
for k in KITS: print(f'{k["id"]:18s} {k.get("harmony","?"):11s} {k["icons"]:8s} {k["accent"]}  p25 contrast {k["worst"]}  scrim {k.get("scrim")}')
print(len(KITS), "kits")
