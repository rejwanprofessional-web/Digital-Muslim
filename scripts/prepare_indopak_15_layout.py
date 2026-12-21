#!/usr/bin/env python3
"""Validate QUL's Qudratullah 15-line layout against the bundled DigitalKhatt word stream.

The layout uses global word IDs. We only emit a renderable asset if the bundled
IndoPak stream has an exact one-to-one word sequence; otherwise stop rather
than silently assigning incorrect Quran words to printed lines.
"""
import argparse
import json
import sqlite3
from pathlib import Path

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--database", required=True)
    ap.add_argument("--quran", required=True)
    ap.add_argument("--output", required=True)
    args = ap.parse_args()

    root = json.loads(Path(args.quran).read_text(encoding="utf-8"))
    tokens = []
    verse_keys = []
    for surah in range(1, 115):
        for verse in root[str(surah)]:
            key = f'{verse["chapter"]}:{verse["verse"]}'
            words = verse["text"].split()
            tokens.extend(words)
            verse_keys.extend([key] * len(words))

    db = sqlite3.connect(args.database)
    db.row_factory = sqlite3.Row
    tables = {r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    if "pages" not in tables or "info" not in tables:
        raise SystemExit(f"Unexpected layout database tables: {sorted(tables)}")

    info = dict(db.execute("SELECT * FROM info").fetchone())
    rows = [dict(r) for r in db.execute(
        "SELECT page_number,line_number,line_type,is_centered,first_word_id,last_word_id,surah_number "
        "FROM pages ORDER BY page_number,line_number"
    )]
    page_count = info.get("number_of_pages")
    line_count = info.get("lines_per_page")
    max_word_id = max((r["last_word_id"] or 0) for r in rows)
    ayah_lines = [r for r in rows if r["line_type"] == "ayah"]

    print(f"Layout: {info}")
    print(f"Pages={page_count}; rows={len(rows)}; ayah_lines={len(ayah_lines)}")
    print(f"DigitalKhatt whitespace tokens={len(tokens)}; layout max_word_id={max_word_id}")

    if page_count != 610 or line_count != 15:
        raise SystemExit("Unexpected page count or line count; expected Qudratullah 610 x 15.")
    if max_word_id != len(tokens):
        raise SystemExit(
            "Word-ID mismatch. Do not render with this pairing. "
            f"Layout expects {max_word_id} words but DigitalKhatt data has {len(tokens)}."
        )

    pages = {}
    used = []
    for row in rows:
        page = str(row["page_number"])
        line = {
            "number": row["line_number"],
            "type": row["line_type"],
            "centered": bool(row["is_centered"]),
        }
        if row["line_type"] == "ayah":
            first_id, last_id = row["first_word_id"], row["last_word_id"]
            if not first_id or not last_id or first_id > last_id:
                raise SystemExit(f"Invalid word range on page {page}, line {row['line_number']}")
            line["text"] = tokens[first_id - 1:last_id]
            line["firstWordId"] = first_id
            line["lastWordId"] = last_id
            used.append((first_id, last_id))
        elif row["line_type"] == "surah_name":
            line["surah"] = row["surah_number"]
        elif row["line_type"] != "basmallah":
            raise SystemExit(f"Unknown line type: {row['line_type']}")
        pages.setdefault(page, []).append(line)

    cursor = 1
    for first_id, last_id in sorted(used):
        if first_id != cursor:
            raise SystemExit(f"Word range gap/overlap at word {cursor}; next line starts {first_id}")
        cursor = last_id + 1
    if cursor != len(tokens) + 1:
        raise SystemExit(f"Layout ends at word {cursor - 1}; expected {len(tokens)}")

    for page, lines in pages.items():
        numbers = [x["number"] for x in lines]
        if numbers != list(range(1, len(lines) + 1)) or len(lines) > 15:
            raise SystemExit(f"Invalid line numbering on page {page}: {numbers}")

    output = {"layout": info, "pages": pages}
    Path(args.output).write_text(json.dumps(output, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"VALID: wrote {len(pages)} pages to {args.output}")

if __name__ == "__main__":
    main()
