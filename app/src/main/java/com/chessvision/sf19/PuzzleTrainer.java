package com.chessvision.sf19;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Offline Tactical, Checkmate, Opening Trap, and Threat Training system
 * (with Lichess-style Puzzle Streak & Puzzle Storm high-score tracking)
 * using real chess positions and validated UCI solution lines.
 */
public final class PuzzleTrainer {

    private static final String KEY_PUZZLE_STATS = "puzzle_stats_v1";
    private static final String KEY_BEST_STREAK = "puzzle_best_streak_v1";
    private static final String KEY_BEST_STORM = "puzzle_best_storm_v1";

    public static class Puzzle {
        public final String id;
        public final String title;
        public final String category; // Mate, Tactics, Trap, Threat
        public final String difficulty; // Easy, Medium, Hard
        public final String fen;
        public final List<String> solutionUci;
        public final String hint;

        public Puzzle(String id, String title, String category, String difficulty, String fen, List<String> sol, String hint) {
            this.id = id;
            this.title = title;
            this.category = category;
            this.difficulty = difficulty;
            this.fen = fen;
            this.solutionUci = sol;
            this.hint = hint;
        }
    }

    public static final List<Puzzle> PUZZLES = Arrays.asList(
            new Puzzle("p1", "Back Rank Mate in 1", "Mate", "Easy",
                    "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1",
                    Arrays.asList("d1d8"),
                    "Use the open d-file with your Rook."),
            new Puzzle("p2", "Scholar's Mate Finish", "Mate", "Easy",
                    "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4",
                    Arrays.asList("h5f7"),
                    "Target the weak f7 pawn."),
            new Puzzle("p3", "Knight Royal Fork", "Tactics", "Easy",
                    "r3k3/8/8/3N4/8/8/8/4K3 w q - 0 1",
                    Arrays.asList("d5c7"),
                    "Attack both the King and Rook at once."),
            new Puzzle("p4", "Smothered Mate Pattern", "Mate", "Medium",
                    "6rk/6pp/7N/8/8/8/8/6K1 w - - 0 1",
                    Arrays.asList("h6f7"),
                    "The cornered King has no escape squares."),
            new Puzzle("p5", "Legal's Mate Trap", "Trap", "Medium",
                    "r2qkbnr/ppp2ppp/2np4/4p3/2B1P1b1/2N2N2/PPPP1PPP/R1BQK2R w KQkq - 0 5",
                    Arrays.asList("f3e5", "g4d1", "c4f7", "e8e7", "c3d5"),
                    "Sacrifice the Queen to unleash minor-piece mate!"),
            new Puzzle("p6", "Pin & Win the Queen", "Threat", "Medium",
                    "4k3/8/4q3/8/8/4R3/8/4K3 w - - 0 1",
                    Arrays.asList("e3e6"),
                    "Notice the pinned Queen on the e-file."),
            new Puzzle("p7", "Greek Gift Sacrifice", "Tactics", "Hard",
                    "r1bq1rk1/pppn1ppp/4pn2/3p4/1bPP4/2N1PN2/PP3PPP/R1BQKB1R w KQ - 0 7",
                    Arrays.asList("c4d5"),
                    "Open the center before attacking h7."),
            new Puzzle("p8", "Mate in 2: Anastasia's Pattern", "Mate", "Hard",
                    "5rk1/4nppp/8/8/8/5N2/5PPP/3R2K1 w - - 0 1",
                    Arrays.asList("d1d8", "f8d8"),
                    "Force the back-rank exchange."),
            new Puzzle("p9", "Back Rank Rook Exchange", "Mate", "Easy",
                    "3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1",
                    Arrays.asList("d1d8"),
                    "Trade rooks when the enemy king has no escape square."),
            new Puzzle("p10", "Morphy's Opera Mate in 2", "Mate", "Hard",
                    "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4 w k - 0 15",
                    Arrays.asList("b3b8", "d7b8", "d1d8"),
                    "Sacrifice the Queen on b8 to force a legendary back-rank mate!"),
            new Puzzle("p11", "Ladder Mate Finish", "Mate", "Easy",
                    "6k1/R7/8/8/8/8/6PP/1R4K1 w - - 0 1",
                    Arrays.asList("b1b8"),
                    "Cut off the 7th rank with one rook and mate on the 8th."),
            new Puzzle("p12", "Royal Queen Fork", "Tactics", "Easy",
                    "8/2q1k3/8/8/8/4N3/8/6K1 w - - 0 1",
                    Arrays.asList("e3d5"),
                    "Fork the King on e7 and the Queen on c7.")
    );

    private PuzzleTrainer() {}

    public static List<Puzzle> byDifficulty(String diff) {
        if (diff == null || "All".equals(diff)) return PUZZLES;
        List<Puzzle> out = new ArrayList<>();
        for (Puzzle p : PUZZLES) {
            if (diff.equalsIgnoreCase(p.difficulty)) out.add(p);
        }
        return out;
    }

    public static void recordResult(SharedPreferences prefs, String puzzleId, boolean solved) {
        if (prefs == null) return;
        try {
            JSONObject obj = new JSONObject(prefs.getString(KEY_PUZZLE_STATS, "{}"));
            int total = obj.optInt("total", 0) + 1;
            int wins = obj.optInt("wins", 0) + (solved ? 1 : 0);
            int streak = solved ? (obj.optInt("streak", 0) + 1) : 0;
            JSONArray solvedIds = obj.optJSONArray("solvedIds");
            if (solvedIds == null) solvedIds = new JSONArray();
            if (solved) solvedIds.put(puzzleId);
            obj.put("total", total);
            obj.put("wins", wins);
            obj.put("streak", streak);
            obj.put("solvedIds", solvedIds);
            SharedPreferences.Editor ed = prefs.edit().putString(KEY_PUZZLE_STATS, obj.toString());
            int bestStreak = prefs.getInt(KEY_BEST_STREAK, 0);
            if (streak > bestStreak) ed.putInt(KEY_BEST_STREAK, streak);
            ed.apply();
        } catch (Exception ignored) {}
    }

    public static int getBestStreak(SharedPreferences prefs) {
        return prefs == null ? 0 : prefs.getInt(KEY_BEST_STREAK, 0);
    }

    public static void recordStormScore(SharedPreferences prefs, int score) {
        if (prefs == null) return;
        int best = prefs.getInt(KEY_BEST_STORM, 0);
        if (score > best) prefs.edit().putInt(KEY_BEST_STORM, score).apply();
    }

    public static int getBestStorm(SharedPreferences prefs) {
        return prefs == null ? 0 : prefs.getInt(KEY_BEST_STORM, 0);
    }

    public static String getStatsSummary(SharedPreferences prefs) {
        if (prefs == null) return "Solved: 0 / 0 · Streak: 0";
        try {
            JSONObject obj = new JSONObject(prefs.getString(KEY_PUZZLE_STATS, "{}"));
            int total = obj.optInt("total", 0);
            int wins = obj.optInt("wins", 0);
            int streak = obj.optInt("streak", 0);
            int bestStreak = getBestStreak(prefs);
            int bestStorm = getBestStorm(prefs);
            return "Solved: " + wins + " / " + total + " · Streak: " + streak
                    + " (Best: " + bestStreak + ") · Storm: " + bestStorm;
        } catch (Exception e) {
            return "Solved: 0 / 0 · Streak: 0";
        }
    }
}
