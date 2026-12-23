package com.chessvision.sf19;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Offline SQLite Chess Data Repository (CVSF19-DATA-001).
 * Imports and validates:
 * - openings_full.tsv / openings_with_fens.txt (ECO, Name, PGN -> legal SAN replay -> UCI, FEN, EPD)
 * - opening_traps_with_fens.txt ([TRAP] records -> legal SAN replay -> intermediate & final FENs)
 * - games_archive.pgn (real PGN parser, duplicate detection, skips empty starter records)
 */
public class ChessDataRepository extends SQLiteOpenHelper {

    public static class OpeningRecord {
        public String eco;
        public String name;
        public String pgn;
        public String uci;
        public String fen;
        public String epd;
    }

    public static class TrapRecord {
        public String id;
        public String name;
        public String eco;
        public String sideToMove;
        public String movesSan;
        public String movesUci;
        public List<String> intermediateFens = new ArrayList<>();
        public String finalFen;
        public String note;
        public boolean isForcedMate;
    }

    public static class ArchiveGameRecord {
        public long rowId;
        public String hash;
        public String event;
        public String white;
        public String black;
        public String date;
        public String result;
        public String pgn;
        public int moveCount;
    }

    public static class ImportStats {
        public int imported;
        public int duplicates;
        public int skippedEmpty;
    }

    private static final String DB_NAME = "chess_data_v1.db";
    private static final int DB_VERSION = 1;

    private final Context context;
    private final List<String> validationLogs = new ArrayList<>();

    public ChessDataRepository(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        this.context = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS openings (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "eco TEXT NOT NULL," +
                "name TEXT NOT NULL," +
                "pgn TEXT NOT NULL," +
                "uci TEXT NOT NULL," +
                "fen TEXT NOT NULL," +
                "epd TEXT NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_openings_eco ON openings(eco)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_openings_name ON openings(name)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_openings_epd ON openings(epd)");

        db.execSQL("CREATE TABLE IF NOT EXISTS traps (" +
                "id TEXT PRIMARY KEY," +
                "name TEXT NOT NULL," +
                "eco TEXT NOT NULL," +
                "side_to_move TEXT NOT NULL," +
                "moves_san TEXT NOT NULL," +
                "moves_uci TEXT NOT NULL," +
                "intermediate_fens TEXT NOT NULL," +
                "final_fen TEXT NOT NULL," +
                "note TEXT NOT NULL," +
                "is_forced_mate INTEGER NOT NULL DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS archive_games (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "hash TEXT UNIQUE NOT NULL," +
                "event TEXT NOT NULL," +
                "white TEXT NOT NULL," +
                "black TEXT NOT NULL," +
                "date TEXT NOT NULL," +
                "result TEXT NOT NULL," +
                "pgn TEXT NOT NULL," +
                "move_count INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS openings");
        db.execSQL("DROP TABLE IF EXISTS traps");
        db.execSQL("DROP TABLE IF EXISTS archive_games");
        onCreate(db);
    }

    public List<String> getValidationLogs() {
        return new ArrayList<>(validationLogs);
    }

