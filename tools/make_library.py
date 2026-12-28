#!/usr/bin/env python3
"""Generate the bundled widget library (content/src/main/assets/templates/*.json) from one source of truth,
so every design shares the palette roles and the ten colorways. Run: python3 tools/make_library.py"""
import json, os, glob, re
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "content/src/main/assets/templates")
os.makedirs(OUT, exist_ok=True)
for f in glob.glob(OUT + "/*.json"): os.remove(f)

ROLES = ["bg1", "bg2", "ink", "accent", "card", "oncard"]
WAYS = {
    "Strawberry": "#ffe3ec #ffc2d6 #7a1d3f #dc286a #fff7fa #7a1d3f",
    "Lavender":   "#ece3ff #cbb6ff #4b2a8a #7946df #faf7ff #4b2a8a",
    "Butter":     "#fff7d1 #ffe58f #6b4200 #c46900 #fffdf2 #6b4200",
    "Matcha":     "#e8f1dd #bfd8a8 #2f4a2a #448020 #f8fbf3 #2f4a2a",
    "Peach":      "#ffe5d6 #ffb8a0 #7a2e1d #cb3916 #fff6f1 #7a2e1d",
    "Sky":        "#e1f1ff #b3d9ff #1d3f7a #2a71e4 #f6fbff #1d3f7a",
    "Cherry":     "#8a1230 #4a0816 #ffe9ee #ff8aa5 #a31b3e #ffe9ee",
    "Midnight":   "#2a1f5c #0f0b26 #efe9ff #c4a8ff #3b2f7a #efe9ff",
    "Y2K":        "#ff9de0 #a98bff #2a0a4a #0a2fd6 #ffffff #2a0a4a",
    "Noir":       "#202024 #0b0b0c #ffffff #ff5fa2 #2e2e34 #ffffff",
}
COLORWAYS = {n: dict(zip(ROLES, v.split())) for n, v in WAYS.items()}
BASE = COLORWAYS["Strawberry"]

def bg(angle=135, a="@bg1", b="@bg2"): return {"colors": [a, b], "angle": angle}
def text(t, x, y, size, color="@ink", font="quicksand", align="center", **k): return dict(type="text", text=t, x=x, y=y, size=size, color=color, font=font, align=align, **k)
def clock(fmt, x, y, size, color="@ink", font="quicksand", align="center", **k): return dict(type="clock", format=fmt, x=x, y=y, size=size, color=color, font=font, align=align, **k)
def rect(x, y, w, h, fill="@card", radius=0.2, **k): return dict(type="rect", x=x, y=y, w=w, h=h, fill=fill, radius=radius, **k)
def ell(x, y, w, h, fill="@accent", **k): return dict(type="ellipse", x=x, y=y, w=w, h=h, fill=fill, **k)
def ring(x, y, d, value, color="@accent", stroke=0.12): return dict(type="ring", x=x, y=y, w=d, h=d, stroke=stroke, color=color, value=value)
def shape(kind, x, y, w, h, fill="@accent", **k): return dict(type=kind, x=x, y=y, w=w, h=h, fill=fill, radius=0, **k)
def icon(name, x, y, size, color="@ink", tap="", **k): return dict(type="icon", icon=name, x=x, y=y, size=size, color=color, tap=tap, **k)
def ticks(x, y, size, count, w, h, color="@ink", **k): return dict(type="ticks", x=x, y=y, size=size, count=count, w=w, h=h, color=color, **k)
def hand(spin, length, w, color, **k): return dict(type="rect", x=.5, y=round(.5 - length / 2, 4), w=w, h=length, fill=color, radius=.5, spin=spin, pivotX=.5, pivotY=.5, **k)
def image(param, x, y, w, h, **k): return dict(type="image", param=param, x=x, y=y, w=w, h=h, **k)
def art(name, x=.5, y=.5, w=1, h=1, **k): return dict(type="image", src="asset:wallpapers/" + name + ".jpg", x=x, y=y, w=w, h=h, **k)
def cal(x, y, w, h, font="quicksand", color="@ink", accent="@accent", on="#ffffff", **k): return dict(type="calendar", x=x, y=y, w=w, h=h, font=font, color=color, accent=accent, onAccent=on, **k)
GLASS = ("#38ffffff", "#80ffffff")
def glass(x, y, w, h, radius=0.2, **k): return rect(x, y, w, h, GLASS[0], radius, stroke=GLASS[1], strokeWidth=0.006, **k)
import math
def polaroid(param, x, y, rot, w=0.5, h=0.58):
    d = h * 0.07; a = math.radians(rot)
    return [rect(x, y, w, h, "#ffffff", .03, shadow=.02, rotate=rot), image(param, round(x + d * math.sin(a), 3), round(y - d * math.cos(a), 3), w - .08, h - .17, radius=.02, rotate=rot)]

T = []
MIN_TEXT_DP = 8.8   # nothing readable is smaller than this at the widget's normal size
def floor_text(size, layers):
    H = 250 if size == "large" else 110
    for l in layers:
        if l.get("type") in ("text", "clock") and l.get("color") != "#00000000":
            t = l.get("text", l.get("format", "")) or ""
            if re.search(r"[A-Za-z0-9]", t) and l.get("size", 1) * H < MIN_TEXT_DP: l["size"] = round(MIN_TEXT_DP / H, 4)
    return layers

def add(id, name, cat, size, layers, params=None, radius=0.2, fill=None, base="Strawberry", frames=0, animate_when=""):
    layers = floor_text(size, layers)
    # the design keeps its own shape (a 2x2 is a square, a 4x2 is wide) however the launcher's cell is proportioned
    T.append(dict(schema=1, id=id, name=name, category=cat, size=size, designAspect={"small": 1.0, "medium": round(250 / 110, 4), "large": 1.0}[size], radius=radius, bg=fill or bg(), font="quicksand",
                  palette=COLORWAYS[base], colorways=COLORWAYS, params=params or [], layers=layers, **({'frames': frames} if frames else {}), **({'animateWhen': animate_when} if animate_when else {})))

# ---------------- Clocks ----------------
add("soft_time", "Soft time", "Clocks", "small", [
    ell(0.9, 0.08, 0.5, 0.5, "@accent", alpha=0.18), ell(0.1, 0.95, 0.4, 0.4, "@accent", alpha=0.14),
    clock("h:mm", .5, .44, .30, font="playfair_bold"),
    clock("EEE, MMM d", .5, .72, .10, "@accent", "quicksand_bold"),
    text("♡", .5, .89, .09, "@accent")])
add("script_time", "Script time", "Clocks", "medium", [
    ell(0.95, 0.1, 0.35, 0.8, "@accent", alpha=0.15),
    clock("h:mm", .33, .5, .52, font="pacifico"),
    clock("EEEE", .78, .38, .17, "@accent", "quicksand_bold"),
    clock("MMMM d", .78, .62, .15, "@ink", "quicksand")])
add("coquette_time", "Coquette", "Clocks", "medium", [
    rect(.5, .5, .94, .86, "@card", .2, stroke="@accent", strokeWidth=.012, alpha=.9),
    text("🎀", .5, .15, .17),
    clock("h:mm", .5, .53, .40, "@oncard", "playfair_italic"),
    clock("EEEE, MMMM d", .5, .86, .11, "@accent", "cormorant_italic")], radius=0.24)
add("bubble_time", "Bubble", "Clocks", "small", [
    ell(.2, .2, .55, .55, "@accent", alpha=.35), ell(.85, .8, .6, .6, "@bg2", alpha=.8), ell(.8, .1, .22, .22, "@card", alpha=.7),
    clock("h:mm", .5, .46, .27, "@ink", "shrikhand"),
    clock("EEE d", .5, .75, .11, "@ink", "fredoka")])
add("y2k_star", "Y2K star", "Clocks", "small", [
    text("✦", .17, .2, .16, "@accent"), text("✧", .85, .3, .12, "@card"), text("✦", .78, .85, .09, "@accent"), text("✧", .12, .8, .1, "@card"),
    clock("h:mm", .5, .46, .20, "@ink", "unbounded"),
    clock("EEE d MMM", .5, .72, .07, "@ink", "unbounded", alpha=.8)], radius=0.26)
add("cloud_nine", "Cloud nine", "Clocks", "large", [
    text("☁️", .22, .17, .15), text("☁️", .8, .3, .1, alpha=.8), text("✨", .85, .12, .06),
    clock("h:mm", .5, .46, .2, "@ink", "playfair"),
    clock("EEEE", .5, .64, .06, "@accent", "quicksand_bold"),
    clock("MMMM d", .5, .72, .055, "@ink", "quicksand"),
    rect(.5, .89, .34, .08, "@card", .5), text("{battery_pct}", .5, .89, .045, "@oncard", "quicksand_bold")], radius=0.14)
add("moonlit", "Moonlit", "Clocks", "medium", [
    text("🌙", .13, .5, .42), text("✦", .3, .2, .11, "@accent"), text("✧", .93, .2, .1, "@accent"), text("✦", .9, .85, .08, "@accent"),
    clock("h:mm", .62, .46, .5, "@ink", "sacramento"),
    clock("EEE, MMM d", .62, .83, .12, "@accent", "quicksand_bold")], fill=bg(160, "@bg1", "@bg2"))
add("tiny_time", "Tiny time", "Clocks", "small", [
    rect(.5, .5, .78, .78, "@card", .5),
    clock("h:mm", .5, .5, .22, "@oncard", "quicksand_bold"),
    text("✿", .8, .2, .1, "@accent"), text("✿", .2, .82, .08, "@accent")], radius=0.3)

# ---------------- Dates ----------------
add("big_date", "Big date", "Dates", "small", [
    rect(.5, .5, .92, .92, "@card", .17, shadow=.015),
    rect(.5, .17, .92, .26, "@accent", .0, alpha=1),
    clock("MMM", .5, .17, .13, "#ffffff", "quicksand_bold"),
    clock("d", .5, .6, .46, "@oncard", "shrikhand"),
    clock("EEEE", .5, .88, .09, "@accent", "quicksand_bold")], radius=0.2)
add("month_card", "Month card", "Dates", "large", [
    rect(.5, .54, .86, .84, "@card", .08, shadow=.012),
    rect(.5, .17, .86, .2, "@accent", .0),
    clock("MMMM", .5, .17, .09, "#ffffff", "playfair_bold"),
    clock("d", .5, .55, .42, "@oncard", "playfair_bold"),
    clock("EEEE", .5, .84, .07, "@accent", "quicksand_bold"),
    text("🌷", .86, .88, .09), text("🌷", .14, .88, .09, rotate=-15)], radius=0.12)
add("date_script", "Date, written", "Dates", "medium", [
    text("today is", .5, .2, .13, "@accent", "quicksand_bold"),
    clock("EEEE", .5, .52, .36, "@ink", "greatvibes"),
    clock("MMMM d", .5, .84, .13, "@oncard", "quicksand")], radius=0.22)

# ---------------- Battery ----------------
add("bloom_battery", "Bloom", "Battery", "small", [
    ring(.5, .5, .78, "battery", "@accent", .11),
    text("🌸", .5, .27, .11),
    text("{battery_pct}", .5, .55, .2, "@ink", "fredoka"),
    text("battery", .5, .75, .08, "@accent", "quicksand_bold")])
add("heart_charge", "Heart charge", "Battery", "small", [
    text("💗", .5, .46, .5),
    text("{battery_pct}", .5, .5, .15, "#ffffff", "quicksand_bold", shadow=.01),
    text("charge", .5, .9, .08, "@accent", "quicksand_bold")])

# ---------------- Year ----------------
add("year_glow", "Year glow", "Dates", "medium", [
    ring(.2, .5, .78, "year_pct", "@accent", .1),
    text("{year_pct}%", .2, .5, .17, "@ink", "fredoka"),
    text("{year}", .4, .32, .3, "@ink", "playfair_bold", align="left"),
    text("{days_left_in_year} days left", .4, .68, .12, "@accent", "quicksand_bold", align="left")])

# ---------------- Countdown ----------------
BDAY = [dict(id="who", type="text", label="Whose birthday?", default="Mia"), dict(id="bday", type="date", label="Birthday", default="+45")]
add("birthday", "Birthday countdown", "Countdown", "medium", [
    ring(.2, .5, .82, "bday_ring", "@accent", .09),
    text("🎂", .2, .5, .3),
    text("{who}'s birthday", .44, .24, .12, "@accent", "quicksand_bold", align="left"),
    text("{bday_days}", .44, .6, .42, "@ink", "shrikhand", align="left"),
    text("days to go", .44, .88, .1, "@oncard", "quicksand", align="left")], BDAY)
add("trip", "Trip countdown", "Countdown", "small", [
    text("✈️", .5, .17, .2, rotate=-10), text("{trip_days}", .5, .5, .36, "@ink", "shrikhand"),
    text("days to {where}", .5, .78, .1, "@accent", "quicksand_bold"), text("☁️", .15, .86, .08, alpha=.8)],
    [dict(id="where", type="text", label="Where to?", default="Paris"), dict(id="trip", type="date", label="Leaving on", default="+60")])
add("days_together", "Days together", "Countdown", "small", [
    ell(.5, .5, .9, .9, "@card", alpha=.55),
    text("{who}", .5, .2, .12, "@accent", "sacramento"), text("{start_since}", .5, .5, .3, "@ink", "playfair_bold"),
    text("days of us ♡", .5, .8, .09, "@accent", "quicksand_bold")],
    [dict(id="who", type="text", label="Name", default="us"), dict(id="start", type="date", label="Since", default="2026-02-14")])
add("event_big", "Big event", "Countdown", "medium", [
    rect(.5, .5, .94, .84, "@card", .2, alpha=.85),
    text("{event}", .5, .22, .13, "@accent", "quicksand_bold"),
    text("{day_days}", .3, .62, .46, "@oncard", "shrikhand"), text("days", .62, .72, .16, "@oncard", "quicksand_bold", align="left"),
    text("{day_date}", .62, .45, .1, "@accent", "quicksand", align="left")],
    [dict(id="event", type="text", label="Event", default="Prom"), dict(id="day", type="date", label="Date", default="+90")])

# ---------------- Photos ----------------
add("polaroid", "Polaroid", "Photos", "small", [
    rect(.5, .5, .78, .88, "#ffffff", .03, shadow=.02, rotate=-4),
    image("photo", .5, .44, .66, .62, radius=.02, rotate=-4),
    text("{caption}", .5, .85, .09, "#444444", "caveat", rotate=-4),
    rect(.5, .08, .32, .1, "@accent", .1, alpha=.6, rotate=-3)],
    [dict(id="photo", type="image", label="Photo"), dict(id="caption", type="text", label="Caption", default="besties")], radius=0.16)
