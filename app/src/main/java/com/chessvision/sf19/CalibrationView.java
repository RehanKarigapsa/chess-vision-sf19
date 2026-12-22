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
 * Interactive View for manual board calibration: displays the captured screen
 * and lets the user drag a square box over the chessboard with a live 8x8 grid.
 */
public class CalibrationView extends View {

    private final Bitmap screenBmp;
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadePaint = new Paint();

    private RectF imgRect = new RectF();
    private float startX, startY;
    private RectF boxRect = new RectF(); // in view coordinates
    private boolean hasBox = false;

    public CalibrationView(Context context, Bitmap screenBmp) {
        super(context);
        this.screenBmp = screenBmp;
        gridPaint.setColor(Color.argb(190, 104, 211, 145));
        gridPaint.setStrokeWidth(2f);
        boxPaint.setColor(Color.parseColor("#68D391"));
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(5f);
        shadePaint.setColor(Color.argb(120, 0, 0, 0));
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

        if (!hasBox) {
            float sq = dw * 0.96f;
            float bx = left + (dw - sq) / 2f;
            float by = top + (dh - sq) / 2f;
            boxRect.set(bx, by, bx + sq, by + sq);
            hasBox = true;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (screenBmp == null) return;
        canvas.drawBitmap(screenBmp, null, imgRect, null);
        if (hasBox && boxRect.width() > 20) {
            // Dim outside box
            canvas.drawRect(imgRect.left, imgRect.top, imgRect.right, boxRect.top, shadePaint);
            canvas.drawRect(imgRect.left, boxRect.bottom, imgRect.right, imgRect.bottom, shadePaint);
            canvas.drawRect(imgRect.left, boxRect.top, boxRect.left, boxRect.bottom, shadePaint);
            canvas.drawRect(boxRect.right, boxRect.top, imgRect.right, boxRect.bottom, shadePaint);

            canvas.drawRect(boxRect, boxPaint);
            float sq = boxRect.width() / 8f;
            for (int k = 1; k < 8; k++) {
                canvas.drawLine(boxRect.left + k * sq, boxRect.top, boxRect.left + k * sq, boxRect.bottom, gridPaint);
                canvas.drawLine(boxRect.left, boxRect.top + k * sq, boxRect.right, boxRect.top + k * sq, gridPaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = Math.max(imgRect.left, Math.min(imgRect.right, event.getX()));
        float y = Math.max(imgRect.top, Math.min(imgRect.bottom, event.getY()));
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                startX = x;
                startY = y;
                hasBox = true;
                boxRect.set(x, y, x, y);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                float dx = x - startX;
                float dy = y - startY;
                float size = Math.max(Math.abs(dx), Math.abs(dy));
                float left = dx >= 0 ? startX : startX - size;
                float top = dy >= 0 ? startY : startY - size;
                if (left < imgRect.left) left = imgRect.left;
                if (top < imgRect.top) top = imgRect.top;
                size = Math.min(size, Math.min(imgRect.right - left, imgRect.bottom - top));
                boxRect.set(left, top, left + size, top + size);
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }

    /**
     * Returns normalized [left, top, right, bottom] in [0..1] relative to the captured screen.
     */
    public float[] getNormalizedRect() {
        if (!hasBox || imgRect.width() <= 0 || imgRect.height() <= 0 || boxRect.width() < 20) {
            return null;
        }
        return new float[]{
                (boxRect.left - imgRect.left) / imgRect.width(),
                (boxRect.top - imgRect.top) / imgRect.height(),
                (boxRect.right - imgRect.left) / imgRect.width(),
                (boxRect.bottom - imgRect.top) / imgRect.height()
        };
    }
}
