#!/usr/bin/env python3
"""Contact sheets from the debug harness (adb shell am start -n app.plait.forge/.DebugSheet; pull files/sheet):
one row per widget, one column per size, each cell scaled to a common height so stretching and clipping show. Usage: sheet.py DIR OUT_PREFIX [per_sheet]"""
import os, sys, re, collections
from PIL import Image, ImageDraw
d, out = sys.argv[1], sys.argv[2]; per = int(sys.argv[3]) if len(sys.argv) > 3 else 8
by = collections.OrderedDict()
for f in sorted(os.listdir(d)):
    m = re.match(r"(.+)__(\d+)x(\d+)\.png", f)
    if m: by.setdefault(m.group(1), []).append((int(m.group(2)), int(m.group(3)), f))
names = list(by); H = 150
for n in range(0, len(names), per):
    chunk = names[n:n + per]; rows = []
    for name in chunk:
        cells = [(w, h, Image.open(os.path.join(d, f)).convert("RGBA")) for w, h, f in by[name]]
        cells = [(w, h, im.resize((max(1, int(im.width * H / im.height)), H))) for w, h, im in cells]
        rows.append((name, cells))
    W = max(sum(c.width + 6 for _, _, c in cs) + 130 for _, cs in rows)
    sheet = Image.new("RGB", (W, (H + 14) * len(rows)), (235, 235, 240)); dr = ImageDraw.Draw(sheet)
    for r, (name, cs) in enumerate(rows):
        y = r * (H + 14); dr.text((4, y + 4), name, fill=(0, 0, 0)); x = 130
        for w, h, im in cs:
            sheet.paste(im, (x, y + 12), im); dr.text((x, y), f"{w}x{h}", fill=(90, 90, 90)); x += im.width + 6
    sheet.save(f"{out}{n // per + 1:02d}.png")
print(len(names), "widgets,", (len(names) + per - 1) // per, "sheets")
