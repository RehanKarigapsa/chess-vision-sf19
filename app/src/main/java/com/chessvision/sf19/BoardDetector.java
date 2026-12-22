package com.chessvision.sf19;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import java.util.List;

/**
 * Detects an 8x8 chessboard from screen-capture Bitmaps and tracks legal moves
 * automatically using per-square visual signatures and stability debouncing.
 */
public class BoardDetector {

    public static class SquareSig {
        public float meanR, meanG, meanB;
        public float occupiedScore;
        public boolean occupied;
        public boolean isLight;
    }

    /**
     * Heuristic auto-detector for a square 8x8 chessboard in a screen Bitmap.
     * Downscales internally for fast scanning (~10-20ms on mobile).
     */
    public static Rect autoDetectBoard(Bitmap bmp) {
        if (bmp == null) return null;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w < 200 || h < 200) return null;

        // Downscale to ~360px wide for fast grid search
        float scale = 360f / w;
        int sw = Math.max(180, Math.round(w * scale));
        int sh = Math.max(180, Math.round(h * scale));
        Bitmap small = Bitmap.createScaledBitmap(bmp, sw, sh, false);

        int[] pixels = new int[sw * sh];
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh);
        small.recycle();

        float[] lum = new float[sw * sh];
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            lum[i] = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c);
        }

        float[] rowEnergy = new float[sh];
        float[] colEnergy = new float[sw];
        for (int y = 1; y < sh - 1; y++) {
            float sum = 0;
            for (int x = 1; x < sw - 1; x += 2) {
                sum += Math.abs(lum[(y + 1) * sw + x] - lum[(y - 1) * sw + x]);
            }
            rowEnergy[y] = sum / (sw / 2f);
        }
        for (int x = 1; x < sw - 1; x++) {
            float sum = 0;
            for (int y = 1; y < sh - 1; y += 2) {
                sum += Math.abs(lum[y * sw + (x + 1)] - lum[y * sw + (x - 1)]);
            }
            colEnergy[x] = sum / (sh / 2f);
        }

        int maxDim = Math.min(sw, sh);
        int minSize = Math.max(120, Math.round(maxDim * 0.45f));
        int maxSize = Math.round(maxDim * 0.98f);

        float bestScore = 0;
        Rect bestRect = null;

        for (int size = minSize; size <= maxSize; size += 8) {
            float sq = size / 8f;
            for (int y = 0; y <= sh - size; y += 6) {
                float yScore = 0;
                for (int k = 1; k < 8; k++) {
                    int gy = Math.round(y + k * sq);
                    if (gy >= 0 && gy < sh) yScore += rowEnergy[gy];
                }
                if (yScore < 40) continue;

                for (int x = 0; x <= sw - size; x += 6) {
                    float xScore = 0;
                    for (int k = 1; k < 8; k++) {
                        int gx = Math.round(x + k * sq);
                        if (gx >= 0 && gx < sw) xScore += colEnergy[gx];
                    }
                    if (xScore < 40) continue;

                    float evenSum = 0, oddSum = 0;
                    for (int r = 0; r < 8; r++) {
                        for (int c = 0; c < 8; c++) {
                            int sx = Math.min(sw - 1, Math.round(x + (c + 0.15f) * sq));
                            int sy = Math.min(sh - 1, Math.round(y + (r + 0.15f) * sq));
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
     * Extracts 8x8 square signatures from `bmp` inside `boardRect`.
     * Indexed by [row][col] in standard chess coordinates (row 0 = rank 8).
     */
    public static SquareSig[][] extractSignatures(Bitmap bmp, Rect boardRect, boolean flipped) {
        if (bmp == null || boardRect == null) return null;
        int left = Math.max(0, boardRect.left);
        int top = Math.max(0, boardRect.top);
        int size = Math.min(boardRect.width(), Math.min(bmp.getWidth() - left, bmp.getHeight() - top));
        if (size < 80) return null;

        SquareSig[][] sigs = new SquareSig[8][8];
        float sqSize = size / 8f;

        int[] pixels = new int[size * size];
        bmp.getPixels(pixels, 0, size, left, top, size, size);

        float lightBase = 0, darkBase = 0;
        int lightCount = 0, darkCount = 0;

        for (int gr = 0; gr < 8; gr++) {
            for (int gc = 0; gc < 8; gc++) {
                int chessRow = flipped ? 7 - gr : gr;
                int chessCol = flipped ? 7 - gc : gc;
                boolean isLight = (gr + gc) % 2 == 0;

                int x0 = Math.floorDiv((int) ((gc + 0.22f) * sqSize), 1);
                int x1 = Math.min(size - 1, (int) Math.ceil((gc + 0.78f) * sqSize));
                int y0 = Math.floorDiv((int) ((gr + 0.22f) * sqSize), 1);
                int y1 = Math.min(size - 1, (int) Math.ceil((gr + 0.78f) * sqSize));

                double sumR = 0, sumG = 0, sumB = 0, sumL = 0, sumL2 = 0, edgeSum = 0;
                int count = 0;

                for (int py = y0; py < y1; py += 2) {
                    for (int px = x0; px < x1; px += 2) {
                        int c = pixels[py * size + px];
                        int r = Color.red(c);
                        int g = Color.green(c);
                        int b = Color.blue(c);
                        double l = 0.299 * r + 0.587 * g + 0.114 * b;
                        sumR += r;
                        sumG += g;
                        sumB += b;
                        sumL += l;
                        sumL2 += l * l;
                        if (px > x0 + 1) {
                            int cl = pixels[py * size + (px - 2)];
                            double ll = 0.299 * Color.red(cl) + 0.587 * Color.green(cl) + 0.114 * Color.blue(cl);
                            edgeSum += Math.abs(l - ll);
                        }
                        count++;
                    }
                }

                SquareSig sig = new SquareSig();
                sig.isLight = isLight;
                if (count > 0) {
                    sig.meanR = (float) (sumR / count);
                    sig.meanG = (float) (sumG / count);
                    sig.meanB = (float) (sumB / count);
                    double meanL = sumL / count;
                    double var = Math.max(0, sumL2 / count - meanL * meanL);
                    sig.occupiedScore = (float) (Math.sqrt(var) * 0.65 + (edgeSum / count) * 1.4);
                }
                sigs[chessRow][chessCol] = sig;
            }
        }

        // Adaptive empty-square threshold from quietest squares
        float minLight = Float.MAX_VALUE, minDark = Float.MAX_VALUE;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                SquareSig s = sigs[r][c];
                if (s.isLight && s.occupiedScore < minLight) minLight = s.occupiedScore;
                if (!s.isLight && s.occupiedScore < minDark) minDark = s.occupiedScore;
            }
        }
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                SquareSig s = sigs[r][c];
                float base = s.isLight ? minLight : minDark;
                s.occupied = s.occupiedScore > base + 10f;
            }
        }

        return sigs;
    }

    private static float squareDelta(SquareSig a, SquareSig b) {
        if (a == null || b == null) return 0f;
        float dr = a.meanR - b.meanR;
        float dg = a.meanG - b.meanG;
        float db = a.meanB - b.meanB;
        float colorDist = (float) Math.sqrt(dr * dr + dg * dg + db * db);
        return colorDist + Math.abs(a.occupiedScore - b.occupiedScore) * 1.2f;
    }

    public static boolean isStable(SquareSig[][] a, SquareSig[][] b) {
        if (a == null || b == null) return false;
        int changed = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if (squareDelta(a[r][c], b[r][c]) > 12f) changed++;
            }
        }
        return changed == 0;
    }

    /**
     * Matches observed square differences between prev and curr against legal moves.
     */
    public static ChessGame.Move detectLegalMove(ChessGame game, SquareSig[][] prev, SquareSig[][] curr) {
        if (prev == null || curr == null) return null;
        List<ChessGame.Move> legalMoves = game.getLegalMoves();
        if (legalMoves.isEmpty()) return null;

        float[][] deltas = new float[8][8];
        int totalChanged = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                deltas[r][c] = squareDelta(prev[r][c], curr[r][c]);
                if (deltas[r][c] > 14f) totalChanged++;
            }
        }
        if (totalChanged < 2) return null;

        ChessGame.Move bestMove = null;
        float bestScore = -1e6f;
        float secondBest = -1e6f;

        for (ChessGame.Move m : legalMoves) {
            float fromDelta = deltas[m.fromRow][m.fromCol];
            float toDelta = deltas[m.toRow][m.toCol];
            if (fromDelta < 10f || toDelta < 10f) continue;

            float fromEmptyBonus = curr[m.fromRow][m.fromCol].occupied ? -25f : 25f;
            float toOccBonus = curr[m.toRow][m.toCol].occupied ? 25f : -25f;

            float otherPenalty = 0f;
            for (int r = 0; r < 8; r++) {
                for (int c = 0; c < 8; c++) {
                    if ((r == m.fromRow && c == m.fromCol) || (r == m.toRow && c == m.toCol)) continue;
                    if (deltas[r][c] > 22f) otherPenalty += deltas[r][c] * 0.35f;
                }
            }
            float promoBonus = m.promotion == 'q' ? 5f : 0f;
            float score = fromDelta + toDelta + fromEmptyBonus + toOccBonus + promoBonus - otherPenalty;

            if (score > bestScore) {
                secondBest = bestScore;
                bestScore = score;
                bestMove = m;
            } else if (score > secondBest) {
                secondBest = score;
            }
        }

        if (bestMove != null && bestScore > 38f && (bestScore - secondBest) > 6f) {
            return bestMove;
        }
        return null;
    }
}
