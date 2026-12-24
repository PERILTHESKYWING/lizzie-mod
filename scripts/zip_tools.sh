#!/usr/bin/env bash

# Checks and unpacks zip files for the packaging scripts. GitHub's Windows machines stopped shipping
# `unzip` in December 2026, so Python does the same work where the command is missing. (Python does
# not restore Unix file modes, which only matters where `unzip` exists anyway.)

_zip_python() {
  local candidate
  for candidate in "${PYTHON_BIN:-}" python3 python; do
    if [[ -n "$candidate" ]] && command -v "$candidate" >/dev/null 2>&1; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done
  return 1
}

require_zip_tool() {
  if ! command -v unzip >/dev/null 2>&1 && ! _zip_python >/dev/null; then
    echo "Missing required command: unzip (or Python)"
    exit 1
  fi
}

# Succeeds when every file in the archive can be read and matches its checksum.
zip_is_intact() {
  local archive="$1"
  if command -v unzip >/dev/null 2>&1; then
    unzip -tqq "$archive" >/dev/null 2>&1
    return
  fi
  "$(_zip_python)" -c '
import sys, zipfile

try:
    with zipfile.ZipFile(sys.argv[1]) as archive:
        sys.exit(1 if archive.testzip() else 0)
except (OSError, zipfile.BadZipFile):
    sys.exit(1)
' "$archive"
}

zip_extract() {
  local archive="$1"
  local out_dir="$2"
  if command -v unzip >/dev/null 2>&1; then
    unzip -qo "$archive" -d "$out_dir"
    return
  fi
  "$(_zip_python)" -c '
import sys, zipfile

with zipfile.ZipFile(sys.argv[1]) as archive:
    archive.extractall(sys.argv[2])
' "$archive" "$out_dir"
}
