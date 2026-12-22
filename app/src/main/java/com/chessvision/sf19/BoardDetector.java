package com.chessvision.sf19;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import java.util.Arrays;

/**
 * Full-board 64-square Chessboard & Piece Recognizer.
 * Locates the 8x8 board in screen captures (ignoring the floating overlay),
 * classifies every square into '.', P/N/B/R/Q/K, p/n/b/r/q/k using 16x16
 * foreground-silhouette Normalized Cross-Correlation, and auto-detects orientation.
 */
public class BoardDetector {

    public static class RecognizedBoard {
        public final char[][] board = new char[8][8]; // [row 0=rank8][col 0=a]
        public boolean flipped;
        public float avgConfidence;
        public String placementFen;
    }

    /**
     * Auto-detects the 8x8 square chessboard in `bmp`, ignoring `ignoreRect` (floating overlay).
     */
    public static Rect autoDetectBoard(Bitmap bmp, Rect ignoreRect) {
        if (bmp == null) return null;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w < 160 || h < 160) return null;

        float scale = Math.min(1f, 360f / w);
        int sw = Math.max(160, Math.round(w * scale));
        int sh = Math.max(160, Math.round(h * scale));
        Bitmap small = (sw == w && sh == h) ? bmp : Bitmap.createScaledBitmap(bmp, sw, sh, false);

        int[] pixels = new int[sw * sh];
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh);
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

        float[] lum = new float[sw * sh];
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            lum[i] = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c);
        }

        float[] rowEnergy = new float[sh];
        float[] colEnergy = new float[sw];
        for (int y = 1; y < sh - 1; y++) {
            float sum = 0;
            for (int x = 4; x < sw - 4; x += 2) {
                sum += Math.abs(lum[(y + 1) * sw + x] - lum[(y - 1) * sw + x]);
            }
            rowEnergy[y] = sum / ((sw - 8) / 2f);
        }
        for (int x = 1; x < sw - 1; x++) {
            float sum = 0;
            for (int y = 4; y < sh - 4; y += 2) {
                sum += Math.abs(lum[y * sw + (x + 1)] - lum[y * sw + (x - 1)]);
            }
            colEnergy[x] = sum / ((sh - 8) / 2f);
        }

        float bestScore = 0;
        Rect bestRect = null;

        // 1. Prioritize full-width mobile boards (x=0, size=sw) with fine 2px y-step
        int minFull = Math.round(sw * 0.85f);
        for (int size = sw; size >= minFull; size -= 4) {
            float sq = size / 8f;
            int x = (sw - size) / 2;
            for (int y = 0; y <= sh - size; y += 2) {
                if (scaledIgnore != null && Rect.intersects(scaledIgnore, new Rect(x, y, x + size, y + size))) {
                    // Only skip if overlay covers >30% of the candidate board
                    Rect inter = new Rect();
                    if (inter.setIntersect(scaledIgnore, new Rect(x, y, x + size, y + size))) {
                        if (inter.width() * inter.height() > size * size * 0.30f) continue;
                    }
                }
                float yScore = 0;
                for (int k = 0; k <= 8; k++) {
                    int gy = Math.round(y + k * sq);
                    float peak = 0;
                    for (int d = -1; d <= 1; d++) {
                        int idx = Math.max(0, Math.min(sh - 1, gy + d));
                        if (rowEnergy[idx] > peak) peak = rowEnergy[idx];
                    }
                    yScore += peak;
                }
                if (yScore < 45f) continue;

                float evenSum = 0, oddSum = 0;
                for (int r = 2; r <= 5; r++) {
                    for (int c = 0; c < 8; c++) {
                        int sx = Math.min(sw - 1, Math.round(x + (c + 0.14f) * sq));
                        int sy = Math.min(sh - 1, Math.round(y + (r + 0.14f) * sq));
                        float l = lum[sy * sw + sx];
                        if ((r + c) % 2 == 0) evenSum += l;
                        else oddSum += l;
                    }
                }
                float parity = Math.abs(evenSum / 16f - oddSum / 16f);
                if (parity < 14f) continue;

                float total = yScore * (1f + parity / 45f);
                if (total > bestScore) {
                    bestScore = total;
                    bestRect = new Rect(
                            Math.round(x / scale),
                            Math.round(y / scale),
                            Math.round((x + size) / scale),
                            Math.round((y + size) / scale)
                    );
                }
            }
        }

        if (bestRect != null) return bestRect;

        // 2. General fallback search for smaller / tablet / windowed boards
        int maxDim = Math.min(sw, sh);
        int minSize = Math.max(120, Math.round(maxDim * 0.45f));
        int maxSize = Math.round(maxDim * 0.98f);

        for (int size = minSize; size <= maxSize; size += 8) {
            float sq = size / 8f;
            for (int y = 0; y <= sh - size; y += 6) {
                float yScore = 0;
                for (int k = 1; k < 8; k++) {
                    int gy = Math.round(y + k * sq);
                    if (gy >= 0 && gy < sh) yScore += rowEnergy[gy];
                }
                if (yScore < 40f) continue;

                for (int x = 0; x <= sw - size; x += 6) {
                    float xScore = 0;
                    for (int k = 1; k < 8; k++) {
                        int gx = Math.round(x + k * sq);
                        if (gx >= 0 && gx < sw) xScore += colEnergy[gx];
                    }
                    if (xScore < 40f) continue;

                    float evenSum = 0, oddSum = 0;
                    for (int r = 0; r < 8; r++) {
                        for (int c = 0; c < 8; c++) {
                            int sx = Math.min(sw - 1, Math.round(x + (c + 0.14f) * sq));
                            int sy = Math.min(sh - 1, Math.round(y + (r + 0.14f) * sq));
                            float l = lum[sy * sw + sx];
                            if ((r + c) % 2 == 0) evenSum += l;
                            else oddSum += l;
                        }
                    }
                    float parity = Math.abs(evenSum / 32f - oddSum / 32f);
                    if (parity < 12f) continue;

                    float total = (xScore + yScore) * (1f + parity / 40f);
                    if (total > bestScore) {
                        bestScore = total;
                        bestRect = new Rect(
                                Math.round(x / scale),
                                Math.round(y / scale),
                                Math.round((x + size) / scale),
                                Math.round((y + size) / scale)
                        );
                    }
                }
            }
        }
        return bestRect;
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
                // Sample 4 outer corners (8% inset) to get local square background color
                // (handles both normal squares AND highlighted last-move squares!)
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

        boolean flipped;
        if (forcedFlipped != null) {
            flipped = forcedFlipped;
        } else {
            flipped = inferFlipped(grid);
        }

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
