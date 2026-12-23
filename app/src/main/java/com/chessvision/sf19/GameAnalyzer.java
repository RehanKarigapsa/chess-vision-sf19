package com.chessvision.sf19;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Full offline PGN Game Analysis & Report Engine powered by Stockfish 19
 * (the exact engine used by Lichess) and Lichess's open-source win-chance,
 * accuracy, and move-judgment formulas (lichess-org/lila).
 */
public final class GameAnalyzer {

    public enum Classification {
        BEST("Best", "#6DD58C"),
        FORCED("Forced", "#80CBC4"),
        EXCELLENT("Excellent", "#90E0A8"),
        GOOD("Good", "#A8C7FA"),
        INACCURACY("Inaccuracy", "#FFD580"),
        MISTAKE("Mistake", "#FFB74D"),
        MISSED_WIN("Missed Win", "#CE93D8"),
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
        public String fenBefore;
        public String playedSan;
        public String playedUci;
        public String bestUci;
        public String bestSan;
        public String bestPv;
        public int evalBeforeCp;
        public int evalAfterCp;
        public int cpLoss;
        public double winPctLoss; // Lichess win% drop (0..100)
        public Classification classification;
        public boolean critical;
        public String explanation;
    }

    public static class GameReport {
        public final List<MoveReport> moves = new ArrayList<>();
        public final List<Integer> evalGraphCp = new ArrayList<>();
        public double whiteAccuracy;
        public double blackAccuracy;
        public double whiteAcpl;
        public double blackAcpl;
        public double openingAcc = 100.0;
        public double middlegameAcc = 100.0;
        public double endgameAcc = 100.0;
        public int whiteBlunders, whiteMistakes, whiteInaccuracies, whiteMissedWins;
        public int blackBlunders, blackMistakes, blackInaccuracies, blackMissedWins;
        public String annotatedPgn;

        public List<MoveReport> getMistakeRetryPositions() {
            List<MoveReport> out = new ArrayList<>();
            for (MoveReport m : moves) {
                if (m.classification == Classification.MISTAKE
                        || m.classification == Classification.BLUNDER
                        || m.classification == Classification.MISSED_WIN) {
                    out.add(m);
                }
            }
            return out;
        }

        public String weakestPhase() {
            if (openingAcc <= middlegameAcc && openingAcc <= endgameAcc) return "Opening";
            if (middlegameAcc <= openingAcc && middlegameAcc <= endgameAcc) return "Middlegame";
            return "Endgame";
        }

        public String summaryText() {
            return String.format(Locale.US,
                    "White: %.1f%% acc (ACPL %.0f) | ?! %d  ? %d  ?? %d  MW %d\n" +
                    "Black: %.1f%% acc (ACPL %.0f) | ?! %d  ? %d  ?? %d  MW %d\n" +
                    "Phases: Open %.1f%% · Mid %.1f%% · End %.1f%% (Focus: %s)\n" +
                    "Analyzed %d moves · Lichess win%% model + Stockfish 19 (Offline)",
                    whiteAccuracy, whiteAcpl, whiteInaccuracies, whiteMistakes, whiteBlunders, whiteMissedWins,
                    blackAccuracy, blackAcpl, blackInaccuracies, blackMistakes, blackBlunders, blackMissedWins,
                    openingAcc, middlegameAcc, endgameAcc, weakestPhase(),
                    moves.size());
        }
    }

    public interface ProgressCallback {
        void onProgress(int donePlies, int totalPlies);
    }

    // Lichess open-source winning-chances sigmoid coefficient (lichess-org/lila)
    private static final double LICHESS_WIN_SIGMOID_K = -0.00368208;

    private GameAnalyzer() {}

    /**
     * Converts centipawns (from a player's perspective) to Lichess win percent [0..100].
     */
    public static double cpToWinPercent(int cp) {
        int clamped = Math.max(-1000, Math.min(1000, cp));
        double winningChances = 2.0 / (1.0 + Math.exp(LICHESS_WIN_SIGMOID_K * clamped)) - 1.0;
        return 50.0 + 50.0 * winningChances;
    }

    /**
     * Computes Lichess win-percent loss for the moving side (0..100).
     */
    public static double computeWinPctLoss(int evalBeforeForMover, int evalAfterForMover) {
        double before = cpToWinPercent(evalBeforeForMover);
        double after = cpToWinPercent(evalAfterForMover);
        return Math.max(0.0, before - after);
    }

