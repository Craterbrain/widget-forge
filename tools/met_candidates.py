#!/usr/bin/env python3
"""List CC0 Met Museum candidates for wallpapers: python3 tools/met_candidates.py OUTDIR term [term ...]
Writes OUTDIR/<id>.jpg (small preview) and OUTDIR/index.json. Public-domain only (isPublicDomain)."""
import json, os, sys, time, urllib.request, urllib.parse
UA = {"User-Agent": "curl/8"}
def get(u): return urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=30)
out = sys.argv[1]; os.makedirs(out, exist_ok=True); idx = {}
B = "https://collectionapi.metmuseum.org/public/collection/v1"
for term in sys.argv[2:]:
    q = urllib.parse.urlencode({"hasImages": "true", "isPublicDomain": "true", "q": term, "limit": 14, "offset": 0})
    ids = json.load(get(f"{B}.1/search?{q}".replace("/v1.1", "/v1.1") if False else f"https://collectionapi.metmuseum.org/public/collection/v1.1/search?{q}"))["objectIDs"] or []
    for oid in ids:
        try: o = json.load(get(f"{B}/objects/{oid}"))
        except Exception: continue
        if not (o.get("isPublicDomain") and o.get("primaryImageSmall")): continue
        p = os.path.join(out, f"{oid}.jpg")
        if not os.path.exists(p): open(p, "wb").write(get(o["primaryImageSmall"]).read())
        idx[oid] = {"term": term, "title": o["title"], "artist": o["artistDisplayName"], "date": o["objectDate"], "dept": o["department"],
                    "image": o["primaryImage"], "url": o["objectURL"], "credit": o["creditLine"]}
        time.sleep(0.05)
json.dump(idx, open(os.path.join(out, "index.json"), "w"), indent=1)
print(len(idx), "candidates")
