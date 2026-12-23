package com.chessvision.sf19;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Comprehensive Opening Explorer: ECO classification, variations, traps,
 * win/draw/loss statistics, continuation suggestions, search, and custom lines.
 */
public final class OpeningsBook {

    private static final String KEY_CUSTOM_LINES = "custom_opening_lines";

    public static class Entry {
        public final String eco;
        public final String name;
        public final String movesUci;
        public final boolean isTrap;
        public final int whiteWinPct;
        public final int drawPct;
        public final int blackWinPct;

        public Entry(String eco, String name, String movesUci, boolean isTrap, int w, int d, int b) {
            this.eco = eco;
            this.name = name;
            this.movesUci = movesUci;
            this.isTrap = isTrap;
            this.whiteWinPct = w;
            this.drawPct = d;
            this.blackWinPct = b;
        }

        public String statsSummary() {
            return String.format(Locale.US, "W %d%% · D %d%% · B %d%%", whiteWinPct, drawPct, blackWinPct);
        }
    }

    public static final List<Entry> CATALOG = Arrays.asList(
            new Entry("A00", "Starting Position", "", false, 38, 32, 30),
            new Entry("B01", "Scandinavian Defense: Modern Variation", "e2e4 d7d5 e4d5 g8f6 d2d4 f6d5 c2c4", false, 41, 29, 30),
            new Entry("B20", "Sicilian Defense: Open", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3", false, 37, 30, 33),
            new Entry("B90", "Sicilian Defense: Najdorf", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6", false, 36, 31, 33),
            new Entry("B33", "Sicilian Defense: Sveshnikov", "e2e4 c7c5 g1f3 b8c6 d2d4 c5d4 f3d4 g8f6 b1c3 e7e5", false, 38, 32, 30),
            new Entry("C50", "Italian Game: Giuoco Piano", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3", false, 39, 33, 28),
            new Entry("C55", "Italian Game: Two Knights Defense", "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6", false, 40, 31, 29),
            new Entry("C60", "Ruy Lopez: Morphy Defense", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1", false, 40, 35, 25),
            new Entry("C65", "Ruy Lopez: Berlin Defense", "e2e4 e7e5 g1f3 b8c6 f1b5 g8f6", false, 35, 42, 23),
            new Entry("C00", "French Defense: Advance", "e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3", false, 39, 30, 31),
            new Entry("C11", "French Defense: Classical", "e2e4 e7e6 d2d4 d7d5 b1c3 g8f6", false, 41, 31, 28),
            new Entry("B12", "Caro-Kann Defense: Classical", "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5", false, 39, 34, 27),
            new Entry("B10", "Caro-Kann Defense: Advance", "e2e4 c7c6 d2d4 d7d5 e4e5 c8f5", false, 38, 32, 30),
            new Entry("D06", "Queen's Gambit Declined", "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c1g5", false, 41, 35, 24),
            new Entry("D10", "Slav Defense", "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6", false, 38, 36, 26),
            new Entry("D30", "London System", "d2d4 d7d5 c1f4 g8f6 e2e3 c7c5 c2c3", false, 39, 33, 28),
            new Entry("E60", "King's Indian Defense", "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6", false, 40, 28, 32),
            new Entry("E20", "Nimzo-Indian Defense", "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4", false, 36, 36, 28),
            new Entry("A10", "English Opening", "c2c4 e7e5 b1c3 g8f6 g2g3", false, 39, 34, 27),
            new Entry("C57", "Fried Liver Attack (Trap)", "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5 d7d5 e4d5 f6d5 g5f7", true, 58, 14, 28),
            new Entry("C42", "Stafford Gambit (Trap)", "e2e4 e7e5 g1f3 g8f6 f3e5 b8c6 e5c6 d7c6 d2d3 f8c5", true, 42, 12, 46),
            new Entry("C50", "Legal's Mate Trap", "e2e4 e7e5 g1f3 d7d6 f1c4 c8g4 b1c3 g7g6 f3e5 g4d1 c4f7 e8e7 c3d5", true, 72, 6, 22),
            new Entry("D00", "Englund Gambit Trap", "d2d4 e7e5 d4e5 b8c6 g1f3 d8e7 c1f4 e7b4 f4d2 b4b2", true, 46, 12, 42),
            new Entry("C50", "Blackburne Shilling Gambit (Trap)", "e2e4 e7e5 g1f3 b8c6 f1c4 c6d4 f3e5 d8g5 e5f7 g5g2", true, 45, 10, 45),
            new Entry("A45", "Trompowsky Attack", "d2d4 g8f6 c1g5", false, 40, 31, 29)
    );

    private OpeningsBook() {}

    public static String identify(List<String> playedUci) {
        Entry e = matchEntry(playedUci, null);
        return e != null ? (e.eco + ": " + e.name) : "Custom Position";
    }

    public static Entry matchEntry(List<String> playedUci, SharedPreferences prefs) {
        if (playedUci == null || playedUci.isEmpty()) return CATALOG.get(0);
        String seq = join(playedUci);
        List<Entry> all = getAllEntries(prefs);
        Entry best = null;
        int bestLen = -1;
        for (Entry e : all) {
            if (e.movesUci.isEmpty()) continue;
            if (seq.startsWith(e.movesUci) || e.movesUci.startsWith(seq)) {
                int overlap = Math.min(seq.length(), e.movesUci.length());
                if (overlap > bestLen) {
                    bestLen = overlap;
                    best = e;
                }
            }
        }
        return best;
    }

    public static List<String> getContinuations(List<String> playedUci, SharedPreferences prefs) {
        String seq = join(playedUci);
        Set<String> nextMoves = new LinkedHashSet<>();
        for (Entry e : getAllEntries(prefs)) {
            if (e.movesUci.isEmpty()) continue;
            if (seq.isEmpty()) {
                String[] parts = e.movesUci.split("\\s+");
                if (parts.length > 0) nextMoves.add(parts[0]);
            } else if (e.movesUci.startsWith(seq + " ")) {
                String rem = e.movesUci.substring(seq.length() + 1).trim();
                String[] parts = rem.split("\\s+");
                if (parts.length > 0 && !parts[0].isEmpty()) nextMoves.add(parts[0]);
            }
        }
        return new ArrayList<>(nextMoves);
    }

    public static List<Entry> search(String query, SharedPreferences prefs) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        List<Entry> out = new ArrayList<>();
        for (Entry e : getAllEntries(prefs)) {
            if (q.isEmpty() || e.name.toLowerCase(Locale.US).contains(q)
                    || e.eco.toLowerCase(Locale.US).contains(q)) {
                out.add(e);
            }
        }
        return out;
    }

    public static void saveCustomLine(SharedPreferences prefs, String name, String movesUci) {
        if (prefs == null || name == null || movesUci == null) return;
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_LINES, "[]"));
            JSONObject obj = new JSONObject();
            obj.put("name", name.trim());
            obj.put("uci", movesUci.trim());
            arr.put(obj);
            prefs.edit().putString(KEY_CUSTOM_LINES, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static List<Entry> getAllEntries(SharedPreferences prefs) {
        List<Entry> all = new ArrayList<>(CATALOG);
        if (prefs != null) {
            try {
                JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_LINES, "[]"));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    all.add(new Entry("CUST", o.optString("name", "Custom Line"), o.optString("uci", ""), false, 34, 32, 34));
                }
            } catch (Exception ignored) {}
        }
        return all;
    }

    private static String join(List<String> list) {
        if (list == null || list.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(list.get(i));
        }
        return sb.toString();
    }
}
