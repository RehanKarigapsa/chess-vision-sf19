package com.chessvision.sf19;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Renders a single chess piece button for the Board Editor palette using the
 * exact same piece rendering logic as ChessBoardView (so white always looks white
 * and black always looks black), or a delete icon when piece == '.'.
 */
public class PieceIconView extends View {

    private final char piece;
    private int pieceStyle = ChessBoardView.PIECE_CLASSIC;
    private boolean selected = false;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint delPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public PieceIconView(Context context, char piece) {
        super(context);
        this.piece = piece;
        this.borderPaint.setStyle(Paint.Style.STROKE);
        this.delPaint.setTextAlign(Paint.Align.CENTER);
        this.delPaint.setColor(Color.parseColor("#EF5350"));
    }

    public char getPiece() {
        return piece;
    }

    public void setPieceStyle(int style) {
        this.pieceStyle = style;
        invalidate();
    }

    public void setSelectedPiece(boolean selected) {
        this.selected = selected;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float pad = 2f;
        rect.set(pad, pad, w - pad, h - pad);
        float rad = Math.min(w, h) * 0.24f;

        bgPaint.setColor(selected ? Color.parseColor("#2A4165") : Color.parseColor("#242B38"));
        canvas.drawRoundRect(rect, rad, rad, bgPaint);

        if (selected) {
            borderPaint.setColor(Color.parseColor("#4C8DF6"));
            borderPaint.setStrokeWidth(Math.max(3f, w * 0.06f));
            canvas.drawRoundRect(rect, rad, rad, borderPaint);
        }

        if (piece == '.') {
            delPaint.setTextSize(Math.min(w, h) * 0.48f);
            Paint.FontMetrics fm = delPaint.getFontMetrics();
            canvas.drawText("🗑", w * 0.5f, h * 0.5f - (fm.ascent + fm.descent) / 2f, delPaint);
        } else {
            ChessBoardView.drawPieceStatic(canvas, piece, w * 0.5f, h * 0.5f,
                    Math.min(w, h) * 0.90f, pieceStyle, fillPaint, strokePaint);
        }
    }
}