add("bestie_circle", "Bestie", "Photos", "small", [
    ell(.5, .45, .78, .78, "@accent"), image("photo", .5, .45, .72, .72, shape="ellipse"),
    text("{name}", .5, .91, .11, "@ink", "pacifico"), text("♡", .85, .15, .13, "@accent")],
    [dict(id="photo", type="image", label="Photo"), dict(id="name", type="text", label="Name", default="bestie")])
add("photo_time", "Photo & time", "Photos", "medium", [
    image("photo", .2, .5, .36, .84, radius=.12, border="@card", borderWidth=.01),
    clock("h:mm", .67, .42, .4, "@ink", "playfair_bold"),
    clock("EEE, MMM d", .67, .75, .13, "@accent", "quicksand_bold")], [dict(id="photo", type="image", label="Photo")], radius=0.22)
add("photo_trio", "Photo trio", "Photos", "medium", [
    image("p1", .2, .45, .3, .7, radius=.1, rotate=-3, shadow=.02), image("p2", .5, .45, .3, .7, radius=.1, shadow=.02), image("p3", .8, .45, .3, .7, radius=.1, rotate=3, shadow=.02),
    text("{caption}", .5, .89, .1, "@ink", "caveat")],
    [dict(id="p1", type="image", label="Photo 1"), dict(id="p2", type="image", label="Photo 2"), dict(id="p3", type="image", label="Photo 3"), dict(id="caption", type="text", label="Caption", default="my people")], radius=0.2)
add("photo_card", "Photo card", "Photos", "large", [
    image("photo", .5, .33, .94, .6, radius=.06, shadow=.01),
    clock("EEEE", .5, .72, .05, "@accent", "quicksand_bold"),
    text("{quote}", .5, .85, .065, "@ink", "playfair_italic")],
    [dict(id="photo", type="image", label="Photo"), dict(id="quote", type="text", label="Words", default="golden hour\nis my favorite")], radius=0.1)

# ---------------- Notes & words ----------------
add("sticky", "Sticky note", "Notes", "small", [
    rect(.5, .52, .8, .8, "#fff3a6", .04, shadow=.02, rotate=-3),
    text("📌", .5, .12, .14, rotate=-3),
    text("{note}", .5, .55, .12, "#5b4a00", "caveat", rotate=-3)],
    [dict(id="note", type="text", label="Note", default="call mom\nbuy glitter")], radius=0.1)
add("affirmation", "Affirmation", "Notes", "small", [
    text("✨", .2, .18, .1), text("✨", .85, .82, .1),
    text("{words}", .5, .5, .2, "@ink", "sacramento")],
    [dict(id="words", type="text", label="Words", default="you are\nenough")])
add("name_plate", "Name plate", "Notes", "medium", [
    text("✧", .1, .25, .15, "@accent"), text("✦", .92, .75, .14, "@accent"), text("✧", .88, .2, .09, "@card"),
    text("{name}", .5, .5, .55, "@ink", "pacifico")], [dict(id="name", type="text", label="Name", default="Mia")])
add("mood_quote", "Mood", "Notes", "medium", [
    text("“", .08, .22, .5, "@accent", "playfair_bold", align="left"),
    text("{quote}", .5, .5, .17, "@oncard", "cormorant_italic"),
    text("— {by}", .9, .88, .1, "@accent", "quicksand_bold", align="right")],
    [dict(id="quote", type="text", label="Quote", default="she believed she could\nso she did"), dict(id="by", type="text", label="By", default="me")], radius=0.22)
add("todo", "To-do", "Notes", "large", [
    rect(.5, .5, .9, .9, "@card", .06, shadow=.012),
    rect(.5, .15, .9, .14, "@accent", .0),
    text("to do ♡", .5, .15, .07, "#ffffff", "pacifico"),
    *[rect(.5, .3 + i * .1, .78, .004, "@accent", .0, alpha=.35) for i in range(7)],
    text("{items}", .13, .58, .085, "@oncard", "caveat", align="left")],
    [dict(id="items", type="text", label="Your list", default="finish essay\nbuy sparkly pens\ncall bestie\nskincare ✨\nplay music\nwater plants")], radius=0.1)

# ---------------- Widget Club-style: photos, glass, shapes, themes ----------------
PHOTO = lambda i="photo", label="Photo": dict(id=i, type="image", label=label)
add("being_together", "Being together", "Countdown", "small", [
    image("photo", .5, .5, 1, 1), rect(.5, .5, 1, 1, "#66000000", 0),
    text("Being together", .5, .2, .105, "#ffffff", "cormorant_italic"), text("{start_since}", .5, .52, .36, "#ffffff", "playfair"),
    text("Days", .5, .8, .12, "#ffffff", "cormorant_italic")],
    [PHOTO(), dict(id="start", type="date", label="Since", default="2026-02-14")], radius=0.18)
add("polaroid_stack", "Polaroid stack", "Photos", "small",
    polaroid("p1", .36, .5, -10) + polaroid("p2", .66, .46, 8) + polaroid("p3", .5, .62, -2) + [text("♡", .86, .12, .1, "@accent")],
    [PHOTO("p1", "Photo 1"), PHOTO("p2", "Photo 2"), PHOTO("p3", "Photo 3")])
add("heart_photo", "Heart", "Photos", "small", [
    image("photo", .5, .52, .84, .78, shape="heart", border="#ffffff", borderWidth=.022, shadow=.02), text("✧", .12, .14, .1, "@accent"), text("✦", .9, .86, .09, "@accent")], [PHOTO()])
add("arch_window", "Arch window", "Photos", "small", [
    ell(.5, .5, .8, .8, "@card", alpha=.55), image("photo", .5, .52, .5, .8, shape="arch", border="@card", borderWidth=.025, shadow=.02),
    text("🌷", .84, .82, .13, rotate=12), text("🌷", .17, .84, .1, rotate=-14)], [PHOTO()])
add("arch_duo", "Arch duo", "Photos", "medium", [
    image("a", .28, .5, .3, .9, shape="arch", border="@card", borderWidth=.012, shadow=.015), image("b", .64, .56, .3, .9, shape="arch", border="@card", borderWidth=.012, shadow=.015),
    text("✦", .9, .2, .12, "@accent"), text("✧", .46, .85, .1, "@accent")], [PHOTO("a", "Left photo"), PHOTO("b", "Right photo")], radius=.2)
add("cd_disc", "CD", "Photos", "small", [
    ell(.5, .5, .9, .9, "#ffffff", alpha=.9, shadow=.02), image("photo", .5, .5, .84, .84, shape="ellipse", motion="spin:1"), image("sys_music_art", .5, .5, .84, .84, shape="ellipse", motion="spin:1"),
    ell(.5, .5, .84, .84, dict(colors=["#99ffffff", "#00ffffff", "#66ffffff"], angle=40)),
    ell(.5, .5, .62, .62, "#00000000", stroke="#55ffffff", strokeWidth=.004), ell(.5, .5, .2, .2, "@bg1", stroke="#ffffff", strokeWidth=.01),
    rect(.5, .5, 1, 1, "#00000000", 0, tap="{music_open}")], [PHOTO()], radius=.22, fill=bg(135, "@accent", "@bg2"), frames=24, animate_when="music_playing")
add("vinyl", "Vinyl", "Photos", "small", [
    ell(.46, .52, .86, .86, "#16161a", shadow=.02),
    *[ell(.46, .52, d, d, "#00000000", stroke="#22ffffff", strokeWidth=.003) for d in (.76, .68, .6, .52)],
    image("photo", .46, .52, .34, .34, shape="ellipse", motion="spin:1"), image("sys_music_art", .46, .52, .34, .34, shape="ellipse", motion="spin:1"), ell(.46, .52, .045, .045, "@bg1"),
    ell(.46, .52, .86, .86, dict(colors=["#30ffffff", "#00ffffff", "#18ffffff"], angle=35)),
    rect(.82, .3, .03, .5, "#e6e6ea", .5, rotate=-24, shadow=.01), ell(.9, .52, .09, .09, "#cfcfd6", shadow=.01), ell(.74, .09, .1, .1, "#cfcfd6"),
    rect(.5, .5, 1, 1, "#00000000", 0, tap="{music_open}")], [PHOTO()], radius=.2, frames=24, animate_when="music_playing")
add("month_serif", "Month", "Dates", "small", [
    clock("MMMM", .08, .13, .12, "@ink", "cormorant_italic", "left"), clock("yyyy", .92, .13, .09, "@accent", "quicksand_bold", "right"),
    cal(.5, .6, .88, .66, "playfair")], radius=.18)
add("month_big", "Month spread", "Dates", "large", [
    clock("MMM", .07, .09, .08, "@accent", "quicksand_bold", "left"), clock("d", .07, .27, .28, "@ink", "playfair_bold", "left"),
    clock("EEEE", .07, .45, .05, "@ink", "cormorant_italic", "left"), text("✿", .9, .1, .08, "@accent"),
    cal(.5, .73, .88, .46, "playfair")], radius=.1)
add("glass_clock", "Glass clock", "Clocks", "medium", [
    image("photo", .5, .5, 1, 1), glass(.5, .5, .86, .72, .22),
    clock("h:mm", .5, .42, .46, "#ffffff", "playfair"), clock("EEEE, MMMM d", .5, .78, .13, "#ffffff", "quicksand")], [PHOTO()], radius=.2)
add("glass_days", "Glass days", "Countdown", "small", [
    image("photo", .5, .5, 1, 1), glass(.5, .52, .82, .7, .2),
    text("{event}", .5, .27, .1, "#ffffff", "quicksand_bold"), text("{day_days}", .5, .56, .34, "#ffffff", "playfair"), text("days to go", .5, .82, .09, "#ffffff", "quicksand")],
    [PHOTO(), dict(id="event", type="text", label="Event", default="Summer"), dict(id="day", type="date", label="Date", default="+80")], radius=.2)
add("photo_lock", "Lock screen", "Clocks", "large", [
    image("photo", .5, .5, 1, 1), rect(.5, .5, 1, 1, dict(colors=["#00000000", "#00000000", "#99000000"], angle=90), 0),
    clock("h:mm", .5, .7, .24, "#ffffff", "unbounded"), clock("EEEE, MMMM d", .5, .86, .045, "#ffffff", "quicksand_bold")], [PHOTO()], radius=.1)
add("coquette_cherry", "Cherry bow", "Clocks", "small", [
    text("🍒", .17, .2, .2, rotate=-14), text("🍒", .86, .82, .17, rotate=12), text("🎀", .5, .15, .17),
    clock("h:mm", .5, .52, .3, "@ink", "playfair_italic"), clock("EEE d MMM", .5, .77, .095, "@accent", "cormorant_italic"),
    text("· · ·", .5, .92, .07, "@accent")], base="Cherry")
add("ocean_bubble", "Ocean", "Clocks", "small", [
    ell(.2, .22, .26, .26, "#33ffffff", stroke="#88ffffff", strokeWidth=.006), ell(.82, .78, .2, .2, "#33ffffff", stroke="#88ffffff", strokeWidth=.006),
    text("🐠", .82, .2, .18, rotate=-10), text("🫧", .16, .8, .14), text("🫧", .3, .9, .08),
    clock("h:mm", .5, .5, .26, "@ink", "fredoka"), clock("EEE, MMM d", .5, .72, .09, "@accent", "quicksand_bold")], base="Sky")
add("cottage_date", "Cottage", "Dates", "small", [
    image("photo", .5, .5, 0, 0) if False else ell(.5, .52, .8, .8, "@card", alpha=.8),
    text("🍄", .16, .2, .16, rotate=-10), text("🌿", .86, .2, .15, rotate=15), text("🌼", .85, .84, .13), text("🌼", .15, .84, .1),
    clock("EEE", .5, .3, .1, "@accent", "quicksand_bold"), clock("d", .5, .56, .34, "@oncard", "dmserif"), clock("MMMM", .5, .78, .1, "@oncard", "cormorant_italic")], base="Matcha")
add("kawaii_bunny", "Bunny", "Clocks", "small", [
    text("🐰", .5, .3, .34), text("🍓", .84, .14, .12, rotate=15), text("🍓", .14, .84, .1, rotate=-15), text("♡", .86, .86, .1, "@accent"),
    clock("h:mm", .5, .72, .2, "@ink", "quicksand_bold"), clock("EEE d", .5, .9, .07, "@accent", "quicksand_bold")], base="Strawberry")
add("starry_night", "Starry night", "Clocks", "medium", [
    text("🌙", .14, .5, .42), text("✦", .3, .2, .12, "@accent"), text("✧", .92, .18, .1, "@accent"), text("✦", .88, .82, .08, "@accent"), clock("h:mm", .64, .44, .5, "@ink", "sacramento"), clock("EEEE d MMMM", .64, .84, .11, "@accent", "quicksand_bold")], base="Midnight", fill=bg(160, "@bg1", "@bg2"))
add("flower_date", "Flower date", "Dates", "small", [
    shape("scallop", .5, .5, .9, .9, "@accent", shadow=.02), ell(.5, .5, .64, .64, "@card", alpha=.9),
    clock("d", .5, .46, .34, "@oncard", "shrikhand"), clock("MMM", .5, .72, .11, "@accent", "quicksand_bold")], radius=.22)
add("flower_battery", "Flower battery", "Battery", "small", [
    shape("scallop", .5, .5, .9, .9, "@accent", shadow=.02), ell(.5, .5, .64, .64, "@card", alpha=.92),
    text("{battery_pct}", .5, .46, .17, "@oncard", "fredoka"), text("charge", .5, .68, .08, "@accent", "quicksand_bold")], radius=.22)
add("mirror_frame", "Mirror", "Photos", "small", [
    shape("scallop", .5, .5, .94, .94, "@card", shadow=.02), image("photo", .5, .5, .66, .66, shape="ellipse", border="@accent", borderWidth=.012), text("✨", .8, .2, .1)], [PHOTO()])
add("love_note", "Love note", "Notes", "medium", [
    glass(.5, .5, .9, .8, .22), shape("heart", .09, .2, .1, .1, "@accent"), shape("heart", .93, .84, .07, .07, "@accent"),
    text("{note}", .5, .5, .2, "@ink", "caveat")], [dict(id="note", type="text", label="Your note", default="you're my favorite\nperson ever")], base="Lavender")
add("retro_tv", "Retro TV", "Photos", "small", [
    rect(.38, .1, .02, .22, "@oncard", .5, rotate=-28), rect(.62, .1, .02, .22, "@oncard", .5, rotate=28),
    rect(.5, .58, .86, .66, "@card", .14, shadow=.02), rect(.4, .58, .56, .5, "@ink", .1), image("photo", .4, .58, .52, .46, radius=.08),
    ell(.82, .48, .09, .09, "@accent"), ell(.82, .66, .09, .09, "@bg2", stroke="@accent", strokeWidth=.006)], [PHOTO()])
