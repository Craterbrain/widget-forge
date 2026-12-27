#!/usr/bin/env python3
"""Build the bundled icon catalogue (engine/src/main/assets/icons/*.json) from open icon sets.

  iconoir        MIT   outline, 1.5 stroke (refs/iconoir, `git clone` of iconoir-icons/iconoir)
  iconoir-solid  MIT   filled
  phosphor       MIT   regular, curated   (refs/core = phosphor-icons/core)
  phosphor-fill  MIT   filled, curated
  material       Apache-2.0  Material Symbols Rounded outline, curated, fetched from google/material-design-icons
  material-fill  Apache-2.0  the same, filled

Each icon becomes one path-data string; the app draws it as a stroke (outline sets) or a fill. Licences are recorded in
assets/icons/LICENSES.json. Run: python3 tools/make_icons.py   (needs refs/iconoir and refs/core; fetches Material from GitHub)"""
import glob, json, os, re, sys, urllib.request, urllib.error
from concurrent.futures import ThreadPoolExecutor
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "engine/src/main/assets/icons"); os.makedirs(OUT, exist_ok=True)
CACHE = os.path.join(ROOT, "refs/.material-cache"); os.makedirs(CACHE, exist_ok=True)

def num(v): return f"{float(v):g}"

def prim_to_d(tag, a):
    g = lambda k, d=0: float(a.get(k, d))
    if tag == "path": return a["d"]
    if tag == "circle":
        cx, cy, r = g("cx"), g("cy"), g("r"); return f"M{num(cx-r)} {num(cy)}a{num(r)} {num(r)} 0 1 0 {num(2*r)} 0a{num(r)} {num(r)} 0 1 0 {num(-2*r)} 0Z"
    if tag == "ellipse":
        cx, cy, rx, ry = g("cx"), g("cy"), g("rx"), g("ry"); return f"M{num(cx-rx)} {num(cy)}a{num(rx)} {num(ry)} 0 1 0 {num(2*rx)} 0a{num(rx)} {num(ry)} 0 1 0 {num(-2*rx)} 0Z"
    if tag == "rect":
        x, y, w, h = g("x"), g("y"), g("width"), g("height"); rx = min(g("rx", a.get("ry", 0)), w / 2); ry = min(g("ry", rx), h / 2)
        if rx == 0 and ry == 0: return f"M{num(x)} {num(y)}h{num(w)}v{num(h)}h{num(-w)}Z"
        return (f"M{num(x+rx)} {num(y)}h{num(w-2*rx)}a{num(rx)} {num(ry)} 0 0 1 {num(rx)} {num(ry)}v{num(h-2*ry)}a{num(rx)} {num(ry)} 0 0 1 {num(-rx)} {num(ry)}"
                f"h{num(-(w-2*rx))}a{num(rx)} {num(ry)} 0 0 1 {num(-rx)} {num(-ry)}v{num(-(h-2*ry))}a{num(rx)} {num(ry)} 0 0 1 {num(rx)} {num(-ry)}Z")
    if tag == "line": return f"M{num(g('x1'))} {num(g('y1'))}L{num(g('x2'))} {num(g('y2'))}"
    if tag in ("polyline", "polygon"):
        pts = re.findall(r"-?[\d.]+", a.get("points", "")); pairs = [f"{pts[i]} {pts[i+1]}" for i in range(0, len(pts) - 1, 2)]
        return "M" + "L".join(pairs) + ("Z" if tag == "polygon" else "")
    return None

def svg_paths(svg):
    out = []
    for m in re.finditer(r"<(path|circle|ellipse|rect|line|polyline|polygon)\b([^>]*?)/?>", svg):
        a = dict(re.findall(r'([\w-]+)="([^"]*)"', m.group(2)))
        if a.get("fill") == "none" and a.get("stroke") is None and m.group(1) != "path": continue
        d = prim_to_d(m.group(1), a)
        if d: out.append(d.strip())
    return out

def vb_of(svg):
    m = re.search(r'viewBox="([^"]+)"', svg); return [float(x) for x in m.group(1).split()] if m else [0, 0, 24, 24]

