#!/usr/bin/env python3
"""A stand-in for api.unsplash.com for testing the app without a real key: python3 tools/fake_unsplash.py [port]
Answers /search/photos (Client-ID testkey1234567890 only, else 401), serves the bundled Mint photos as results, and logs /photos/<id>/download calls.
Point the app at it by writing shared_prefs/unsplash.xml with base=http://10.0.2.2:PORT (see ROADMAP). Not Unsplash: the photos are the bundled CC0 ones."""
import io, json, os, sys
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlparse, parse_qs
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
IMGS = os.path.join(ROOT, "content/src/main/assets/wallpapers")
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8766
NAMES = sorted(f[:-4] for f in os.listdir(IMGS) if f.startswith("mint_") and f.endswith(".jpg"))
AUTHORS = {"mint_ajilden_blossom": "Anders Jilden", "mint_jchavez_twin_peaks": "John Chavez", "mint_jvasek_xmas_bokeh": "Jan Vasek", "mint_rlukeman_skye": "Robert Lukeman"}
class H(BaseHTTPRequestHandler):
    def log_message(self, fmt, *a): sys.stderr.write("fake-unsplash: " + (fmt % a) + "\n")
    def send(self, code, body, ctype="application/json"):
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)
    def do_GET(self):
        u = urlparse(self.path); q = parse_qs(u.query); host = self.headers.get("Host")
        if u.path == "/search/photos":
            if self.headers.get("Authorization") != "Client-ID testkey1234567890": return self.send(401, b'{"errors":["OAuth error"]}')
            term = (q.get("query", [""])[0]).lower()
            res = []
            for n in NAMES:
                if term and term not in n and term not in "blossom pastel sky cloud beach fog wheat sea snow pine bokeh":  # lenient: any word returns the set
                    continue
                res.append({"id": n, "color": "#88aacc", "alt_description": n.replace("mint_", "").replace("_", " "), "width": 2000, "height": 1333,
                            "urls": {"regular": f"http://{host}/img/{n}.jpg?ixid=fake&w=1080", "small": f"http://{host}/img/{n}.jpg?ixid=fake&w=400"},
                            "links": {"html": f"https://unsplash.com/photos/{n}", "download_location": f"http://{host}/photos/{n}/download?ixid=fake"},
                            "user": {"name": AUTHORS.get(n, "Test Photographer"), "links": {"html": "https://unsplash.com/@test"}}})
            return self.send(200, json.dumps({"total": len(res), "total_pages": 1, "results": res}).encode())
        if u.path.startswith("/img/"):
            im = Image.open(os.path.join(IMGS, u.path[5:])).convert("RGB"); im.thumbnail((int(q.get("w", ["1080"])[0]), 4000))
            b = io.BytesIO(); im.save(b, "JPEG", quality=80); return self.send(200, b.getvalue(), "image/jpeg")
        if u.path.endswith("/download"):
            if self.headers.get("Authorization") != "Client-ID testkey1234567890": return self.send(401, b"{}")
            sys.stderr.write("fake-unsplash: DOWNLOAD TRACKED " + u.path + "\n"); return self.send(200, b'{"url":"x"}')
        self.send(404, b"{}")
HTTPServer(("0.0.0.0", PORT), H).serve_forever()
