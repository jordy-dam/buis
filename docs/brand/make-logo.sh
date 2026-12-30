#!/usr/bin/env bash
# Turns the round BUIS logo (buis-logo-source.jpg: the ring logo on a flat dark square) into
# the logo, the launcher icon and the launcher banner. Needs ImageMagick and python3 with numpy. Re-run after replacing
# the source; if the ring moves, re-measure cx, cy, R in shine.py (the outer edge of the metal ring, in pixels).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BRAND="$ROOT/docs/brand"; RES="$ROOT/app/src/main/res"
SRC="$BRAND/buis-logo-source.jpg"
mkdir -p "$RES/drawable-xhdpi" "$RES/drawable-xxxhdpi"

# 1. The round logo, transparent outside so it sits on any screen: chrome and blue light over the source's letters.
#    The flat one from before 2026-12-30 is buis-logo-classic.png.
python3 "$BRAND/shine.py" "$SRC" "$BRAND/buis-logo.png"

# 2. Launcher icon (108dp): the round logo, xhdpi and xxxhdpi.
magick "$BRAND/buis-logo.png" -resize 216x216 "$RES/drawable-xhdpi/ic_buis.png"
magick "$BRAND/buis-logo.png" -resize 432x432 "$RES/drawable-xxxhdpi/ic_buis.png"

# 3. Banner (320x180dp): the round logo filling the height, on the app's dark with a breath of blue behind it.
magick -size 1280x720 radial-gradient:'#12233d'-'#090a0c' \
  \( "$BRAND/buis-logo.png" -resize 660x660 \) -gravity center -composite "$RES/drawable-xxxhdpi/banner.png"
magick "$RES/drawable-xxxhdpi/banner.png" -resize 640x360 "$RES/drawable-xhdpi/banner.png"
cp "$RES/drawable-xxxhdpi/banner.png" "$BRAND/buis-banner.png"

# 4. The intro shows it larger than an icon.
mkdir -p "$RES/drawable-nodpi"
cwebp -quiet -q 90 -resize 640 640 "$BRAND/buis-logo.png" -o "$RES/drawable-nodpi/intro_logo.webp"
echo "done: $BRAND/buis-logo.png, icon, banner, intro"
