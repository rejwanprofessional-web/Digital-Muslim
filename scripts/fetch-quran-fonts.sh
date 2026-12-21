#!/usr/bin/env bash
set -euo pipefail
FONT_REV="ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9"
FONT_DIR="app/src/main/res/font"
LICENSE_DIR="app/src/main/assets/font_licenses"
mkdir -p "$FONT_DIR" "$LICENSE_DIR"
curl --fail --location --silent --show-error "https://raw.githubusercontent.com/google/fonts/${FONT_REV}/ofl/amiri/Amiri-Regular.ttf" --output "$FONT_DIR/amiri_regular.ttf"
curl --fail --location --silent --show-error "https://raw.githubusercontent.com/google/fonts/${FONT_REV}/ofl/amiri/OFL.txt" --output "$LICENSE_DIR/AMIRI_OFL.txt"
curl --fail --location --silent --show-error "https://raw.githubusercontent.com/google/fonts/${FONT_REV}/ofl/scheherazadenew/ScheherazadeNew-Regular.ttf" --output "$FONT_DIR/scheherazade_new_regular.ttf"
curl --fail --location --silent --show-error "https://raw.githubusercontent.com/google/fonts/${FONT_REV}/ofl/scheherazadenew/OFL.txt" --output "$LICENSE_DIR/SCHEHERAZADE_NEW_OFL.txt"
test -s "$FONT_DIR/amiri_regular.ttf"
test -s "$FONT_DIR/scheherazade_new_regular.ttf"
test -s "$LICENSE_DIR/AMIRI_OFL.txt"
test -s "$LICENSE_DIR/SCHEHERAZADE_NEW_OFL.txt"
