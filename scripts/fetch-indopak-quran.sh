#!/usr/bin/env bash
set -euo pipefail

ASSET_DIR="app/src/main/assets"
FONT_DIR="app/src/main/res/font"
LICENSE_DIR="app/src/main/assets/font_licenses"
mkdir -p "$ASSET_DIR" "$FONT_DIR" "$LICENSE_DIR"

# Pinned DigitalKhatt IndoPak text (MIT) and its matching font (SIL OFL 1.1).
curl --fail --location --silent --show-error \
  "https://raw.githubusercontent.com/ousmaan/quran-dataset/b197d1ba6711767490c627065c01868f8eb488c7/data/digitalkhatt/quran.json" \
  --output "$ASSET_DIR/quran-indopak.json"
echo "cd4901ed2b9d47038379a3b0e81e767988663ee6d4516a9832eb98335927b85d  $ASSET_DIR/quran-indopak.json" | sha256sum --check -

curl --fail --location --silent --show-error \
  "https://raw.githubusercontent.com/DigitalKhatt/digitalkhatt-js/17ea160e96c4d7cc35a126963868209ee09516e1/apps/site-angular/src/assets/fonts/coretext/DigitalKhattIndoPak.ttf" \
  --output "$FONT_DIR/digitalkhatt_indopak.ttf"
curl --fail --location --silent --show-error \
  "https://raw.githubusercontent.com/DigitalKhatt/digitalkhatt-js/17ea160e96c4d7cc35a126963868209ee09516e1/packages/wasm/assets/fonts/indopak/LICENSE" \
  --output "$LICENSE_DIR/DIGITALKHATT_INDOPAK_OFL.txt"
curl --fail --location --silent --show-error \\
  "https://raw.githubusercontent.com/DigitalKhatt/digitalkhatt-js/17ea160e96c4d7cc35a126963868209ee09516e1/LICENSE" \\
  --output "$ASSET_DIR/INDOPAK_TEXT_MIT_LICENSE.txt"

test -s "$ASSET_DIR/quran-indopak.json"
test -s "$FONT_DIR/digitalkhatt_indopak.ttf"
test -s "$LICENSE_DIR/DIGITALKHATT_INDOPAK_OFL.txt"
test -s "$ASSET_DIR/INDOPAK_TEXT_MIT_LICENSE.txt"
