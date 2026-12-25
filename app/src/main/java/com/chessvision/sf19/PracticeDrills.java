package com.chessvision.sf19;

import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Offline Lichess-style Practice drills playable against Stockfish 19:
 * Checkmates, Tactics, and Endgames with saved completion state.
 */
public final class PracticeDrills {

    private static final String KEY_DONE = "practice_drills_done_v1";

    public static class Drill {
        public final String id;
        public final String category; // Checkmates, Tactics, Endgames
        public final String title;
        public final String description;
        public final String fen;
        public final boolean playAsWhite;
        public final String goalText;

        public Drill(String id, String category, String title, String description,
                     String fen, boolean playAsWhite, String goalText) {
            this.id = id;
            this.category = category;
            this.title = title;
            this.description = description;
            this.fen = fen;
            this.playAsWhite = playAsWhite;
            this.goalText = goalText;
        }
    }

    public static final List<Drill> DRILLS = Arrays.asList(
            // Basic Checkmates
            new Drill("qk_mate", "Checkmates", "Queen + King Mate",
                    "Drive the lone King to the edge and deliver checkmate with your Queen and King.",
                    "4k3/8/8/8/8/8/3Q4/4K3 w - - 0 1", true, "Checkmate Stockfish"),
            new Drill("rk_mate", "Checkmates", "Rook + King Mate",
                    "Use the Rook to cut off the King, bring your King up, and mate on the edge.",
                    "4k3/8/8/8/8/8/3R4/4K3 w - - 0 1", true, "Checkmate Stockfish"),
            new Drill("two_rooks", "Checkmates", "Ladder Mate (Two Rooks)",
                    "Use alternating rook checks to march the Black King off the board.",
                    "4k3/8/8/8/8/8/R6R/4K3 w - - 0 1", true, "Checkmate Stockfish"),
            new Drill("two_bishops", "Checkmates", "Two Bishops Mate",
                    "Coordinate your light and dark-squared bishops to corner the King.",
                    "4k3/8/8/8/8/8/2BB4/4K3 w - - 0 1", true, "Checkmate Stockfish"),

            // Tactics vs Stockfish
            new Drill("fork_drill", "Tactics", "Knight Fork Conversion",
                    "Win material immediately with a fork and convert the endgame.",
                    "r3k3/8/8/3N4/8/8/5PPP/4R1K1 w q - 0 1", true, "Play Nc7+ & convert"),
            new Drill("pin_drill", "Tactics", "Absolute Pin",
                    "Exploit the pin on the e-file to win the Queen.",
                    "4k3/8/4q3/8/8/4R3/5PPP/6K1 w - - 0 1", true, "Win the pinned Queen"),
            new Drill("skewer_drill", "Tactics", "Rook Skewer",
                    "Check the King and win the Rook sitting behind it.",
                    "4k2r/8/8/8/8/8/4R3/4K3 w - - 0 1", true, "Check & win the Rook"),
            new Drill("back_rank", "Tactics", "Back Rank Weakness",
                    "Punish the trapped King on the back rank.",
                    "3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", true, "Punish the back rank"),

            // Endgames
            new Drill("kp_opposition", "Endgames", "King & Pawn Opposition",
                    "Take the opposition and escort your pawn to promotion.",
                    "4k3/8/8/4P3/4K3/8/8/8 w - - 0 1", true, "Promote & win"),
            new Drill("lucena", "Endgames", "Lucena Position",
                    "Build a bridge with your Rook to force pawn promotion.",
                    "1K6/1P1k4/8/8/8/8/r7/3R4 w - - 0 1", true, "Win with the bridge"),
            new Drill("philidor", "Endgames", "Philidor Defense (Draw)",
                    "Hold the draw against King + Pawn + Rook using the 3rd-rank defense.",
                    "4k3/8/8/4PK2/8/8/8/r4R2 b - - 0 1", false, "Hold the draw"),
            new Drill("outside_passer", "Endgames", "Outside Passed Pawn",
                    "Create and push your outside passed pawn to deflect Black's King.",
                    "8/5pp1/6k1/8/P4K2/6PP/8/8 w - - 0 1", true, "Promote & win")
    );

    private PracticeDrills() {}

    public static Set<String> getCompleted(SharedPreferences prefs) {
        if (prefs == null) return new HashSet<>();
        return new HashSet<>(prefs.getStringSet(KEY_DONE, new HashSet<>()));
    }

    public static void markCompleted(SharedPreferences prefs, String drillId) {
        if (prefs == null || drillId == null) return;
        Set<String> s = getCompleted(prefs);
        s.add(drillId);
        prefs.edit().putStringSet(KEY_DONE, s).apply();
    }
}
