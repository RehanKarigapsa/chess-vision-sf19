package com.chessvision.sf19;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Material 3 Expressive evaluation bar supporting both Horizontal and Vertical orientations.
 */
public class EvalBarView extends View {

    private float targetWhiteShare = 0.5f;
    private float currentWhiteShare = 0.5f;
    private String label = "0.00 (depth: 0)";
    private String shortScore = "0.0";
    private boolean vertical = false;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();

    public EvalBarView(Context context) {
        super(context);
        bgPaint.setColor(Color.parseColor("#2A2F3D"));
        whitePaint.setColor(Color.parseColor("#EAEFF7"));
        tickPaint.setColor(Color.argb(90, 120, 130, 150));
        tickPaint.setStrokeWidth(M3Expressive.dp(context, 1));
        pillBg.setColor(Color.argb(190, 16, 20, 29));

        textPaint.setColor(M3Expressive.PRIMARY);
        textPaint.setTextSize(M3Expressive.dp(context, 12));
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setVertical(boolean vertical) {
        this.vertical = vertical;
        requestLayout();
        invalidate();
    }

    public boolean isVertical() { return vertical; }

    public void setEval(Integer cp, Integer mate, int depth) {
        double share = 0.5;
        String scoreStr;
        if (mate != null) {
            scoreStr = (mate > 0 ? "+M" : "-M") + Math.abs(mate);
            shortScore = (mate > 0 ? "M" : "-M") + Math.abs(mate);
            share = mate > 0 ? 0.96 : 0.04;
        } else if (cp != null) {
            double pawns = cp / 100.0;
            scoreStr = String.format(java.util.Locale.US, "%+.2f", pawns);
            shortScore = String.format(java.util.Locale.US, "%+.1f", pawns);
            share = 1.0 / (1.0 + Math.exp(-0.42 * pawns));
            share = Math.max(0.05, Math.min(0.95, share));
        } else {
            scoreStr = "0.00";
            shortScore = "0.0";
        }
        this.targetWhiteShare = (float) share;
        this.label = scoreStr + " (depth: " + depth + ")";
        invalidate();
    }

    public void reset() {
        this.targetWhiteShare = 0.5f;
        this.label = "0.00 (depth: 0)";
        this.shortScore = "0.0";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (Math.abs(currentWhiteShare - targetWhiteShare) > 0.005f) {
            currentWhiteShare += (targetWhiteShare - currentWhiteShare) * 0.25f;
            postInvalidateOnAnimation();
        } else {
            currentWhiteShare = targetWhiteShare;
        }

        float radius = M3Expressive.dp(getContext(), vertical ? 8 : 10);
        rect.set(0, 0, w, h);
        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);

        canvas.drawRect(rect, bgPaint);

        if (vertical) {
            // White at bottom, Black at top
            float whiteH = h * currentWhiteShare;
            canvas.drawRect(0, h - whiteH, w, h, whitePaint);
            textPaint.setTextSize(M3Expressive.dp(getContext(), 9));
            textPaint.setColor(currentWhiteShare >= 0.5f ? Color.parseColor("#181C24") : Color.parseColor("#EAEFF7"));
            float y = currentWhiteShare >= 0.5f ? h - M3Expressive.dp(getContext(), 8) : M3Expressive.dp(getContext(), 14);
            canvas.drawText(shortScore, w * 0.5f, y, textPaint);
        } else {
            float splitX = w * currentWhiteShare;
            canvas.drawRect(0, 0, splitX, h, whitePaint);
            canvas.drawLine(w * 0.5f, 0, w * 0.5f, h * 0.22f, tickPaint);
            canvas.drawLine(w * 0.25f, 0, w * 0.25f, h * 0.14f, tickPaint);
            canvas.drawLine(w * 0.75f, 0, w * 0.75f, h * 0.14f, tickPaint);

            textPaint.setTextSize(M3Expressive.dp(getContext(), 12));
            textPaint.setColor(M3Expressive.PRIMARY);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float textY = h * 0.5f - (fm.ascent + fm.descent) * 0.5f;
            float tw = textPaint.measureText(label);
            RectF pill = new RectF(w * 0.5f - tw * 0.5f - 18f, h * 0.16f, w * 0.5f + tw * 0.5f + 18f, h * 0.84f);
            canvas.drawRoundRect(pill, h * 0.35f, h * 0.35f, pillBg);
            canvas.drawText(label, w * 0.5f, textY, textPaint);
        }

        canvas.restore();
    }
}
