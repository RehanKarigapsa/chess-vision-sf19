package com.chessvision.sf19;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Evaluation Graph View plotting centipawn advantage across all moves of a game.
 */
public class EvalGraphView extends View {

    private final List<Integer> evalsCp = new ArrayList<>();
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint midPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private final RectF rect = new RectF();

    public EvalGraphView(Context context) {
        super(context);
        bgPaint.setColor(Color.parseColor("#181D29"));
        midPaint.setColor(Color.argb(90, 160, 175, 200));
        midPaint.setStrokeWidth(M3Expressive.dp(context, 1));

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(M3Expressive.dp(context, 2));
        linePaint.setColor(M3Expressive.PRIMARY);

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(Color.argb(75, 168, 199, 250));
    }

    public void setEvals(List<Integer> cps) {
        evalsCp.clear();
        if (cps != null) evalsCp.addAll(cps);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, M3Expressive.dp(getContext(), 12), M3Expressive.dp(getContext(), 12), bgPaint);

        float midY = h * 0.5f;
        canvas.drawLine(0, midY, w, midY, midPaint);
        if (evalsCp.size() < 2) return;

        linePath.reset();
        fillPath.reset();
        float stepX = w / (evalsCp.size() - 1);
        fillPath.moveTo(0, midY);

        for (int i = 0; i < evalsCp.size(); i++) {
            float x = i * stepX;
            double pawns = Math.max(-8.0, Math.min(8.0, evalsCp.get(i) / 100.0));
            float y = midY - (float) ((pawns / 8.0) * (h * 0.44f));
            if (i == 0) linePath.moveTo(x, y);
            else linePath.lineTo(x, y);
            fillPath.lineTo(x, y);
        }
        fillPath.lineTo(w, midY);
        fillPath.close();

        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
    }
}
