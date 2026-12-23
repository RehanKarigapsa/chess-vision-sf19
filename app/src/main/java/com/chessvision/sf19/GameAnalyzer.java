package com.chessvision.sf19;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full PGN Game Analysis & Report Engine powered by real Stockfish 19 evaluations.
 * Computes move-by-move centipawn loss, accuracy %, critical positions,
 * move classifications (Brilliant / Best / Excellent / Good / Inaccuracy / Mistake / Blunder),
 * and annotated PGN export.
 */
public final class GameAnalyzer {

    public enum Classification {
        BEST("Best", "#6DD58C"),
        EXCELLENT("Excellent", "#90E0A8"),
        GOOD("Good", "#A8C7FA"),
        INACCURACY("Inaccuracy", "#FFD580"),
        MISTAKE("Mistake", "#FFB74D"),
        BLUNDER("Blunder", "#F2B8B5");

        public final String label;
        public final String colorHex;
        Classification(String label, String colorHex) {
            this.label = label;
            this.colorHex = colorHex;
        }
    }

    public static class MoveReport {
        public int ply;
        public boolean whiteMove;
        public String playedSan;
        public String playedUci;
        public String bestUci;
        public String bestSan;
        public int evalBeforeCp;
        public int evalAfterCp;
        public int cpLoss;
        public Classification classification;
        public boolean critical;
    }

    public static class GameReport {
        public final List<MoveReport> moves = new ArrayList<>();
        public final List<Integer> evalGraphCp = new ArrayList<>();
        public double whiteAccuracy;
        public double blackAccuracy;
        public int whiteBlunders, whiteMistakes, whiteInaccuracies;
        public int blackBlunders, blackMistakes, blackInaccuracies;
        public String annotatedPgn;

        public String summaryText() {
            return String.format(Locale.US,
                    "White Accuracy: %.1f%%  (?! %d  ? %d  ?? %d)\n" +
                    "Black Accuracy: %.1f%%  (?! %d  ? %d  ?? %d)\n" +
                    "Analyzed %d moves with Stockfish",
                    whiteAccuracy, whiteInaccuracies, whiteMistakes, whiteBlunders,
                    blackAccuracy, blackInaccuracies, blackMistakes, blackBlunders,
                    moves.size());
        }
    }

    public interface ProgressCallback {
        void onProgress(int donePlies, int totalPlies);
    }

    private GameAnalyzer() {}

    public static GameReport analyzeMoves(
            StockfishEngine engine,
            List<String> playedUcis,
            int evalDepth,
            int movetimeMs,
            ProgressCallback cb) {
        GameReport report = new GameReport();
        ChessGame g = new ChessGame();
        int total = playedUcis.size();

        int prevCp = 20;
        report.evalGraphCp.add(prevCp);
        double wAccSum = 0, bAccSum = 0;
        int wCount = 0, bCount = 0;

        StringBuilder pgn = new StringBuilder();
        pgn.append("[Event \"Chess Vision SF19 Game Report\"]\n\n");

        for (int i = 0; i < total; i++) {
            String uci = playedUcis.get(i);
            boolean white = g.isWhiteTurn();
            String fenBefore = g.getFen();

            StockfishEngine.AnalysisLine bestBefore = engine.evaluatePositionSync(fenBefore, evalDepth, movetimeMs);
            String bestUci = (bestBefore != null && bestBefore.bestMoveUci != null) ? bestBefore.bestMoveUci : uci;
            String bestSan = g.uciToSan(bestUci);
            int evalBefore = toCp(bestBefore, prevCp);

            String playedSan = g.uciToSan(uci);
            g.makeUciMove(uci);

            StockfishEngine.AnalysisLine afterLine = engine.evaluatePositionSync(g.getFen(), evalDepth, movetimeMs);
            int evalAfter = toCp(afterLine, evalBefore);

            // Loss from moving side's perspective
            int loss = white ? (evalBefore - evalAfter) : (evalAfter - evalBefore);
            if (uci.equalsIgnoreCase(bestUci)) {
                loss = 0;
            }
            loss = Math.max(0, loss);

            Classification cls = classify(loss, uci.equalsIgnoreCase(bestUci));
            MoveReport mr = new MoveReport();
            mr.ply = i + 1;
            mr.whiteMove = white;
            mr.playedSan = playedSan;
            mr.playedUci = uci;
            mr.bestUci = bestUci;
            mr.bestSan = bestSan;
            mr.evalBeforeCp = evalBefore;
            mr.evalAfterCp = evalAfter;
            mr.cpLoss = loss;
            mr.classification = cls;
            mr.critical = loss >= 100;
            report.moves.add(mr);
            report.evalGraphCp.add(evalAfter);

            double moveAcc = Math.max(0.0, Math.min(100.0, 103.1668 * Math.exp(-0.0045 * loss) - 3.1668));
            if (white) {
                wAccSum += moveAcc;
                wCount++;
                if (cls == Classification.INACCURACY) report.whiteInaccuracies++;
                else if (cls == Classification.MISTAKE) report.whiteMistakes++;
                else if (cls == Classification.BLUNDER) report.whiteBlunders++;
            } else {
                bAccSum += moveAcc;
                bCount++;
                if (cls == Classification.INACCURACY) report.blackInaccuracies++;
                else if (cls == Classification.MISTAKE) report.blackMistakes++;
                else if (cls == Classification.BLUNDER) report.blackBlunders++;
            }

            if (white) pgn.append((i / 2) + 1).append(". ");
            pgn.append(playedSan);
            if (cls == Classification.INACCURACY) pgn.append("?! {Best: ").append(bestSan).append("}");
            else if (cls == Classification.MISTAKE) pgn.append("? {Best: ").append(bestSan).append("}");
            else if (cls == Classification.BLUNDER) pgn.append("?? {Best: ").append(bestSan).append("}");
            pgn.append(' ');

            prevCp = evalAfter;
            if (cb != null) cb.onProgress(i + 1, total);
        }

        report.whiteAccuracy = wCount > 0 ? wAccSum / wCount : 100.0;
        report.blackAccuracy = bCount > 0 ? bAccSum / bCount : 100.0;
        pgn.append(g.getGameResult());
        report.annotatedPgn = pgn.toString().trim();
        return report;
    }

    private static int toCp(StockfishEngine.AnalysisLine line, int fallback) {
        if (line == null) return fallback;
        if (line.scoreMate != null) {
            return line.scoreMate > 0 ? 1500 : -1500;
        }
        return line.scoreCp != null ? line.scoreCp : fallback;
    }

    private static Classification classify(int cpLoss, boolean isBest) {
        if (isBest || cpLoss <= 10) return Classification.BEST;
        if (cpLoss <= 25) return Classification.EXCELLENT;
        if (cpLoss <= 55) return Classification.GOOD;
        if (cpLoss <= 115) return Classification.INACCURACY;
        if (cpLoss <= 240) return Classification.MISTAKE;
        return Classification.BLUNDER;
    }
}
