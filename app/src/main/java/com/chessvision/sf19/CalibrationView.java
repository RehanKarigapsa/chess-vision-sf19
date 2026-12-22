package com.chessvision.sf19;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * Full-screen & independent 64-tile Calibration View (in-app only).
 * - Covers the whole captured screen by default.
 * - Supports Whole-Grid resize/move (independent width & height) AND
 *   Single-Tile move/resize/separate so every one of the 64 tiles can be
 *   positioned independently with its own chess coordinates.
 */
public class CalibrationView extends View {

    public interface OnTileSelectedListener {
        void onTileSelected(int row, int col, String coordName, RectF normRect);
    }

    private final Bitmap screenBmp;
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF imgRect = new RectF();
    private final RectF[][] tileRects = new RectF[8][8]; // in view coordinates
    private boolean initialized = false;

    private boolean wholeGridMode = false;
    private int selRow = 3, selCol = 4; // default e5/e4
    private boolean flipped = false;
    private OnTileSelectedListener listener;

    private int dragMode = 0; // 0=none, 1=move tile, 2=resize tile BR, 3=move whole grid, 4=resize whole grid BR
    private float lastX, lastY;
    private final RectF wholeBox = new RectF();

    public CalibrationView(Context context, Bitmap screenBmp, float[] existingNormTiles, boolean flipped) {
        super(context);
        this.screenBmp = screenBmp;
        this.flipped = flipped;

        gridPaint.setColor(Color.argb(200, 104, 211, 145));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(2f);

        selectedPaint.setColor(Color.parseColor("#F6E05E"));
        selectedPaint.setStyle(Paint.Style.STROKE);
        selectedPaint.setStrokeWidth(4f);

        handlePaint.setColor(Color.parseColor("#F6E05E"));
        handlePaint.setStyle(Paint.Style.FILL);

        coordPaint.setColor(Color.WHITE);
        coordPaint.setTextSize(22f);
        coordPaint.setFakeBoldText(true);
        coordPaint.setShadowLayer(3f, 1f, 1f, Color.BLACK);

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                tileRects[r][c] = new RectF();
            }
        }
        this.pendingNormTiles = existingNormTiles;
    }

    private float[] pendingNormTiles;

    public void setOnTileSelectedListener(OnTileSelectedListener listener) {
        this.listener = listener;
    }

    public void setWholeGridMode(boolean whole) {
        this.wholeGridMode = whole;
        invalidate();
    }

    public void setFlipped(boolean flipped) {
        this.flipped = flipped;
        notifySelected();
        invalidate();
    }

    public void fillWholeScreen() {
        if (imgRect.width() <= 0 || imgRect.height() <= 0) return;
        distributeGrid(imgRect);
        invalidate();
        notifySelected();
    }

    public void nudgeSelectedSize(float deltaPx) {
        RectF r = tileRects[selRow][selCol];
        float nw = Math.max(18f, r.width() + deltaPx);
        float nh = Math.max(18f, r.height() + deltaPx);
        r.right = Math.min(imgRect.right, r.left + nw);
        r.bottom = Math.min(imgRect.bottom, r.top + nh);
        invalidate();
        notifySelected();
    }

    private void distributeGrid(RectF bounds) {
        wholeBox.set(bounds);
        float tw = bounds.width() / 8f;
        float th = bounds.height() / 8f;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                tileRects[r][c].set(
                        bounds.left + c * tw,
                        bounds.top + r * th,
                        bounds.left + (c + 1) * tw,
                        bounds.top + (r + 1) * th
                );
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (screenBmp == null || w <= 0 || h <= 0) return;
        float bw = screenBmp.getWidth();
        float bh = screenBmp.getHeight();
        float scale = Math.min(w / bw, h / bh);
        float dw = bw * scale;
        float dh = bh * scale;
        float left = (w - dw) / 2f;
        float top = (h - dh) / 2f;
        imgRect.set(left, top, left + dw, top + dh);

        if (!initialized) {
            if (pendingNormTiles != null && pendingNormTiles.length == 256) {
                int idx = 0;
                for (int r = 0; r < 8; r++) {
                    for (int c = 0; c < 8; c++) {
                        tileRects[r][c].set(
                                imgRect.left + pendingNormTiles[idx++] * imgRect.width(),
                                imgRect.top + pendingNormTiles[idx++] * imgRect.height(),
                                imgRect.left + pendingNormTiles[idx++] * imgRect.width(),
                                imgRect.top + pendingNormTiles[idx++] * imgRect.height()
                        );
                    }
                }
                wholeBox.set(tileRects[0][0].left, tileRects[0][0].top,
                        tileRects[7][7].right, tileRects[7][7].bottom);
            } else {
                // Default: cover the WHOLE screen
                distributeGrid(imgRect);
            }
            initialized = true;
            notifySelected();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (screenBmp == null) return;
        canvas.drawBitmap(screenBmp, null, imgRect, null);

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                RectF tr = tileRects[r][c];
                boolean isSel = (!wholeGridMode && r == selRow && c == selCol);
                canvas.drawRect(tr, isSel ? selectedPaint : gridPaint);
                if (isSel) {
                    canvas.drawCircle(tr.right, tr.bottom, 12f, handlePaint);
                    canvas.drawText(coordFor(r, c), tr.left + 4f, tr.top + 22f, coordPaint);
                }
            }
        }

        if (wholeGridMode) {
            canvas.drawRect(wholeBox, selectedPaint);
            canvas.drawCircle(wholeBox.right, wholeBox.bottom, 14f, handlePaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = Math.max(imgRect.left, Math.min(imgRect.right, event.getX()));
        float y = Math.max(imgRect.top, Math.min(imgRect.bottom, event.getY()));

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                lastX = x;
                lastY = y;
                if (wholeGridMode) {
                    if (Math.hypot(x - wholeBox.right, y - wholeBox.bottom) < 36f) {
                        dragMode = 4;
                    } else if (wholeBox.contains(x, y)) {
                        dragMode = 3;
                    } else {
                        dragMode = 0;
                    }
                    return true;
                }

                // Check selected tile's resize handle first
                RectF sel = tileRects[selRow][selCol];
                if (Math.hypot(x - sel.right, y - sel.bottom) < 34f) {
                    dragMode = 2;
                    return true;
                }

                // Hit-test all 64 independent tiles
                for (int r = 0; r < 8; r++) {
                    for (int c = 0; c < 8; c++) {
                        if (tileRects[r][c].contains(x, y)) {
                            selRow = r;
                            selCol = c;
                            dragMode = 1;
                            notifySelected();
                            invalidate();
                            return true;
                        }
                    }
                }
                dragMode = 0;
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = x - lastX;
                float dy = y - lastY;
                lastX = x;
                lastY = y;

                if (dragMode == 1) {
                    // Move ONLY the selected tile independently
                    RectF tr = tileRects[selRow][selCol];
                    float w = tr.width(), h = tr.height();
                    float nl = Math.max(imgRect.left, Math.min(imgRect.right - w, tr.left + dx));
                    float nt = Math.max(imgRect.top, Math.min(imgRect.bottom - h, tr.top + dy));
                    tr.set(nl, nt, nl + w, nt + h);
                    notifySelected();
                    invalidate();
                } else if (dragMode == 2) {
                    // Resize ONLY the selected tile independently
                    RectF tr = tileRects[selRow][selCol];
                    float nr = Math.max(tr.left + 16f, Math.min(imgRect.right, tr.right + dx));
                    float nb = Math.max(tr.top + 16f, Math.min(imgRect.bottom, tr.bottom + dy));
                    tr.set(tr.left, tr.top, nr, nb);
                    notifySelected();
                    invalidate();
                } else if (dragMode == 3) {
                    float w = wholeBox.width(), h = wholeBox.height();
                    float nl = Math.max(imgRect.left, Math.min(imgRect.right - w, wholeBox.left + dx));
                    float nt = Math.max(imgRect.top, Math.min(imgRect.bottom - h, wholeBox.top + dy));
                    distributeGrid(new RectF(nl, nt, nl + w, nt + h));
                    invalidate();
                } else if (dragMode == 4) {
                    float nr = Math.max(wholeBox.left + 80f, Math.min(imgRect.right, wholeBox.right + dx));
                    float nb = Math.max(wholeBox.top + 80f, Math.min(imgRect.bottom, wholeBox.bottom + dy));
                    distributeGrid(new RectF(wholeBox.left, wholeBox.top, nr, nb));
                    invalidate();
                }
                return true;

            case MotionEvent.ACTION_UP:
                dragMode = 0;
                return true;
        }
        return super.onTouchEvent(event);
    }

    private String coordFor(int gr, int gc) {
        int r = flipped ? 7 - gr : gr;
        int c = flipped ? 7 - gc : gc;
        return "" + (char) ('a' + c) + (char) ('8' - r);
    }

    private void notifySelected() {
        if (listener == null || imgRect.width() <= 0 || imgRect.height() <= 0) return;
        RectF tr = tileRects[selRow][selCol];
        RectF norm = new RectF(
                (tr.left - imgRect.left) / imgRect.width(),
                (tr.top - imgRect.top) / imgRect.height(),
                (tr.right - imgRect.left) / imgRect.width(),
                (tr.bottom - imgRect.top) / imgRect.height()
        );
        listener.onTileSelected(selRow, selCol, coordFor(selRow, selCol), norm);
    }

    /**
     * Returns 256 floats: 64 independent [left, top, right, bottom] normalized [0..1] rects.
     */
    public float[] getNormalizedTileRects() {
        if (imgRect.width() <= 0 || imgRect.height() <= 0) return null;
        float[] out = new float[256];
        int idx = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                RectF tr = tileRects[r][c];
                out[idx++] = (tr.left - imgRect.left) / imgRect.width();
                out[idx++] = (tr.top - imgRect.top) / imgRect.height();
                out[idx++] = (tr.right - imgRect.left) / imgRect.width();
                out[idx++] = (tr.bottom - imgRect.top) / imgRect.height();
            }
        }
        return out;
    }
}