def build_dir(path, suffix=""):
    icons = {}; vb = None
    for f in sorted(os.listdir(path)):
        if not f.endswith(".svg"): continue
        svg = open(os.path.join(path, f)).read(); ps = svg_paths(svg)
        if not ps: continue
        name = f[:-4]
        if suffix and name.endswith(suffix): name = name[: -len(suffix)]
        icons[name] = "".join(ps); vb = vb or vb_of(svg)
    return icons, vb

def write(setid, label, license_, source, style, vb, icons, stroke=None):
    doc = {"set": setid, "label": label, "license": license_, "source": source, "style": style, "vb": vb, "icons": icons}
    if stroke: doc["stroke"] = stroke
    json.dump(doc, open(os.path.join(OUT, setid + ".json"), "w"), separators=(",", ":"), ensure_ascii=False)
    print(f"{setid:14s} {len(icons):5d} icons {os.path.getsize(os.path.join(OUT, setid + '.json')) // 1024} KB")
    return {"label": label, "license": license_, "source": source, "icons": len(icons)}

lic = {}
# ---- Iconoir (all) ----
ic, vb = build_dir(os.path.join(ROOT, "refs/iconoir/icons/regular"))
lic["iconoir"] = write("iconoir", "Outline", "MIT (c) 2021 Luca Burgio", "https://github.com/iconoir-icons/iconoir", "stroke", vb, ic, 1.5)
ic, vb = build_dir(os.path.join(ROOT, "refs/iconoir/icons/solid"))
lic["iconoir-solid"] = write("iconoir-solid", "Solid", "MIT (c) 2021 Luca Burgio", "https://github.com/iconoir-icons/iconoir", "fill", vb, ic)

# ---- Phosphor (curated by keyword) ----
WORDS = """heart star sparkle sun moon cloud rain snow wind thermometer drop rainbow flower leaf plant tree butterfly bird cat dog paw fish rabbit bug battery wifi bluetooth
phone device chat message envelope camera image video film music play pause skip rewind fast speaker microphone headphones radio calendar clock alarm timer hourglass watch
house map compass navigation car bus train airplane bicycle walk run barbell coffee cup pizza cake cookie ice-cream fork wine gift balloon confetti party crown diamond
ribbon smiley game tv laptop desktop headset user baby lightbulb fire umbrella glasses t-shirt dress sneaker handbag shopping bag cart wallet lock key shield bell gear
magnifying globe link share download upload trash check plus minus arrow caret list dots bookmark book pencil pen brush paint palette scissors note checklist flag trophy
medal target rocket planet alien ghost skull mask magic wand pill first-aid bandage tooth eye hand thumbs fingerprint qr barcode scan sliders toggle flashlight power plug
lightning tent mountains wave anchor sailboat beach palm cactus mushroom pumpkin snowflake candle bed couch bathtub lipstick mirror hair perfume sunglasses polaroid vinyl
disc cassette guitar piano drum notebook sticker flower-lotus flower-tulip graduation-cap student backpack pencil-line cpu memory hard-drive wifi-high cell-signal""".split()
names = sorted(f[:-4] for f in os.listdir(os.path.join(ROOT, "refs/core/assets/regular")) if f.endswith(".svg"))
pick = [n for n in names if any(w in n for w in WORDS)]
import tempfile
for setid, folder, suffix, label in (("phosphor", "regular", "", "Rounded"), ("phosphor-fill", "fill", "-fill", "Filled")):
    d = os.path.join(ROOT, "refs/core/assets", folder); icons = {}; vb = None
    for n in pick:
        f = os.path.join(d, n + suffix + ".svg")
        if not os.path.exists(f): continue
        svg = open(f).read(); ps = svg_paths(svg)
        if ps: icons[n] = "".join(ps); vb = vb or vb_of(svg)
    lic[setid] = write(setid, label, "MIT (c) 2023 Phosphor Icons", "https://github.com/phosphor-icons/core", "fill", vb, icons)

