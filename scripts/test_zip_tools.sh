#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=zip_tools.sh
source "$ROOT_DIR/scripts/zip_tools.sh"

work_dir="$(mktemp -d)"
trap 'rm -rf "$work_dir"' EXIT

"$(_zip_python)" -c '
import sys, zipfile

with zipfile.ZipFile(sys.argv[1], "w") as archive:
    archive.writestr("katago/default gtp.cfg", "rules = chinese\n")
data = open(sys.argv[1], "rb").read()
open(sys.argv[2], "wb").write(data.replace(b"chinese", b"cXinese"))
' "$work_dir/good.zip" "$work_dir/damaged.zip"
printf 'not a zip' >"$work_dir/page.zip"

check_zip_tools() {
  local way="$1"
  local out_dir="$work_dir/out $way"
  mkdir -p "$out_dir"
  require_zip_tool
  zip_is_intact "$work_dir/good.zip" || { echo "$way: a good zip was refused" >&2; exit 1; }
  for bad in damaged page missing; do
    if zip_is_intact "$work_dir/$bad.zip" 2>/dev/null; then
      echo "$way: $bad.zip was accepted" >&2
      exit 1
    fi
  done
  zip_extract "$work_dir/good.zip" "$out_dir"
  [[ "$(cat "$out_dir/katago/default gtp.cfg")" == "rules = chinese" ]]
}

check_zip_tools "this machine"

# The same without `unzip`, as on GitHub's Windows machines.
command() {
  if [[ "$1" == "-v" && "$2" == "unzip" ]]; then
    return 1
  fi
  builtin command "$@"
}
unzip() {
  echo "unzip must not be called when it is missing" >&2
  exit 1
}
check_zip_tools "without unzip"

echo "zip tools tests passed"
