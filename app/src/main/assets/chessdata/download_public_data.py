#!/usr/bin/env python3
"""Download the CC0 Lichess chess-openings source TSVs and combine them.

Usage: python3 download_public_data.py
Requires: Python 3.9+, internet access. No third-party packages required.
"""
from pathlib import Path
from urllib.request import urlopen

BASE = "https://raw.githubusercontent.com/lichess-org/chess-openings/master/"
FILES = ["a.tsv", "b.tsv", "c.tsv", "d.tsv", "e.tsv"]
OUT = Path(__file__).resolve().parent
rows = []
for filename in FILES:
    url = BASE + filename
    print(f"Downloading {url}")
    with urlopen(url, timeout=60) as response:
        data = response.read().decode("utf-8-sig")
    target = OUT / filename
    target.write_text(data, encoding="utf-8")
    rows.append(data.rstrip())
    print(f"  saved {target.name}: {len(data.splitlines())} lines")
combined = "\n".join(rows) + "\n"
(OUT / "openings_full.tsv").write_text(combined, encoding="utf-8")
print(f"Wrote openings_full.tsv ({len(combined.splitlines())} lines)")
print("Source license: CC0 as stated by lichess-org/chess-openings.")