# ---- Material Symbols Rounded (curated) ----
MAT = """favorite star star_half light_mode dark_mode nightlight wb_sunny cloud water_drop thermostat air bolt flash_on battery_full battery_charging_full battery_5_bar battery_3_bar battery_1_bar battery_alert
wifi wifi_off bluetooth bluetooth_connected signal_cellular_4_bar airplanemode_active call sms mail chat_bubble forum photo_camera image videocam music_note queue_music library_music play_arrow pause stop
play_circle pause_circle pause_circle_filled skip_next skip_previous fast_forward fast_rewind shuffle repeat volume_up volume_off mic headphones headset_mic equalizer album radio calendar_month event today schedule
alarm timer hourglass_empty hourglass_top watch home location_on explore map directions_car flight directions_bike directions_walk directions_run directions_bus train fitness_center sports_esports sports_soccer
local_cafe restaurant fastfood local_pizza cake icecream redeem celebration party_mode palette brush edit draw settings tune search public language link share download upload delete check check_circle close add remove
arrow_back arrow_forward arrow_upward arrow_downward chevron_left chevron_right keyboard_arrow_up keyboard_arrow_down expand_more expand_less menu more_vert more_horiz bookmark book menu_book notifications notifications_active
lock lock_open key shield person group face mood sentiment_satisfied sentiment_very_satisfied lightbulb local_fire_department umbrella memory speed storage developer_board cpu partly_cloudy_day rainy snowing thunderstorm
foggy sunny cloudy_snowing apps grid_view widgets dashboard view_agenda wallpaper style auto_awesome auto_fix_high flare spa eco local_florist pets cruelty_free emoji_nature park forest grass landscape
shopping_bag shopping_cart credit_card wallet payments savings account_balance work school backpack science psychology volunteer_activism diversity_1 favorite_border thumb_up thumb_down visibility visibility_off
qr_code_2 fingerprint flashlight_on flashlight_off power_settings_new restart_alt refresh sync cloud_upload cloud_download folder description sticky_note_2 checklist task_alt done_all flag emoji_events military_tech
rocket_launch travel_explore luggage hotel beach_access pool surfing kayaking hiking skateboarding downhill_skiing ice_skating sports_tennis sports_basketball sports_volleyball sports_esports videogame_asset
cast tv laptop desktop_windows phone_android smartphone tablet watch_later headset keyboard mouse print scanner router lan hub bedtime bedtime_off self_improvement spa water lightbulb_circle skip_next
chevron_right pause_circle_filled lock_open headset_mic battery_charging_full keyboard_arrow_up music_note memory""".split()
MAT = sorted(set(MAT))
def fetch(args):
    n, fill = args
    f = os.path.join(CACHE, f"{n}{'_fill' if fill else ''}.svg")
    if not os.path.exists(f):
        url = f"https://raw.githubusercontent.com/google/material-design-icons/master/symbols/web/{n}/materialsymbolsrounded/{n}{'_fill1' if fill else ''}_24px.svg"
        try: open(f, "wb").write(urllib.request.urlopen(url, timeout=30).read())
        except Exception: return n, fill, None
    return n, fill, open(f).read()
with ThreadPoolExecutor(12) as ex: got = list(ex.map(fetch, [(n, f) for n in MAT for f in (False, True)]))
for setid, fill, label in (("material", False, "Rounded"), ("material-fill", True, "Filled")):
    icons = {}; vb = None
    for n, f, svg in got:
        if f != fill or not svg: continue
        ps = svg_paths(svg)
        if ps: icons[n] = "".join(ps); vb = vb or vb_of(svg)
    lic[setid] = write(setid, label, "Apache-2.0 (c) Google", "https://github.com/google/material-design-icons", "fill", vb, icons)

# ---- Lucide, Tabler, Bootstrap, Heroicons (added 2026-12-27; licences read from each repo's LICENSE) ----
def svg_paths2(svg):
    """Like svg_paths, but skips Tabler's invisible `stroke="none"` frame and reports fill-rule evenodd (stored as an `e:` prefix)."""
    out = []; eo = False
    for m in re.finditer(r"<(path|circle|ellipse|rect|line|polyline|polygon)\b([^>]*?)/?>", svg):
        a = dict(re.findall(r'([\w-]+)="([^"]*)"', m.group(2)))
        if a.get("stroke") == "none" or (a.get("fill") == "none" and a.get("stroke") is None): continue
        d = prim_to_d(m.group(1), a)
        if d: out.append(d.strip()); eo = eo or a.get("fill-rule") == "evenodd" or a.get("clip-rule") == "evenodd"
    return out, eo

def build_files(files, strip=""):
    icons = {}; vb = None
    for name, f in files:
        svg = open(f).read(); ps, eo = svg_paths2(svg)
        if not ps: continue
        if strip and name.endswith(strip): name = name[: -len(strip)]
        icons[name] = ("e:" if eo else "") + "".join(ps); vb = vb or vb_of(svg)
    return icons, vb

