package com.chessvision.sf19;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Loads offline puzzles from bundled Lichess CC0 CSV asset (`chessdata/puzzles_offline.csv`)
 * if present, falling back seamlessly to PuzzleTrainer.PUZZLES.
 */
public final class LichessPuzzlesLoader {

    private static List<PuzzleTrainer.Puzzle> cached = null;

    private LichessPuzzlesLoader() {}

    public static synchronized List<PuzzleTrainer.Puzzle> load(Context ctx) {
        if (cached != null) return cached;
        List<PuzzleTrainer.Puzzle> out = new ArrayList<>(PuzzleTrainer.PUZZLES);
        if (ctx != null) {
            try (InputStream is = ctx.getAssets().open("chessdata/puzzles_offline.csv");
                 BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
                String line;
                int count = 0;
                while ((line = br.readLine()) != null && count < 1500) {
                    String t = line.trim();
                    if (t.isEmpty() || t.startsWith("PuzzleId")) continue;
                    String[] cols = t.split(",");
                    if (cols.length < 8) continue;
                    String id = cols[0].trim();
                    String fen = cols[1].trim();
                    String movesStr = cols[2].trim();
                    int rating = 1200;
                    try { rating = Integer.parseInt(cols[3].trim()); } catch (Exception ignored) {}
                    String themes = cols[7].trim();
                    String[] mv = movesStr.split("\\s+");
                    if (mv.length < 2) continue;

                    // In Lichess CSV, move 0 is the opponent's blunder leading into the puzzle position
                    ChessGame g = new ChessGame();
                    if (!g.loadFen(fen)) continue;
                    if (!g.makeUciMove(mv[0])) continue;
                    String puzzleFen = g.getFen();
                    List<String> sol = new ArrayList<>(Arrays.asList(mv).subList(1, mv.length));
                    String diff = rating < 1100 ? "Easy" : (rating < 1650 ? "Medium" : "Hard");
                    String cat = themes.contains("mate") ? "Mate" : (themes.contains("endgame") ? "Endgame" : "Tactics");
                    String title = "Lichess Puzzle #" + id + " (" + rating + ")";
                    String hint = themes.isEmpty() ? "Find the best tactical continuation." : ("Theme: " + themes.replace(' ', ','));
                    out.add(new PuzzleTrainer.Puzzle(id, title, cat, diff, puzzleFen, sol, hint));
                    count++;
                }
            } catch (Exception ignored) {}
        }
        cached = out;
        return out;
    }
}
