package com.chessvision.sf19;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.util.Arrays;

/**
 * Separated 64-square Piece Recognizer operating strictly on a cropped board bitmap.
 * Computes per-square confidence scores and refuses to emit an uncertain FEN.
 */
public final class PieceClassifier {

    private static final String KEYS = "PNBRQKpnbrqk";
    private static final int GRID = 32;
    private static final int MARGIN = 3;
    private static final int DIFF_THRESH = 48;

    public static class Templates {
        public final boolean[][] mask = new boolean[12][GRID * GRID];
        public final int[] lum = new int[12];
    }

    public static class RecognitionResult {
        public final char[][] board = new char[8][8];
        public boolean whiteAtBottom = true;
        public float avgConfidence;
        public float minConfidence = 1f;
        public int unsureSquares;
        public boolean reliable;
        public String fen;
    }

    private static class Sil {
        int count;
        int lum;
        final boolean[] mask = new boolean[GRID * GRID];
    }

    private PieceClassifier() {}

    public static Templates learnFromCroppedBoard(Bitmap croppedBoard) {
        if (croppedBoard == null) return null;
        Sil bottomPawn = extractSil(croppedBoard, 6, 0);
        Sil topPawn = extractSil(croppedBoard, 1, 0);
        if (bottomPawn.count < 35 || topPawn.count < 35 || bottomPawn.lum == topPawn.lum) {
            return null;
        }
        boolean whiteAtBottom = bottomPawn.lum > topPawn.lum;
        int[][] locs = whiteAtBottom
                ? new int[][]{{6,0},{7,1},{7,2},{7,0},{7,3},{7,4},{1,0},{0,1},{0,2},{0,0},{0,3},{0,4}}
                : new int[][]{{1,0},{0,1},{0,2},{0,0},{0,4},{0,3},{6,0},{7,1},{7,2},{7,0},{7,4},{7,3}};
        Templates tpl = new Templates();
        for (int i = 0; i < 12; i++) {
            Sil s = extractSil(croppedBoard, locs[i][0], locs[i][1]);
            if (s.count < 35) return null;
            System.arraycopy(s.mask, 0, tpl.mask[i], 0, GRID * GRID);
            tpl.lum[i] = s.lum;
        }
        return tpl;
    }

