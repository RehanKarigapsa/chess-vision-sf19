package com.chessvision.sf19;

import android.content.SharedPreferences;

import java.util.Random;

/**
 * Offline Lichess-style Coordinates Trainer logic:
 * 30-second speed drills, accuracy tracking, and saved high score.
 */
public final class CoordinatesTrainer {

    private static final String KEY_BEST_WHITE = "coords_best_white";
    private static final String KEY_BEST_BLACK = "coords_best_black";
    private static final Random RNG = new Random();

    private CoordinatesTrainer() {}

    public static String nextRandomSquare(String exclude) {
        String sq;
        do {
            char file = (char) ('a' + RNG.nextInt(8));
            char rank = (char) ('1' + RNG.nextInt(8));
            sq = "" + file + rank;
        } while (sq.equals(exclude));
        return sq;
    }

    public static String squareName(int row, int col) {
        if (row < 0 || row > 7 || col < 0 || col > 7) return "";
        return "" + (char) ('a' + col) + (char) ('8' - row);
    }

    public static int getBestScore(SharedPreferences prefs, boolean asWhite) {
        if (prefs == null) return 0;
        return prefs.getInt(asWhite ? KEY_BEST_WHITE : KEY_BEST_BLACK, 0);
    }

    public static boolean recordScore(SharedPreferences prefs, boolean asWhite, int score) {
        if (prefs == null) return false;
        int prev = getBestScore(prefs, asWhite);
        if (score > prev) {
            prefs.edit().putInt(asWhite ? KEY_BEST_WHITE : KEY_BEST_BLACK, score).apply();
            return true;
        }
        return false;
    }
}
