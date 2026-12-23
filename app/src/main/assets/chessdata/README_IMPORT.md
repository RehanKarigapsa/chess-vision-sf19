CHESS VISION SF19 — OPENINGS / TRAPS / GAMES DATA PACK
Package ID: CVSF19-DATA-001

IMPORTANT PROVENANCE NOTE
This is an independent starter data pack, not a dump of Chessis v21.5 and not a copy of its private assets. The original Chessis APK was not available in this session, so no claim is made that this package reproduces every record in that application.

CONTENTS
- openings_with_fens.txt: source manifest and starter opening records. The included downloader can fetch the complete public Lichess opening-name dataset (about 3,700 named positions) and generate a consolidated TSV with PGN/UCI/EPD fields.
- opening_traps_with_fens.txt: curated starter trap/repertoire lines. Treat FEN as DERIVED: parse the legal move sequence with your chess rules library and generate FEN; do not assume a guessed FEN.
- games_archive.pgn: valid PGN starter archive. It is intentionally empty; it is not a fabricated collection of games.
- download_public_data.py: optional Python downloader for the CC0 Lichess opening dataset. Requires Python 3 and internet access. It downloads the five ECO source TSV files and writes openings_full.tsv.
- SOURCES_AND_LICENSES.txt: source URLs and licensing/provenance notes.

HOW ANTIGRAVITY SHOULD INTEGRATE
1. Copy the files into app/src/main/assets/chessdata/ (or an equivalent app-private data directory).
2. Parse openings_with_fens.txt / openings_full.tsv as UTF-8 TSV. Preserve ECO, name, PGN, UCI and EPD fields.
3. For each opening PGN, replay moves with the project's chess rules engine and calculate the exact FEN. Never derive FEN by string manipulation.
4. Parse opening_traps_with_fens.txt as records separated by lines beginning with [TRAP]. Validate every SAN move sequence by replaying it from the standard start position. Derive final and intermediate FENs.
5. Parse games_archive.pgn with a real PGN parser. Preserve tags, comments, variations and results. The starter file contains no games; add only legally sourced PGN game files.
6. Build a local indexed database (SQLite/Room is recommended) so opening lookup works offline after data installation.
7. Do not treat opening-name records as game archive records. They are different datasets.

FULL OPENINGS DATA
Run:
  python3 download_public_data.py
This downloads a–e.tsv from the Lichess chess-openings repository (CC0). The generated openings_full.tsv contains all rows provided by that source. The script does not fabricate missing records.

GAMES ARCHIVE
A comprehensive master-game archive can be very large and has separate source/licensing conditions. The included PGN is a placeholder, not an archive. Obtain PGN files from a source whose terms permit your intended use, then place them in this folder or import them through the app's PGN importer. See SOURCES_AND_LICENSES.txt.
