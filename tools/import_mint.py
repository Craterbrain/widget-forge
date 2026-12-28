#!/usr/bin/env python3
"""Import chosen Linux Mint backgrounds into content/src/main/assets/wallpapers and record who made each one, and under which license.

Mint's photos come from many photographers, each with their own license, listed in the `Credits` file of every mint-backgrounds-<codename> package
(http://packages.linuxmint.com/pool/main/m/). Only CC0 and CC BY (no share-alike, no non-commercial, no no-derivatives) photographs are taken; Unsplash-licensed,
"All rights reserved", CC BY-NC-ND and CC BY-SA ones are left out. Nothing with a Mint or distro logo.
Needs a clone of github.com/rt2yrru/linux_mint_wallpaper at refs/linux_mint_wallpaper (or MINT_REPO). Run: python3 tools/import_mint.py"""
import json, os
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REPO = os.environ.get("MINT_REPO", os.path.join(ROOT, "refs/linux_mint_wallpaper"))
OUT = os.path.join(ROOT, "content/src/main/assets/wallpapers")
# (release folder, package codename, file, title, artist, license, link)
PICKS = [
    ("linux_mint_18", "serena", "ajilden_blossom", "Cherry blossom", "Anders Jilden", "CC0", "http://www.andersjilden.com"),
    ("linux_mint_17.3", "rosa", None, None, None, None, None),  # placeholder removed below
]
PICKS = [
    ("linux_mint_18", "serena", "ajilden_blossom", "Cherry blossom", "Anders Jilden", "CC0", "http://www.andersjilden.com"),
    ("linux_mint_18", "serena", "jchavez_twin_peaks", "Twin peaks above the clouds", "John Chavez", "CC0", ""),
    ("linux_mint_18", "serena", "jvasek_xmas_bokeh", "Golden bokeh", "Jan Vasek", "CC0", ""),
    ("linux_mint_18", "serena", "rlukeman_skye", "Fairy glen", "Robert Lukeman", "CC0", ""),
    ("linux_mint_18", "serena", "pfischer_pine_branch", "Pine branch", "Petra Fischer", "CC0", "http://agoutizucht.jimdo.com"),
    ("linux_mint_18", "serena", "sradford_didley", "Golden wheat", "Stephen Radford", "CC0", "http://stephenradford.me"),
    ("linux_mint_18", "serena", "ldpiccolo_berthoud_pass", "Snowy tree", "Lionello DelPiccolo", "CC0", "http://www.lionellodelpiccolo.com"),
    ("linux_mint_18", "serena", "sschooler_sky", "Summer sky", "Sam Schooler", "CC0", "https://sam.ink"),
    ("linux_mint_19", "tessa", "aruban_pitsunda", "Sun on the sea", "Alex Ruban", "CC0", "http://medium.com/@kartochky"),
    ("linux_mint_19", "tessa", "skunze_beach", "Beach from above", "Stefan Kunze", "CC0", "https://www.bornonmay20th.com"),
    ("linux_mint_19", "tina", "dzawila_fog", "Morning fog", "Dawid Zawila", "CC0", "http://facebook.com/dawidzawilafotografia"),
    ("linux_mint_19", "tina", "acaproni_maldives", "Maldives", "Alessandro Caproni", "CC BY 4.0", "https://www.flickr.com/people/weyes/"),
    ("linux_mint_20.3", "ulyssa", None, None, None, None, None),
]
PICKS = [p for p in PICKS if p[2]]
credits_path = os.path.join(OUT, "CREDITS.json")
credits = json.load(open(credits_path)) if os.path.exists(credits_path) else {}
for rel, pkg, name, title, artist, lic, link in PICKS:
    src = os.path.join(REPO, rel, "backgrounds", "linuxmint-" + pkg, name + ".jpg")
    if not os.path.exists(src): print("MISSING", src); continue
    im = Image.open(src).convert("RGB"); im.thumbnail((2000, 2000), Image.LANCZOS)
    key = "mint_" + name
    im.save(os.path.join(OUT, key + ".jpg"), quality=82, optimize=True)
    credits[key] = {"title": title, "artist": artist, "date": "", "credit": f"Linux Mint backgrounds ({pkg}), contributed by {artist}", "url": link,
                    "license": lic, "collection": "Photographs from Linux Mint's wallpaper contests"}
    print(key, im.size, os.path.getsize(os.path.join(OUT, key + ".jpg")) // 1024, "KB")
for k, v in credits.items():
    v.setdefault("collection", "Paintings and prints from The Met Open Access")
    if k.startswith("met_"): v["license"] = "CC0"
json.dump(credits, open(credits_path, "w"), indent=1, ensure_ascii=False)
