#!/bin/sh
# Puts the finished app into a folder: mobile/build.sh <folder>. The networks must have been
# fetched (engine/fetch_net.sh) and the training tools made (logic/build.sh).
set -e
cd "$(dirname "$0")"
OUT="${1:?folder}"
rm -rf "$OUT"
mkdir -p "$OUT"
cp -RL web/. "$OUT"
test -s "$OUT/engine/katago.lznet"
test -s "$OUT/engine/humanv0.lznet"
test -s "$OUT/logic/logic.js"
test -s "$OUT/logic/tsumego.js"
test -s "$OUT/logic/words.js"
# every release gets its own cache name, made from its content, so phones pick it up
VERSION=$(cd "$OUT" && find . -type f ! -name '*.lznet' | LC_ALL=C sort | xargs sha256sum | sha256sum | cut -c1-12)
for FILE in sw.js js/app.js; do
  sed -i "s/const VERSION = 'dev'/const VERSION = '$VERSION'/" "$OUT/$FILE"
  grep -q "'$VERSION'" "$OUT/$FILE"
done
echo "built $VERSION"