add("ipod_photo", "iPod", "Photos", "small", [
    rect(.5, .5, .62, .92, dict(colors=["@card", "@bg2"], angle=120), .12, shadow=.02), rect(.5, .28, .5, .34, "@ink", .04), image("photo", .5, .28, .46, .3, radius=.03),
    ell(.5, .7, .46, .46, "@bg1", stroke="@bg2", strokeWidth=.006), ell(.5, .7, .17, .17, "@card", stroke="@bg2", strokeWidth=.006),
    text("⏮", .3, .7, .06, "@oncard"), text("⏭", .7, .7, .06, "@oncard"), text("▶", .5, .53, .05, "@oncard")], [PHOTO()], base="Sky")
add("photo_clock_big", "Photo & time", "Clocks", "large", [
    image("photo", .5, .38, .88, .66, radius=.05, shadow=.012), clock("h:mm", .5, .78, .16, "@ink", "playfair_bold"), clock("EEEE, MMMM d", .5, .91, .045, "@accent", "quicksand_bold"),
    text("♡", .88, .08, .06, "@accent")], [PHOTO()], radius=.1)

# ---------------- Icons that do things, and analog clocks ----------------
def tile(x, y, d, ar, fill="@card", **k): return rect(x, y, round(d / ar, 4), d, fill, .5, **k)   # a round button: d is a canvas-height fraction, ar the canvas shape
add("dock_four", "Quick dock", "Icons", "medium", [
    glass(.5, .5, .96, .84, .3),
    *[tile(x, .5, .54, 2.27, "@card", shadow=.012) for x in (.135, .378, .622, .865)],
    icon("phosphor-fill:camera", .135, .5, .3, "@accent", "act:camera"), icon("phosphor-fill:phone", .378, .5, .3, "@accent", "act:phone"),
    icon("phosphor-fill:chat-circle", .622, .5, .3, "@accent", "act:messages"), icon("phosphor-fill:music-notes", .865, .5, .3, "@accent", "act:music")], radius=.3)
add("quick_grid", "Quick actions", "Icons", "small", [
    *[tile(x, y, .4, 1, "@card", shadow=.012) for x, y in ((.27, .27), (.73, .27), (.27, .73), (.73, .73))],
    icon("iconoir:camera", .27, .27, .24, "@ink", "act:camera"), icon("iconoir:alarm", .73, .27, .24, "@ink", "act:alarms"),
    icon("iconoir:map-pin", .27, .73, .24, "@ink", "act:maps"), icon("iconoir:settings", .73, .73, .24, "@ink", "act:settings")], radius=.22)
add("speed_dial", "Speed dial", "Icons", "small", [
    image("photo", .5, .34, .52, .52, shape="ellipse", border="#ffffff", borderWidth=.018, shadow=.015),
    text("{who}", .5, .69, .105, "@ink", "pacifico"),
    tile(.3, .87, .2, 1, "@accent"), tile(.7, .87, .2, 1, "@accent"),
    icon("phosphor-fill:phone", .3, .87, .12, "#ffffff", "tel:{phone}"), icon("phosphor-fill:chat-circle-dots", .7, .87, .12, "#ffffff", "sms:{phone}")],
    [PHOTO(), dict(id="who", type="text", label="Name", default="Mom"), dict(id="phone", type="text", label="Phone number", default="")], radius=.22)
add("charge_icon", "Charge", "Battery", "small", [
    ell(.5, .45, .66, .66, "@card", alpha=.7), icon("material-fill:{charge_icon}", .5, .45, .46, "@accent"),
    text("{battery_pct}", .5, .86, .13, "@ink", "fredoka")], radius=.22)
add("analog_soft", "Analog, soft", "Clocks", "small", [
    ell(.5, .5, .9, .9, "@card", shadow=.015), ticks(.5, .5, .78, 12, .014, .05, "@accent", round=True),
    text("♡", .5, .27, .08, "@accent", alpha=.7),
    hand("hour", .21, .05, "@ink"), hand("minute", .31, .032, "@accent"), ell(.5, .5, .07, .07, "@ink")], radius=.28)
add("analog_ticks", "Analog, minimal", "Clocks", "small", [
    ticks(.5, .5, .86, 60, .006, .03, "@ink", alpha=.55), ticks(.5, .5, .86, 12, .014, .06, "@ink"),
    hand("hour", .22, .028, "@ink"), hand("minute", .34, .018, "@ink"), ell(.5, .5, .045, .045, "@accent")], radius=.25)
add("icon_strip", "Icon strip", "Icons", "medium", [
    rect(.5, .5, .94, .74, "@card", .5, shadow=.012),
    icon("phosphor-fill:heart", .12, .5, .34, "@accent"), icon("iconoir:star", .31, .5, .34, "@ink"), icon("phosphor-fill:cloud", .5, .5, .34, "@accent"),
    icon("iconoir:half-moon", .69, .5, .34, "@ink"), icon("phosphor-fill:sparkle", .88, .5, .34, "@accent")], radius=.3)

# ---------------- Art: the bundled museum paintings behind a clock, a date and words ----------------
add("art_roses", "Van Gogh roses", "Art", "small", [
    art("met_436534"), rect(.5, .5, 1, 1, dict(colors=["#00000000", "#00000000", "#a6000000"], angle=90), 0),
    clock("h:mm", .5, .72, .22, "#ffffff", "playfair"), clock("EEEE d MMMM", .5, .89, .07, "#ffffff", "quicksand_bold")], radius=.2)
add("art_moon_rabbit", "Moon rabbit", "Art", "small", [
    art("met_55076"), glass(.5, .5, .8, .6, .2),
    clock("d", .5, .42, .3, "#ffffff", "dmserif"), clock("MMMM", .5, .68, .1, "#ffffff", "cormorant_italic")], radius=.2)
add("art_peonies_quote", "Peony words", "Art", "medium", [
    art("met_54092"), rect(.5, .5, 1, 1, "#4dffffff", 0), glass(.5, .5, .86, .7, .2),
    text("{quote}", .5, .5, .17, "#2a1a1f", "cormorant_italic")], [dict(id="quote", type="text", label="Words", default="gather the\nsmall flowers")], radius=.2)
add("art_irises_time", "Irises", "Art", "medium", [
    art("met_436528"), rect(.5, .5, 1, 1, "#40000000", 0),
    clock("h:mm", .5, .42, .5, "#ffffff", "playfair"), clock("EEEE, MMMM d", .5, .8, .13, "#ffffff", "quicksand")], radius=.2)
add("art_wisteria_days", "Wisteria days", "Art", "small", [
    art("met_36726"), rect(.5, .5, 1, 1, "#59000000", 0),
    text("{ev}", .5, .22, .1, "#ffffff", "cormorant_italic"), text("{day_days}", .5, .52, .34, "#ffffff", "playfair"), text("days", .5, .78, .11, "#ffffff", "cormorant_italic")],
    [dict(id="ev", type="text", label="Counting down to", default="spring"), dict(id="day", type="date", label="Date", default="+90")], radius=.2)

# ---------------- Slideshows and gradient type ----------------
add("photo_flip", "Photo flip", "Photos", "small", [
    rect(.5, .5, .86, .92, "#ffffff", .05, shadow=.02, rotate=-3),
    image("photos", .5, .45, .76, .68, radius=.03, rotate=-3, cycleMin=60), text("{caption}", .5, .88, .09, "#444444", "caveat", rotate=-3), text("♡", .86, .12, .1, "@accent")],
    [dict(id="photos", type="gallery", label="Photos"), dict(id="caption", type="text", label="Caption", default="our year")], radius=.2)
add("photo_slideshow_wide", "Slideshow", "Photos", "medium", [
    image("photos", .5, .5, .94, .9, radius=.14, border="@card", borderWidth=.012, shadow=.015, cycleMin=30),
    rect(.22, .78, .3, .22, "#99000000", .5), clock("h:mm", .22, .78, .16, "#ffffff", "quicksand_bold")], [dict(id="photos", type="gallery", label="Photos")], radius=.2)
add("gradient_time", "Sunset time", "Clocks", "small", [
    clock("h:mm", .5, .44, .3, "@accent", "pacifico", color2="@ink"), clock("EEEE", .5, .72, .1, "@accent", "quicksand_bold"), text("✦", .85, .15, .09, "@accent")], radius=.25)
add("gradient_name", "Gradient name", "Notes", "medium", [
    text("{name}", .5, .5, .6, "@accent", "dancing", color2="@ink"), text("✧", .08, .25, .14, "@accent"), text("✦", .93, .78, .12, "@accent")],
    [dict(id="name", type="text", label="Name", default="Mia")], radius=.22)

add("art_blossom_time", "Cherry blossom", "Art", "small", [
    art("mint_ajilden_blossom"), rect(.5, .5, 1, 1, dict(colors=["#00000000", "#00000000", "#66ffffff"], angle=90), 0),
    clock("h:mm", .5, .76, .22, "#ffffff", "playfair", shadow=.012), clock("EEEE", .5, .91, .07, "#ffffff", "quicksand_bold", shadow=.01)], radius=.2)
add("art_blossom_note", "Blossom words", "Art", "medium", [
    art("mint_ajilden_blossom"), glass(.5, .5, .86, .66, .2),
    text("{words}", .5, .5, .17, "#ffffff", "dancing", shadow=.008)], [dict(id="words", type="text", label="Words", default="spring is\nhere for you")], radius=.2)
add("art_lilac_dream", "Cloud sea", "Art", "small", [
    art("mint_jchavez_twin_peaks"), rect(.5, .5, 1, 1, "#33000000", 0),
    clock("d", .5, .42, .32, "#ffffff", "playfair"), clock("MMMM", .5, .66, .1, "#ffffff", "cormorant_italic"), clock("EEEE", .5, .8, .07, "#ffffff", "quicksand_bold")], radius=.2)
add("art_bokeh_days", "Golden lights", "Art", "small", [
    art("mint_jvasek_xmas_bokeh"), rect(.5, .5, 1, 1, "#4d000000", 0),
    text("{ev}", .5, .22, .1, "#ffffff", "cormorant_italic"), text("{day_days}", .5, .52, .34, "#ffffff", "playfair"), text("days", .5, .78, .11, "#ffffff", "cormorant_italic")],
    [dict(id="ev", type="text", label="Counting down to", default="the party"), dict(id="day", type="date", label="Date", default="+30")], radius=.2)
add("art_fairy_glen", "Fairy glen", "Art", "medium", [
    art("mint_rlukeman_skye"), glass(.5, .5, .84, .7, .22),
    clock("h:mm", .5, .42, .46, "#ffffff", "pacifico"), clock("EEEE, MMMM d", .5, .8, .13, "#ffffff", "quicksand")], radius=.2)
add("art_summer_sky", "Summer sky", "Art", "small", [
    art("mint_sschooler_sky"), clock("h:mm", .5, .5, .26, "#ffffff", "unbounded", shadow=.012), clock("EEE d MMM", .5, .72, .08, "#ffffff", "quicksand_bold", shadow=.01)], radius=.25)

# ---------------- Designs that read the phone: calendar, weather, music, steps ----------------
add("up_next", "Up next", "Data", "medium", [
    glass(.5, .5, .94, .84, .22),
    text("up next", .07, .17, .12, "@accent", "quicksand_bold", align="left"),
    text("{event1_time}", .07, .4, .1, "@accent", "quicksand_bold", align="left"), text("{event1_title}", .3, .4, .12, "@ink", "quicksand_bold", align="left"),
    text("{event2_time}", .07, .62, .1, "@accent", "quicksand_bold", align="left"), text("{event2_title}", .3, .62, .12, "@ink", "quicksand", align="left"),
    text("{event3_time}", .07, .84, .1, "@accent", "quicksand_bold", align="left"), text("{event3_title}", .3, .84, .12, "@ink", "quicksand", align="left")], radius=.24)
add("next_event", "Next event", "Data", "small", [
    text("{event1_day}", .5, .2, .1, "@accent", "quicksand_bold"), text("{event1_time}", .5, .42, .2, "@ink", "playfair_bold"),
    text("{event1_title}", .5, .72, .11, "@ink", "quicksand_bold"), text("📅", .12, .12, .1)], radius=.22)
add("weather_card", "Weather", "Data", "small", [
    icon("material-fill:{weather_icon}", .5, .3, .38, "@accent"), text("{temp}°", .5, .66, .24, "@ink", "fredoka"),
    text("{weather_text}", .5, .85, .08, "@accent", "quicksand_bold"), text("{city}", .5, .95, .055, "@ink", "quicksand", alpha=.7)], radius=.24)
add("weather_wide", "Weather, wide", "Data", "medium", [
    icon("material-fill:{weather_icon}", .14, .5, .5, "@accent"), text("{temp}°", .27, .4, .38, "@ink", "fredoka", align="left"),
    text("{weather_text}", .27, .82, .1, "@ink", "quicksand", align="left"),
    text("{city}", .95, .25, .13, "@accent", "quicksand_bold", align="right"),
    text("H {hi}°   L {lo}°", .95, .5, .1, "@ink", "quicksand_bold", align="right")], radius=.24)
add("weather_blossom", "Weather over blossom", "Data", "small", [
    art("mint_ajilden_blossom"), rect(.5, .5, 1, 1, "#40000000", 0), glass(.5, .5, .8, .72, .2),
    icon("material-fill:{weather_icon}", .5, .3, .3, "#ffffff"), text("{temp}°", .5, .62, .2, "#ffffff", "fredoka"), text("{weather_text}", .5, .82, .08, "#ffffff", "quicksand_bold")], radius=.2)
add("now_playing", "Now playing", "Data", "medium", [
    glass(.5, .5, .96, .86, .26),
    image("sys_music_art", .19, .5, round(.64 / 2.2727, 4), .64, shape="ellipse", border="#ffffff", borderWidth=.01, shadow=.012),
    text("{music_title}", .64, .26, .16, "@ink", "quicksand_bold", align="center"), text("{music_artist}", .64, .46, .12, "@accent", "quicksand", align="center"),
    icon("material-fill:skip_previous", .46, .76, .3, "@ink", "media:previous"), icon("material-fill:{play_icon}", .64, .76, .36, "@accent", "media:play_pause"), icon("material-fill:skip_next", .82, .76, .3, "@ink", "media:next")], radius=.26)
