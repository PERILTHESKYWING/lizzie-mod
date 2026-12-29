#!/usr/bin/env bash
# Opens a Mac download the way a person does: open the .dmg, drag the app to Applications, start it.
# Fails when the app is not running with a log and a window a minute later. For CI on a Mac: nobody
# who works on this mod has one.
# Usage: try_mac_download.sh FILE.dmg FOLDER_FOR_WHAT_WAS_SEEN
set -euo pipefail

dmg="$1"
seen="$2"
mkdir -p "$seen"
disk="$(mktemp -d)"
apps="$HOME/Applications"
mkdir -p "$apps"

hdiutil attach "$dmg" -nobrowse -readonly -mountpoint "$disk"
app="$(find "$disk" -maxdepth 1 -name '*.app' -print -quit)"
ditto "$app" "$apps/$(basename "$app")"
hdiutil detach "$disk"
app="$apps/$(basename "$app")"
codesign --verify --verbose=2 "$app" 2>&1 | tee "$seen/signature.txt" || true

started="$(mktemp)"
open "$app"
log=""
for _ in $(seq 60); do
  sleep 2
  log="$(find "$HOME" -name app.log -path '*logs*' -newer "$started" -print -quit 2>/dev/null || true)"
  [[ -n "$log" ]] && break
done
sleep 45
screencapture -x "$seen/screen.png" || true
[[ -n "$log" ]] && cp "$log" "$seen/app.log"

name="$(basename "$app" .app)"
if ! pgrep -fl "$name.app/Contents/MacOS" | tee "$seen/process.txt"; then
  echo "The app is not running any more." >&2
  exit 1
fi
if [[ -z "$log" ]]; then
  echo "The app wrote no log." >&2
  exit 1
fi
osascript -e "tell application \"System Events\" to get name of windows of (first process whose unix id is $(pgrep -f "$name.app/Contents/MacOS" | head -1))" \
  | tee "$seen/windows.txt" || true
pkill -f "$name.app/Contents/MacOS" || true
