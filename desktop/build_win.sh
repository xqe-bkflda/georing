#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
# 首次运行自动从 npmmirror 下载 Electron 35.7.5 win32-x64
if [ ! -f electron-win32-x64.zip ]; then
  curl -L --fail -o electron-win32-x64.zip \
    "https://cdn.npmmirror.com/binaries/electron/35.7.5/electron-v35.7.5-win32-x64.zip"
fi
mkdir -p dist
unzip -q -o electron-win32-x64.zip -d dist
rm -f dist/resources/app.asar
mkdir -p dist/resources/app
cp -r app/* main.js preload.js package.json dist/resources/app/
cat > dist/resources/app/package.json <<'PKG'
{
  "name": "georing",
  "version": "1.5.0",
  "main": "main.js"
}
PKG
mv -f dist/electron.exe dist/georing.exe
rm -f georing-win32-x64-v1.5.0.zip
7z a -tzip -mx=5 georing-win32-x64-v1.5.0.zip dist >/dev/null
echo "built: $(pwd)/georing-win32-x64-v1.5.0.zip"
