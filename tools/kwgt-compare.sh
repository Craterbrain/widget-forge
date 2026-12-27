#!/bin/sh
# Import a .kwgt on the emulator and put its own thumbnail beside our render: tools/kwgt-compare.sh path/to/x.kwgt [out.png]
# The thumbnail inside the file is what KWGT itself drew; ours should look like it (same layout, same fonts, the colours may differ).
E=${EMU:-emulator-5582}; F=$1; OUT=${2:-/tmp/kwgt-compare.png}; N=$(basename "$F")
adb -s $E shell run-as app.plait.forge mkdir -p files
adb -s $E shell "run-as app.plait.forge sh -c 'cat > files/$N'" < "$F"
adb -s $E shell am force-stop app.plait.forge
adb -s $E shell am start -a android.intent.action.VIEW -d file:///data/data/app.plait.forge/files/$N -t application/octet-stream -n app.plait.forge/.MainActivity >/dev/null; sleep 6
adb -s $E shell input tap 504 2030; sleep 3
adb -s $E exec-out screencap -p > /tmp/kc-shot.png
python3 -I - "$F" "$OUT" <<'P'
import sys, zipfile, io
from PIL import Image
f, out = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(f)
import json
info = json.loads(z.read('preset.json'))['preset_info']; want = info['width'] / info['height']
cands = [Image.open(io.BytesIO(z.read(n))).convert('RGB') for n in ('preset_thumb_portrait.jpg', 'preset_thumb_landscape.jpg')]
thumb = min(cands, key=lambda im: abs(im.width / im.height - want))
shot = Image.open('/tmp/kc-shot.png').convert('RGB').crop((0, 150, 1008, 2000))
h = 1100
thumb = thumb.resize((int(thumb.width * h / thumb.height), h)); shot = shot.resize((int(shot.width * h / shot.height), h))
s = Image.new('RGB', (shot.width + thumb.width + 30, h), 'white'); s.paste(shot, (0, 0)); s.paste(thumb, (shot.width + 30, 0)); s.save(out)
P