    public static RecognitionResult recognize(Bitmap croppedBoard, Templates templates, boolean whiteToMove) {
        RecognitionResult res = new RecognitionResult();
        if (croppedBoard == null || templates == null) {
            res.reliable = false;
            return res;
        }

        char[][] raw = new char[8][8];
        int whiteBottom = 0, whiteTop = 0;
        float confSum = 0f;

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                Sil sil = extractSil(croppedBoard, r, c);
                if (sil.count < 140) {
                    raw[r][c] = '.';
                    confSum += 1f;
                    continue;
                }
                double bestScore = -9.0;
                double bestIou = 0.0;
                int bestIdx = 0;
                for (int t = 0; t < 12; t++) {
                    int inter = 0, union = 0;
                    for (int k = 0; k < GRID * GRID; k++) {
                        boolean m1 = sil.mask[k], m2 = templates.mask[t][k];
                        if (m1 && m2) inter++;
                        if (m1 || m2) union++;
                    }
                    double iou = union == 0 ? 0.0 : (double) inter / union;
                    double lumDiff = Math.abs(sil.lum - templates.lum[t]);
                    double score = iou - (lumDiff / 255.0) * 0.8;
                    if (score > bestScore) {
                        bestScore = score;
                        bestIou = iou;
                        bestIdx = t;
                    }
                }
                float sqConf = (float) Math.max(0.0, Math.min(1.0, bestIou));
                confSum += sqConf;
                if (sqConf < res.minConfidence) res.minConfidence = sqConf;

                if (bestIou >= 0.36) {
                    raw[r][c] = KEYS.charAt(bestIdx);
                    if (bestIou < 0.46) res.unsureSquares++;
                    if (bestIdx < 6) {
                        if (r < 4) whiteTop++; else whiteBottom++;
                    }
                } else {
                    raw[r][c] = '.';
                    res.unsureSquares++;
                }
            }
        }

        res.avgConfidence = confSum / 64f;
        res.whiteAtBottom = whiteBottom >= whiteTop;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                res.board[r][c] = res.whiteAtBottom ? raw[r][c] : raw[7 - r][7 - c];
            }
        }

        String fen = buildFen(res.board, whiteToMove);
        boolean legal = isStrictlyLegal(res.board);
        res.fen = fen;
        res.reliable = legal && res.unsureSquares <= 4 && res.avgConfidence >= 0.72f;
        return res;
    }

    private static Sil extractSil(Bitmap croppedBoard, int row, int col) {
        float sqW = croppedBoard.getWidth() / 8f;
        float sqH = croppedBoard.getHeight() / 8f;
        int x0 = Math.round(col * sqW);
        int y0 = Math.round(row * sqH);
        int w = Math.max(8, Math.round((col + 1) * sqW) - x0);
        int h = Math.max(8, Math.round((row + 1) * sqH) - y0);
        if (x0 + w > croppedBoard.getWidth()) w = croppedBoard.getWidth() - x0;
        if (y0 + h > croppedBoard.getHeight()) h = croppedBoard.getHeight() - y0;

        int[] px = new int[w * h];
        croppedBoard.getPixels(px, 0, w, x0, y0, w, h);

        int midY = h / 2;
        int[] corners = {
                px[midY * w + MARGIN],
                px[midY * w + (w - 1 - MARGIN)],
                px[(h - 1 - MARGIN) * w + MARGIN],
                px[(h - 1 - MARGIN) * w + (w - 1 - MARGIN)]
        };
        int[] bg = new int[3];
        for (int ch = 0; ch < 3; ch++) {
            int[] vals = new int[4];
            for (int k = 0; k < 4; k++) {
                vals[k] = ch == 0 ? Color.red(corners[k]) : ch == 1 ? Color.green(corners[k]) : Color.blue(corners[k]);
            }
            Arrays.sort(vals);
            bg[ch] = (vals[1] + vals[2]) / 2;
        }

        Sil sil = new Sil();
        long lumSum = 0;
        for (int py = MARGIN; py < GRID - MARGIN; py++) {
            int sy = (int) (((py + 0.5) * h) / GRID);
            for (int pxIdx = MARGIN; pxIdx < GRID - MARGIN; pxIdx++) {
                int sx = (int) (((pxIdx + 0.5) * w) / GRID);
                int p = px[sy * w + sx];
                int diff = Math.abs(Color.red(p) - bg[0])
                        + Math.abs(Color.green(p) - bg[1])
                        + Math.abs(Color.blue(p) - bg[2]);
                if (diff > DIFF_THRESH) {
                    sil.mask[py * GRID + pxIdx] = true;
                    sil.count++;
                    lumSum += (Color.red(p) * 299L + Color.green(p) * 587L + Color.blue(p) * 114L) / 1000L;
                }
            }
        }
        sil.lum = sil.count > 0 ? (int) (lumSum / sil.count) : 0;
        return sil;
    }

    private static boolean isStrictlyLegal(char[][] b) {
        int wk = 0, bk = 0, wp = 0, bp = 0, wc = 0, bc = 0;
        int wkR = -1, wkC = -1, bkR = -1, bkC = -1;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char ch = b[r][c];
                if (ch == '.' || ch == 0) continue;
                if ((r == 0 || r == 7) && (ch == 'P' || ch == 'p')) return false;
                if (ch == 'K') { wk++; wkR = r; wkC = c; }
                else if (ch == 'k') { bk++; bkR = r; bkC = c; }
                else if (ch == 'P') wp++;
                else if (ch == 'p') bp++;
                if (Character.isUpperCase(ch)) wc++; else bc++;
            }
        }
        if (wk != 1 || bk != 1 || wp > 8 || bp > 8 || wc > 16 || bc > 16) return false;
        return Math.abs(wkR - bkR) > 1 || Math.abs(wkC - bkC) > 1;
    }

    private static String buildFen(char[][] b, boolean whiteToMove) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < 8; r++) {
            int empty = 0;
            for (int c = 0; c < 8; c++) {
                char ch = b[r][c];
                if (ch == '.' || ch == 0) empty++;
                else {
                    if (empty > 0) { sb.append(empty); empty = 0; }
                    sb.append(ch);
                }
            }
            if (empty > 0) sb.append(empty);
            if (r < 7) sb.append('/');
        }
        String castling = "";
        if (b[7][4] == 'K' && b[7][7] == 'R') castling += "K";
        if (b[7][4] == 'K' && b[7][0] == 'R') castling += "Q";
        if (b[0][4] == 'k' && b[0][7] == 'r') castling += "k";
        if (b[0][4] == 'k' && b[0][0] == 'r') castling += "q";
        if (castling.isEmpty()) castling = "-";
        sb.append(whiteToMove ? " w " : " b ").append(castling).append(" - 0 1");
        return sb.toString();
    }
}
