#!/usr/bin/env python3
"""Generate the Widget Forge wallpapers (soft, girly, patterned, CC0 because they are drawn here) into content/src/main/assets/wallpapers/forge_*.jpg
and add them to CREDITS.json. Deterministic. Run: python3 tools/make_wallpapers.py"""
import json, math, os, random
from PIL import Image, ImageDraw, ImageFilter, ImageChops
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "content/src/main/assets/wallpapers"); W, H = 1080, 2400
def hx(s): s = s.lstrip("#"); return tuple(int(s[i:i+2], 16) for i in (0, 2, 4))
def lerp(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))
def grad(cols, angle=100):
    """linear gradient through [cols] at [angle] degrees (0 = left to right, 90 = top to bottom)"""
    cols = [hx(c) for c in cols]; a = math.radians(angle); dx, dy = math.cos(a), math.sin(a)
    small = Image.new("RGB", (54, 120)); px = small.load()
    for y in range(120):
        for x in range(54):
            t = ((x / 54 - .5) * dx * .45 + (y / 120 - .5) * dy) + .5
            t = max(0, min(1, t)) * (len(cols) - 1); i = min(int(t), len(cols) - 2); px[x, y] = lerp(cols[i], cols[i + 1], t - i)
    return small.resize((W, H), Image.BICUBIC)
def blobs(base, specs, blur=220, seed=1):
    im = grad(base[0], base[1]); L = Image.new("RGB", (W, H)); L.paste(im)
    layer = Image.new("RGB", (W, H)); layer.paste(im); d = ImageDraw.Draw(layer)
    for (c, cx, cy, r) in specs: d.ellipse([cx * W - r, cy * H - r, cx * W + r, cy * H + r], fill=hx(c))
    return layer.filter(ImageFilter.GaussianBlur(blur))
def ss(draw_fn, bg, k=2):
    """draw at k x size for smooth edges, then shrink"""
    big = bg.resize((W * k, H * k), Image.BICUBIC); d = ImageDraw.Draw(big, "RGBA"); draw_fn(d, k); return big.resize((W, H), Image.LANCZOS)
def gingham(c1, c2, size=120, a=.22):
    def f(d, k):
        s = size * k
        for x in range(0, W * k, s * 2): d.rectangle([x, 0, x + s, H * k], fill=hx(c2) + (int(255 * a),))
        for y in range(0, H * k, s * 2): d.rectangle([0, y, W * k, y + s], fill=hx(c2) + (int(255 * a),))
    return ss(f, Image.new("RGB", (W, H), hx(c1)))
