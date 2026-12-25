#!/bin/sh
# Reads names of changed files, from the root of the repository, and succeeds when one of them goes into the phone app.
cd "$(dirname "$0")"
CHANGED=$(cat)
echo "$CHANGED" | grep -E '^(mobile/|\.github/workflows/mobile-app\.yml$|src/main/resources/(l10n/DisplayStrings_en_US\.|fonts/|practice/|models/strength/|assets/grill-me/|assets/progress/))' \
  || echo "$CHANGED" | sed -n 's#^src/main/java/featurecat/lizzie/\(.*\)\.java$#\1#p' | grep -xF -f sources.txt
