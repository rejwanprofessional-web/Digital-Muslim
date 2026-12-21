#!/usr/bin/env bash
set -euo pipefail
mkdir -p app/src/main/assets
DB="build/qudratullah-indopak-15-lines.db"
mkdir -p build
curl --fail --location --silent --show-error \
  "https://raw.githubusercontent.com/zeeyado/quran-ebook/bdde65b4d19131983e62d854ce40e8b81424ad7f/data/qudratullah-indopak-15-lines.db" \
  --output "$DB"
echo "Downloaded Qudratullah layout database checksum:"
md5sum "$DB"
python3 scripts/prepare_indopak_15_layout.py \
  --database "$DB" \
  --quran app/src/main/assets/quran-indopak.json \
  --output app/src/main/assets/quran-indopak-15-layout.json
