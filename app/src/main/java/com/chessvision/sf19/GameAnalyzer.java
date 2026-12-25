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
        public double winBefore;
        public double winAfter;
        public int cpLoss;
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
                    "Analyzed %d moves with Stockfish",
                    whiteAccuracy, whiteAcpl, whiteInaccuracies, whiteMistakes, whiteBlunders, whiteMissedWins,
                    blackAccuracy, blackAcpl, blackInaccuracies, blackMistakes, blackBlunders, blackMissedWins,
                    openingAcc, middlegameAcc, endgameAcc, weakestPhase(),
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
        long wCpLossSum = 0, bCpLossSum = 0;
        int wCount = 0, bCount = 0;
        double openSum = 0, midSum = 0, endSum = 0;
        int openN = 0, midN = 0, endN = 0;

        StringBuilder pgn = new StringBuilder();
        pgn.append("[Event \"Chess Vision SF19 Game Report\"]\n\n");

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

            // Lichess Win% & Accuracy from moving side's perspective
            int evalBeforeForMover = white ? evalBefore : -evalBefore;
            int evalAfterForMover = white ? evalAfter : -evalAfter;
            double winBeforeMover = winPercent(evalBeforeForMover);
            double winAfterMover = winPercent(evalAfterForMover);
            int loss = evalBeforeForMover - evalAfterForMover;
            if (uci.equalsIgnoreCase(bestUci)) {
                loss = 0;
                winAfterMover = Math.max(winAfterMover, winBeforeMover);
            }
            loss = Math.max(0, loss);

            Classification cls = classifyByWinLoss(winBeforeMover, winAfterMover, uci.equalsIgnoreCase(bestUci), onlyOneLegal);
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
            mr.winBefore = winBeforeMover;
            mr.winAfter = winAfterMover;
            mr.cpLoss = loss;
            mr.classification = cls;
            mr.critical = loss >= 100 || cls == Classification.MISSED_WIN || (winBeforeMover - winAfterMover) >= 18.0;
            mr.explanation = buildExplanation(mr);
            report.moves.add(mr);
            report.evalGraphCp.add(evalAfter);

            double moveAcc = accuracyFromWinLoss(winBeforeMover, winAfterMover);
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
            if (cls == Classification.INACCURACY) pgn.append("?! {Best: ").append(bestSan).append("}");
            else if (cls == Classification.MISTAKE) pgn.append("? {Best: ").append(bestSan).append("}");
            else if (cls == Classification.MISSED_WIN) pgn.append("? {Missed win, best: ").append(bestSan).append("}");
            else if (cls == Classification.BLUNDER) pgn.append("?? {Best: ").append(bestSan).append("}");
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
                "%s played %s (%s, -%.2f pawns). Engine preferred %s (eval %s -> %s).%s",
                side, mr.playedSan, mr.classification.label, mr.cpLoss / 100.0,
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

    /** Lichess open-source Win% formula from centipawns. */
    public static double winPercent(int cp) {
        int clamped = Math.max(-1000, Math.min(1000, cp));
        return 50.0 + 50.0 * (2.0 / (1.0 + Math.exp(-0.00368208 * clamped)) - 1.0);
    }

    /** Lichess open-source per-move Accuracy% from Win% difference. */
    public static double accuracyFromWinLoss(double winBeforeMover, double winAfterMover) {
        double winDiff = Math.max(0.0, winBeforeMover - winAfterMover);
        return Math.max(0.0, Math.min(100.0, 103.1668 * Math.exp(-0.04354 * winDiff) - 3.1669));
    }

    /** Lichess-aligned move classification based on Win% loss. */
    public static Classification classifyByWinLoss(double winBeforeMover, double winAfterMover,
                                                   boolean isBest, boolean onlyOneLegal) {
        if (onlyOneLegal) return Classification.FORCED;
        double winDiff = Math.max(0.0, winBeforeMover - winAfterMover);
        if (isBest || winDiff <= 2.0) return Classification.BEST;
        if (winBeforeMover >= 70.0 && winAfterMover <= 52.0 && winDiff >= 15.0) {
            return Classification.MISSED_WIN;
        }
        if (winDiff <= 5.0) return Classification.EXCELLENT;
        if (winDiff <= 10.0) return Classification.GOOD;
        if (winDiff <= 20.0) return Classification.INACCURACY;
        if (winDiff <= 30.0) return Classification.MISTAKE;
        return Classification.BLUNDER;
    }

    public static Classification classify(int cpLoss, boolean isBest, boolean onlyOneLegal,
                                          int evalBeforeForMover, int evalAfterForMover) {
        if (onlyOneLegal) return Classification.FORCED;
        if (isBest || cpLoss <= 10) return Classification.BEST;
        if (evalBeforeForMover >= 250 && evalAfterForMover <= 60 && cpLoss >= 150) {
            return Classification.MISSED_WIN;
        }
        if (cpLoss <= 25) return Classification.EXCELLENT;
        if (cpLoss <= 55) return Classification.GOOD;
        if (cpLoss <= 115) return Classification.INACCURACY;
        if (cpLoss <= 240) return Classification.MISTAKE;
        return Classification.BLUNDER;
    }
}
