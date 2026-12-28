#!/usr/bin/env python3
"""Fetch the bundled font faces (latin subset, TTF) from the Fontsource CDN and write
engine/src/main/res/font/*.ttf plus assets/fonts/LICENSES.json. Every font here is OFL-1.1; the script fails otherwise.
Run: python3 tools/fetch_fonts.py"""
import json, os, urllib.request, sys

def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'curl/8'}))
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# face id -> (fontsource id, weight, style)
FACES = {
    "playfair": ("playfair-display", 400, "normal"),
    "playfair_bold": ("playfair-display", 700, "normal"),
    "playfair_italic": ("playfair-display", 400, "italic"),
    "dmserif": ("dm-serif-display", 400, "normal"),
    "cormorant_italic": ("cormorant-garamond", 500, "italic"),
    "pacifico": ("pacifico", 400, "normal"),
    "sacramento": ("sacramento", 400, "normal"),
    "greatvibes": ("great-vibes", 400, "normal"),
    "caveat": ("caveat", 600, "normal"),
    "quicksand": ("quicksand", 500, "normal"),
    "quicksand_bold": ("quicksand", 700, "normal"),
    "fredoka": ("fredoka", 500, "normal"),
    "shrikhand": ("shrikhand", 400, "normal"),
    "unbounded": ("unbounded", 600, "normal"),
    "dancing": ("dancing-script", 700, "normal"),
    "parisienne": ("parisienne", 400, "normal"),
    "lobster": ("lobster", 400, "normal"),
    "comfortaa": ("comfortaa", 700, "normal"),
    "baloo": ("baloo-2", 700, "normal"),
    "poppins": ("poppins", 500, "normal"),
    "poppins_bold": ("poppins", 700, "normal"),
    "abril": ("abril-fatface", 400, "normal"),
}
out = os.path.join(ROOT, "engine/src/main/res/font"); os.makedirs(out, exist_ok=True)
lic = {}
for face, (fid, w, style) in FACES.items():
    meta = json.load(get(f"https://api.fontsource.org/v1/fonts/{fid}"))
    if meta["license"] != "OFL-1.1": sys.exit(f"{fid}: license {meta['license']}, not OFL-1.1")
    v = meta["variants"].get(str(w), {}).get(style, {}).get("latin")
    if not v: sys.exit(f"{fid} {w} {style}: no latin variant")
    data = get(v["url"]["ttf"]).read()
    open(os.path.join(out, face + ".ttf"), "wb").write(data)
    lic[face] = {"family": meta["family"], "weight": w, "style": style, "license": meta["license"], "source": f"https://fontsource.org/fonts/{fid}"}
    print(face, len(data) // 1024, "KB")
os.makedirs(os.path.join(ROOT, "content/src/main/assets/fonts"), exist_ok=True)
json.dump(lic, open(os.path.join(ROOT, "content/src/main/assets/fonts/LICENSES.json"), "w"), indent=1)