add("now_vinyl", "Vinyl player", "Data", "small", [
    ell(.5, .5, .92, .92, "#16161a", shadow=.02), *[ell(.5, .5, d, d, "#00000000", stroke="#22ffffff", strokeWidth=.003) for d in (.82, .72, .62)],
    image("sys_music_art", .5, .5, .4, .4, shape="ellipse", motion="spin:1"), ell(.5, .5, .05, .05, "@bg1"),
    ell(.5, .5, .92, .92, dict(colors=["#30ffffff", "#00ffffff", "#18ffffff"], angle=35)),
    rect(.5, .5, 1, 1, "#00000000", 0, tap="{music_open}"),
    icon("material-fill:{play_icon}", .5, .9, .16, "#ffffff", "media:play_pause", alpha=.9)], radius=.22, frames=24, animate_when="music_playing")
add("steps_ring", "Steps", "Data", "small", [
    ring(.5, .5, .78, "steps_pct", "@accent", .1), icon("material-fill:directions_walk", .5, .27, .14, "@accent"),
    text("{steps}", .5, .52, .17, "@ink", "fredoka"), text("steps", .5, .7, .08, "@accent", "quicksand_bold")], radius=.24)
add("steps_wide", "Steps, wide", "Data", "medium", [
    ring(.2, .5, .78, "steps_pct", "@accent", .1), text("{steps_pct}%", .2, .5, .17, "@ink", "fredoka"),
    text("{steps}", .44, .38, .32, "@ink", "playfair_bold", align="left"), text("of {steps_goal} steps today", .44, .78, .11, "@accent", "quicksand_bold", align="left")], radius=.24)

# Record grooves, a spindle and a date ticket
add("after_hours", "After hours", "Clocks", "medium", [
    ell(.19,.5,.54,1.227,"@ink"),
    *[ell(.19,.5,d,round(d*250/110,4),"@ink",stroke="@bg1",strokeWidth=.005)
      for d in (.42,.36,.30,.24)],
    ell(.19,.5,.185,.42),
    image("sys_music_art", .19, .5, .185, .42, shape="ellipse", motion="spin:1"),   # the cover of what is playing, in the middle; it turns while music plays
    ell(.19,.5,.033,.075,"@ink"),
    clock("HH:mm",.711,.405,.32,"@ink","fredoka"),
    rect(.71,.716,.382,.18,"@ink",.5),
    clock("EEE  ·  d MMM",.71,.716,.093,"@bg1","quicksand_bold"),
    rect(.5, .5, 1, 1, "#00000000", 0, tap="{music_open}")   # a tap opens the app that is playing
], base="Cherry", frames=24, animate_when="music_playing")

# A sun rising behind layers of cut paper
add("alpine", "Alpine", "Clocks", "small", [
    clock("HH:mm",.5,.22,.231,font="playfair_bold"),
    clock("EEEE",.5,.428,.092,font="quicksand_bold"),
    ell(.64,.735,.396,.396),
    *[rect(.64,y,.39,.014,"@bg2",0) for y in (.66,.70,.74,.78)],
    ell(.18,1.08,1.42,.92,"@ink",alpha=.54),
    ell(.97,1.12,1.46,.84,"@ink"),
    ell(.09,1.29,1.37,1,"@ink")
], base="Peach",radius=.22)

# A camera dial with a live battery counter
add("aperture", "Aperture", "Clocks", "small", [
    ell(.5,.5,.94,.94,"@ink"),
    ticks(.5,.5,.86,60,.006,.035,"@bg1",alpha=.6),
    ticks(.5,.5,.86,12,.016,.069,"@bg1",round=True),
    ring(.5,.5,.676,"battery","@accent",.04),
    clock("MMM d",.5,.345,.077,"@bg1","quicksand_bold"),
    clock("HH:mm",.5,.49,.177,"@bg1","fredoka"),
    text("{battery_pct}",.5,.65,.083,"@bg1","quicksand_bold")
], base="Midnight",radius=.5)

# ---------------- Flip clocks, fortunes, reminders (parity with Widget Club's flip / fortune / reminder kinds) ----------------
def flipcard(x, y, w, h, fill="@card", pin="@accent"):
    return [rect(x, y, w, h, fill, .1, shadow=.012), rect(x, y, w, .012, "@bg2", 0, alpha=.9),
            ell(round(x - w / 2 + .005, 4), y, .018, .03, pin, alpha=.8), ell(round(x + w / 2 - .005, 4), y, .018, .03, pin, alpha=.8)]
add("flip_soft", "Flip clock", "Clocks", "small", [
    *flipcard(.27, .5, .42, .62), *flipcard(.73, .5, .42, .62),
    clock("hh", .27, .5, .31, "@oncard", "fredoka"), clock("mm", .73, .5, .31, "@oncard", "fredoka"),
    clock("EEE d", .5, .87, .075, "@accent", "quicksand_bold"), clock("a", .5, .14, .07, "@accent", "quicksand_bold")], radius=.24)
add("flip_wide", "Flip clock, wide", "Clocks", "medium", [
    *flipcard(.2, .5, .34, .78), *flipcard(.6, .5, .34, .78),
    clock("hh", .2, .5, .5, "@oncard", "fredoka"), clock("mm", .6, .5, .5, "@oncard", "fredoka"),
    clock("EEE", .89, .34, .2, "@accent", "quicksand_bold"), clock("d", .89, .6, .3, "@ink", "fredoka")], radius=.22)
add("flip_heart", "Flip heart", "Clocks", "small", [
    text("♡", .5, .12, .13, "@accent"),
    *flipcard(.27, .54, .42, .56, "@accent", "@card"), *flipcard(.73, .54, .42, .56, "@accent", "@card"),
    clock("hh", .27, .54, .29, "#ffffff", "fredoka"), clock("mm", .73, .54, .29, "#ffffff", "fredoka"),
    clock("EEEE", .5, .9, .075, "@ink", "quicksand_bold")], radius=.26)
add("flip_calendar", "Flip page", "Dates", "small", [
    rect(.5, .5, .72, .8, "@card", .1, shadow=.015), rect(.5, .2, .72, .22, "@accent", .1), rect(.5, .28, .72, .06, "@accent", 0),
    clock("MMM", .5, .2, .11, "#ffffff", "quicksand_bold", caps=True, spacing=.08),
    clock("d", .5, .58, .46, "@oncard", "fredoka"), clock("EEEE", .5, .86, .075, "@accent", "quicksand_bold"),
    ell(.3, .08, .06, .06, "@ink"), ell(.7, .08, .06, .06, "@ink")], radius=.2)
add("flip_photo", "Flip & photo", "Photos", "medium", [
    image("photo", .5, .5, 1, 1, radius=.2),
    rect(.5, .5, 1, 1, "#33000000", .2),
    *flipcard(.3, .5, .26, .56, "#d9ffffff", "#00000000"), *flipcard(.64, .5, .26, .56, "#d9ffffff", "#00000000"),
    clock("hh", .3, .5, .38, "@oncard", "fredoka"), clock("mm", .64, .5, .38, "@oncard", "fredoka"),
    clock("EEE d", .89, .5, .13, "#ffffff", "quicksand_bold")],
    [dict(id="photo", type="image", label="Photo")], radius=.2)
add("flip_neon", "Neon flip", "Clocks", "small", [
    *flipcard(.27, .5, .42, .62, "#14121f", "#00e5ff"), *flipcard(.73, .5, .42, .62, "#14121f", "#00e5ff"),
    clock("hh", .27, .5, .27, "#ffffff", "unbounded"), clock("mm", .73, .5, .27, "#00e5ff", "unbounded"),
    clock("EEE d MMM", .5, .87, .06, "@ink", "unbounded", alpha=.85)], base="Y2K", radius=.24)

add("fortune_cookie", "Fortune cookie", "Notes", "small", [
    text("🥠", .5, .24, .28), text("{fortune}", .5, .62, .095, "@ink", "quicksand_bold"),
    text("today's fortune", .5, .92, .06, "@accent", "quicksand_bold", caps=True, spacing=.06)], radius=.24)
add("fortune_card", "Fortune card", "Notes", "medium", [
    rect(.5, .5, .95, .88, "@card", .12, stroke="@accent", strokeWidth=.008),
    text("✦  F O R T U N E  ✦", .5, .15, .1, "@accent", "quicksand_bold"),
    text("{fortune_wide}", .5, .5, .17, "@oncard", "playfair_italic"),
    text("lucky number {lucky_number}  ·  {lucky_color}", .5, .86, .085, "@accent", "quicksand_bold")], radius=.22)
add("fortune_moon", "Moon fortune", "Notes", "small", [
    ell(.8, .16, .36, .36, "@accent", alpha=.25), text("🌙", .24, .2, .2), text("✦", .85, .75, .09, "@accent"), text("✧", .15, .75, .07, "@card"),
    text("{vibe}", .5, .5, .13, "@ink", "pacifico"),
    text("lucky {lucky_number}", .5, .72, .1, "@accent", "quicksand_bold"), text("{lucky_color}", .5, .86, .075, "@ink", "quicksand")], base="Midnight", radius=.26)
add("fortune_tarot", "Tarot card", "Notes", "large", [
    rect(.5, .5, .62, .94, "@card", .08, stroke="@accent", strokeWidth=.006, shadow=.015),
    rect(.5, .5, .56, .88, "#00000000", .06, stroke="@accent", strokeWidth=.003),
    text("{mood_emoji}", .5, .25, .2), text("{mood}", .5, .43, .085, "@accent", "pacifico"),
    text("{fortune}", .5, .62, .06, "@oncard", "playfair_italic"),
    text("✦ {lucky_number} ✦", .5, .82, .06, "@accent", "quicksand_bold"), text("lucky {lucky_color}", .5, .9, .042, "@oncard", "quicksand")], radius=.1)

add("reminder", "Reminder", "Notes", "medium", [
    rect(.5, .5, .94, .84, "@card", .2, shadow=.012), rect(.07, .5, .02, .5, "@accent", .5),
    icon("material-fill:notifications", .13, .3, .22, "@accent"),
    text("{what}", .55, .36, .2, "@oncard", "fredoka"),
    text("in {when_days} days  ·  {when_date}", .55, .68, .12, "@accent", "quicksand_bold")],
    [dict(id="what", type="text", label="Don't forget", default="Call grandma"), dict(id="when", type="date", label="When", default="+3")], radius=.22)
add("reminder_check", "Checkbox", "Notes", "small", [
    rect(.5, .5, .9, .9, "@card", .2, shadow=.012), rect(.24, .3, .2, .2, "@accent", .3),
    icon("material-fill:check", .24, .3, .15, "#ffffff"),
    text("{what}", .5, .62, .12, "@oncard", "fredoka"), text("{when_date}", .5, .86, .07, "@accent", "quicksand_bold")],
    [dict(id="what", type="text", label="Task", default="Water the plants"), dict(id="when", type="date", label="Due", default="+1")], radius=.24)

# ---------------- Animated (aquarium / animate): frames loop in the widget; `motion` says how each layer moves ----------------
add("fish_tank", "Fish tank", "Animated", "small", [
    rect(.5, .93, 1, .16, "#f3d9a4", 0, alpha=.9),
    text("🌿", .12, .86, .16, motion="sway:1"), text("🌿", .86, .87, .13, motion="sway:1@.5"),
    text("🐠", .5, .4, .17, motion="swim:1"), text("🐟", .5, .66, .13, motion="swim:1@.45"), text("🐡", .5, .52, .11, motion="swim:1@.75"),
    *[ell(x, .8, d, d * 1, "#ffffff", alpha=.55, stroke="#ffffff", strokeWidth=.004, motion=f"rise:1@{o}") for x, d, o in ((.3, .045, 0), (.68, .06, .35), (.5, .035, .7))],
    clock("h:mm", .5, .14, .15, "@ink", "fredoka"), clock("EEE d MMM", .5, .27, .055, "@accent", "quicksand_bold")], base="Sky", radius=.26, frames=8)
add("fish_tank_wide", "Fish tank, wide", "Animated", "medium", [
    rect(.5, .94, 1, .14, "#f3d9a4", 0, alpha=.9),
    text("🌿", .06, .84, .3, motion="sway:1"), text("🌿", .94, .85, .26, motion="sway:1@.5"), text("🪸", .46, .86, .26),
    text("🐠", .5, .3, .3, motion="swim:1"), text("🐟", .5, .62, .22, motion="swim:2@.2"), text("🐡", .5, .46, .2, motion="swim:1@.6"),
    text("🪼", .75, .55, .27, motion="bob:1"), text("🦀", .3, .87, .2, motion="swimr:1@.3"),
    *[ell(x, .8, d, d * 2.2, "#ffffff", alpha=.55, stroke="#ffffff", strokeWidth=.004, motion=f"rise:1@{o}") for x, d, o in ((.2, .02, 0), (.6, .028, .3), (.88, .018, .65), (.4, .016, .8))],
    clock("h:mm", .5, .5, .42, "@ink", "fredoka", alpha=.9)], base="Sky", radius=.22, frames=8)
add("fish_night", "Night swim", "Animated", "small", [
    *[text("✦", x, y, .06, "@card", motion=f"twinkle:1@{o}") for x, y, o in ((.15, .12, 0), (.82, .2, .3), (.6, .08, .6), (.3, .3, .8))],
    text("🪼", .3, .55, .2, motion="bob:1"), text("🪼", .72, .66, .14, motion="bob:1@.5"), text("🐠", .5, .78, .1, motion="swim:1"),
    clock("h:mm", .5, .2, .17, "@ink", "playfair_bold")], base="Midnight", radius=.26, frames=8)
add("lily_pond", "Lily pond", "Animated", "small", [
    ell(.5, .62, .8, .5, "@accent", alpha=.35), ell(.5, .62, .6, .38, "#00000000", stroke="#ffffff", strokeWidth=.005, alpha=.7, motion="pulse:1"),
    text("🪷", .35, .6, .2, motion="bob:1"), text("🐸", .65, .55, .17, motion="bob:1@.5"), text("🐟", .5, .8, .1, motion="swim:1"),
    clock("h:mm", .5, .17, .16, "@ink", "fredoka")], base="Matcha", radius=.26, frames=8)
add("heartbeat", "Heartbeat", "Animated", "small", [
    text("❤️", .5, .4, .36, motion="pulse:1.6"), text("✨", .2, .2, .08, motion="twinkle:1"), text("✨", .8, .65, .07, motion="twinkle:1@.5"),
    clock("h:mm", .5, .78, .14, "@ink", "fredoka"), clock("EEE d MMM", .5, .92, .05, "@accent", "quicksand_bold")], radius=.26, frames=8)
add("star_sky", "Twinkle sky", "Animated", "medium", [
    *[text("✦", x, y, s_, "@card", motion=f"twinkle:1@{o}") for x, y, s_, o in ((.08, .2, .12, 0), (.3, .75, .09, .25), (.55, .15, .1, .5), (.9, .7, .13, .75), (.72, .4, .08, .1), (.18, .55, .07, .6))],
    text("🌙", .85, .27, .3, motion="bob:1"), clock("h:mm", .4, .5, .46, "@ink", "playfair_bold"), clock("EEEE, MMMM d", .4, .82, .1, "@accent", "quicksand_bold")], base="Midnight", radius=.22, frames=8)
