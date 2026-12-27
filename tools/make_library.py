#!/usr/bin/env python3
"""Generate the bundled widget library (engine/src/main/assets/templates/*.json) from one source of truth,
so every design shares the palette roles and the ten colourways. Run: python3 tools/make_library.py"""
import json, os, glob
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "engine/src/main/assets/templates")
os.makedirs(OUT, exist_ok=True)
for f in glob.glob(OUT + "/*.json"): os.remove(f)

ROLES = ["bg1", "bg2", "ink", "accent", "card", "oncard"]
WAYS = {
    "Strawberry": "#ffe3ec #ffc2d6 #7a1d3f #ff4f86 #fff7fa #7a1d3f",
    "Lavender":   "#ece3ff #cbb6ff #4b2a8a #8b5cf6 #faf7ff #4b2a8a",
    "Butter":     "#fff7d1 #ffe58f #6b4200 #ff9f1c #fffdf2 #6b4200",
    "Matcha":     "#e8f1dd #bfd8a8 #2f4a2a #5c9a3c #f8fbf3 #2f4a2a",
    "Peach":      "#ffe5d6 #ffb8a0 #7a2e1d #ff6b4a #fff6f1 #7a2e1d",
    "Sky":        "#e1f1ff #b3d9ff #1d3f7a #3b82f6 #f6fbff #1d3f7a",
    "Cherry":     "#8a1230 #4a0816 #ffe9ee #ff8aa5 #a31b3e #ffe9ee",
    "Midnight":   "#2a1f5c #0f0b26 #efe9ff #c4a8ff #3b2f7a #efe9ff",
    "Y2K":        "#ff9de0 #a98bff #2a0a4a #00e5ff #ffffff #2a0a4a",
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
def image(param, x, y, w, h, **k): return dict(type="image", param=param, x=x, y=y, w=w, h=h, **k)

T = []
def add(id, name, cat, size, layers, params=None, radius=0.2, fill=None):
    T.append(dict(schema=1, id=id, name=name, category=cat, size=size, radius=radius, bg=fill or bg(), font="quicksand",
                  palette=BASE, colorways=COLORWAYS, params=params or [], layers=layers))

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
    [dict(id="photo", type="image", label="Photo"), dict(id="quote", type="text", label="Words", default="golden hour\nis my favourite")], radius=0.1)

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
    text("{items}", .13, .57, .062, "@oncard", "caveat", align="left")],
    [dict(id="items", type="text", label="Your list", default="finish essay\nbuy sparkly pens\ncall bestie\nskincare ✨\nplay music\nwater plants")], radius=0.1)

for t in T:
    json.dump(t, open(f"{OUT}/{t['id']}.json", "w"), indent=1, ensure_ascii=False)
print(len(T), "templates")