def dots(bg, col, r=26, gap=130, a=.55, stagger=True, back=None):
    def f(d, k):
        for j, y in enumerate(range(gap // 2, H + gap, gap)):
            for x in range(gap // 2 + (gap // 2 if stagger and j % 2 else 0), W + gap, gap):
                d.ellipse([(x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k], fill=hx(col) + (int(255 * a),))
    return ss(f, back or Image.new("RGB", (W, H), hx(bg)))
def heart(d, cx, cy, s, fill):
    pts = []
    for i in range(0, 360, 6):
        t = math.radians(i); x = 16 * math.sin(t) ** 3; y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        pts.append((cx + x * s / 17, cy + y * s / 17))
    d.polygon(pts, fill=fill)
def sparkle(d, cx, cy, s, fill):
    pts = []
    for i in range(8):
        a = math.pi / 4 * i - math.pi / 2; r = s if i % 2 == 0 else s * .22; pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    d.polygon(pts, fill=fill)
def scatter(bg, shapes, n, seed, minr, maxr, cols, a=(80, 190), shape="heart", margin=60):
    rnd = random.Random(seed)
    def f(d, k):
        for _ in range(n):
            x, y, s = rnd.uniform(margin, W - margin), rnd.uniform(margin, H - margin), rnd.uniform(minr, maxr); col = hx(rnd.choice(cols)) + (rnd.randint(*a),)
            if shape == "heart": heart(d, x * k, y * k, s * k, col)
            elif shape == "star": sparkle(d, x * k, y * k, s * k, col)
            else: d.ellipse([(x - s) * k, (y - s) * k, (x + s) * k, (y + s) * k], fill=col)
    return ss(f, bg)
def stripes(c1, c2, w=70, angle=-35, a=.5):
    big = Image.new("RGB", (W * 2, H * 2), hx(c1)); d = ImageDraw.Draw(big, "RGBA")
    for x in range(-H * 2, W * 2 + H * 2, w * 2): d.polygon([(x, 0), (x + w, 0), (x + w, H * 2), (x, H * 2)], fill=hx(c2) + (int(255 * a),))
    big = big.rotate(angle, Image.BICUBIC, expand=False); return big.crop((W // 2, H // 2, W // 2 + W, H // 2 + H))
def daisies(bg, n, seed):
    rnd = random.Random(seed); im = Image.new("RGB", (W, H), hx(bg))
    def f(d, k):
        for _ in range(n):
            x, y, r = rnd.uniform(40, W - 40), rnd.uniform(40, H - 40), rnd.uniform(34, 62)
            for p in range(10):
                a = math.tau * p / 10; px, py = x + math.cos(a) * r * .8, y + math.sin(a) * r * .8
                d.ellipse([(px - r * .42) * k, (py - r * .42) * k, (px + r * .42) * k, (py + r * .42) * k], fill=(255, 255, 255, 235))
            d.ellipse([(x - r * .38) * k, (y - r * .38) * k, (x + r * .38) * k, (y + r * .38) * k], fill=(255, 200, 70, 255))
    return ss(f, im)
def clouds(top, bot, seed):
    im = grad([top, bot], 90); rnd = random.Random(seed); layer = Image.new("L", (W, H), 0); d = ImageDraw.Draw(layer)
    for _ in range(12):
        cx, cy = rnd.uniform(0, W), rnd.uniform(150, H - 300); s = rnd.uniform(110, 220)
        for dx, dy, r in ((0, 0, 1), (.9, .1, .8), (-.9, .15, .75), (.4, -.4, .8), (-.4, -.3, .7)): d.ellipse([cx + dx * s - r * s, cy + dy * s - r * s * .8, cx + dx * s + r * s, cy + dy * s + r * s * .8], fill=255)
    layer = layer.filter(ImageFilter.GaussianBlur(40)).point(lambda v: int(v * .9)); white = Image.new("RGB", (W, H), (255, 255, 255)); return Image.composite(white, im, layer)
def moon_night(seed):
    im = grad(["#2a1f5c", "#4b2d86", "#a864c9"], 90); rnd = random.Random(seed)
    def f(d, k):
        for _ in range(70):
            x, y, s = rnd.uniform(30, W - 30), rnd.uniform(30, H * .8), rnd.uniform(5, 18); sparkle(d, x * k, y * k, s * k, (255, 255, 255, rnd.randint(110, 240)))
        cx, cy, r = W * .72, H * .17, 120
        d.ellipse([(cx - r) * k, (cy - r) * k, (cx + r) * k, (cy + r) * k], fill=(255, 241, 196, 255)); d.ellipse([(cx - r + 55) * k, (cy - r - 20) * k, (cx + r + 55) * k, (cy + r - 20) * k], fill=(75, 45, 134, 255))
    return ss(f, im)
def glitter(base, seed):
    im = grad(base, 100); rnd = random.Random(seed)
    def f(d, k):
        for _ in range(260):
            x, y, r = rnd.uniform(0, W), rnd.uniform(0, H), rnd.uniform(3, 15); col = rnd.choice([(255, 255, 255), (255, 220, 240), (230, 215, 255)])
            d.ellipse([(x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k], fill=col + (rnd.randint(40, 150),))
    out = ss(f, im); return Image.blend(out, out.filter(ImageFilter.GaussianBlur(2)), .25)
def checker(c1, c2, s=150, a=.3):
    def f(d, k):
        for j, y in enumerate(range(0, H, s)):
            for i, x in enumerate(range(0, W, s)):
                if (i + j) % 2: d.rectangle([x * k, y * k, (x + s) * k, (y + s) * k], fill=hx(c2) + (int(255 * a),))
    return ss(f, grad([c1, c1], 90), 1)
def sheen(im, a=.18):
    s = Image.new("L", (W, H)); px = s.load()
    for y in range(0, H, 4):
        for x in range(0, W, 4):
            t = abs(((x + y * .7) % 900) / 450 - 1); v = int(255 * a * (1 - t) ** 2)
            for yy in range(y, min(y + 4, H)):
                for xx in range(x, min(x + 4, W)): px[xx, yy] = v
    return Image.composite(Image.new("RGB", (W, H), (255, 255, 255)), im, s.filter(ImageFilter.GaussianBlur(30)))

WALLS = {
 "gingham_pink":  ("Pink gingham", lambda: gingham("#fff1f5", "#ff9fbc", 120, .28)),
 "gingham_lilac": ("Lilac gingham", lambda: gingham("#f6f0ff", "#b9a2ff", 120, .30)),
 "gingham_mint":  ("Mint gingham", lambda: gingham("#f1fbf5", "#8fd8b4", 120, .30)),
 "polka_cream":   ("Cream polka dots", lambda: dots("#fff6e6", "#ff9fbc", 24, 125, .6)),
 "polka_cherry":  ("Cherry polka dots", lambda: dots("#c2183f", "#ffffff", 22, 120, .7)),
 "hearts_blush":  ("Blush hearts", lambda: scatter(grad(["#ffe6ee", "#ffc4d6"], 100), None, 90, 3, 22, 52, ["#ff7aa2", "#ffffff", "#ff9fbc"], (90, 200), "heart")),
 "stars_night":   ("Starry night", moon_night.__call__ if False else (lambda: moon_night(5))),
 "candy_stripes": ("Candy stripes", lambda: stripes("#fff4f7", "#ffb3c8", 64, -32, .55)),
 "cloud_sky":     ("Cotton clouds", lambda: clouds("#9fd4ff", "#e3f3ff", 7)),
 "watercolor":    ("Watercolor blush", lambda: blobs((["#fff0f4", "#ffe3d6"], 100), [("#ffb3c8", .2, .18, 380), ("#d9c2ff", .85, .45, 420), ("#ffd9a8", .3, .75, 380), ("#ffc4e0", .8, .95, 360)], 200)),
 "pastel_mesh":   ("Pastel dream", lambda: blobs((["#ffe9f3", "#e9e4ff"], 100), [("#ffb7d5", .1, .1, 420), ("#c4b5ff", .9, .35, 460), ("#b8f0e0", .15, .7, 420), ("#ffe1a8", .85, .95, 380)], 240)),
 "glitter_lilac": ("Lilac glitter", lambda: glitter(["#ead9ff", "#c3a6ff", "#ff9fd8"], 11)),
 "glitter_pink":  ("Pink glitter", lambda: glitter(["#ffd9e8", "#ff9fc4", "#ffb8e8"], 13)),
 "daisy_butter":  ("Butter daisies", lambda: daisies("#ffe49a", 46, 9)),
 "checker_y2k":   ("Y2K checker", lambda: Image.blend(checker("#ffd0ea", "#ffffff", 150, 1.0), grad(["#ff9de0", "#a98bff", "#8bd3ff"], 100), .45)),
 "satin_pink":    ("Pink satin", lambda: sheen(grad(["#ff9fbf", "#ffc7d9", "#ff8fb4"], 80), .35)),
 "peach_mesh":    ("Peach sorbet", lambda: blobs((["#ffe2cf", "#ffb8a0"], 100), [("#ff9f9f", .15, .2, 400), ("#ffd08a", .9, .5, 420), ("#ffb3d1", .2, .85, 400)], 230)),
 "cotton_candy":  ("Cotton candy", lambda: blobs((["#cfeaff", "#ffd0e6"], 100), [("#9fd0ff", .1, .15, 460), ("#ffa9d2", .9, .55, 480), ("#d7c4ff", .2, .9, 400)], 240)),
}
credits = json.load(open(os.path.join(OUT, "CREDITS.json")))
for k, (title, fn) in WALLS.items():
    im = fn().convert("RGB"); name = "forge_" + k; im.save(os.path.join(OUT, name + ".jpg"), "JPEG", quality=86, optimize=True)
    credits[name] = dict(title=title, artist="Widget Forge", date="2026", credit="Drawn by Widget Forge's tools/make_wallpapers.py", url="", license="CC0", collection="Widget Forge")
    print(name, os.path.getsize(os.path.join(OUT, name + ".jpg")) // 1024, "KB")
json.dump(credits, open(os.path.join(OUT, "CREDITS.json"), "w"), indent=1, ensure_ascii=False)