add("balloons", "Balloons", "Animated", "small", [
    text("🎈", .22, .5, .2, motion="rise:1"), text("🎈", .5, .5, .26, motion="rise:1@.35"), text("🎈", .8, .5, .17, motion="rise:1@.7"),
    clock("d", .5, .7, .3, "@ink", "shrikhand"), clock("EEE MMM", .5, .9, .07, "@accent", "quicksand_bold")], base="Peach", radius=.26, frames=8)
add("petals", "Falling petals", "Animated", "medium", [
    *[text("🌸", x, .5, s_, motion=f"fall:1@{o}") for x, s_, o in ((.1, .12, 0), (.28, .09, .3), (.46, .13, .55), (.66, .08, .15), (.84, .11, .75), (.95, .08, .45))],
    clock("h:mm", .5, .5, .5, "@ink", "pacifico"), clock("EEEE, MMMM d", .5, .84, .1, "@accent", "quicksand_bold")], radius=.22, frames=8)
add("spinning_sun", "Sunny", "Animated", "small", [
    text("☀️", .5, .38, .4, motion="spin:1"), clock("h:mm", .5, .76, .17, "@ink", "fredoka"), clock("EEEE", .5, .92, .06, "@accent", "quicksand_bold")], base="Butter", radius=.26, frames=8)
add("love_rain", "Love rain", "Animated", "small", [
    *[text("💗", x, .5, s_, motion=f"fall:1@{o}") for x, s_, o in ((.15, .1, 0), (.38, .13, .4), (.62, .09, .7), (.85, .12, .2))],
    clock("h:mm", .5, .5, .26, "@ink", "playfair_bold"), text("♡", .5, .72, .09, "@accent", motion="pulse:1.5")], radius=.26, frames=8)

VOICE = [dict(id="clip", type="audio", label="Voice clip"), dict(id="who", type="text", label="Name", default="Mom")]
def tapall(): return rect(.5, .5, 1, 1, "#00000000", 0, tap="sound:{clip}")
add("voice_bubble", "Voice bubble", "Voice", "small", [
    ell(.5, .45, .62, .62, "@accent", alpha=.9, shadow=.02), icon("material-fill:play_arrow", .5, .45, .4, "#ffffff"),
    text("{who}", .5, .86, .1, "@ink", "fredoka"), tapall()], VOICE, radius=.26)
add("voice_wave", "Voice wave", "Voice", "medium", [
    rect(.5, .5, .94, .8, "@card", .3, shadow=.012),
    ell(.17, .5, .3, .68, "@accent"), icon("material-fill:play_arrow", .17, .5, .4, "#ffffff"),
    *[rect(round(.34 + i * .042, 3), .6, .02, round(h * .55, 3), "@accent", .5, alpha=.85) for i, h in enumerate((.16, .3, .5, .36, .62, .44, .26, .54, .38, .2, .46, .3, .14, .28, .18))],
    text("{who}", .66, .15, .11, "@oncard", "fredoka"), text("tap to listen", .66, .9, .085, "@accent", "quicksand_bold"), tapall()], VOICE, radius=.22)
add("voice_photo", "Voice photo", "Voice", "medium", [
    image("photo", .5, .5, 1, 1, radius=.2), rect(.5, .5, 1, 1, "#33000000", .2),
    ell(.5, .42, .24, .54, "#d9ffffff"), icon("material-fill:play_arrow", .5, .42, .36, "@accent"),
    rect(.5, .88, .22, .2, "#66000000", .5), text("{who}", .5, .88, .12, "#ffffff", "fredoka", shadow=.012), tapall()],
    [dict(id="photo", type="image", label="Photo")] + VOICE, radius=.2)
add("voice_heart", "Voice heart", "Voice", "small", [
    shape("heart", .5, .48, .8, .8, "@accent", shadow=.02), icon("material-fill:play_arrow", .5, .45, .3, "#ffffff"),
    text("{who}", .5, .91, .09, "@ink", "pacifico"), tapall()], VOICE, radius=.26)
add("voice_vinyl", "Voice record", "Voice", "small", [
    ell(.5, .5, .92, .92, "#16161a", shadow=.02), *[ell(.5, .5, d, d, "#00000000", stroke="#22ffffff", strokeWidth=.003) for d in (.82, .72, .62)],
    ell(.5, .5, .38, .38, "@accent"), icon("material-fill:play_arrow", .5, .5, .24, "#ffffff"), text("{who}", .5, .5, .05, "#00000000"), tapall()], VOICE, radius=.5)

YT = [dict(id="link", type="text", label="YouTube link (a video, or a channel to show its newest)", default="")]
def ytplay(x, y, d=.2):  # a red play badge
    return [rect(x, y, round(d / 1.0, 4), round(d * .72, 4), "#ff0033", .3, shadow=.01), shape("rtriangle", x, y, d * .3, d * .3, "#ffffff", rotate=45)]
add("yt_small", "YouTube", "YouTube", "small", [
    image("sys_youtube_thumb", .5, .5, 1, 1, radius=.1), rect(.5, .5, 1, 1, "#26000000", 0),
    rect(.5, .86, 1, .34, dict(colors=["#00000000", "#cc000000"], angle=90), 0),
    icon("material-fill:play_arrow", .5, .38, .3, "#ffffff", shadow=.01),
    text("{yt_title}", .5, .87, .085, "#ffffff", "quicksand_bold"), rect(.5, .5, 1, 1, "#00000000", 0, tap="url:{yt_url}")], YT, radius=.24)
add("yt_wide", "YouTube, wide", "YouTube", "medium", [
    image("sys_youtube_thumb", .5, .5, 1, 1, radius=.1), rect(.5, .5, 1, 1, "#26000000", 0),
    rect(.5, .8, 1, .46, dict(colors=["#00000000", "#d9000000"], angle=90), 0),
    ell(.5, .38, .1, .22, "#ff0033", shadow=.01), icon("material-fill:play_arrow", .5, .38, .2, "#ffffff"),
    text("{yt_title_wide}", .05, .79, .095, "#ffffff", "quicksand_bold", align="left"), text("{yt_channel}", .05, .93, .085, "#ffd0da", "quicksand", align="left"),
    rect(.5, .5, 1, 1, "#00000000", 0, tap="url:{yt_url}")], YT, radius=.2)
add("yt_card", "YouTube card", "YouTube", "large", [
    rect(.5, .5, 1, 1, "@card", 0), image("sys_youtube_thumb", .5, .27, .92, .5, radius=.06),
    ell(.5, .27, .17, .17, "#ff0033", shadow=.01), icon("material-fill:play_arrow", .5, .27, .12, "#ffffff"),
    text("{yt_title}", .5, .63, .075, "@oncard", "quicksand_bold"), text("{yt_channel}", .5, .78, .055, "@accent", "quicksand_bold"),
    rect(.5, .91, .5, .1, "#ff0033", .5), text("Watch", .5, .91, .05, "#ffffff", "quicksand_bold"),
    rect(.5, .5, 1, 1, "#00000000", 0, tap="url:{yt_url}")], YT, radius=.14)

CUT = [dict(id="who", type="image", label="Photo (cut it out for the pop-out look)")]
add("popout_name", "Pop-out name", "Photos", "small", [
    ell(.5, .62, .86, .86, "@accent", alpha=.35), text("{nm}", .5, .3, .3, "@ink", "shrikhand"),
    image("who", .5, .62, .86, .86, radius=0, fit="contain")], [dict(id="nm", type="text", label="Name", default="Mia")] + CUT, radius=.26)
add("popout_time", "Pop-out time", "Photos", "medium", [
    clock("h:mm", .5, .44, .62, "@ink", "unbounded", alpha=.9), clock("EEEE d MMM", .5, .86, .1, "@accent", "quicksand_bold"),
    image("who", .5, .5, .45, .95, radius=0, fit="contain")], CUT, radius=.2)
add("popout_card", "Pop-out card", "Photos", "large", [
    rect(.5, .56, .9, .6, "@accent", .12, alpha=.85), text("{cap}", .5, .18, .13, "@ink", "pacifico"),
    image("who", .5, .55, .8, .9, radius=0, fit="contain"), clock("MMMM d", .5, .93, .06, "@accent", "quicksand_bold")], [dict(id="cap", type="text", label="Caption", default="main character")] + CUT, radius=.12)

GIFP = [dict(id="gif", type="image", label="Your GIF")]
add("gif_square", "GIF", "Animated", "small", [image("gif", .5, .5, 1, 1, radius=.1, motion="frames"), rect(.5, .9, .36, .15, "#80000000", .5), clock("h:mm", .5, .9, .1, "#ffffff", "fredoka")], GIFP, radius=.26, frames=8)
add("gif_wide", "GIF, wide", "Animated", "medium", [image("gif", .5, .5, 1, 1, radius=.1, motion="frames"), rect(.89, .17, .17, .28, "#80000000", .5), clock("h:mm", .89, .17, .2, "#ffffff", "fredoka")], GIFP, radius=.22, frames=8)
add("gif_heart", "GIF heart", "Animated", "small", [image("gif", .5, .5, .94, .94, shape="heart", motion="frames"), rect(.5, .46, .42, .17, "#80000000", .5), clock("h:mm", .5, .46, .12, "#ffffff", "fredoka")], GIFP, radius=.26, frames=8)
add("gif_arch", "GIF arch", "Animated", "small", [image("gif", .5, .46, .8, .84, shape="arch", border="#ffffff", borderWidth=.02, motion="frames"), clock("d MMM", .5, .95, .08, "@accent", "quicksand_bold")], GIFP, radius=.26, frames=8)

# ---------------- Cutesy & girly (2026-12 pass: coquette, gingham, bows, cherries, kawaii, ballet, scrapbook) ----------------
def gingham(n=6, a=.16, color="@accent"):
    """a gingham check: translucent stripes both ways, so the crossings are darker"""
    s = round(1 / n, 4)
    return [*[rect(round((i + .5) * s, 4), .5, s / 2 * 1.0, 1, color, 0, alpha=a) for i in range(0, n, 2)],
            *[rect(.5, round((i + .5) * s, 4), 1, s / 2 * 1.0, color, 0, alpha=a) for i in range(0, n, 2)]]
def pearls(y, n=9, d=.07, x0=.1, x1=.9, a=.95):
    return [ell(round(x0 + (x1 - x0) * i / (n - 1), 3), y, d, round(d * 2.27, 3), "#ffffff", alpha=a, stroke="#33000000", strokeWidth=.003) for i in range(n)]
def washi(x, y, w, rot, color="@accent"):
    return rect(x, y, w, .1, color, .0, alpha=.6, rotate=rot)
SPARK = lambda *pts: [text(t, x, y, s, c) for t, x, y, s, c in pts]

add("gingham_time", "Gingham", "Clocks", "small", [
    *gingham(6, .2), rect(.5, .5, .66, .56, "@card", .2, shadow=.015, alpha=.96),
    clock("h:mm", .5, .46, .22, "@oncard", "fredoka"), clock("EEE d", .5, .66, .09, "@accent", "quicksand_bold"),
    text("🍒", .17, .17, .14, rotate=-15), text("🍒", .84, .84, .12, rotate=12)], radius=.26)
add("bow_time", "Bow", "Clocks", "medium", [
    text("🎀", .17, .5, .62, rotate=-8), clock("h:mm", .64, .44, .44, "@ink", "pacifico"),
    clock("EEEE, MMM d", .64, .8, .11, "@accent", "quicksand_bold"), text("♡", .92, .18, .09, "@accent")], radius=.24)
add("cherry_date", "Cherry date", "Dates", "small", [
    text("🍒", .3, .2, .2, rotate=-10), text("🍒", .72, .17, .17, rotate=10),
    clock("d", .5, .56, .42, "@ink", "shrikhand"), clock("EEE · MMM", .5, .86, .09, "@accent", "quicksand_bold")], base="Cherry", radius=.26)
add("butterfly_clock", "Butterflies", "Clocks", "small", [
    text("🦋", .2, .2, .17, rotate=-20), text("🦋", .82, .82, .14, rotate=15), text("✧", .84, .2, .09, "@accent"), text("✦", .15, .85, .08, "@accent"),
    clock("h:mm", .5, .48, .26, "@ink", "playfair_italic"), clock("EEEE", .5, .72, .09, "@accent", "quicksand_bold")], base="Lavender", radius=.26)
add("milk_carton", "Strawberry milk", "Clocks", "small", [
    rect(.5, .5, .62, .84, "@card", .08, shadow=.02), rect(.5, .2, .62, .2, "@accent", .0),
    text("🍓", .5, .5, .2), text("milk", .5, .2, .1, "#ffffff", "fredoka"),
    clock("h:mm", .5, .72, .15, "@oncard", "quicksand_bold"), clock("EEE d", .5, .88, .065, "@accent", "quicksand_bold")], radius=.24)
add("diary_lock", "Dear diary", "Notes", "small", [
    rect(.5, .5, .84, .86, "@card", .06, shadow=.02), rect(.15, .5, .06, .86, "@accent", .0),
    text("dear diary,", .55, .2, .11, "@accent", "pacifico"), clock("EEEE", .55, .45, .12, "@oncard", "caveat"), clock("MMMM d", .55, .62, .1, "@oncard", "caveat"),
    text("🔒", .8, .84, .13), text("♡", .3, .84, .09, "@accent")], radius=.18)
add("love_letter", "Love letter", "Notes", "medium", [
    text("💌", .13, .5, .55, rotate=-10), text("{note}", .6, .45, .17, "@ink", "caveat"),
    text("xoxo", .6, .84, .12, "@accent", "pacifico"), text("✧", .92, .2, .1, "@accent"), text("♡", .3, .88, .09, "@accent")],
    [dict(id="note", type="text", label="Your note", default="thinking of you\nall day")], radius=.24)
add("ballet_time", "Ballet", "Clocks", "medium", [
    *pearls(.14, 11, .035, .08, .92), *pearls(.88, 11, .035, .08, .92),
    clock("h:mm", .5, .45, .4, "@ink", "cormorant_italic"), clock("EEEE d MMMM", .5, .77, .09, "@accent", "quicksand_bold"), text("🩰", .88, .5, .17)], base="Peach", radius=.24)
add("pearl_date", "Pearl date", "Dates", "medium", [
    *pearls(.17, 9, .05, .14, .86), clock("EEEE", .5, .47, .15, "@accent", "quicksand_bold"),
    clock("d MMMM", .5, .74, .3, "@ink", "playfair_italic")], base="Butter", radius=.24)
