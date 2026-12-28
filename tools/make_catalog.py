#!/usr/bin/env python3
"""Build a hostable catalog folder from the bundled designs: python3 tools/make_catalog.py OUTDIR [category ...]
Writes OUTDIR/index.json and OUTDIR/packs/<id>.forge (design.json + meta.json). Host OUTDIR anywhere (a git repo's raw files, a web server) and point the app at .../index.json.
Used here to test the whole path; a real community catalog is the same folder with people's own packs."""
import hashlib, json, os, sys, zipfile
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
out = sys.argv[1]; cats = set(sys.argv[2:]) or {"Art", "Icons"}
os.makedirs(os.path.join(out, "packs"), exist_ok=True)
designs = []
for f in sorted(os.listdir(os.path.join(ROOT, "content/src/main/assets/templates"))):
    d = json.load(open(os.path.join(ROOT, "content/src/main/assets/templates", f)))
    if d.get("category") not in cats: continue
    id = f[:-5].replace("_", "-"); path = os.path.join(out, "packs", id + ".forge")
    d["category"] = "Mine"
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("design.json", json.dumps(d)); z.writestr("meta.json", json.dumps({"format": 1, "name": d["name"], "author": "Widget Forge"}))
    b = open(path, "rb").read()
    designs.append({"id": id, "name": d["name"], "author": "Widget Forge", "category": sorted(cats)[0] if False else json.load(open(os.path.join(ROOT, "content/src/main/assets/templates", f)))["category"],
                    "size": d.get("size", "small"), "pack": f"packs/{id}.forge", "sha256": hashlib.sha256(b).hexdigest(), "bytes": len(b)})
json.dump({"format": 1, "name": "Widget Forge sample catalog", "designs": designs}, open(os.path.join(out, "index.json"), "w"), indent=1)
print(len(designs), "designs ->", out)