    /**
     * Exact Lichess per-move accuracy formula using win-percent drop.
     */
    public static double lichessMoveAccuracy(int evalBeforeForMover, int evalAfterForMover, boolean isBest) {
        if (isBest) return 100.0;
        double winDiff = computeWinPctLoss(evalBeforeForMover, evalAfterForMover);
        double raw = 103.1668 * Math.exp(-0.04354 * winDiff) - 3.1669 + 1.0;
        return Math.max(0.0, Math.min(100.0, raw));
    }

    /**
     * Formats an evaluation comment compatible with Lichess Studies: [%eval +0.35] or [%eval #3].
     */
    public static String formatLichessEvalTag(Integer scoreCp, Integer scoreMate) {
        if (scoreMate != null) {
            return String.format(Locale.US, "[%%eval #%d]", scoreMate);
        }
        int cp = scoreCp != null ? scoreCp : 0;
        return String.format(Locale.US, "[%%eval %+.2f]", cp / 100.0);
    }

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
        long wCpLossSum = 0, bCpLossSum = 0;
        int wCount = 0, bCount = 0;
        double openSum = 0, midSum = 0, endSum = 0;
        int openN = 0, midN = 0, endN = 0;

        StringBuilder pgn = new StringBuilder();
        pgn.append("[Event \"Chess Vision SF19 Offline Analysis\"]\n\n");

        for (int i = 0; i < total; i++) {
            String uci = playedUcis.get(i);
            boolean white = g.isWhiteTurn();
            String fenBefore = g.getFen();
            boolean onlyOneLegal = g.getLegalMoves().size() == 1;
            int nonKingPieces = countNonKingPieces(g);

            StockfishEngine.AnalysisLine bestBefore = engine.evaluatePositionSync(fenBefore, evalDepth, movetimeMs);
            String bestUci = (bestBefore != null && bestBefore.bestMoveUci != null) ? bestBefore.bestMoveUci : uci;
            String bestSan = g.uciToSan(bestUci);
            String bestPv = (bestBefore != null && bestBefore.pv != null) ? bestBefore.pv : bestUci;
            int evalBefore = toCp(bestBefore, prevCp);

            String playedSan = g.uciToSan(uci);
            g.makeUciMove(uci);

            StockfishEngine.AnalysisLine afterLine = engine.evaluatePositionSync(g.getFen(), evalDepth, movetimeMs);
            int evalAfter = toCp(afterLine, evalBefore);

            boolean isBest = uci.equalsIgnoreCase(bestUci);
            int evalBeforeForMover = white ? evalBefore : -evalBefore;
            int evalAfterForMover = white ? evalAfter : -evalAfter;
            int loss = isBest ? 0 : Math.max(0, evalBeforeForMover - evalAfterForMover);
            double winDrop = isBest ? 0.0 : computeWinPctLoss(evalBeforeForMover, evalAfterForMover);

            Classification cls = classify(loss, isBest, onlyOneLegal,
                    evalBeforeForMover, evalAfterForMover);
            MoveReport mr = new MoveReport();
            mr.ply = i + 1;
            mr.whiteMove = white;
            mr.fenBefore = fenBefore;
            mr.playedSan = playedSan;
            mr.playedUci = uci;
            mr.bestUci = bestUci;
            mr.bestSan = bestSan;
            mr.bestPv = bestPv;
            mr.evalBeforeCp = evalBefore;
            mr.evalAfterCp = evalAfter;
            mr.cpLoss = loss;
            mr.winPctLoss = winDrop;
            mr.classification = cls;
            mr.critical = winDrop >= 10.0 || loss >= 100 || cls == Classification.MISSED_WIN;
            mr.explanation = buildExplanation(mr);
            report.moves.add(mr);
            report.evalGraphCp.add(evalAfter);

            double moveAcc = lichessMoveAccuracy(evalBeforeForMover, evalAfterForMover, isBest);
            if (i < 20) {
                openSum += moveAcc; openN++;
            } else if (nonKingPieces > 10) {
                midSum += moveAcc; midN++;
            } else {
                endSum += moveAcc; endN++;
            }

            if (white) {
                wAccSum += moveAcc;
                wCpLossSum += loss;
                wCount++;
                if (cls == Classification.INACCURACY) report.whiteInaccuracies++;
                else if (cls == Classification.MISTAKE) report.whiteMistakes++;
                else if (cls == Classification.MISSED_WIN) report.whiteMissedWins++;
                else if (cls == Classification.BLUNDER) report.whiteBlunders++;
            } else {
                bAccSum += moveAcc;
                bCpLossSum += loss;
                bCount++;
                if (cls == Classification.INACCURACY) report.blackInaccuracies++;
                else if (cls == Classification.MISTAKE) report.blackMistakes++;
                else if (cls == Classification.MISSED_WIN) report.blackMissedWins++;
                else if (cls == Classification.BLUNDER) report.blackBlunders++;
            }

            if (white) pgn.append((i / 2) + 1).append(". ");
            pgn.append(playedSan);
            String evalTag = formatLichessEvalTag(
                    afterLine != null ? afterLine.scoreCp : evalAfter,
                    afterLine != null ? afterLine.scoreMate : null);
            if (cls == Classification.INACCURACY) pgn.append("?! { ").append(evalTag).append(" Best: ").append(bestSan).append(" }");
            else if (cls == Classification.MISTAKE) pgn.append("? { ").append(evalTag).append(" Best: ").append(bestSan).append(" }");
            else if (cls == Classification.MISSED_WIN) pgn.append("? { ").append(evalTag).append(" Missed win, best: ").append(bestSan).append(" }");
            else if (cls == Classification.BLUNDER) pgn.append("?? { ").append(evalTag).append(" Best: ").append(bestSan).append(" }");
            else pgn.append(" { ").append(evalTag).append(" }");
            pgn.append(' ');

            prevCp = evalAfter;
            if (cb != null) cb.onProgress(i + 1, total);
        }