    public synchronized void ensureInitialized() {
        SQLiteDatabase db = getWritableDatabase();
        long openCount = countTable(db, "openings");
        long trapCount = countTable(db, "traps");
        if (openCount > 0 && trapCount > 0) return;

        validationLogs.clear();
        if (openCount == 0) {
            String tsv = readAssetOptional("chessdata/openings_full.tsv");
            if (tsv == null || tsv.trim().isEmpty()) {
                tsv = readAssetOptional("chessdata/openings_with_fens.txt");
            }
            if (tsv != null) {
                List<OpeningRecord> records = parseOpeningsTsv(tsv, validationLogs);
                db.beginTransaction();
                try {
                    for (OpeningRecord r : records) {
                        ContentValues cv = new ContentValues();
                        cv.put("eco", r.eco);
                        cv.put("name", r.name);
                        cv.put("pgn", r.pgn);
                        cv.put("uci", r.uci);
                        cv.put("fen", r.fen);
                        cv.put("epd", r.epd);
                        db.insert("openings", null, cv);
                    }
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }
        }

        if (trapCount == 0) {
            String trapsTxt = readAssetOptional("chessdata/opening_traps_with_fens.txt");
            if (trapsTxt != null) {
                List<TrapRecord> traps = parseTrapsText(trapsTxt, validationLogs);
                db.beginTransaction();
                try {
                    for (TrapRecord t : traps) {
                        ContentValues cv = new ContentValues();
                        cv.put("id", t.id);
                        cv.put("name", t.name);
                        cv.put("eco", t.eco);
                        cv.put("side_to_move", t.sideToMove);
                        cv.put("moves_san", t.movesSan);
                        cv.put("moves_uci", t.movesUci);
                        cv.put("intermediate_fens", joinStrings(t.intermediateFens, "\n"));
                        cv.put("final_fen", t.finalFen);
                        cv.put("note", t.note);
                        cv.put("is_forced_mate", t.isForcedMate ? 1 : 0);
                        db.insertWithOnConflict("traps", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                    }
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }
        }

        // Import starter games_archive.pgn (empty starter -> 0 rows imported, no fake records)
        String starterPgn = readAssetOptional("chessdata/games_archive.pgn");
        if (starterPgn != null && countTable(db, "archive_games") == 0) {
            importPgnIntoArchive(starterPgn);
        }
    }

    public List<OpeningRecord> searchOpenings(String query, int limit) {
        ensureInitialized();
        SQLiteDatabase db = getReadableDatabase();
        List<OpeningRecord> out = new ArrayList<>();
        String q = query == null ? "" : query.trim();
        Cursor c;
        if (q.isEmpty()) {
            c = db.rawQuery("SELECT eco, name, pgn, uci, fen, epd FROM openings LIMIT ?",
                    new String[]{String.valueOf(limit)});
        } else {
            String like = "%" + q + "%";
            c = db.rawQuery("SELECT eco, name, pgn, uci, fen, epd FROM openings " +
                            "WHERE eco LIKE ? OR name LIKE ? OR pgn LIKE ? OR fen LIKE ? LIMIT ?",
                    new String[]{like, like, like, like, String.valueOf(limit)});
        }
        try {
            while (c.moveToNext()) {
                OpeningRecord r = new OpeningRecord();
                r.eco = c.getString(0);
                r.name = c.getString(1);
                r.pgn = c.getString(2);
                r.uci = c.getString(3);
                r.fen = c.getString(4);
                r.epd = c.getString(5);
                out.add(r);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public OpeningRecord lookupOpeningByFen(String fen) {
        if (fen == null || fen.trim().isEmpty()) return null;
        ensureInitialized();
        String epd = fenToEpd(fen);
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery("SELECT eco, name, pgn, uci, fen, epd FROM openings WHERE epd = ? LIMIT 1",
                new String[]{epd});
        try {
            if (c.moveToFirst()) {
                OpeningRecord r = new OpeningRecord();
                r.eco = c.getString(0);
                r.name = c.getString(1);
                r.pgn = c.getString(2);
                r.uci = c.getString(3);
                r.fen = c.getString(4);
                r.epd = c.getString(5);
                return r;
            }
        } finally {
            c.close();
        }
        return null;
    }

    public List<TrapRecord> getAllTraps() {
        ensureInitialized();
        SQLiteDatabase db = getReadableDatabase();
        List<TrapRecord> out = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT id, name, eco, side_to_move, moves_san, moves_uci, intermediate_fens, final_fen, note, is_forced_mate FROM traps ORDER BY id", null);
        try {
            while (c.moveToNext()) {
                TrapRecord t = new TrapRecord();
                t.id = c.getString(0);
                t.name = c.getString(1);
                t.eco = c.getString(2);
                t.sideToMove = c.getString(3);
                t.movesSan = c.getString(4);
                t.movesUci = c.getString(5);
                String fens = c.getString(6);
                if (fens != null && !fens.isEmpty()) {
                    for (String f : fens.split("\n")) {
                        if (!f.trim().isEmpty()) t.intermediateFens.add(f.trim());
                    }
                }
                t.finalFen = c.getString(7);
                t.note = c.getString(8);
                t.isForcedMate = c.getInt(9) == 1;
                out.add(t);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public List<ArchiveGameRecord> getArchiveGames() {
        ensureInitialized();
        SQLiteDatabase db = getReadableDatabase();
        List<ArchiveGameRecord> out = new ArrayList<>();
        Cursor c = db.rawQuery("SELECT id, hash, event, white, black, date, result, pgn, move_count FROM archive_games ORDER BY id DESC", null);
        try {
            while (c.moveToNext()) {
                ArchiveGameRecord g = new ArchiveGameRecord();
                g.rowId = c.getLong(0);
                g.hash = c.getString(1);
                g.event = c.getString(2);
                g.white = c.getString(3);
                g.black = c.getString(4);
                g.date = c.getString(5);
                g.result = c.getString(6);
                g.pgn = c.getString(7);
                g.moveCount = c.getInt(8);
                out.add(g);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public ImportStats importPgnIntoArchive(String pgnText) {
        SQLiteDatabase db = getWritableDatabase();
        Set<String> existingHashes = new HashSet<>();
        Cursor c = db.rawQuery("SELECT hash FROM archive_games", null);
        try {
            while (c.moveToNext()) existingHashes.add(c.getString(0));
        } finally {
            c.close();
        }

        ImportStats stats = new ImportStats();
        List<ArchiveGameRecord> parsed = parsePgnArchive(pgnText, existingHashes, stats, validationLogs);
        db.beginTransaction();
        try {
            for (ArchiveGameRecord g : parsed) {
                ContentValues cv = new ContentValues();
                cv.put("hash", g.hash);
                cv.put("event", g.event);
                cv.put("white", g.white);
                cv.put("black", g.black);
                cv.put("date", g.date);
                cv.put("result", g.result);
                cv.put("pgn", g.pgn);
                cv.put("move_count", g.moveCount);
                long row = db.insertWithOnConflict("archive_games", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                if (row != -1) stats.imported++;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return stats;
    }

    public String getSourcesAndLicensesText() {
        String txt = readAssetOptional("chessdata/SOURCES_AND_LICENSES.txt");
        return txt != null ? txt : "No SOURCES_AND_LICENSES.txt found.";
    }

    // ==================== PURE-JAVA PARSERS & REPLAY VALIDATORS ====================

    public static List<OpeningRecord> parseOpeningsTsv(String tsvText, List<String> invalidLog) {
        List<OpeningRecord> out = new ArrayList<>();
        if (tsvText == null) return out;
        String[] lines = tsvText.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String raw = lines[i].trim();
            if (raw.isEmpty() || raw.startsWith("#")) continue;
            if (i == 0 && raw.toLowerCase(Locale.US).startsWith("eco\tname\tpgn")) continue;
            OpeningRecord rec = parseOpeningTsvLine(raw, i + 1, invalidLog);
            if (rec != null) out.add(rec);
        }
        return out;
    }

    public static OpeningRecord parseOpeningTsvLine(String line, int lineNum, List<String> invalidLog) {
        String[] cols = line.split("\t");
        if (cols.length < 3) {
            if (invalidLog != null) invalidLog.add("Opening line " + lineNum + ": fewer than 3 TSV columns");
            return null;
        }
        String eco = cols[0].trim();
        String name = cols[1].trim();
        String pgn = cols[2].trim();
        if (eco.isEmpty() || name.isEmpty() || pgn.isEmpty()) {
            if (invalidLog != null) invalidLog.add("Opening line " + lineNum + ": empty required field");
            return null;
        }

        ChessGame g = new ChessGame();
        if (!replaySanMovesStrict(pgn, g) || g.getUciHistory().isEmpty()) {
            if (invalidLog != null) invalidLog.add("Opening line " + lineNum + " (" + eco + " " + name + "): illegal/unparseable PGN");
            return null;
        }

        OpeningRecord rec = new OpeningRecord();
        rec.eco = eco;
        rec.name = name;
        rec.pgn = pgn;
        rec.uci = joinStrings(g.getUciHistory(), " ");
        rec.fen = g.getFen();
        rec.epd = fenToEpd(rec.fen);
        return rec;
    }

    public static List<TrapRecord> parseTrapsText(String text, List<String> invalidLog) {
        List<TrapRecord> out = new ArrayList<>();
        if (text == null) return out;
        StringBuilder cleaned = new StringBuilder();
        for (String line : text.split("\\r?\\n")) {
            if (!line.trim().startsWith("#")) cleaned.append(line).append('\n');
        }
        String[] blocks = cleaned.toString().split("(?=\\[TRAP\\])");
        for (String block : blocks) {
            String trimmed = block.trim();
            if (!trimmed.startsWith("[TRAP]")) continue;

            TrapRecord t = new TrapRecord();
            t.id = "";
            t.name = "";
            t.eco = "";
            t.sideToMove = "White";
            t.movesSan = "";
            t.note = "";

            for (String line : trimmed.split("\\r?\\n")) {
                String l = line.trim();
                if (l.startsWith("ID:")) t.id = l.substring(3).trim();
                else if (l.startsWith("NAME:")) t.name = l.substring(5).trim();
                else if (l.startsWith("ECO:")) t.eco = l.substring(4).trim();
                else if (l.startsWith("SIDE_TO_MOVE:")) t.sideToMove = l.substring(13).trim();
                else if (l.startsWith("MOVES:")) t.movesSan = l.substring(6).trim();
                else if (l.startsWith("NOTE:")) t.note = l.substring(5).trim();
            }

            if (t.id.isEmpty() || t.movesSan.isEmpty()) {
                if (invalidLog != null) invalidLog.add("Trap missing ID or MOVES");
                continue;
            }

            ChessGame g = new ChessGame();
            if (!replaySanMovesStrict(t.movesSan, g) || g.getUciHistory().isEmpty()) {
                if (invalidLog != null) invalidLog.add("Trap " + t.id + " (" + t.name + "): illegal SAN move sequence");
                continue;
            }

            // Derive intermediate FENs by replaying UCI moves cleanly from start position
            ChessGame replay = new ChessGame();
            for (String uci : g.getUciHistory()) {
                replay.makeUciMove(uci);
                t.intermediateFens.add(replay.getFen());
            }
            t.movesUci = joinStrings(g.getUciHistory(), " ");
            t.finalFen = replay.getFen();
            t.isForcedMate = replay.isCheckmate();
            out.add(t);
        }
        return out;
    }

    public static boolean replaySanMovesStrict(String moveText, ChessGame g) {
        if (moveText == null || moveText.trim().isEmpty()) return false;
        String cleaned = moveText
                .replaceAll("\\{[^}]*\\}", " ")
                .replaceAll(";[^\\n]*", " ")
                .replaceAll("\\([^)]*\\)", " ")
                .trim();
        String[] tokens = cleaned.split("\\s+");
        for (String tok : tokens) {
            if (tok.isEmpty()) continue;
            if (tok.matches("\\d+\\.+")) continue;
            if (tok.equals("1-0") || tok.equals("0-1") || tok.equals("1/2-1/2") || tok.equals("*")) continue;
            if (tok.matches("\\$\\d+")) continue;
            tok = tok.replaceAll("[!?]+$", "");
            if (tok.isEmpty()) continue;
            if (!g.makeSanMove(tok)) {
                return false;
            }
        }
        return !g.getUciHistory().isEmpty();
    }

    public static List<ArchiveGameRecord> parsePgnArchive(
            String pgnText,
            Set<String> existingHashes,
            ImportStats stats,
            List<String> invalidLog) {
        List<ArchiveGameRecord> out = new ArrayList<>();
        if (pgnText == null || pgnText.trim().isEmpty()) return out;

        List<String> blocks = ChessGame.splitPgnGames(pgnText);
        for (int i = 0; i < blocks.size(); i++) {
            String block = blocks.get(i);
            ChessGame g = new ChessGame();
            if (!g.loadPgn(block)) {
                if (invalidLog != null) invalidLog.add("PGN game #" + (i + 1) + ": invalid PGN");
                continue;
            }
            if (g.getUciHistory().isEmpty()) {
                if (stats != null) stats.skippedEmpty++;
                continue; // Do not import empty starter placeholder as a game record
            }

            String uciJoined = joinStrings(g.getUciHistory(), " ");
            String hash = sha256(g.getHeaderEvent() + "|" + g.getHeaderWhite() + "|" + g.getHeaderBlack() + "|" + uciJoined);
            if (existingHashes != null && existingHashes.contains(hash)) {
                if (stats != null) stats.duplicates++;
                continue;
            }
            if (existingHashes != null) existingHashes.add(hash);

            ArchiveGameRecord rec = new ArchiveGameRecord();
            rec.hash = hash;
            rec.event = g.getHeaderEvent();
            rec.white = g.getHeaderWhite();
            rec.black = g.getHeaderBlack();
            rec.date = extractTag(block, "Date");
            rec.result = g.getGameResult();
            rec.pgn = block;
            rec.moveCount = g.getUciHistory().size();
            out.add(rec);
        }
        return out;
    }

    public static String fenToEpd(String fen) {
        if (fen == null) return "";
        String[] parts = fen.trim().split("\\s+");
        if (parts.length >= 4) {
            return parts[0] + " " + parts[1] + " " + parts[2] + " " + parts[3];
        }
        return fen.trim();
    }

    private static String extractTag(String pgn, String tagName) {
        String prefix = "[" + tagName + " \"";
        int idx = pgn.indexOf(prefix);
        if (idx < 0) return "";
        int end = pgn.indexOf("\"]", idx + prefix.length());
        return end > idx ? pgn.substring(idx + prefix.length(), end) : "";
    }

    private static String joinStrings(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    private static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : dig) hex.append(String.format(Locale.US, "%02x", b));
            return hex.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }

    private static long countTable(SQLiteDatabase db, String table) {
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + table, null);
        try {
            return c.moveToFirst() ? c.getLong(0) : 0;
        } finally {
            c.close();
        }
    }

    private String readAssetOptional(String assetPath) {
        try (InputStream is = context.getAssets().open(assetPath);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
