#!/usr/bin/env python3
"""Fetch the curated CC0 Met Museum artworks in tools/wallpaper_picks.json, crop them to a phone-shaped wallpaper
(1080x2340, centered on the artwork's middle third) and write content/src/main/assets/wallpapers/*.jpg plus CREDITS.json.
Run: python3 tools/fetch_wallpapers.py   (needs Pillow)"""
import io, json, os, urllib.request
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
out = os.path.join(ROOT, "content/src/main/assets/wallpapers"); os.makedirs(out, exist_ok=True)
picks = json.load(open(os.path.join(ROOT, "tools/wallpaper_picks.json")))
W, H = 1080, 2340
credits = {}
for oid, m in picks.items():
    im = Image.open(io.BytesIO(urllib.request.urlopen(urllib.request.Request(m["image"], headers={"User-Agent": "curl/8"}), timeout=60).read())).convert("RGB")
    # Fill the frame; when the art is wider than the phone, keep a window of it rather than shrinking it.
    s = max(W / im.width, H / im.height)
    im = im.resize((int(im.width * s) + 1, int(im.height * s) + 1), Image.LANCZOS)
    x = (im.width - W) // 2; y = (im.height - H) // 2
    im.crop((x, y, x + W, y + H)).save(os.path.join(out, f"met_{oid}.jpg"), quality=84, optimize=True)
    credits[f"met_{oid}"] = {"title": m["title"], "artist": m["artist"], "date": m["date"], "credit": m["credit"], "url": m["url"], "license": "CC0 (The Met Open Access)"}
    print(oid, m["title"][:40])
json.dump(credits, open(os.path.join(out, "CREDITS.json"), "w"), indent=1)