add("daisy_battery", "Daisy battery", "Battery", "small", [
    *[ell(round(.5 + .27 * math.cos(math.radians(a)), 3), round(.5 + .27 * math.sin(math.radians(a)), 3), .24, .24, "#ffffff", shadow=.008) for a in range(0, 360, 45)],
    ell(.5, .5, .42, .42, "#ffcf3f", shadow=.01), text("{battery_pct}", .5, .5, .13, "#7a4a00", "fredoka")], base="Sky", radius=.3)
add("rainbow_cloud", "Rainbow cloud", "Clocks", "small", [
    text("🌈", .5, .3, .38), text("☁️", .22, .45, .2), text("☁️", .8, .42, .17),
    clock("h:mm", .5, .72, .2, "@ink", "fredoka"), clock("EEE d MMM", .5, .9, .07, "@accent", "quicksand_bold")], base="Sky", radius=.26)
add("sticker_name", "Sticker name", "Notes", "medium", [
    rect(.5, .5, .74, .62, "#ffffff", .5, shadow=.02, stroke="@accent", strokeWidth=.012, rotate=-4),
    text("{name}", .5, .5, .38, "@accent", "shrikhand", rotate=-4),
    text("⭐", .1, .2, .16, rotate=-15), text("💖", .9, .78, .17, rotate=12), text("✨", .88, .2, .12), text("✨", .12, .8, .1)],
    [dict(id="name", type="text", label="Name", default="Mia")], radius=.24)
add("washi_note", "Washi note", "Notes", "small", [
    rect(.5, .54, .8, .78, "#ffffff", .03, shadow=.02, rotate=2), *[rect(.5, round(.36 + i * .14, 3), .62, .004, "@accent", 0, alpha=.4, rotate=2) for i in range(4)],
    washi(.5, .12, .46, -4), text("{note}", .5, .56, .12, "@oncard", "caveat", rotate=2)],
    [dict(id="note", type="text", label="Note", default="don't forget\nyour water 💧")], radius=.16)
add("scrapbook", "Scrapbook", "Photos", "medium", [
    *polaroid("photo", .3, .52, -5, .42, .84), washi(.3, .08, .2, -8), washi(.72, .88, .22, 6, "@bg2"),
    text("{caption}", .7, .35, .15, "@ink", "caveat", rotate=3), clock("MMM d", .7, .58, .13, "@accent", "quicksand_bold"),
    text("💖", .9, .15, .15, rotate=10), text("✨", .58, .8, .11), text("🌷", .88, .72, .15, rotate=-10)],
    [dict(id="photo", type="image", label="Photo"), dict(id="caption", type="text", label="Caption", default="best day ever")], radius=.2)
add("kitty_bow", "Kitty", "Clocks", "small", [
    text("🐱", .5, .3, .36), text("🎀", .67, .13, .14, rotate=20),
    clock("h:mm", .5, .68, .2, "@ink", "quicksand_bold"), clock("EEE d", .5, .88, .075, "@accent", "quicksand_bold")], radius=.26)
add("star_wish", "Make a wish", "Clocks", "small", [
    text("⭐", .5, .3, .34), *SPARK(("✦", .2, .18, .1, "@accent"), ("✧", .82, .22, .09, "@accent"), ("✦", .8, .85, .08, "@accent")),
    text("make a wish", .5, .56, .09, "@accent", "pacifico"), clock("h:mm", .5, .78, .2, "@ink", "fredoka")], base="Butter", radius=.26)
add("lip_gloss", "Lip gloss", "Dates", "medium", [
    text("💄", .15, .5, .5, rotate=15), clock("EEEE", .6, .3, .14, "@accent", "quicksand_bold"),
    clock("d MMMM", .6, .62, .26, "@ink", "pacifico"), text("♡", .92, .2, .1, "@accent"), text("✧", .9, .86, .09, "@accent")], base="Cherry", radius=.24)
add("sparkle_weather", "Sparkle weather", "Data", "small", [
    icon("material-fill:{weather_icon}", .5, .3, .34, "@accent"), text("{temp}°", .5, .62, .26, "@ink", "pacifico"),
    text("{weather_text}", .5, .83, .08, "@accent", "quicksand_bold"), *SPARK(("✧", .17, .15, .1, "@accent"), ("✦", .86, .2, .08, "@accent"), ("✧", .84, .62, .07, "@card"))], base="Lavender", radius=.26)
add("bunny_steps", "Bunny steps", "Data", "small", [
    ring(.5, .5, .8, "steps_pct", "@accent", .09), text("🐰", .5, .3, .2), text("{steps}", .5, .56, .16, "@ink", "fredoka"), text("hops", .5, .73, .08, "@accent", "quicksand_bold")], base="Peach", radius=.3)
add("angel_time", "Angel", "Clocks", "small", [
    ell(.5, .15, .34, .09, "#00000000", stroke="#ffd34d", strokeWidth=.025), text("👼", .5, .36, .3),
    clock("h:mm", .5, .7, .2, "@ink", "cormorant_italic"), clock("EEE d MMM", .5, .88, .07, "@accent", "quicksand_bold"), text("✧", .16, .5, .1, "@accent"), text("✧", .85, .56, .09, "@accent")], base="Sky", radius=.26)
add("pink_planner", "Planner", "Notes", "large", [
    rect(.5, .5, .9, .9, "@card", .06, shadow=.012), rect(.5, .17, .9, .2, "@accent", 0),
    clock("EEEE", .5, .12, .045, "#ffffff", "quicksand_bold"), clock("MMMM d", .5, .22, .07, "#ffffff", "pacifico"),
    *[x for i in range(5) for x in (ell(.14, round(.4 + i * .115, 3), .045, .045, "#00000000", stroke="@accent", strokeWidth=.004),
                                    rect(.54, round(.44 + i * .115, 3), .72, .004, "@accent", 0, alpha=.35),
                                    text("{i%d}" % (i + 1), .21, round(.4 + i * .115, 3), .07, "@oncard", "caveat", align="left"))],
    text("🌷", .86, .93, .06)],
    [dict(id="i%d" % (i + 1), type="text", label="Thing %d" % (i + 1), default=d) for i, d in enumerate(["gym", "lunch w bestie", "study for quiz", "skincare ✨", "read"])], radius=.1)
add("mushroom_time", "Cottage", "Clocks", "small", [
    text("🍄", .5, .3, .34), text("🌼", .16, .82, .12), text("🌿", .84, .84, .12), text("🐌", .8, .4, .09),
    clock("h:mm", .5, .66, .2, "@ink", "playfair_italic"), clock("EEE d MMM", .5, .86, .07, "@accent", "quicksand_bold")], base="Matcha", radius=.26)
add("cloud_battery", "Cloud battery", "Battery", "small", [
    text("☁️", .5, .5, .8), text("{battery_pct}", .5, .52, .16, "@ink", "fredoka"), text("💗", .78, .22, .1), text("✨", .2, .22, .09)], base="Sky", radius=.26)
add("photo_bow", "Bow frame", "Photos", "small", [
    shape("scallop", .5, .5, .94, .94, "@accent", shadow=.02), image("photo", .5, .5, .76, .76, shape="ellipse", border="#ffffff", borderWidth=.02),
    text("🎀", .8, .16, .22, rotate=20)], [dict(id="photo", type="image", label="Photo")], radius=.3)
add("candy_countdown", "Candy countdown", "Countdown", "small", [
    text("🍭", .5, .22, .22, rotate=-10), text("{candy_days}", .5, .55, .34, "@ink", "shrikhand"), text("days until {what}", .5, .84, .085, "@accent", "quicksand_bold"), text("✧", .84, .2, .09, "@accent")],
    [dict(id="what", type="text", label="What's coming", default="my bday"), dict(id="candy", type="date", label="Date", default="+30")], radius=.26)
add("ribbon_photo", "Ribbon photo", "Photos", "medium", [
    image("photo", .5, .5, 1, 1), rect(.5, .5, 1, 1, "#22ffb3d1", 0),
    rect(.5, .5, .1, 1.1, "@accent", 0, alpha=.9, rotate=0), rect(.5, .5, 1.1, .16, "@accent", 0, alpha=.9, rotate=0), text("🎀", .5, .5, .5),
    clock("h:mm", .83, .22, .22, "#ffffff", "fredoka", shadow=.01)], [dict(id="photo", type="image", label="Photo")], radius=.22)

# ---------------- Cutesy batch 2: sweets, animals, flowers, trackers ----------------
def sprinkles(n, seed=7):
    import random; r = random.Random(seed); cols = ["@accent", "#ffffff", "#ffd34d", "#7ad7f0"]
    return [rect(round(r.uniform(.1, .9), 3), round(r.uniform(.1, .9), 3), .05, .016, cols[i % 4], .5, rotate=r.randint(0, 170)) for i in range(n)]
add("donut_time", "Donut", "Clocks", "small", [
    ell(.5, .5, .86, .86, "#e9b27a", shadow=.02), ell(.5, .5, .8, .8, "@accent"), ell(.5, .5, .24, .24, "@bg1"),
    *[rect(round(.5 + .28 * math.cos(math.radians(a)), 3), round(.5 + .28 * math.sin(math.radians(a)), 3), .07, .022, c, .5, rotate=a + 90) for a, c in zip(range(10, 360, 40), ["#ffffff", "#ffd34d", "#7ad7f0", "#ffffff", "#ffd34d", "#7ad7f0", "#ffffff", "#ffd34d", "#7ad7f0"])],
    clock("h:mm", .5, .5, .12, "@ink", "fredoka")], base="Strawberry", radius=.3)
