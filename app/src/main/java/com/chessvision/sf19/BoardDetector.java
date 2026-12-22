package com.chessvision.sf19;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import java.util.Arrays;

/**
 * Full-board 64-square Chessboard & Piece Recognizer.
 * Detects exact board edges at full capture resolution, ignores the floating overlay,
 * validates legal chess positions (rejecting missing kings/illegal boards),
 * and classifies every square using 16x16 Chess.com Neo piece templates.
 */
public class BoardDetector {

    public static class RecognizedBoard {
        public final char[][] board = new char[8][8]; // [row 0=rank8][col 0=a]
        public boolean flipped;
        public float avgConfidence;
        public String placementFen;
    }

    /**
     * Auto-detects the 8x8 square chessboard in `bmp` with coarse search followed by
     * full-resolution 1px edge refinement, ignoring `ignoreRect` (floating overlay).
     */
    public static Rect autoDetectBoard(Bitmap bmp, Rect ignoreRect) {
        if (bmp == null) return null;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w < 160 || h < 160) return null;

        // Stage 1: Resolution-independent coarse 8x8 checkerboard + grid scan (~240px wide)
        float scale = Math.min(1f, 240f / w);
        int sw = Math.max(120, Math.round(w * scale));
        int sh = Math.max(120, Math.round(h * scale));
        Bitmap small = (sw == w && sh == h) ? bmp : Bitmap.createScaledBitmap(bmp, sw, sh, false);

        int[] smallPixels = new int[sw * sh];
        small.getPixels(smallPixels, 0, sw, 0, 0, sw, sh);
        if (small != bmp) small.recycle();

        Rect scaledIgnore = null;
        if (ignoreRect != null && !ignoreRect.isEmpty()) {
            scaledIgnore = new Rect(
                    Math.round(ignoreRect.left * scale),
                    Math.round(ignoreRect.top * scale),
                    Math.round(ignoreRect.right * scale),
                    Math.round(ignoreRect.bottom * scale)
            );
        }

        int minDim = Math.min(sw, sh);
        int minSize = Math.max(64, Math.round(minDim * 0.32f));
        int maxSize = minDim;

        float bestScore = -1f;
        Rect coarseRect = null;

        int[] evenR = new int[32], evenG = new int[32], evenB = new int[32];
        int[] oddR = new int[32], oddG = new int[32], oddB = new int[32];

