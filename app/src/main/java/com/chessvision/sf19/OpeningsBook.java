package com.chessvision.sf19;

import java.util.Arrays;
import java.util.List;

/**
 * Built-in ECO Openings & Tactical Traps catalog for Chess Vision.
 */
public final class OpeningsBook {

    public static class Entry {
        public final String eco;
        public final String name;
        public final String movesUci; // space-separated UCI moves
        public final boolean isTrap;

        public Entry(String eco, String name, String movesUci, boolean isTrap) {
            this.eco = eco;
            this.name = name;
            this.movesUci = movesUci;
            this.isTrap = isTrap;
        }
    }

    public static final List<Entry> CATALOG = Arrays.asList(
            new Entry("A00", "Starting Position", "", false),
            new Entry("B01", "Scandinavian Defense: Modern Variation", "e2e4 d7d5 e4d5 g8f6 d2d4 f6d5 c2c4", false),
            new Entry("B20", "Sicilian Defense: Open", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3", false),
            new Entry("C50", "Italian Game: Giuoco Piano", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3", false),
            new Entry("C60", "Ruy Lopez: Morphy Defense", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1", false),
            new Entry("D06", "Queen's Gambit Declined", "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c1g5", false),
            new Entry("C00", "French Defense: Advance", "e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3", false),
            new Entry("B12", "Caro-Kann Defense: Classical", "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5", false),
            new Entry("E60", "King's Indian Defense", "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6", false),
            new Entry("C57", "Fried Liver Attack (Trap)", "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5 d7d5 e4d5 f6d5 g5f7", true),
            new Entry("C42", "Stafford Gambit (Trap)", "e2e4 e7e5 g1f3 g8f6 f3e5 b8c6 e5c6 d7c6 d2d3 f8c5", true),
            new Entry("C50", "Legal's Mate Trap", "e2e4 e7e5 g1f3 d7d6 f1c4 c8g4 b1c3 g7g6 f3e5 g4d1 c4f7 e8e7 c3d5", true)
    );

    private OpeningsBook() {}

    public static String identify(List<String> playedUci) {
        if (playedUci == null || playedUci.isEmpty()) {
            return "A00: Starting Position";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < playedUci.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(playedUci.get(i));
        }
        String seq = sb.toString();

        Entry best = null;
        int bestLen = -1;
        for (Entry e : CATALOG) {
            if (e.movesUci.isEmpty()) continue;
            if (seq.startsWith(e.movesUci) || e.movesUci.startsWith(seq)) {
                int overlap = Math.min(seq.length(), e.movesUci.length());
                if (overlap > bestLen) {
                    bestLen = overlap;
                    best = e;
                }
            }
        }
        if (best != null) {
            return best.eco + ": " + best.name;
        }
        return "Custom Position";
    }
}
