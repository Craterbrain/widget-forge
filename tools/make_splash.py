#!/usr/bin/env python3
"""Draw the README banner (docs/splash.jpg) from the screenshots in docs/screenshots, the app's own fonts and the bundled Fluent emoji.
Run: python3 tools/make_splash.py"""
import math, os
from PIL import Image, ImageDraw, ImageFilter, ImageFont
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
def P(*a): return os.path.join(ROOT, *a)
W, H, S = 1600, 640, 2
def font(name, size): return ImageFont.truetype(P("engine/src/main/res/font", name + ".ttf"), size * S)

# soft pink -> lilac -> sky gradient
small = Image.new("RGB", (160, 64)); px = small.load()
c0, c1, c2 = (255, 205, 228), (222, 205, 255), (190, 226, 255)
for y in range(64):
    for x in range(160):
        t = x / 160 * .6 + y / 64 * .4; a, b, u = (c0, c1, t / .5) if t < .5 else (c1, c2, (t - .5) / .5)
        px[x, y] = tuple(int(a[i] + (b[i] - a[i]) * u) for i in range(3))
bg = small.resize((W * S, H * S), Image.BICUBIC).convert("RGBA")
for cx, cy, r, col in ((200, 560, 260, (255, 255, 255, 80)), (1500, 90, 300, (255, 255, 255, 70)), (820, 640, 200, (255, 160, 200, 60))):
    layer = Image.new("RGBA", bg.size, (0, 0, 0, 0)); ImageDraw.Draw(layer).ellipse([(cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S], fill=col)
    bg.alpha_composite(layer.filter(ImageFilter.GaussianBlur(60)))
d = ImageDraw.Draw(bg, "RGBA")

def spark(cx, cy, s, col):
    pts = []
    for i in range(8):
        a = math.pi / 4 * i - math.pi / 2; r = s if i % 2 == 0 else s * .22; pts.append(((cx + r * math.cos(a)) * S, (cy + r * math.sin(a)) * S))
    d.polygon(pts, fill=col)
for x, y, s, a in ((70, 80, 20, 230), (690, 64, 13, 200), (720, 560, 17, 220), (960, 40, 15, 200), (60, 400, 11, 190), (610, 330, 9, 180)): spark(x, y, s, (255, 255, 255, a))

# title, tagline, promises
d.text((86 * S, 92 * S), "Widget Forge", font=font("pacifico", 124), fill=(104, 24, 74, 255))
d.text((92 * S, 322 * S), "Cute, private, free widgets, themes", font=font("quicksand_bold", 38), fill=(120, 44, 90, 255))
d.text((92 * S, 372 * S), "and icons for your Android home screen.", font=font("quicksand_bold", 38), fill=(120, 44, 90, 255))
x = 92
for label in ("No ads", "No tracking", "Nothing locked"):
    f = font("quicksand_bold", 26); w = int(d.textlength(label, font=f) / S) + 44
    d.rounded_rectangle([x * S, 452 * S, (x + w) * S, 508 * S], radius=28 * S, fill=(255, 255, 255, 215))
    d.text(((x + 22) * S, 464 * S), label, font=f, fill=(150, 40, 100, 255)); x += w + 16
d.text((92 * S, 548 * S), "193 widgets  ·  66 themes  ·  stickers  ·  depth clocks", font=font("quicksand_bold", 26), fill=(120, 44, 90, 230))

def emoji(name, size, cx, cy, rot=0):
    im = Image.open(P("content/src/main/assets/emoji", name + ".webp")).convert("RGBA").resize((size * S, size * S), Image.LANCZOS)
    # a white die-cut edge, like the app's stickers
    a = im.split()[3]; edge = Image.new("RGBA", im.size, (255, 255, 255, 0))
    for k in range(24):
        ang = math.tau * k / 24; sh = Image.new("RGBA", im.size, (255, 255, 255, 255)); m = Image.new("L", im.size, 0); m.paste(a, (int(math.cos(ang) * 5 * S), int(math.sin(ang) * 5 * S)))
        edge.paste(sh, (0, 0), m)
    edge.alpha_composite(im); out = edge.rotate(rot, Image.BICUBIC, expand=True)
    bg.alpha_composite(out, (int(cx * S - out.width / 2), int(cy * S - out.height / 2)))
for name, size, cx, cy, rot in (("ribbon", 92, 690, 80, 14), ("sparkles", 66, 520, 48, -10), ("strawberry", 84, 760, 470, -12), ("butterfly", 76, 890, 190, 10)): emoji(name, size, cx, cy, rot)

# three screenshots, fanned, with a shadow
def card(path, w, rot):
    im = Image.open(path).convert("RGB"); h = int(im.height * w / im.width); c = im.resize((w * S, h * S), Image.LANCZOS)
    m = Image.new("L", c.size, 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, c.width - 1, c.height - 1], radius=44 * S, fill=255)
    pad = 12 * S; frame = Image.new("RGBA", (c.width + 2 * pad, c.height + 2 * pad), (0, 0, 0, 0))
    ImageDraw.Draw(frame).rounded_rectangle([0, 0, frame.width - 1, frame.height - 1], radius=56 * S, fill=(255, 255, 255, 255)); frame.paste(c, (pad, pad), m)
    pad2 = 90 * S; sheet = Image.new("RGBA", (frame.width + 2 * pad2, frame.height + 2 * pad2), (0, 0, 0, 0))
    shadow = Image.new("RGBA", sheet.size, (0, 0, 0, 0)); shadow.paste(Image.new("RGBA", frame.size, (110, 30, 80, 130)), (pad2, pad2 + 14 * S), frame.split()[3])
    sheet.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(24 * S))); sheet.alpha_composite(frame, (pad2, pad2))
    return sheet.rotate(rot, Image.BICUBIC, expand=True)
D = P("docs/screenshots")
for fn, w, rot, cx, cy in (("03-depth.jpg", 250, 8, 1500, 360), ("05-editor.jpg", 250, -8, 1060, 370), ("01-themes.jpg", 290, 0, 1280, 330)):
    c = card(os.path.join(D, fn), w, rot); bg.alpha_composite(c, (int(cx * S - c.width / 2), int(cy * S - c.height / 2)))

bg.convert("RGB").resize((W, H), Image.LANCZOS).save(P("docs/splash.jpg"), quality=92, optimize=True)
print("docs/splash.jpg", os.path.getsize(P("docs/splash.jpg")) // 1024, "KB")