def svgs(path): return [(f[:-4], os.path.join(path, f)) for f in sorted(os.listdir(path)) if f.endswith(".svg")]
CUTE = "bow ribbon cherry strawberry bunny cat paw sparkles stars star-four wand potion mushroom cupcake candy lollipop donut cookie heart-handshake moon-stars flower-2 clover feather ghost-2 eyeglasses mood-smile"
def curated(files, extra=""):
    ws = WORDS + extra.split() + CUTE.split()
    return [(n, f) for n, f in files if any(w in n for w in ws)]

ic, vb = build_files(svgs(os.path.join(ROOT, "refs/lucide/icons")))
lic["lucide"] = write("lucide", "Lucide", "ISC (c) Lucide Icons and Contributors", "https://github.com/lucide-icons/lucide", "stroke", vb, ic, 2)
TAB = os.path.join(ROOT, "refs/tabler-icons/icons")
ic, vb = build_files(curated(svgs(TAB + "/outline")))
lic["tabler"] = write("tabler", "Tabler", "MIT (c) 2020-2026 Pawel Kuna", "https://github.com/tabler/tabler-icons", "stroke", vb, ic, 2)
ic, vb = build_files(curated(svgs(TAB + "/filled")))
lic["tabler-fill"] = write("tabler-fill", "Tabler solid", "MIT (c) 2020-2026 Pawel Kuna", "https://github.com/tabler/tabler-icons", "fill", vb, ic)
BS = svgs(os.path.join(ROOT, "refs/icons/icons"))
ic, vb = build_files(curated([x for x in BS if not x[0].endswith("-fill")]))
lic["bootstrap"] = write("bootstrap", "Bootstrap", "MIT (c) 2019-2024 The Bootstrap Authors", "https://github.com/twbs/icons", "fill", vb, ic)
ic, vb = build_files(curated([x for x in BS if x[0].endswith("-fill")]), "-fill")
lic["bootstrap-fill"] = write("bootstrap-fill", "Bootstrap solid", "MIT (c) 2019-2024 The Bootstrap Authors", "https://github.com/twbs/icons", "fill", vb, ic)
HERO = os.path.join(ROOT, "refs/heroicons/optimized/24")
ic, vb = build_files(svgs(HERO + "/outline"))
lic["heroicons"] = write("heroicons", "Hero", "MIT (c) Tailwind Labs, Inc.", "https://github.com/tailwindlabs/heroicons", "stroke", vb, ic, 1.5)
ic, vb = build_files(svgs(HERO + "/solid"))
lic["heroicons-solid"] = write("heroicons-solid", "Hero solid", "MIT (c) Tailwind Labs, Inc.", "https://github.com/tailwindlabs/heroicons", "fill", vb, ic)

# ---- Fluent UI System Icons (MIT, Microsoft; curated, 24 px regular and filled) ----
FL = os.path.join(ROOT, "refs/fluent/assets")
def fluent(kind):
    out = []
    for d in sorted(os.listdir(FL)):
        for f in glob.glob(os.path.join(FL, d, "SVG", f"ic_fluent_*_24_{kind}.svg")):
            if re.search(r"-(rtl|ltr|dismiss|add|checkmark|lock|warning|prohibited|arrow|subtract|edit|sparkle|settings|search|person|more|question|error|info)(-|$)", os.path.basename(f)[10:].replace("_", "-")): continue
            out.append((os.path.basename(f)[len("ic_fluent_"):-len(f"_24_{kind}.svg")].replace("_", "-"), f))
    return out
ic, vb = build_files(curated(fluent("regular"), "emoji sticker pet balloon bow"))
lic["fluent"] = write("fluent", "Fluent", "MIT (c) 2020 Microsoft Corporation", "https://github.com/microsoft/fluentui-system-icons", "fill", vb, ic)
ic, vb = build_files(curated(fluent("filled"), "emoji sticker pet balloon bow"))
lic["fluent-fill"] = write("fluent-fill", "Fluent solid", "MIT (c) 2020 Microsoft Corporation", "https://github.com/microsoft/fluentui-system-icons", "fill", vb, ic)
json.dump(lic, open(os.path.join(OUT, "LICENSES.json"), "w"), indent=1)