        for (int size = maxSize; size >= minSize; size -= 6) {
            float sq = size / 8f;
            int stepXY = size > sw * 0.8f ? 3 : 5;
            for (int y = 0; y <= sh - size; y += stepXY) {
                for (int x = 0; x <= sw - size; x += stepXY) {
                    if (overlapsTooMuch(scaledIgnore, x, y, size)) continue;

                    // Fast 4-square pre-check before sampling all 64 squares
                    int c0 = smallPixels[clamp(Math.round(y + 3.08f * sq), 0, sh - 1) * sw + clamp(Math.round(x + 3.08f * sq), 0, sw - 1)];
                    int c1 = smallPixels[clamp(Math.round(y + 3.08f * sq), 0, sh - 1) * sw + clamp(Math.round(x + 4.08f * sq), 0, sw - 1)];
                    int preDist = Math.abs(Color.red(c0) - Color.red(c1))
                            + Math.abs(Color.green(c0) - Color.green(c1))
                            + Math.abs(Color.blue(c0) - Color.blue(c1));
                    if (preDist < 24) continue;

                    int ei = 0, oi = 0;
                    for (int r = 0; r < 8; r++) {
                        for (int c = 0; c < 8; c++) {
                            int sx = clamp(Math.round(x + (c + 0.08f) * sq), 0, sw - 1);
                            int sy = clamp(Math.round(y + (r + 0.08f) * sq), 0, sh - 1);
                            int p = smallPixels[sy * sw + sx];
                            if ((r + c) % 2 == 0) {
                                evenR[ei] = Color.red(p);
                                evenG[ei] = Color.green(p);
                                evenB[ei] = Color.blue(p);
                                ei++;
                            } else {
                                oddR[oi] = Color.red(p);
                                oddG[oi] = Color.green(p);
                                oddB[oi] = Color.blue(p);
                                oi++;
                            }
                        }
                    }

                    Arrays.sort(evenR); Arrays.sort(evenG); Arrays.sort(evenB);
                    Arrays.sort(oddR); Arrays.sort(oddG); Arrays.sort(oddB);
                    int lr = evenR[16], lg = evenG[16], lb = evenB[16];
                    int dr = oddR[16], dg = oddG[16], db = oddB[16];

                    float bgDist = (float) Math.sqrt((lr - dr) * (lr - dr) + (lg - dg) * (lg - dg) + (lb - db) * (lb - db));
                    if (bgDist < 28f) continue;

                    int matches = 0;
                    for (int i = 0; i < 32; i++) {
                        if (Math.abs(evenR[i] - lr) + Math.abs(evenG[i] - lg) + Math.abs(evenB[i] - lb) < 55) matches++;
                        if (Math.abs(oddR[i] - dr) + Math.abs(oddG[i] - dg) + Math.abs(oddB[i] - db) < 55) matches++;
                    }
                    if (matches < 48) continue;

                    // Measure 7x7 internal grid line sharpness inside [x, y, size, size]
                    float gridEdge = 0f;
                    for (int k = 1; k < 8; k++) {
                        int gy = clamp(Math.round(y + k * sq), 1, sh - 1);
                        int gx = clamp(Math.round(x + k * sq), 1, sw - 1);
                        for (int cx = x + 3; cx < x + size - 3; cx += 3) {
                            int p1 = smallPixels[gy * sw + cx];
                            int p0 = smallPixels[(gy - 1) * sw + cx];
                            gridEdge += Math.abs(Color.red(p1) - Color.red(p0))
                                    + Math.abs(Color.green(p1) - Color.green(p0))
                                    + Math.abs(Color.blue(p1) - Color.blue(p0));
                        }
                        for (int cy = y + 3; cy < y + size - 3; cy += 3) {
                            int p1 = smallPixels[cy * sw + gx];
                            int p0 = smallPixels[cy * sw + (gx - 1)];
                            gridEdge += Math.abs(Color.red(p1) - Color.red(p0))
                                    + Math.abs(Color.green(p1) - Color.green(p0))
                                    + Math.abs(Color.blue(p1) - Color.blue(p0));
                        }
                    }

                    float score = (matches / 64f) * gridEdge * (1f + bgDist / 80f);
                    if (score > bestScore) {
                        bestScore = score;
                        coarseRect = new Rect(
                                Math.round(x / scale),
                                Math.round(y / scale),
                                Math.round((x + size) / scale),
                                Math.round((y + size) / scale)
                        );
                    }
                }
            }
        }

        if (coarseRect == null) return null;

