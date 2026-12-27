#!/usr/bin/env python3
"""Where do the colourways fail contrast? Text must be 4.5:1, icons and shapes 3:1 (WCAG 1.4.3 / 1.4.11), measured on the role pairs the library designs use."""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from colour import *
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
src = open(os.path.join(ROOT, "tools/make_library.py")).read()
ns = {}; exec(src[src.index("ROLES"):src.index("COLORWAYS =")], ns)
WAYS = ns["WAYS"]; ROLES = ns["ROLES"]
PAIRS = [("ink", "bg1", 4.5), ("ink", "bg2", 4.5), ("oncard", "card", 4.5), ("accent", "bg1", 3.0), ("accent", "bg2", 3.0), ("accent", "card", 3.0)]
bad = 0
for name, v in WAYS.items():
    c = dict(zip(ROLES, v.split()))
    for a, b, need in PAIRS:
        r = contrast(hex2rgb(c[a]), hex2rgb(c[b]))
        if r < need: bad += 1; print(f"{name:11s} {a:7s} on {b:5s} {r:4.1f}:1 (needs {need})  {c[a]} on {c[b]}")
print(bad, "failing pairs")
