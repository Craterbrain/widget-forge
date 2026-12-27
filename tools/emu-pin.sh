#!/bin/sh
# Fresh install on the emulator, open the library, tap the card at ($1,$2) (default: first card), pin it, screenshot the home screen top to /tmp/pin.png.
# The emulator launcher drops widgets when the app updates, hence uninstall + install each time.
E=${EMU:-emulator-5582}
cd "$(dirname "$0")/.."
adb -s $E uninstall app.plait.forge >/dev/null 2>&1
adb -s $E install app/build/outputs/apk/debug/app-debug.apk >/dev/null || exit 1
adb -s $E shell am start -n app.plait.forge/.MainActivity >/dev/null; sleep 4
adb -s $E shell input tap ${1:-260} ${2:-530}; sleep 2
adb -s $E shell input tap 745 2060; sleep 2
adb -s $E shell input tap 775 2065; sleep 3
adb -s $E shell input keyevent KEYCODE_HOME; sleep 3
adb -s $E exec-out screencap -p | python3 -I -c "
import sys,io
from PIL import Image
Image.open(io.BytesIO(sys.stdin.buffer.read())).crop((0,0,1008,${3:-900})).save('/tmp/pin.png')"
