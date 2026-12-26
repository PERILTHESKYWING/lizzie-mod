#!/bin/sh
# Makes mobile/web/logic: Lizzie's training tools as JavaScript, their words, and the pictures and fonts they use.
# The tools are the desktop's own classes, listed in sources.txt. What they need of the desktop's window
# (java.awt, javax.swing) comes from src/page, which does the same with the elements of a web page; other
# classes in src stand in for parts of Lizzie the phone has in its own way.
set -e
cd "$(dirname "$0")"
OUT=../web/logic
DESKTOP=../../src/main
SOURCES=target/sources
mkdir -p "$OUT"
if [ "$1" != "--words" ]; then
  rm -rf "$SOURCES"
  while read -r name; do
    mkdir -p "$(dirname "$SOURCES/featurecat/lizzie/$name")"
    cp "$DESKTOP/java/featurecat/lizzie/$name.java" "$SOURCES/featurecat/lizzie/$name.java"
  done < sources.txt
  cp -R src/. "$SOURCES"
  find "$SOURCES/featurecat" -name '*.java' -exec sed -i -e 's/\bjavax\.swing\./page.swing./g' \
    -e 's/\bjava\.awt\./page.awt./g' -e 's/\bjavax\.imageio\./page.imageio./g' -e 's/\bjavax\.accessibility\./page.accessibility./g' \
    -e 's/StudyUi\.class\.getResourceAsStream("\/fonts\/" + name)/Font.file(name)/' \
    -e 's/\bFiles\.readString(/featurecat.lizzie.phoneapp.Packed.read(/' \
    -e 's/\bFiles\.createDirectories(/featurecat.lizzie.phoneapp.Packed.folders(/' \
    -e 's/\bLocalDate\.ofInstant(/featurecat.lizzie.phoneapp.Packed.day(/' \
    -e 's/\bCollections\.unmodifiableNavigableMap(/featurecat.lizzie.phoneapp.Packed.fixed(/' \
    -e 's/\bLocale\.forLanguageTag(/new Locale(/' \
    -e 's/[A-Za-z0-9]*\.class\.getResourceAsStream(/featurecat.lizzie.phoneapp.Packed.open(/' {} +
  sed -i 's/gaps\.put(part, gap)/gaps.put(part, page.awt.Screen.gap(gap))/' "$SOURCES/featurecat/lizzie/gui/StudyColumn.java"
  # the phone lays out the pages of Progress in its own way, from the desktop's own parts
  find "$SOURCES/featurecat/lizzie/gui" -name 'Progress*.java' -exec sed -i -e 's/\bprivate //' \
    -e 's/^final class/class/' -e 's/ProgressStyle\.PAD\b/ProgressPage.PAD/g' {} +
  mvn -B -q ${MVN_ARGS:-} process-classes
fi
node words.mjs "$DESKTOP/resources/l10n/DisplayStrings_en_US.properties" "$OUT/words.js"
cp -R "$DESKTOP/resources/practice" "$OUT"
mkdir -p "$OUT/models/strength"
cp "$DESKTOP"/resources/models/strength/xgboost20tun_*.json "$OUT/models/strength"
cp "$DESKTOP/resources/assets/grill-me/misty-pines.jpg" "$DESKTOP"/resources/fonts/AlegreyaSans-*.ttf \
  "$DESKTOP"/resources/fonts/BarlowSemiCondensed-*.ttf "$OUT"
mkdir -p "$OUT/progress"
cp "$DESKTOP"/resources/assets/progress/* "$OUT/progress"
cp "$DESKTOP/resources/fonts/YujiSyuku-Plates.ttf" "$DESKTOP/resources/fonts/MaShanZheng-Names.ttf" "$OUT"
