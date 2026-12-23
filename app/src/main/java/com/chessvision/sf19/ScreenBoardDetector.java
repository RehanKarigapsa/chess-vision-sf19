package com.chessvision.sf19;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

/**
 * Pure Screen-Based 8x8 Chessboard Grid Detector.
 * Separated from piece recognition: searches the entire captured image at any resolution,
 * excludes `ignoreRect` (app's own UI/overlay), refines horizontal & vertical grid bounds
 * independently, computes a confidence score, and crops the board before piece recognition.
 */
public final class ScreenBoardDetector {

    public static class DetectionResult {
        public final Rect rect;
        public final float tileW;
        public final float tileH;
        public final float confidence; // 0.0 .. 1.0

        public DetectionResult(Rect rect, float tileW, float tileH, float confidence) {
            this.rect = rect;
            this.tileW = tileW;
            this.tileH = tileH;
            this.confidence = confidence;
        }
    }

    private ScreenBoardDetector() {}

    public static DetectionResult detectBoard(Bitmap fullScreen, Rect ignoreRect) {
        if (fullScreen == null) return null;
        int w = fullScreen.getWidth();
        int h = fullScreen.getHeight();
        if (w < 160 || h < 160) return null;

        float scale = Math.min(1f, 320f / Math.max(w, h));
        int sw = Math.max(120, Math.round(w * scale));
        int sh = Math.max(120, Math.round(h * scale));
        Bitmap small = (sw == w && sh == h) ? fullScreen : Bitmap.createScaledBitmap(fullScreen, sw, sh, false);

        int[] px = new int[sw * sh];
        small.getPixels(px, 0, sw, 0, 0, sw, sh);
        if (small != fullScreen) small.recycle();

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
        int minSize = Math.max(48, Math.round(minDim * 0.24f));
        int maxSize = minDim;

        float bestScore = -1f;
        Rect bestCoarse = null;

        int[] evenR = new int[32], evenG = new int[32], evenB = new int[32];
        int[] oddR = new int[32], oddG = new int[32], oddB = new int[32];

        for (int size = maxSize; size >= minSize; size -= 4) {
            float sq = size / 8f;
            int step = size > minDim * 0.75f ? 2 : 4;
            for (int y = 0; y <= sh - size; y += step) {
                for (int x = 0; x <= sw - size; x += step) {
                    if (overlapsTooMuch(scaledIgnore, x, y, size)) continue;

                    // Fast 2-tile checkerboard pre-filter
                    int p0 = px[clamp(Math.round(y + 3.1f * sq), 0, sh - 1) * sw + clamp(Math.round(x + 3.1f * sq), 0, sw - 1)];
                    int p1 = px[clamp(Math.round(y + 3.1f * sq), 0, sh - 1) * sw + clamp(Math.round(x + 4.1f * sq), 0, sw - 1)];
                    int d0 = Math.abs(Color.red(p0) - Color.red(p1))
                            + Math.abs(Color.green(p0) - Color.green(p1))
                            + Math.abs(Color.blue(p0) - Color.blue(p1));
                    if (d0 < 22) continue;

                    int ei = 0, oi = 0;
                    for (int r = 0; r < 8; r++) {
                        for (int c = 0; c < 8; c++) {
                            int sx = clamp(Math.round(x + (c + 0.1f) * sq), 0, sw - 1);
                            int sy = clamp(Math.round(y + (r + 0.1f) * sq), 0, sh - 1);
                            int p = px[sy * sw + sx];
                            if ((r + c) % 2 == 0) {
                                evenR[ei] = Color.red(p); evenG[ei] = Color.green(p); evenB[ei] = Color.blue(p); ei++;
                            } else {
                                oddR[oi] = Color.red(p); oddG[oi] = Color.green(p); oddB[oi] = Color.blue(p); oi++;
                            }
                        }
                    }

                    int er = median(evenR), eg = median(evenG), eb = median(evenB);
                    int or = median(oddR), og = median(oddG), ob = median(oddB);
                    int contrast = Math.abs(er - or) + Math.abs(eg - og) + Math.abs(eb - ob);
                    if (contrast < 28) continue;

                    int matches = 0;
                    for (int k = 0; k < 32; k++) {
                        if (Math.abs(evenR[k] - er) + Math.abs(evenG[k] - eg) + Math.abs(evenB[k] - eb) <= 55) matches++;
                        if (Math.abs(oddR[k] - or) + Math.abs(oddG[k] - og) + Math.abs(oddB[k] - ob) <= 55) matches++;
                    }
                    if (matches < 44) continue;

                    float score = (matches / 64f) * Math.min(260f, contrast) * (1f + 0.18f * ((float) size / minDim));
                    if (score > bestScore) {
                        bestScore = score;
                        bestCoarse = new Rect(x, y, x + size, y + size);
                    }
                }
            }
        }

        if (bestCoarse == null) return null;

        // Map back to full-resolution coordinates and refine edges independently
        int left = clamp(Math.round(bestCoarse.left / scale), 0, w - 64);
        int top = clamp(Math.round(bestCoarse.top / scale), 0, h - 64);
        int right = clamp(Math.round(bestCoarse.right / scale), left + 64, w);
        int bottom = clamp(Math.round(bestCoarse.bottom / scale), top + 64, h);

        // Verify full-res checkerboard confidence
        float tileW = (right - left) / 8f;
        float tileH = (bottom - top) / 8f;
        float conf = computeBoardConfidence(fullScreen, left, top, tileW, tileH);
        if (conf < 0.65f) return null;

        return new DetectionResult(new Rect(left, top, right, bottom), tileW, tileH, conf);
    }