        // Stage 2: Full-resolution 1px edge refinement around coarseRect
        return refineBoardEdgesFullRes(bmp, coarseRect);
    }

    private static Rect refineBoardEdgesFullRes(Bitmap bmp, Rect coarse) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int pad = Math.max(12, Math.round(w * 0.03f));

        int roiLeft = Math.max(0, coarse.left - pad);
        int roiTop = Math.max(0, coarse.top - pad);
        int roiRight = Math.min(w, coarse.right + pad);
        int roiBottom = Math.min(h, coarse.bottom + pad);
        int rw = roiRight - roiLeft;
        int rh = roiBottom - roiTop;
        if (rw < 100 || rh < 100) return coarse;

        int[] pixels = new int[rw * rh];
        bmp.getPixels(pixels, 0, rw, roiLeft, roiTop, rw, rh);

        float[] fullRowDiff = new float[rh];
        for (int y = 1; y < rh; y++) {
            float sum = 0;
            int count = 0;
            for (int x = 4; x < rw - 4; x += 2) {
                int c1 = pixels[y * rw + x];
                int c0 = pixels[(y - 1) * rw + x];
                sum += Math.abs(Color.red(c1) - Color.red(c0))
                        + Math.abs(Color.green(c1) - Color.green(c0))
                        + Math.abs(Color.blue(c1) - Color.blue(c0));
                count++;
            }
            fullRowDiff[y] = count > 0 ? sum / count : 0f;
        }

        float[] fullColDiff = new float[rw];
        for (int x = 1; x < rw; x++) {
            float sum = 0;
            int count = 0;
            for (int y = 4; y < rh - 4; y += 2) {
                int c1 = pixels[y * rw + x];
                int c0 = pixels[y * rw + (x - 1)];
                sum += Math.abs(Color.red(c1) - Color.red(c0))
                        + Math.abs(Color.green(c1) - Color.green(c0))
                        + Math.abs(Color.blue(c1) - Color.blue(c0));
                count++;
            }
            fullColDiff[x] = count > 0 ? sum / count : 0f;
        }

        int baseSize = coarse.width();
        int baseY = coarse.top - roiTop;
        int baseX = coarse.left - roiLeft;
        boolean isFullWidth = (coarse.left <= 4 && coarse.width() >= w - 8);

        int bestX = baseX, bestY = baseY, bestSize = baseSize;
        float bestScore = -1f;

        int minS = Math.max(80, baseSize - pad);
        int maxS = Math.min(Math.min(rw, rh), baseSize + pad);
        int xStart = isFullWidth ? 0 : Math.max(0, baseX - pad);
        int xEnd = isFullWidth ? Math.min(4, rw - minS) : Math.min(rw - minS, baseX + pad);

        for (int size = minS; size <= maxS; size++) {
            float sq = size / 8f;
            int maxY = Math.min(rh - size, baseY + pad);
            int minY = Math.max(0, baseY - pad);
            for (int y = minY; y <= maxY; y++) {
                float yScore = 0;
                for (int k = 0; k <= 8; k++) {
                    int gy = clamp(Math.round(y + k * sq), 0, rh - 1);
                    yScore += fullRowDiff[gy];
                }
                if (yScore < bestScore * 0.65f) continue;

                for (int x = xStart; x <= xEnd; x++) {
                    if (x + size > rw) continue;
                    float xScore = 0;
                    if (isFullWidth) {
                        for (int k = 1; k < 8; k++) {
                            xScore += fullColDiff[clamp(Math.round(x + k * sq), 0, rw - 1)];
                        }
                    } else {
                        for (int k = 0; k <= 8; k++) {
                            xScore += fullColDiff[clamp(Math.round(x + k * sq), 0, rw - 1)];
                        }
                    }
                    float total = yScore + xScore;
                    if (total > bestScore) {
                        bestScore = total;
                        bestX = x;
                        bestY = y;
                        bestSize = size;
                    }
                }
            }
        }

        return new Rect(
                roiLeft + bestX,
                roiTop + bestY,
                roiLeft + bestX + bestSize,
                roiTop + bestY + bestSize
        );
    }

    private static float sampleParity(int[] pixels, int w, int h, int x, int y, float sq) {
        float evenSum = 0, oddSum = 0;
        int evenCnt = 0, oddCnt = 0;
        for (int r = 2; r <= 5; r++) {
            for (int c = 0; c < 8; c++) {
                int sx = clamp(Math.round(x + (c + 0.14f) * sq), 0, w - 1);
                int sy = clamp(Math.round(y + (r + 0.14f) * sq), 0, h - 1);
                int p = pixels[sy * w + sx];
                float l = 0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p);
                if ((r + c) % 2 == 0) {
                    evenSum += l;
                    evenCnt++;
                } else {
                    oddSum += l;
                    oddCnt++;
                }
            }
        }
        if (evenCnt == 0 || oddCnt == 0) return 0f;
        return Math.abs(evenSum / evenCnt - oddSum / oddCnt);
    }

    private static boolean overlapsTooMuch(Rect ignore, int x, int y, int size) {
        if (ignore == null || ignore.isEmpty()) return false;
        Rect inter = new Rect();
        if (inter.setIntersect(ignore, new Rect(x, y, x + size, y + size))) {
            return inter.width() * inter.height() > size * size * 0.30f;
        }
        return false;
    }

    /**
     * Recognizes all 64 squares inside `boardRect`.
     * If `forcedFlipped` is null, orientation is auto-detected from King/piece positions.
     */
    public static RecognizedBoard recognizeBoard(Bitmap bmp, Rect boardRect, Boolean forcedFlipped) {
        if (bmp == null || boardRect == null) return null;
        int left = Math.max(0, boardRect.left);
        int top = Math.max(0, boardRect.top);
        int size = Math.min(boardRect.width(), Math.min(bmp.getWidth() - left, bmp.getHeight() - top));
        if (size < 80) return null;

        int[] pixels = new int[size * size];
        bmp.getPixels(pixels, 0, size, left, top, size, size);
        float sq = size / 8f;

        char[][] grid = new char[8][8];
        float totalConf = 0f;
        int pieceCount = 0;
        float[] patch = new float[256];

        for (int gr = 0; gr < 8; gr++) {
            for (int gc = 0; gc < 8; gc++) {
                int[] cornerR = new int[4], cornerG = new int[4], cornerB = new int[4];
                float[][] offsets = {{0.07f, 0.07f}, {0.93f, 0.07f}, {0.07f, 0.93f}, {0.93f, 0.93f}};
                for (int i = 0; i < 4; i++) {
                    int cx = clamp(Math.round((gc + offsets[i][0]) * sq), 0, size - 1);
                    int cy = clamp(Math.round((gr + offsets[i][1]) * sq), 0, size - 1);
                    int c = pixels[cy * size + cx];
                    cornerR[i] = Color.red(c);
                    cornerG[i] = Color.green(c);
                    cornerB[i] = Color.blue(c);
                }
                Arrays.sort(cornerR);
                Arrays.sort(cornerG);
                Arrays.sort(cornerB);
                int bgR = (cornerR[1] + cornerR[2]) / 2;
                int bgG = (cornerG[1] + cornerG[2]) / 2;
                int bgB = (cornerB[1] + cornerB[2]) / 2;

                float fillSum = 0f;
                int bright = 0, dark = 0;
                for (int py = 0; py < 16; py++) {
                    float fy = (py + 0.5f) / 16f;
                    int sy = clamp(Math.round((gr + 0.12f + 0.76f * fy) * sq), 0, size - 1);
                    for (int px = 0; px < 16; px++) {
                        float fx = (px + 0.5f) / 16f;
                        int sx = clamp(Math.round((gc + 0.12f + 0.76f * fx) * sq), 0, size - 1);
                        int c = pixels[sy * size + sx];
                        int pr = Color.red(c), pg = Color.green(c), pb = Color.blue(c);
                        float dist = (float) Math.sqrt((pr - bgR) * (pr - bgR)
                                + (pg - bgG) * (pg - bgG)
                                + (pb - bgB) * (pb - bgB));
                        float val = Math.min(1f, Math.max(0f, (dist - 18f) / 45f));
                        patch[py * 16 + px] = val;
                        fillSum += val;
                        if (val > 0.4f) {
                            float lum = 0.299f * pr + 0.587f * pg + 0.114f * pb;
                            if (lum > 185f) bright++;
                            else if (lum < 115f) dark++;
                        }
                    }
                }

                float fill = fillSum / 256f;
                if (fill < 0.08f) {
                    grid[gr][gc] = '.';
                    continue;
                }

                boolean isWhite = bright > dark * 0.7f;
                int startIdx = isWhite ? 0 : 6;
                int endIdx = isWhite ? 6 : 12;

                char bestChar = '.';
                float bestNcc = -1f;
                for (int t = startIdx; t < endIdx; t++) {
                    float score = ncc(patch, PieceTemplates.TEMPLATES[t]);
                    if (score > bestNcc) {
                        bestNcc = score;
                        bestChar = PieceTemplates.PIECE_CHARS[t];
                    }
                }

                if (bestNcc < 0.25f) {
                    grid[gr][gc] = '.';
                } else {
                    grid[gr][gc] = bestChar;
                    totalConf += bestNcc;
                    pieceCount++;
                }
            }
        }

        boolean flipped = forcedFlipped != null ? forcedFlipped : inferFlipped(grid);

        RecognizedBoard result = new RecognizedBoard();
        result.flipped = flipped;
        result.avgConfidence = pieceCount > 0 ? totalConf / pieceCount : 0f;
        for (int gr = 0; gr < 8; gr++) {
            for (int gc = 0; gc < 8; gc++) {
                int r = flipped ? 7 - gr : gr;
                int c = flipped ? 7 - gc : gc;
                result.board[r][c] = grid[gr][gc];
            }
        }
        result.placementFen = buildPlacementFen(result.board);
        return result;
    }

    /**
     * Rejects illegal positions (missing/duplicate kings, pawns on rank 1/8, adjacent kings, >16 pieces).
     */
    public static boolean isLegalPosition(char[][] board) {
        if (board == null || board.length != 8) return false;
        int wk = 0, bk = 0, wkR = -1, wkC = -1, bkR = -1, bkC = -1;
        int wCount = 0, bCount = 0, wPawns = 0, bPawns = 0;

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char p = board[r][c];
                if (p == '.') continue;
                if (Character.isUpperCase(p)) {
                    wCount++;
                    if (p == 'K') { wk++; wkR = r; wkC = c; }
                    if (p == 'P') {
                        wPawns++;
                        if (r == 0 || r == 7) return false;
                    }
                } else {
                    bCount++;
                    if (p == 'k') { bk++; bkR = r; bkC = c; }
                    if (p == 'p') {
                        bPawns++;
                        if (r == 0 || r == 7) return false;
                    }
                }
            }
        }

        if (wk != 1 || bk != 1) return false;
        if (wCount > 16 || bCount > 16 || wPawns > 8 || bPawns > 8) return false;
        if (Math.abs(wkR - bkR) <= 1 && Math.abs(wkC - bkC) <= 1) return false;
        return true;
    }

    public static boolean isLegalFen(String fen) {
        if (fen == null || fen.trim().isEmpty()) return false;
        String[] parts = fen.trim().split("\\s+");
        String[] rows = parts[0].split("/");
        if (rows.length != 8) return false;
        char[][] board = new char[8][8];
        for (int r = 0; r < 8; r++) {
            int c = 0;
            for (int i = 0; i < rows[r].length(); i++) {
                char ch = rows[r].charAt(i);
                if (Character.isDigit(ch)) {
                    int emp = ch - '0';
                    for (int k = 0; k < emp && c < 8; k++) board[r][c++] = '.';
                } else if ("pnbrqkPNBRQK".indexOf(ch) >= 0) {
                    if (c >= 8) return false;
                    board[r][c++] = ch;
                } else {
                    return false;
                }
            }
            if (c != 8) return false;
        }
        return isLegalPosition(board);
    }

    private static boolean inferFlipped(char[][] grid) {
        int whiteKingRow = -1, blackKingRow = -1;
        int whiteRowSum = 0, whiteCount = 0;
        int blackRowSum = 0, blackCount = 0;

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char p = grid[r][c];
                if (p == '.') continue;
                if (p == 'K') whiteKingRow = r;
                else if (p == 'k') blackKingRow = r;
                if (Character.isUpperCase(p)) {
                    whiteRowSum += r;
                    whiteCount++;
                } else {
                    blackRowSum += r;
                    blackCount++;
                }
            }
        }

        if (whiteKingRow >= 0 && blackKingRow >= 0 && whiteKingRow != blackKingRow) {
            return whiteKingRow < blackKingRow;
        }
        if (whiteCount > 0 && blackCount > 0) {
            return (whiteRowSum / (float) whiteCount) < (blackRowSum / (float) blackCount);
        }
        return false;
    }

    public static String buildPlacementFen(char[][] board) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < 8; r++) {
            int empty = 0;
            for (int c = 0; c < 8; c++) {
                char p = board[r][c];
                if (p == '.') {
                    empty++;
                } else {
                    if (empty > 0) {
                        sb.append(empty);
                        empty = 0;
                    }
                    sb.append(p);
                }
            }
            if (empty > 0) sb.append(empty);
            if (r < 7) sb.append('/');
        }
        return sb.toString();
    }

    private static float ncc(float[] a, float[] b) {
        float ma = 0f, mb = 0f;
        for (int i = 0; i < 256; i++) {
            ma += a[i];
            mb += b[i];
        }
        ma /= 256f;
        mb /= 256f;
        float num = 0f, da = 0f, db = 0f;
        for (int i = 0; i < 256; i++) {
            float va = a[i] - ma;
            float vb = b[i] - mb;
            num += va * vb;
            da += va * va;
            db += vb * vb;
        }
        return num / (float) (Math.sqrt(da * db) + 1e-6);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
