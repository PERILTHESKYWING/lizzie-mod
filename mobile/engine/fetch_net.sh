#!/bin/sh
# Downloads KataGo's networks, checks them, and converts them for the phone. Networks that are
# already in web/engine are left alone.
set -e
cd "$(dirname "$0")"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
BASE=https://media.katagotraining.org/uploaded/networks/models

fetch() { # name, path below $BASE, SHA-256
  OUT="../web/engine/$1.lznet"
  if [ -s "$OUT" ]; then echo "$OUT is there"; return; fi
  curl -fsSL --retry 4 -o "$WORK/net.bin.gz" "$BASE$2"
  echo "$3  $WORK/net.bin.gz" | sha256sum -c -
  python3 convert_net.py "$WORK/net.bin.gz" "$OUT"
  ls -l "$OUT"
}

# analysis
fetch katago /kata1/kata1-b18c384nbt-s9996604416-d4316597426.bin.gz \
  9d7a6afed8ff5b74894727e156f04f0cd36060a24824892008fbb6e0cba51f1d
# the human-like opponent
fetch humanv0 _extra/b18c384nbt-humanv0.bin.gz \
  637746e44f0efe00ad1245a50aa9bbf0716efe364c43965ead97bd6835d84ab5
