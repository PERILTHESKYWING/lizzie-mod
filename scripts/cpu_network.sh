#!/usr/bin/env bash
# The network for computers without a graphics card.
#
# The large network that comes with the other packages is made for graphics cards: four processor
# cores do 2 searches a second with it, but 10 with this one (KataGo 1.18.1, Eigen). So the
# "Any PC" packages get this one instead, when it was fetched before packing.
#
#   ./scripts/cpu_network.sh fetch     puts it at weights/cpu.bin.gz
#   source scripts/cpu_network.sh      gives the packaging scripts use_cpu_network
CPU_NETWORK_NAME="kata1-b18c384nbt-s9996604416-d4316597426.bin.gz"
CPU_NETWORK_SHA256="9d7a6afed8ff5b74894727e156f04f0cd36060a24824892008fbb6e0cba51f1d"
CPU_NETWORK_URL="https://media.katagotraining.org/uploaded/networks/models/kata1/$CPU_NETWORK_NAME"
CPU_NETWORK_FILE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/weights/cpu.bin.gz"

# use_cpu_network APP_DIR BACKEND: replaces the network of a package that runs on the processor.
use_cpu_network() {
  local app_dir="$1" backend="$2" version="$1/engines/katago/VERSION.txt"
  [[ "$backend" == "cpu" && -f "$CPU_NETWORK_FILE" ]] || return 0
  cp "$CPU_NETWORK_FILE" "$app_dir/weights/default.bin.gz"
  [[ -f "$version" ]] || return 0
  {
    grep -v '^Model \|^Minimum KataGo version:' "$version" || true
    printf 'Model source: %s\n' "$CPU_NETWORK_NAME"
    printf 'Model SHA-256: %s\n' "$CPU_NETWORK_SHA256"
    printf 'Model size: %s\n' "$(wc -c <"$CPU_NETWORK_FILE" | tr -d ' ')"
    printf 'Model architecture: convolutional\n'
  } >"$version.new"
  mv "$version.new" "$version"
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
  set -euo pipefail
  [[ "${1:-}" == "fetch" ]] || { echo "usage: $0 fetch" >&2; exit 2; }
  mkdir -p "$(dirname "$CPU_NETWORK_FILE")"
  curl -fL --retry 5 --retry-all-errors -o "$CPU_NETWORK_FILE.part" "$CPU_NETWORK_URL"
  if ! printf '%s  %s\n' "$CPU_NETWORK_SHA256" "$CPU_NETWORK_FILE.part" | sha256sum -c - >/dev/null; then
    rm -f "$CPU_NETWORK_FILE.part"
    echo "$CPU_NETWORK_NAME is not the file it should be" >&2
    exit 1
  fi
  mv "$CPU_NETWORK_FILE.part" "$CPU_NETWORK_FILE"
fi