        report.whiteAccuracy = wCount > 0 ? wAccSum / wCount : 100.0;
        report.blackAccuracy = bCount > 0 ? bAccSum / bCount : 100.0;
        report.whiteAcpl = wCount > 0 ? (double) wCpLossSum / wCount : 0.0;
        report.blackAcpl = bCount > 0 ? (double) bCpLossSum / bCount : 0.0;
        report.openingAcc = openN > 0 ? openSum / openN : 100.0;
        report.middlegameAcc = midN > 0 ? midSum / midN : 100.0;
        report.endgameAcc = endN > 0 ? endSum / endN : 100.0;
        pgn.append(g.getGameResult());
        report.annotatedPgn = pgn.toString().trim();
        return report;
    }

    public static String buildExplanation(MoveReport mr) {
        if (mr == null) return "";
        String side = mr.whiteMove ? "White" : "Black";
        String beforeStr = formatCp(mr.evalBeforeCp);
        String afterStr = formatCp(mr.evalAfterCp);
        if (mr.classification == Classification.BEST || mr.classification == Classification.FORCED) {
            return String.format(Locale.US, "%s played %s (%s). Evaluation stayed at %s.",
                    side, mr.playedSan, mr.classification.label, afterStr);
        }
        String pvNote = (mr.bestPv != null && !mr.bestPv.isEmpty()) ? (" Line: " + mr.bestPv) : "";
        return String.format(Locale.US,
                "%s played %s (%s, -%.1f%% win, -%.2f pawns). Engine preferred %s (eval %s -> %s).%s",
                side, mr.playedSan, mr.classification.label, mr.winPctLoss, mr.cpLoss / 100.0,
                mr.bestSan, beforeStr, afterStr, pvNote);
    }

    private static String formatCp(int cp) {
        return String.format(Locale.US, "%+.2f", cp / 100.0);
    }

    private static int countNonKingPieces(ChessGame g) {
        int count = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char p = g.getPiece(r, c);
                if (p != '.' && Character.toLowerCase(p) != 'k') count++;
            }
        }
        return count;
    }

    private static int toCp(StockfishEngine.AnalysisLine line, int fallback) {
        if (line == null) return fallback;
        if (line.scoreMate != null) {
            return line.scoreMate > 0 ? 1500 : -1500;
        }
        return line.scoreCp != null ? line.scoreCp : fallback;
    }

    /**
     * Lichess-calibrated move judgment using win-percent loss thresholds:
     * Inaccuracy >= 10%, Mistake >= 20%, Blunder >= 30%.
     */
    public static Classification classify(int cpLoss, boolean isBest, boolean onlyOneLegal,
                                          int evalBeforeForMover, int evalAfterForMover) {
        if (onlyOneLegal) return Classification.FORCED;
        double winBefore = cpToWinPercent(evalBeforeForMover);
        double winAfter = cpToWinPercent(evalAfterForMover);
        double winDrop = isBest ? 0.0 : Math.max(0.0, winBefore - winAfter);
        if (isBest || winDrop <= 0.8) return Classification.BEST;
        if (winBefore >= 70.0 && winAfter <= 55.0 && winDrop >= 20.0) {
            return Classification.MISSED_WIN;
        }
        if (winDrop <= 2.5) return Classification.EXCELLENT;
        if (winDrop < 10.0) return Classification.GOOD;
        if (winDrop < 20.0) return Classification.INACCURACY;
        if (winDrop < 30.0) return Classification.MISTAKE;
        return Classification.BLUNDER;
    }
}
