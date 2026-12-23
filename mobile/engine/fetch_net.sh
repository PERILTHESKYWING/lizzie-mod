#!/bin/sh
# Downloads KataGo's human-like network, checks it, and converts it for the phone.
set -e
cd "$(dirname "$0")"
URL=https://media.katagotraining.org/uploaded/networks/models_extra/b18c384nbt-humanv0.bin.gz
SUM=637746e44f0efe00ad1245a50aa9bbf0716efe364c43965ead97bd6835d84ab5
OUT="${1:-../web/engine/humanv0.lznet}"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
curl -fsSL --retry 4 -o "$WORK/net.bin.gz" "$URL"
echo "$SUM  $WORK/net.bin.gz" | sha256sum -c -
python3 convert_net.py "$WORK/net.bin.gz" "$OUT"
ls -l "$OUT"