add("boba_battery", "Boba", "Battery", "small", [
    rect(.5, .56, .46, .7, "#ffffff", .12, alpha=.7, stroke="#66ffffff", strokeWidth=.01, shadow=.015),
    rect(.5, .66, .4, .46, "#d9a982", .1), *[ell(round(.36 + .07 * (i % 4), 3), round(.84 - .045 * (i // 4), 3), .06, .06, "#3b2418") for i in range(8)],
    rect(.5, .19, .5, .05, "@accent", .5), rect(.56, .08, .03, .2, "#ff6fa8", .3, rotate=12),
    text("{battery_pct}", .5, .52, .12, "#ffffff", "fredoka", shadow=.01)], base="Peach", radius=.28)
add("icecream_date", "Ice cream", "Dates", "small", [
    shape("triangle", .5, .64, .34, .42, "#e0a96a", rotate=180), ell(.5, .36, .5, .5, "@accent", shadow=.015), ell(.5, .27, .34, .3, "@card", alpha=.9),
    clock("d", .5, .36, .22, "@oncard", "shrikhand"), clock("EEE MMM", .5, .93, .07, "@accent", "quicksand_bold")], base="Strawberry", radius=.26)
add("cupcake_time", "Cupcake", "Clocks", "small", [
    text("🧁", .5, .34, .38), text("🍓", .72, .12, .1), clock("h:mm", .5, .72, .2, "@ink", "pacifico"), clock("EEE d MMM", .5, .9, .07, "@accent", "quicksand_bold")], base="Strawberry", radius=.26)
add("matcha_latte", "Matcha latte", "Clocks", "small", [
    text("🍵", .5, .32, .36), text("✧", .2, .2, .1, "@accent"), clock("h:mm", .5, .7, .2, "@ink", "quicksand_bold"), clock("EEEE", .5, .89, .075, "@accent", "quicksand_bold")], base="Matcha", radius=.26)
add("frog_time", "Froggy", "Clocks", "small", [
    text("🐸", .5, .32, .36), text("🌿", .85, .2, .1), text("🌿", .15, .84, .1, rotate=-30), clock("h:mm", .5, .7, .2, "@ink", "fredoka"), clock("EEE d MMM", .5, .89, .07, "@accent", "quicksand_bold")], base="Matcha", radius=.26)
add("duck_date", "Duckie", "Dates", "small", [
    text("🐥", .5, .3, .34), *SPARK(("🫧", .2, .2, .1, "@accent"), ("🫧", .85, .4, .08, "@accent")), clock("d", .5, .66, .3, "@ink", "shrikhand"), clock("EEE · MMM", .5, .9, .075, "@accent", "quicksand_bold")], base="Butter", radius=.26)
add("panda_battery", "Panda", "Battery", "small", [
    text("🐼", .5, .4, .5), text("{battery_pct}", .5, .82, .17, "@ink", "fredoka"), text("🎋", .15, .2, .1), text("✨", .86, .2, .09)], base="Matcha", radius=.26)
add("bear_hug", "Bear hug", "Notes", "small", [
    text("🧸", .5, .36, .4), text("{words}", .5, .75, .15, "@ink", "pacifico"), text("♡", .2, .15, .1, "@accent"), text("♡", .84, .2, .08, "@accent")],
    [dict(id="words", type="text", label="Words", default="you've got this")], base="Peach", radius=.26)
add("sunflower_time", "Sunflower", "Clocks", "small", [
    *[ell(round(.5 + .3 * math.cos(math.radians(a)), 3), round(.5 + .3 * math.sin(math.radians(a)), 3), .2, .12, "#ffcf3f", rotate=a) for a in range(0, 360, 30)],
    ell(.5, .5, .46, .46, "#6b3f1d", shadow=.01), clock("h:mm", .5, .5, .13, "#ffffff", "fredoka")], base="Butter", radius=.3)
add("tulip_date", "Tulips", "Dates", "medium", [
    text("🌷", .07, .72, .26, rotate=-10), text("🌷", .93, .72, .26, rotate=10), text("🌸", .88, .2, .12), text("🌸", .12, .22, .1),
    clock("EEEE", .5, .3, .15, "@accent", "quicksand_bold"), clock("d MMMM", .5, .62, .26, "@ink", "playfair_italic")], base="Strawberry", radius=.24)
add("moon_phase", "Moon phase", "Clocks", "small", [
    ell(.5, .38, .42, .42, "#fff3c4", shadow=.03), ell(.62, .36, .38, .38, "@bg1", alpha=.96), text("✦", .2, .2, .1, "@accent"), text("✧", .84, .18, .09, "@accent"),
    clock("h:mm", .5, .76, .2, "@ink", "cormorant_italic"), clock("EEE d MMM", .5, .92, .065, "@accent", "quicksand_bold")], base="Midnight", fill=bg(160, "@bg1", "@bg2"), radius=.28)
add("zodiac_card", "Zodiac", "Notes", "small", [
    rect(.5, .5, .8, .9, "@card", .14, stroke="@accent", strokeWidth=.012, shadow=.02), text("{sign}", .5, .36, .3, "@accent"),
    text("{name}", .5, .66, .13, "@oncard", "cormorant_italic"), text("✦  ✧  ✦", .5, .86, .08, "@accent")],
    [dict(id="sign", type="text", label="Symbol", default="♌"), dict(id="name", type="text", label="Name", default="Leo")], base="Lavender", radius=.2)
add("water_tracker", "Water tracker", "Data", "small", [
    ring(.5, .5, .8, "battery", "#5bb8ff", .1), text("💧", .5, .3, .2), text("{water}", .5, .56, .18, "@ink", "fredoka"), text("glasses", .5, .74, .08, "@accent", "quicksand_bold")],
    [dict(id="water", type="text", label="Glasses today", default="5/8")], base="Sky", radius=.3)
add("mood_tracker", "Mood", "Notes", "medium", [
    rect(.5, .5, .94, .8, "@card", .25, shadow=.012), text("today i feel", .5, .2, .11, "@accent", "pacifico"),
    *[text(e, round(.14 + i * .18, 3), .62, .3) for i, e in enumerate(["🥰", "😊", "😐", "😢", "😤"])], ell(.5, .86, .06, .05, "@accent")], base="Strawberry", radius=.24)
add("habit_dots", "Habit dots", "Notes", "medium", [
    rect(.5, .5, .94, .82, "@card", .22, shadow=.012), text("{habit}", .5, .2, .14, "@oncard", "quicksand_bold"),
    *[ell(round(.14 + i * .12, 3), .62, .085, .19, "@accent" if i < 5 else "@accent", alpha=1 if i < 5 else .25) for i in range(7)],
    *[text(d, round(.14 + i * .12, 3), .88, .08, "@accent", "quicksand_bold") for i, d in enumerate("MTWTFSS")]],
    [dict(id="habit", type="text", label="Habit", default="skincare 🧴")], base="Lavender", radius=.24)
add("study_timer", "Study date", "Countdown", "small", [
    text("📚", .5, .22, .2), text("{exam_days}", .5, .55, .34, "@ink", "shrikhand"), text("days to {what}", .5, .84, .085, "@accent", "quicksand_bold")],
    [dict(id="what", type="text", label="What's it for", default="exams"), dict(id="exam", type="date", label="Date", default="+14")], base="Sky", radius=.26)
add("heart_calendar", "Heart calendar", "Dates", "large", [
    shape("heart", .5, .5, .98, .92, "@accent", alpha=.18), rect(.5, .5, .86, .84, "@card", .08, shadow=.01, alpha=.92),
    clock("MMMM", .5, .13, .08, "@accent", "pacifico"), cal(.5, .56, .8, .6, "quicksand"), text("♡", .15, .9, .06, "@accent"), text("♡", .85, .9, .06, "@accent")], base="Strawberry", radius=.1)
add("polaroid_bow", "Bow polaroid", "Photos", "small", [
    rect(.5, .52, .78, .88, "#ffffff", .03, shadow=.02, rotate=3), image("photo", .5, .45, .66, .62, radius=.02, rotate=3),
    text("{caption}", .5, .86, .09, "#444444", "caveat", rotate=3), text("🎀", .2, .12, .24, rotate=-20)],
    [dict(id="photo", type="image", label="Photo"), dict(id="caption", type="text", label="Caption", default="us ♡")], radius=.16)
add("heart_frame_photo", "Heart frame", "Photos", "medium", [
    image("photo", .5, .5, 1, 1), rect(.5, .5, 1, 1, "#33ff9ec2", 0), shape("heart", .22, .5, .34, .8, "#ffffff", alpha=.0),
    rect(.72, .5, .5, .66, "#b3ffffff", .2, stroke="#ffffff", strokeWidth=.008), clock("h:mm", .72, .38, .22, "@ink", "pacifico"), clock("EEE, MMM d", .72, .66, .1, "@accent", "quicksand_bold"), text("💗", .92, .13, .13)],
    [dict(id="photo", type="image", label="Photo")], radius=.22)
add("kawaii_weather", "Kawaii weather", "Data", "medium", [
    text("☁️", .16, .46, .55), text("{temp}°", .5, .45, .44, "@ink", "fredoka", align="left"), text("{weather_text}", .5, .82, .1, "@accent", "quicksand_bold", align="left"),
    text("{city} ♡", .93, .2, .11, "@accent", "pacifico", align="right")], base="Sky", radius=.24)
add("sakura_time", "Sakura", "Clocks", "medium", [
    text("🌸", .1, .2, .22, rotate=-15), text("🌸", .9, .78, .26, rotate=20), text("🌸", .8, .15, .12), text("🌸", .2, .85, .1),
    clock("h:mm", .5, .46, .5, "@ink", "playfair_italic"), clock("EEEE d MMMM", .5, .82, .11, "@accent", "quicksand_bold")], base="Strawberry", radius=.24)
add("pastel_rainbow_date", "Rainbow date", "Dates", "medium", [
    *[rect(.5, round(.16 + i * .07, 3), .94, .05, c, .5) for i, c in enumerate(["#ffb3c1", "#ffd6a5", "#fdffb6", "#caffbf", "#9bf6ff", "#bdb2ff"])],
    clock("EEEE", .5, .66, .11, "@accent", "quicksand_bold"), clock("d MMMM", .5, .84, .16, "@ink", "pacifico")], base="Butter", radius=.24)
add("disco_ball", "Disco", "Clocks", "small", [
    ell(.5, .4, .5, .5, dict(colors=["#ffffff", "#c8c8d8", "#8a8aa8"], angle=135), shadow=.03), *[rect(.5, .4, .5, .004, "#55000000", 0, rotate=a) for a in (0, 30, 60, 90, 120, 150)],
    text("✦", .84, .14, .12, "@accent"), text("✧", .14, .24, .1, "@accent"), clock("h:mm", .5, .8, .2, "@ink", "unbounded")], base="Y2K", radius=.26)
add("notes_app", "Notes app", "Notes", "medium", [
    rect(.5, .5, .94, .84, "#fff6c9", .18, shadow=.012), rect(.5, .17, .94, .22, "#ffe66d", 0), text("Notes", .12, .17, .12, "#6b4200", "quicksand_bold", align="left"), text("📝", .9, .17, .12),
    text("{note}", .1, .56, .13, "#5b4a00", "caveat", align="left")],
    [dict(id="note", type="text", label="Note", default="things to do:\nbuy glitter gel pens ✨\ncall mia")], radius=.2)


# ---------------- Stickers (Fluent Emoji with a die-cut edge) ----------------
def stk(slug, x, y, size, rot=0, **k): return icon("emoji:" + slug, x, y, size, "@ink", style="sticker", rotate=rot, **k)
add("sticker_time", "Sticker time", "Stickers", "small", [
    stk("sparkles", .2, .2, .22, -10), stk("red-heart", .82, .18, .2, 12), stk("cherry-blossom", .84, .82, .22, 15), clock("h:mm", .5, .52, .26, "@ink", "shrikhand"), clock("EEE d MMM", .5, .76, .085, "@accent", "quicksand_bold")], radius=.26)
add("sticker_board", "Sticker board", "Stickers", "medium", [
    stk("butterfly", .1, .3, .36, -12), stk("strawberry", .9, .72, .36, 12), stk("rainbow", .9, .22, .3, 8), stk("star", .14, .84, .26, -8),
    clock("h:mm", .5, .46, .46, "@ink", "pacifico"), clock("EEEE d MMMM", .5, .8, .11, "@accent", "quicksand_bold")], radius=.24)
add("sticker_bow", "Bow sticker", "Stickers", "small", [
    stk("ribbon", .5, .4, .5, -6), text("{words}", .5, .8, .13, "@ink", "pacifico"), stk("sparkles", .82, .16, .18, 10)],
    [dict(id="words", type="text", label="Words", default="so cute")], radius=.26)
add("sticker_kitty", "Kitty sticker", "Stickers", "small", [
    stk("cat-face", .5, .36, .5, 4), stk("red-heart", .8, .14, .2, 14), clock("h:mm", .5, .78, .2, "@ink", "fredoka"), clock("EEE d", .5, .93, .07, "@accent", "quicksand_bold")], radius=.26)
add("sticker_sweet", "Sweet stickers", "Stickers", "medium", [
    stk("cupcake", .1, .52, .4, -10), stk("ice-cream", .3, .18, .24, 8), stk("candy", .92, .2, .24, 14), stk("cherries", .92, .8, .26, -8),
    clock("EEEE", .53, .3, .1, "@accent", "quicksand_bold"), clock("d MMMM", .53, .64, .17, "@ink", "shrikhand")], radius=.24)
add("sticker_moon", "Moon sticker", "Stickers", "small", [
    stk("crescent-moon", .5, .34, .46, -8), stk("sparkles", .18, .2, .2), stk("star", .84, .26, .18, 12), clock("h:mm", .5, .74, .22, "@ink", "cormorant_italic"), clock("EEE d MMM", .5, .92, .07, "@accent", "quicksand_bold")], base="Midnight", fill=bg(160, "@bg1", "@bg2"), radius=.26)
add("sticker_unicorn", "Unicorn", "Stickers", "small", [
    stk("unicorn", .5, .4, .54, 5), stk("rainbow", .2, .15, .22, -12), stk("sparkles", .84, .2, .2), clock("h:mm", .5, .82, .17, "@ink", "pacifico")], base="Lavender", radius=.26)
add("sticker_planner", "Sticker note", "Stickers", "small", [
    rect(.5, .54, .8, .78, "#ffffff", .03, shadow=.02, rotate=-2), text("{note}", .5, .56, .12, "@oncard", "caveat", rotate=-2), stk("ribbon", .2, .16, .26, -18), stk("sparkles", .84, .84, .2)],
    [dict(id="note", type="text", label="Note", default="you're\nglowing ✨")], radius=.16)


# ---------------- Depth (the photo's subject in front of the time, like the lock screen) ----------------
DEPTH = [dict(id="photo", type="image", label="Photo of someone or a pet (they come forward)")]
def depth_stack(): return [image("photo", .5, .5, 1, 1, radius=0), rect(.5, .5, 1, 1, dict(colors=["#47000000", "#00000000", "#26000000"], angle=90), 0)]
def front(): return image("sys_photo_pop", .5, .5, 1, 1, radius=0)
add("depth_big", "Depth clock", "Photos", "large", [*depth_stack(),
    clock("EEEE d MMM", .5, .06, .045, "#ffffff", "quicksand_bold", alpha=.95, shadow=.006),
    clock("h", .5, .24, .4, "#ffffff", "fredoka", alpha=.93, shadow=.012), clock("mm", .5, .54, .4, "#ffffff", "fredoka", alpha=.93, shadow=.012), front()], DEPTH, radius=.1)
add("depth_time", "Depth time", "Photos", "small", [*depth_stack(),
    clock("EEE d MMM", .5, .1, .075, "#ffffff", "quicksand_bold", alpha=.95, shadow=.01), clock("h:mm", .5, .3, .34, "#ffffff", "fredoka", alpha=.95, shadow=.012), front()], DEPTH, radius=.26)
add("depth_wide", "Depth wide", "Photos", "medium", [*depth_stack(),
    clock("EEEE d MMMM", .5, .1, .1, "#ffffff", "quicksand_bold", alpha=.95, shadow=.008), clock("h:mm", .5, .56, .62, "#ffffff", "fredoka", alpha=.95, shadow=.012), front()], DEPTH, radius=.22)
add("depth_script", "Depth script", "Photos", "small", [*depth_stack(),
    clock("h:mm", .5, .3, .36, "#ffffff", "pacifico", shadow=.025), clock("EEE d MMM", .5, .12, .075, "#ffffff", "quicksand_bold", alpha=.95, shadow=.01), front()], DEPTH, radius=.26)
add("depth_name", "Depth name", "Photos", "medium", [*depth_stack(),
    text("{nm}", .5, .42, .7, "#ffffff", "shrikhand", alpha=.95, shadow=.014), clock("h:mm · EEE d MMM", .5, .9, .09, "#ffffff", "quicksand_bold", alpha=.95, shadow=.008), front()],
    DEPTH + [dict(id="nm", type="text", label="Name", default="Mia")], radius=.22)

# Night crossing. A porthole, a crescent and a little sailboat cut from palette shapes.
add("night_crossing", "Night crossing", "Clocks", "medium", [
    ell(.211,.5,.363,.825,"@ink"),
    ell(.164,.306,.092,.209,"@bg1"), ell(.181,.275,.083,.189,"@ink"),
    ell(.263,.251,.012,.027,"@bg1"), ell(.303,.375,.008,.018,"@bg1"),
    shape("rtriangle",.254,.469,.079,.256,"@bg1"),
    shape("triangle",.177,.512,.061,.17,"@accent"),
    rect(.215,.644,.168,.055,"@bg1",.5),
    rect(.21,.721,.218,.018,"@accent",.5), rect(.18,.774,.098,.015,"@bg2",.5),
    clock("EEE, MMM d",.68,.212,.109,"@ink","quicksand_bold"),
    clock("h:mm",.68,.474,.345,"@ink","dmserif"),
    rect(.68,.784,.323,.162,"@ink",.5),
    text("POWER  {battery_pct}",.68,.784,.081,"@bg1","quicksand_bold")
], base="Midnight", radius=.23)


# ---------------- Search (tap to open the phone's search; the words are the person's own hint) ----------------
HINT = [dict(id="hint", type="text", label="Words in the bar", default="Search the web")]
def pill(y, h=.5, w=.94): return rect(.5, y, w, h, "@card", .5, shadow=.014)
add("search_pill", "Search bar", "Search", "medium", [
    rect(.5, .5, 1, 1, "#00000000", 0, tap="act:search"), pill(.5, .52),
    icon("material-fill:search", .1, .5, .3, "@accent"), text("{hint}", .21, .5, .17, "@oncard", "quicksand_bold", align="left", alpha=.8),
    ell(.9, .5, .09, .2, "@accent", tap="act:voice"), icon("material-fill:mic", .9, .5, .22, "#ffffff", tap="act:voice")], HINT, radius=.3)
add("search_glass", "Glass search", "Search", "medium", [
    ell(.12, .2, .22, .5, "@accent", alpha=.35), ell(.9, .85, .3, .7, "@bg2", alpha=.7),
    glass(.5, .5, .92, .56, .5, tap="act:search"), icon("material-fill:search", .1, .5, .3, "@ink"), text("{hint}", .21, .5, .17, "@ink", "quicksand", align="left", alpha=.85),
    icon("material-fill:mic", .9, .5, .26, "@ink", tap="act:voice")], HINT, radius=.28)
add("search_kawaii", "Cute search", "Search", "medium", [
    text("what are you looking for?", .5, .2, .13, "@accent", "pacifico"), rect(.5, .66, .86, .46, "@card", .5, shadow=.014, tap="act:search"),
    icon("material-fill:search", .13, .66, .26, "@accent"), text("{hint}", .25, .66, .15, "@oncard", "quicksand_bold", align="left", alpha=.75),
    icon("emoji:rabbit-face", .9, .64, .3, "@ink", style="sticker", rotate=10), icon("emoji:sparkles", .07, .14, .16, "@ink", style="sticker", rotate=-10)], HINT, radius=.26)
add("search_dock", "Search and shortcuts", "Search", "medium", [
    rect(.5, .5, 1, 1, "#00000000", 0, tap="act:search"), pill(.28, .4),
    icon("material-fill:search", .09, .28, .22, "@accent"), text("{hint}", .19, .28, .13, "@oncard", "quicksand_bold", align="left", alpha=.8), icon("material-fill:mic", .91, .28, .2, "@accent", tap="act:voice"),
    *[x for i, (ic, label, tap) in enumerate([("location_on", "Maps", "act:maps"), ("play_circle", "Videos", "url:https://www.youtube.com"), ("image", "Images", "url:https://www.google.com/imghp"), ("sparkle", "Assistant", "act:assistant")])
      for x in (ell(round(.16 + i * .226, 3), .67, .132, .3, "@accent", alpha=.9, tap=tap), icon(("phosphor-fill:" if ic == "sparkle" else "material-fill:") + ic, round(.16 + i * .226, 3), .67, .17, "#ffffff", tap=tap), text(label, round(.16 + i * .226, 3), .92, .085, "@ink", "quicksand_bold"))]], HINT, radius=.26)
add("search_small", "Search button", "Search", "small", [
    rect(.5, .5, 1, 1, "#00000000", 0, tap="act:search"), ell(.5, .46, .62, .62, "@card", shadow=.02), icon("material-fill:search", .5, .46, .4, "@accent"),
    text("{hint}", .5, .86, .1, "@ink", "quicksand_bold"), icon("emoji:sparkles", .84, .14, .2, "@ink", style="sticker", rotate=12)], [dict(id="hint", type="text", label="Words under it", default="search")], radius=.3)


# ---------------- Tools: widgets that do something. Counts live on the widget itself (state:), switches flip real settings (sys:) ----------------
AR = 2.2727
TID = "{_id}"
def count(name, op, period="day"): return f"state:{name}:{op}:{TID}" + (f":{period}" if period else "")
def mini(x, y, d, ar, glyph, tap, fill="@accent", ink="#ffffff", **k): return [tile(x, y, d, ar, fill, tap=tap, **k), icon("material-fill:" + glyph, x, y, round(d * .55, 4), ink, tap=tap)]
GOAL = [dict(id="goal", type="text", label="Goal for the day", default="8")]
add("tool_torch", "Flashlight", "Tools", "small", [
    rect(.5, .5, 1, 1, "#00000000", 0, tap="sys:torch"), ell(.5, .44, .66, .66, "@card", shadow=.02), icon("material-fill:{torch_icon}", .5, .44, .42, "@accent"),
    text("{torch_state}", .5, .85, .12, "@ink", "quicksand_bold")], radius=.3)
add("tool_dnd", "Do Not Disturb", "Tools", "small", [
    rect(.5, .5, 1, 1, "#00000000", 0, tap="sys:dnd"), ell(.5, .44, .66, .66, "@card", shadow=.02), icon("material-fill:{dnd_icon}", .5, .44, .42, "@accent"),
    text("Quiet: {dnd_state}", .5, .85, .1, "@ink", "quicksand_bold")], radius=.3, base="Midnight")
add("tool_switches", "Quick switches", "Tools", "medium", [
    glass(.5, .5, .96, .84, .3),
    *[x for i, (g, tap, label) in enumerate([("{torch_icon}", "sys:torch", "Light"), ("{ringer_icon}", "sys:ringer", "Sound"), ("{dnd_icon}", "sys:dnd", "Quiet"), ("light_mode", "sys:brightness", "Bright"), ("wifi", "act:wifi", "Wi-Fi")])
      for x in (*mini(round(.12 + i * .19, 3), .42, .4, AR, g, tap), text(label, round(.12 + i * .19, 3), .78, .1, "@ink", "quicksand_bold"))]], radius=.28)
add("tool_water", "Water counter", "Tools", "small", [
    rect(.5, .5, 1, 1, "#00000000", 0, tap=count("water", "+1")), ring(.5, .42, .64, "s_water_pct", "@accent", .11),
    icon("material-fill:water_drop", .5, .25, .13, "@accent"), text("{s_water}", .5, .45, .22, "@ink", "fredoka"), text("of {goal}", .5, .62, .09, "@accent", "quicksand_bold"),
    *mini(.16, .88, .18, 1, "remove", count("water", "-1"), "@card", "@oncard"), text("tap to add", .58, .9, .08, "@ink", "quicksand", alpha=.7)], GOAL, radius=.26, base="Sky")
add("tool_water_wide", "Water counter, wide", "Tools", "medium", [
    ring(.19, .5, .8, "s_water_pct", "@accent", .1), icon("material-fill:water_drop", .19, .5, .24, "@accent"),
    text("{s_water} of {goal}", .62, .3, .2, "@ink", "fredoka"), text("glasses today", .62, .52, .1, "@accent", "quicksand_bold"),
    *mini(.5, .78, .26, AR, "remove", count("water", "-1"), "@card", "@oncard"), *mini(.74, .78, .26, AR, "add", count("water", "+1")), *mini(.9, .78, .26, AR, "restart_alt", count("water", "reset"), "@card", "@oncard"),
    rect(.19, .5, .36, .9, "#00000000", 0, tap=count("water", "+1"))], GOAL, radius=.26, base="Sky")
add("tool_tally", "Tally counter", "Tools", "medium", [
    text("{label}", .5, .17, .12, "@accent", "quicksand_bold"), text("{s_count}", .5, .5, .42, "@ink", "playfair_bold"),
    *mini(.14, .5, .4, AR, "remove", count("count", "-1", ""), "@card", "@oncard"), *mini(.86, .5, .4, AR, "add", count("count", "+1", "")),
    text("reset", .5, .88, .1, "@accent", "quicksand_bold", tap=count("count", "reset", ""))], [dict(id="label", type="text", label="What are you counting?", default="Tally")], radius=.26)
DAYS = ["M", "T", "W", "T", "F", "S", "S"]
add("tool_habit", "Habit week", "Tools", "medium", [
    text("{habit}", .5, .2, .16, "@ink", "quicksand_bold"),
    *[x for i, d in enumerate(DAYS) for x in (
        ell(round(.1 + i * .133, 3), .62, round(.3 / AR, 4), .3, "@card", tap=count(f"d{i+1}", "toggle", "week")),
        icon("material-fill:{s_d%d_icon}" % (i + 1), round(.1 + i * .133, 3), .62, .24, "@accent", tap=count(f"d{i+1}", "toggle", "week")),
        text(d, round(.1 + i * .133, 3), .9, .1, "@accent", "quicksand_bold"))]],
    [dict(id="habit", type="text", label="Your habit", default="Read for 10 minutes")], radius=.26, base="Lavender")
CHECKS = [dict(id=f"item{i}", type="text", label=f"Task {i}", default=d) for i, d in enumerate(["Drink water", "Stretch", "Read", "Tidy up", "Call someone"], 1)]
add("tool_checklist", "Daily checklist", "Tools", "large", [
    text("Today", .5, .1, .08, "@accent", "pacifico"),
    *[x for i in range(1, 6) for x in (
        rect(.5, round(.24 + (i - 1) * .16, 3), .88, .13, "@card", .5, tap=count(f"c{i}", "toggle")),
        ell(.14, round(.24 + (i - 1) * .16, 3), .08, .08, "@bg1", tap=count(f"c{i}", "toggle")),
        icon("material-fill:{s_c%d_icon}" % i, .14, round(.24 + (i - 1) * .16, 3), .07, "@accent", tap=count(f"c{i}", "toggle")),
        text("{item%d}" % i, .24, round(.24 + (i - 1) * .16, 3), .055, "@oncard", "quicksand_bold", align="left"))]], CHECKS, radius=.1, base="Matcha")
add("tool_vitals", "Phone health", "Tools", "medium", [
    *[x for i, (v, label, glyph) in enumerate([("storage_pct", "Storage", "storage"), ("ram_pct", "Memory", "memory"), ("battery", "Battery", "bolt")])
      for x in (ring(round(.12 + i * .21, 3), .4, .56, v, "@accent", .12), icon("material-fill:" + glyph, round(.12 + i * .21, 3), .4, .12, "@accent"), text(label, round(.12 + i * .21, 3), .8, .09, "@ink", "quicksand_bold"))],
    text("{net}", .83, .2, .11, "@ink", "quicksand_bold"), text("up {uptime}", .83, .42, .1, "@accent", "quicksand_bold"), text("{battery_temp}", .83, .62, .1, "@ink", "quicksand"),
    text("{storage_free} free", .83, .83, .09, "@accent", "quicksand")], radius=.26, base="Noir")
add("tool_storage", "Storage", "Tools", "small", [
    ring(.5, .5, .78, "storage_pct", "@accent", .1), icon("material-fill:storage", .5, .28, .14, "@accent"), text("{storage_free}", .5, .5, .17, "@ink", "fredoka"), text("free", .5, .69, .09, "@accent", "quicksand_bold")], radius=.26, base="Noir")
add("tool_alarm", "Next alarm", "Tools", "small", [
    rect(.5, .5, 1, 1, "#00000000", 0, tap="act:alarms"), icon("material-fill:alarm", .5, .26, .2, "@accent"), text("{next_alarm}", .5, .52, .17, "@ink", "fredoka"), text("in {alarm_in}", .5, .74, .09, "@accent", "quicksand_bold")], radius=.26, base="Peach")
add("tool_screen", "Screen time", "Tools", "small", [
    ring(.5, .5, .78, "screen_pct", "@accent", .1), icon("material-fill:phone_android", .5, .27, .13, "@accent"), text("{screen_time}", .5, .5, .15, "@ink", "fredoka"), text("today", .5, .69, .09, "@accent", "quicksand_bold")], radius=.26, base="Lavender")

for t in T:
    json.dump(t, open(f"{OUT}/{t['id']}.json", "w"), indent=1, ensure_ascii=False)
print(len(T), "templates")

# Keep the assistant's worked example identical to the shipped art without copying ten palettes.
sample = next(t for t in T if t["id"] == "night_crossing")
example = {k: v for k, v in sample.items() if k not in ("id", "colorways", "params", "category", "designAspect")}
prompt = """Design one original Android widget for Widget Forge from my description at the end. If the description is empty or only specifies size, ask what I want and wait for my next message. Otherwise reply with ONE valid JSON object only. No Markdown, images, code, or explanation. Use double quotes, leading zeroes on decimals, and no comments or trailing commas.

Use schema 1 and only the fields below. Choose a short name. Size is "small" (square 2x2), "medium" (wide 4x2, width 2.27 times height) or "large" (square 4x4). Default to medium. Make an intentional composition with a clear focal point, strong contrast, and breathing room. Check the widest time and date, avoid text collisions and keep important content inside the rounded edges.

Always include palette with six #RRGGBB colors named bg1, bg2, ink, accent, card, oncard. Use @ink on @bg1 or @bg2, @oncard on @card. Use role references so the design can be recolored. bg is a role or a gradient like the example. radius is 0 to 0.5. Fonts: quicksand, quicksand_bold, dmserif, fredoka, playfair_bold, pacifico, sys_sans, sys_mono.

layers contains 1 to 40 objects in drawing order, back to front. Each has type and center x,y in 0..1 measured from top left. Width w is a fraction of widget width. Height h and text size are fractions of widget height. For a circle in medium use w = h / 2.27. Optional alpha is 0..1. Choose only these types:
- rect, ellipse, triangle, rtriangle, arch, scallop, hexagon or heart: w, h, fill. Optional radius and rotate in degrees. rtriangle has its right angle at bottom left.
- text: text, size, color, font. Use short labels. Live values are written in braces inside the text and update by themselves; see the list of live values below.
- clock: format, size, color, font. Use "h:mm" for live time, "EEE, MMM d" for a live date, or another short Android date pattern. Up to three clocks. Never hardcode a time or date.
- icon: icon, size, color. Write the icon as material-fill:name (for example material-fill:favorite, star, bolt, water_drop, air, thermostat, location_on, schedule, directions_walk, music_note, cake, coffee, spa, wb_sunny, nightlight). For live weather icons use material-fill:{weather_icon}, material-fill:{h1_icon} or material-fill:{d1_icon}; the app picks the right sun, cloud or rain icon.
- ring: w, h, color, stroke (0.02 to 0.3), value ("battery", "year_pct" or "steps_pct" without braces).
Live values (use these instead of typing numbers or words that change; a widget that types a forecast, a temperature, a step count or an event is static and wrong the next day):
- Battery and year: {battery_pct} (with its % sign), {year}, {day_of_year}, {year_pct}, {days_left_in_year}.
- Weather, now: {temp} (a number, add the unit yourself or use {temp_unit}), {temp_unit}, {weather_text}, {weather_icon}, {hi}, {lo}, {feels}, {rain} (chance of rain today, a number), {city}, {sunrise}, {sunset}.
- Weather, the next six hours: {h1_time} (like 3 PM), {h1_temp}, {h1_icon} up to {h6_time}, {h6_temp}, {h6_icon}.
- Weather, the next five days (d1 is tomorrow): {d1_name} (like Tue), {d1_hi}, {d1_lo}, {d1_icon}, {d1_text}, {d1_rain} up to {d5_name} and so on.
- Phone: {storage_pct}, {storage_free}, {ram_pct}, {ram_free}, {uptime}, {battery_temp}, {net}, {next_alarm}, {alarm_in}, {screen_time} (asks for usage access). A ring value may be any of the numbers: "storage_pct", "ram_pct", "battery", "screen_pct".
- Steps: {steps}, {steps_pct}, {steps_goal}. Calendar: {events_today}, {event_next}, {event1_title}, {event1_time}, {event1_day} up to event3. Music: {music_title}, {music_artist}.
A forecast is a row or column of repeated groups: for example an hour group is text {h1_time}, an icon material-fill:{h1_icon} and text {h1_temp}°, repeated with h2, h3 and so on. Do not write sample temperatures or day names. The app asks the person for the city (weather) or permission (steps, calendar, music) when they add the widget.
Use align "center" for text and clocks, size at least 0.08 on small or medium, 0.04 on large. Use no other fields, external assets, URLs, actions or formulas. If a feature isn't supported, approximate its appearance with shapes.

Working example for structure only. Invent a fresh layout for my request:
""" + json.dumps(example, ensure_ascii=False, separators=(",", ":")) + "\n\nMy widget description (size, purpose, colors, mood, layout and details):\n"
with open(os.path.join(OUT, "..", "widget-prompt.txt"), "w", encoding="utf-8") as f:
    f.write(prompt)
