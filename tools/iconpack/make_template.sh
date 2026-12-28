#!/bin/sh
# Builds the empty icon-pack APK the app fills in and signs on the phone (assets/iconpack-template.apk).
# Slots icon_0001..icon_0400 are 1x1 placeholders the app overwrites with real icons; iconback and iconmask are the fallback for apps with no icon of their own.
# Needs the Android SDK (aapt2, d8, platform android.jar), javac and python3. Run: tools/iconpack/make_template.sh
set -e
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
BT=$(ls -d $SDK/build-tools/* | tail -1)
JAR=$(ls -d $SDK/platforms/android-3[0-9]* | sort -V | tail -1)/android.jar
OUT=../../app/src/main/assets/iconpack-template.apk
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
mkdir -p "$W/res/drawable-nodpi" "$W/src/app/plait/forge/iconpack" "$W/classes" "$W/dex"
python3 -I - "$W" <<'PY'
import sys, struct, zlib
w = sys.argv[1]
def png(path):  # a 1x1 transparent PNG
    raw = b"\x00\x00\x00\x00\x00"
    def chunk(t, d): c = struct.pack(">I", len(d)) + t + d; return c + struct.pack(">I", zlib.crc32(t + d))
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 1, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))
for i in range(1, 401): png(f"{w}/res/drawable-nodpi/icon_{i:04d}.png")
for n in ("iconback", "iconmask", "iconupon", "pack_icon"): png(f"{w}/res/drawable-nodpi/{n}.png")
PY
cat > "$W/src/app/plait/forge/iconpack/PackActivity.java" <<'J'
package app.plait.forge.iconpack;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
/** Launchers look for an activity with their icon-pack action; this one just opens Widget Forge, where the pack is made. */
public class PackActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getPackageManager().getLaunchIntentForPackage("app.plait.forge");
        if (i != null && !Intent.ACTION_PICK.equals(getIntent().getAction())) startActivity(i);
        finish();
    }
}
J
ACTIONS="com.fede.launcher.THEME_ICONPACK com.anddoes.launcher.THEME com.novalauncher.THEME com.teslacoilsw.launcher.THEME org.adw.launcher.THEMES org.adw.launcher.icons.ACTION_PICK_ICON com.gau.go.launcherex.theme com.dlto.atom.launcher.THEME net.oneplus.launcher.icons.ACTION_PICK_ICON"
{
cat <<'X'
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="app.plait.forge.iconpack">
    <application android:label="Widget Forge icons" android:icon="@drawable/pack_icon" android:roundIcon="@drawable/pack_icon" android:hasCode="true" android:allowBackup="false">
        <activity android:name=".PackActivity" android:exported="true" android:theme="@android:style/Theme.NoDisplay">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
X
for a in $ACTIONS; do echo "            <intent-filter><action android:name=\"$a\"/><category android:name=\"android.intent.category.DEFAULT\"/></intent-filter>"; done
cat <<'X'
        </activity>
    </application>
</manifest>
X
} > "$W/AndroidManifest.xml"
"$BT/aapt2" compile --dir "$W/res" -o "$W/res.zip"
"$BT/aapt2" link -o "$W/base.apk" -I "$JAR" --manifest "$W/AndroidManifest.xml" --min-sdk-version 31 --target-sdk-version 28 --version-code 1 --version-name 1.0 "$W/res.zip"
javac -source 8 -target 8 -cp "$JAR" -d "$W/classes" "$W/src/app/plait/forge/iconpack/PackActivity.java" 2>&1 | grep -v "^warning\|^Note" || true
"$BT/d8" --min-api 31 --lib "$JAR" --output "$W/dex" "$W"/classes/app/plait/forge/iconpack/*.class
( cd "$W/dex" && python3 -I -c "
import zipfile
z = zipfile.ZipFile('$W/base.apk', 'a'); z.write('classes.dex', 'classes.dex'); z.close()" )
cp "$W/base.apk" "$OUT"
ls -la "$OUT"; unzip -l "$OUT" | head -12
