#!/usr/bin/env python3
"""Theme kits: a wallpaper, a set of widgets placed on a phone, and an icon style that go together. Writes app/src/main/assets/kits.json.
Layout: each widget is (template, colourway, centre x, top y, width), all fractions of the phone mock; a medium is 2.27x wide as tall, a small is square."""
import json, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLYPHS = ["chat-circle", "camera", "music-notes", "image", "envelope", "map-pin", "calendar", "heart"]
def W(t, cw, x, y, w, **v): return dict(t=t, cw=cw, x=x, y=y, w=w, v=v)
def kit(id, name, styles, wall, acc, icons, widgets, rows=(0.76,), grad=None):
    k = dict(id=id, name=name, styles=styles, accent=acc, icons=icons, widgets=widgets, rows=list(rows))
    if wall: k["wallpaper"] = wall
    if grad: k["gradient"] = grad
    return k
KITS = [
 kit("cherry_blossom", "Cherry blossom", ["Cute", "Minimal"], "asset:wallpapers/mint_ajilden_blossom.jpg", "#ff6b9a", "jelly",
     [W("art_blossom_note", None, .5, .07, .9), W("art_blossom_time", None, .27, .30, .42), W("weather_blossom", None, .73, .30, .42)], rows=(.55, .72)),
 kit("cottage_morning", "Cottage morning", ["Cute", "Neutral"], "asset:wallpapers/mint_sradford_didley.jpg", "#d9902f", "tile",
     [W("script_time", "Butter", .5, .07, .9), W("cottage_date", "Butter", .27, .30, .42), W("flower_battery", "Butter", .73, .30, .42)], rows=(.55, .72)),
 kit("y2k_glam", "Y2K glam", ["Y2K", "Neon"], None, "#00e5ff", "jelly",
     [W("flip_neon", "Y2K", .27, .07, .42), W("y2k_star", "Y2K", .73, .07, .42), W("heartbeat", "Y2K", .5, .30, .42)], grad=["#ff9de0", "#a98bff", "#4a1fa8"], rows=(.56, .72)),
 kit("midnight_soft", "Midnight soft", ["Dark", "Cute"], "asset:wallpapers/met_55076.jpg", "#c4a8ff", "jelly",
     [W("starry_night", "Midnight", .5, .07, .9), W("art_moon_rabbit", None, .27, .30, .42), W("fortune_moon", "Midnight", .73, .30, .42)], rows=(.55, .72)),
 kit("lavender_haze", "Lavender haze", ["Cute", "Minimal"], None, "#8b5cf6", "jelly",
     [W("soft_time", "Lavender", .27, .07, .42), W("affirmation", "Lavender", .73, .07, .42), W("steps_wide", "Lavender", .5, .30, .9)], grad=["#ece3ff", "#cbb6ff", "#a98bff"], rows=(.50, .66)),
 kit("matcha_minimal", "Matcha minimal", ["Minimal", "Neutral"], None, "#5c9a3c", "outline",
     [W("analog_ticks", "Matcha", .27, .07, .42), W("steps_ring", "Matcha", .73, .07, .42), W("up_next", "Matcha", .5, .30, .9)], grad=["#f3f7ec", "#d9e8c8", "#bfd8a8"], rows=(.50, .66)),
 kit("neon_night", "Neon night", ["Neon", "Dark"], None, "#ff5fa2", "jelly",
     [W("aperture", "Noir", .27, .07, .42), W("flip_neon", "Y2K", .73, .07, .42), W("after_hours", "Noir", .5, .30, .9)], grad=["#1a0b2e", "#0b0b0c", "#2a0a4a"], rows=(.50, .66)),
 kit("strawberry_milk", "Strawberry milk", ["Cute", "Y2K"], None, "#ff4f86", "jelly",
     [W("bubble_time", "Strawberry", .27, .07, .42), W("heart_charge", "Strawberry", .73, .07, .42), W("fortune_cookie", "Strawberry", .27, .30, .42), W("charge_icon", "Strawberry", .73, .30, .42)], grad=["#ffe3ec", "#ffc2d6", "#ff9fbc"], rows=(.55, .72)),
 kit("ocean_day", "Ocean day", ["Minimal", "Neutral"], "asset:wallpapers/mint_skunze_beach.jpg", "#3b82f6", "tile",
     [W("soft_time", "Sky", .27, .07, .42), W("weather_card", "Sky", .73, .07, .42), W("fish_tank_wide", "Sky", .5, .30, .9)], rows=(.50, .66)),
 kit("coquette_bow", "Coquette bow", ["Cute", "Neutral"], "asset:wallpapers/met_436534.jpg", "#ff4f86", "jelly",
     [W("coquette_time", "Strawberry", .5, .07, .9), W("coquette_cherry", "Cherry", .27, .30, .42), W("love_note", "Strawberry", .5, .50, .9)], rows=(.72,)),
 kit("alpine_calm", "Alpine calm", ["Minimal", "Neutral"], "asset:wallpapers/mint_jchavez_twin_peaks.jpg", "#6b7fa8", "outline",
     [W("alpine", "Peach", .27, .07, .42), W("big_date", "Sky", .73, .07, .42)], rows=(.36, .52, .68)),
 kit("golden_hour", "Golden hour", ["Neutral", "Y2K"], "asset:wallpapers/mint_jvasek_xmas_bokeh.jpg", "#ffb703", "jelly",
     [W("gradient_time", "Butter", .27, .07, .42), W("now_vinyl", "Butter", .73, .07, .42), W("event_big", "Butter", .5, .30, .9)], rows=(.50, .66)),
]
json.dump(KITS, open(os.path.join(ROOT, "app/src/main/assets/kits.json"), "w"), indent=1, ensure_ascii=False)
print(len(KITS), "kits")
