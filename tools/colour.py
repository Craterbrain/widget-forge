"""Colour maths for the kit and library audits: sRGB <-> OKLab/OKLCH, WCAG contrast, and harmony picks."""
import math
def hex2rgb(h): h = h.lstrip('#'); return tuple(int(h[i:i+2], 16) / 255 for i in (0, 2, 4))
def rgb2hex(c): return '#%02x%02x%02x' % tuple(max(0, min(255, round(v * 255))) for v in c)
def lin(c): return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
def delin(c): return 12.92 * c if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055
def luminance(rgb): r, g, b = (lin(v) for v in rgb); return 0.2126 * r + 0.7152 * g + 0.0722 * b
def contrast(a, b):
    la, lb = luminance(a), luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
def to_oklab(rgb):
    r, g, b = (lin(v) for v in rgb)
    l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
    m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
    s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b
    l, m, s = (x ** (1 / 3) for x in (l, m, s))
    return (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s, 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s, 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)
def from_oklab(L, a, b):
    l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3; m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3; s = (L - 0.0894841775 * a - 1.2914855480 * b) ** 3
    r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
    g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
    bb = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
    return tuple(delin(max(0.0, min(1.0, v))) for v in (r, g, bb))
def to_oklch(rgb): L, a, b = to_oklab(rgb); return L, math.hypot(a, b), math.degrees(math.atan2(b, a)) % 360
def from_oklch(L, C, H):
    """Closest in-gamut colour: chroma is reduced until it fits."""
    for k in range(40):
        c = C * (1 - k / 40)
        rgb = from_oklab(L, c * math.cos(math.radians(H)), c * math.sin(math.radians(H)))
        l2 = to_oklab(rgb)
        if abs(l2[0] - L) < 0.02: return rgb
    return rgb
def mean_hue(pixels):
    """Chroma-weighted mean hue of the colourful pixels, plus mean lightness; pixels are sRGB 0..1 triples."""
    x = y = w = 0.0; Ls = []
    for p in pixels:
        L, C, H = to_oklch(p); Ls.append(L)
        x += C * math.cos(math.radians(H)); y += C * math.sin(math.radians(H)); w += C
    return (math.degrees(math.atan2(y, x)) % 360 if w > 1e-6 else None), sum(Ls) / max(1, len(Ls)), w / max(1, len(Ls))
def harmony(h, scheme):
    return {"complement": [(h + 180) % 360], "split": [(h + 150) % 360, (h + 210) % 360], "analogous": [(h + 30) % 360, (h - 30) % 360], "triad": [(h + 120) % 360, (h + 240) % 360]}[scheme]
def pick_accent(bg_pixels, scheme, chroma, min_contrast=3.5, prefer="auto"):
    """An accent for icons: the hue a harmony scheme gives from the background's own hue, at the lightness (searched in OKLCH) that clears min_contrast against the darkest/lightest local backgrounds."""
    h, Lm, Cm = mean_hue(bg_pixels)
    if h is None: h = 330.0
    best = None
    for hh in harmony(h, scheme):
        for L in [i / 100 for i in range(20, 96, 2)]:
            rgb = from_oklch(L, chroma, hh)
            worst = min(contrast(rgb, p) for p in bg_pixels)  # against the harshest spot behind an icon
            if worst >= min_contrast:
                score = abs(L - (0.45 if Lm > 0.6 else 0.82))  # lean dark on light backgrounds, light on dark ones
                if best is None or score < best[0]: best = (score, rgb, hh, L, worst)
    return best[1:] if best else None
