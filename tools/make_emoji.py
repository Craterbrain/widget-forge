#!/usr/bin/env python3
"""Bundle a curated set of Fluent Emoji (3D style, MIT, (c) Microsoft Corporation, https://github.com/microsoft/fluentui-emoji)
as 160 px WebP in content/src/main/assets/emoji plus index.json (slug -> label and search words). Needs refs/fluent-emoji (sparse clone).
Run: python3 tools/make_emoji.py"""
import json, os, re, glob
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "refs/fluent-emoji/assets"); OUT = os.path.join(ROOT, "content/src/main/assets/emoji"); os.makedirs(OUT, exist_ok=True)
for f in glob.glob(OUT + "/*"): os.remove(f)
ALL = {"Smileys & Emotion", "Animals & Nature", "Food & Drink", "Activities"}
SOME = {"Objects": "gift ribbon balloon party crown gem ring lipstick mirror camera music microphone headphones book pencil crayon paint palette scissors lock key bell candle lamp bulb magic wand crystal teddy game puzzle kite yo-yo pinata nesting mirror dress shirt bikini boot sandal purse handbag glasses sunglasses top-hat lotion soap bubbles mailbox love-letter envelope telephone calendar clock hourglass package pushpin paperclip scroll newspaper trophy medal gear alarm clock folder shopping magnifying memo battery shield laptop mobile-phone computer pencil".split(),
        "Travel & Places": "sun moon star cloud rainbow rain snow fire water wave comet milky volcano mountain camping tent beach island house castle ferris carousel roller circus tent rocket flying-saucer globe cityscape sunrise sunset night automobile taxi bus".split(),
        "Symbols": "heart sparkle star sparkles zodiac aries taurus gemini cancer leo virgo libra scorpio sagittarius capricorn aquarius pisces infinity recycl check plus question exclamation hundred play-button".split(),
        "People & Body": "waving clapping folded victory love-you crossed sign-of-the-horns raising-hands open-hands palms handshake nail-polish selfie flexed ballet dancer mermaid fairy genie angel princess prince".split()}
index = {}
for d in sorted(os.listdir(SRC)):
    mp = os.path.join(SRC, d, "metadata.json")
    if not os.path.exists(mp): continue
    m = json.load(open(mp)); g = m["group"]
    if g not in ALL and not (g in SOME and any(w in d.lower().replace(" ", "-") for w in SOME[g])): continue
    pngs = glob.glob(os.path.join(SRC, d, "3D", "*_3d.png")) or glob.glob(os.path.join(SRC, d, "Default", "3D", "*_3d_default.png"))
    if not pngs: continue
    slug = re.sub(r"[^a-z0-9]+", "-", d.lower()).strip("-")
    im = Image.open(pngs[0]).convert("RGBA"); im.thumbnail((160, 160), Image.LANCZOS)
    im.save(os.path.join(OUT, slug + ".webp"), "WEBP", quality=78, method=6)
    index[slug] = [m.get("cldr", d), " ".join(sorted(set(m.get("keywords", [])) | set(m.get("glyphAsUtfInEmoticons", []))))]
json.dump(index, open(os.path.join(OUT, "index.json"), "w"), ensure_ascii=False, separators=(",", ":"))
tot = sum(os.path.getsize(f) for f in glob.glob(OUT + "/*"))
print(len(index), "emoji", tot // 1024, "KB")