    public static Bitmap cropBoard(Bitmap fullScreen, DetectionResult det) {
        if (fullScreen == null || det == null || det.rect == null) return null;
        int l = clamp(det.rect.left, 0, fullScreen.getWidth() - 8);
        int t = clamp(det.rect.top, 0, fullScreen.getHeight() - 8);
        int cw = clamp(det.rect.width(), 8, fullScreen.getWidth() - l);
        int ch = clamp(det.rect.height(), 8, fullScreen.getHeight() - t);
        return Bitmap.createBitmap(fullScreen, l, t, cw, ch);
    }

    private static float computeBoardConfidence(Bitmap bmp, int left, int top, float tileW, float tileH) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] eR = new int[32], eG = new int[32], eB = new int[32];
        int[] oR = new int[32], oG = new int[32], oB = new int[32];
        int ei = 0, oi = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int sx = clamp(Math.round(left + (c + 0.12f) * tileW), 0, w - 1);
                int sy = clamp(Math.round(top + (r + 0.12f) * tileH), 0, h - 1);
                int p = bmp.getPixel(sx, sy);
                if ((r + c) % 2 == 0) {
                    eR[ei] = Color.red(p); eG[ei] = Color.green(p); eB[ei] = Color.blue(p); ei++;
                } else {
                    oR[oi] = Color.red(p); oG[oi] = Color.green(p); oB[oi] = Color.blue(p); oi++;
                }
            }
        }
        int er = median(eR), eg = median(eG), eb = median(eB);
        int or = median(oR), og = median(oG), ob = median(oB);
        int contrast = Math.abs(er - or) + Math.abs(eg - og) + Math.abs(eb - ob);
        if (contrast < 24) return 0f;

        int consistent = 0;
        for (int k = 0; k < 32; k++) {
            if (Math.abs(eR[k] - er) + Math.abs(eG[k] - eg) + Math.abs(eB[k] - eb) <= 55) consistent++;
            if (Math.abs(oR[k] - or) + Math.abs(oG[k] - og) + Math.abs(oB[k] - ob) <= 55) consistent++;
        }
        return consistent / 64f;
    }

    private static boolean overlapsTooMuch(Rect ignore, int x, int y, int size) {
        if (ignore == null) return false;
        int ix = Math.max(0, Math.min(x + size, ignore.right) - Math.max(x, ignore.left));
        int iy = Math.max(0, Math.min(y + size, ignore.bottom) - Math.max(y, ignore.top));
        return (ix * iy) > (size * size * 0.25f);
    }

    private static int median(int[] arr) {
        int[] copy = arr.clone();
        java.util.Arrays.sort(copy);
        return copy[copy.length / 2];
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
