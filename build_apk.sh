#!/usr/bin/env bash
set -euo pipefail

SDK=/root/android-sdk
BT=$SDK/build-tools/36.0.0
AJAR=$SDK/platforms/android-36/android.jar
ROOT=$(cd "$(dirname "$0")" && pwd)
APP=$ROOT/app
B=$ROOT/build

rm -rf "$B/out" "$B/gen" "$B/classes" "$B/dex"
mkdir -p "$B/out" "$B/gen" "$B/classes" "$B/dex"

echo "[1/7] aapt2 compile resources..."
"$BT/aapt2" compile --dir "$APP/res" -o "$B/out/res.zip"

echo "[2/7] aapt2 link APK..."
"$BT/aapt2" link \
  -o "$B/out/base.apk" \
  -I "$AJAR" \
  --manifest "$APP/AndroidManifest.xml" \
  -R "$B/out/res.zip" --auto-add-overlay \
  --java "$B/gen" \
  -A "$APP/assets" \
  --min-sdk-version 23 \
  --target-sdk-version 35 \
  --version-code 6 \
  --version-name "1.5.0" \
  --rename-manifest-package "com.yg.georing"

echo "[3/7] javac compile sources..."
javac -encoding UTF-8 --release 8 -nowarn \
  -cp "$AJAR" \
  -d "$B/classes" \
  "$B/gen/com/yg/georing/R.java" \
  "$APP/src/com/yg/georing/MainActivity.java" \
  "$APP/src/com/yg/georing/LocalShareProvider.java" \
  "$APP/src/com/yg/georing/Net.java"

echo "[4/7] d8 dex..."
"$BT/d8" --release --min-api 23 \
  --lib "$AJAR" \
  --output "$B/dex" \
  $(find "$B/classes" -name "*.class")

echo "[5/7] pack dex into apk + zipalign..."
python3 - <<PY
import zipfile, shutil
src = "$B/out/base.apk"
dst = "$B/out/withdex.apk"
with zipfile.ZipFile(src, 'r') as zin, zipfile.ZipFile(dst, 'w') as zout:
    for item in zin.infolist():
        zout.writestr(item, zin.read(item.filename))
    zout.write("$B/dex/classes.dex", "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
print("packed classes.dex")
PY
"$BT/zipalign" -f 4 "$B/out/withdex.apk" "$B/out/aligned.apk"

if [ ! -f "$B/debug.keystore" ]; then
  keytool -genkeypair -v -keystore "$B/debug.keystore" -storepass georing123 \
    -alias georing -keypass georing123 -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Yuansin,O=Local,C=CN" >/dev/null 2>&1
fi

echo "[6/7] apksigner sign..."
mkdir -p /sdcard/Download/DSH-Go
OUT_APK="/sdcard/Download/DSH-Go/圆心-位置圈定-v1.5.apk"
"$BT/apksigner" sign \
  --ks "$B/debug.keystore" \
  --ks-pass pass:georing123 \
  --key-pass pass:georing123 \
  --out "$OUT_APK" \
  "$B/out/aligned.apk"

echo "[7/7] verify & check permissions..."
"$BT/apksigner" verify --print-certs "$OUT_APK" | head -4
"$BT/aapt2" dump permissions "$OUT_APK"
cp "$OUT_APK" "$B/圆心.apk"
ls -lh "$OUT_APK"
