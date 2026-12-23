# Chess Vision SF19 — Build and Test Report (`CVSF19-RELEASE-002`)

## 1. Build Summary
- **Application**: Chess Vision SF19 (`com.chessvision.sf19`)
- **Version**: `2.2.0` (`versionCode 12`)
- **Supported Android Versions**: `minSdkVersion 26` (Android 8.0) to `targetSdkVersion 35` (Android 15)
- **Toolchain**: `aapt2` + `javac --release 17` + `d8` + `apksigner` (pure Android SDK, zero Gradle/AndroidX dependency conflicts)
- **Local Compile & DEX Result**: **PASSED** (`classes.dex` 235 KB, 0 compilation errors)
- **Release APK**: `ChessVision-v2.2.0.apk` (built with Stockfish 19 ARM64 `libstockfish.so` and signed with release keystore via GitHub Actions `.github/workflows/build-apk.yml`)

## 2. Implemented Features (v2.2.0 Expansion)
1. **Chess Core (`ChessGame.java`)**:
   - Standard chess rules + **Chess960 (Fischer Random)** (`startChess960(id)`, Shredder-FEN castling).
   - **Threefold repetition** detection integrated into `isGameOver()` and `getGameStatusText()`.
   - Multi-game PGN splitting (`splitPgnGames`), move comments (`setMoveComment`/`getMoveComment`), game headers, and `getUciHistory()`.
   - Advanced Board Editor setters (`setCastlingRights`, `setEnPassantSquare`, `setMoveCounters`).
2. **Engine System (`StockfishEngine.java`, `EngineManager.java`)**:
   - UCI `id name`, `nodes`, `nps`, `MultiPV`, `UCI_Chess960`, `movetime`, and `Skill Level` / `UCI_Elo`.
   - `EngineManager` verifying bundled `libstockfish.so` and user-imported custom UCI binaries (`canExecute()` check).
3. **Full Game Analysis (`GameAnalyzer.java`)**:
   - Added `FORCED` and `MISSED_WIN` move classifications alongside `BEST`, `EXCELLENT`, `GOOD`, `INACCURACY`, `MISTAKE`, `BLUNDER`.
   - Added `whiteAcpl` / `blackAcpl` and **Phase-Based Accuracy** (Opening, Middlegame, Endgame + `weakestPhase()`).
   - Engine-grounded **"Why Was This a Blunder?"** explanation generator and interactive **Mistake Retry** training.
4. **Interactive Board & Feedback (`ChessBoardView.java`, `SoundFeedbackManager.java`)**:
   - `ValueAnimator` piece move animation with configurable speed (`0–240 ms`).
   - Custom light/dark square color presets and `undoAnnotation()`.
   - Synthesized PCM `AudioTrack` chess sounds (`MOVE`, `CAPTURE`, `CHECK`, `CHECKMATE`, `ILLEGAL`) + haptic feedback.
5. **External Import, Libraries, Backup & Hardware (`ChessComClient.java`, `PositionLibrary.java`, `BackupManager.java`, `HardwareBoardManager.java`, `MainActivity.java`)**:
   - **Chess.com** public archive import + saved multi-username management for Lichess & Chess.com + `ACTION_VIEW` `.pgn` intent handling.
   - **Position Library** (save, search, open, delete named FENs).
   - **Engine-vs-Engine** match mode, **Photo / Camera** board recognition into Board Editor, **JSON Backup & Restore** with schema validation, and **Bluetooth Hardware Board** environment inspection boundary.

## 3. Automated Test Results
Executed `com.chessvision.sf19.TestRunner` on JVM 17 against compiled classes:
- **Total**: 25 tests | **Passed**: 25 | **Failed**: 0
  - `ChessGame` (15/15): Initial FEN, legal/illegal moves, undo, Fool's Mate checkmate, en passant, pawn promotion, threefold repetition, Chess960 `#518` & `#42`, multi-game PGN split, move comments & PGN export.
  - `StockfishEngine` (2/2): `parseUciInfoLine` (white `cp`/`nodes`/`nps`/`multipv`, black `mate` sign inversion).
  - `GameAnalyzer` (4/4): `FORCED`, `MISSED_WIN`, `BLUNDER` classifications, engine-grounded `buildExplanation()`.
  - `OpeningsBook`, `BotManager`, `PuzzleTrainer` (4/4): non-empty datasets, Italian Game identification, bot profiles, puzzles.

## 4. Known Limitations
- On-device UI, MediaProjection screen capture, camera capture, and native ARM64 `libstockfish.so` execution require an Android ARM64 device (verified via SDK compilation and CI packaging).
- `HardwareBoardManager` provides the Bluetooth permission/discovery boundary; commercial electronic board protocols (DGT/Millennium/Chessnut) are not claimed until tested with physical hardware.
- Chess.com / Lichess imports require internet access; all core analysis, review, opening, bot, and editor features operate offline.
