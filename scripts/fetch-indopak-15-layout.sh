#!/usr/bin/env bash
set -euo pipefail
mkdir -p app/src/main/assets
DB="build/qudratullah-indopak-15-lines.db"
mkdir -p build
curl --fail --location --silent --show-error \
  "https://raw.githubusercontent.com/zeeyado/quran-ebook/bdde65b4d19131983e62d854ce40e8b81424ad7f/data/qudratullah-indopak-15-lines.db" \
  --output "$DB"
echo "3e1bf69bd0db9fd479ad15f2f5e0d508  $DB" | md5sum --check -
python3 scripts/prepare_indopak_15_layout.py \
  --database "$DB" \
  --quran app/src/main/assets/quran-indopak.json \
  --output app/src/main/assets/quran-indopak-15-layout.json
