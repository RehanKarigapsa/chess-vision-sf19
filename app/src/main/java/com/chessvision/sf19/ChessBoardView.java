package com.chessvision.sf19;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.List;

/**
 * Interactive 8x8 Chessboard View with last-move highlight, tap-to-move,
 * and Stockfish 19 best-move arrow overlay.
 */
public class ChessBoardView extends View {

    public interface OnMoveListener {
        void onUserMove(ChessGame.Move move);
    }

    private ChessGame game;
    private OnMoveListener onMoveListener;
    private boolean flipped = false;
    private int selectedRow = -1, selectedCol = -1;
    private String bestMoveUci = null;

    private final Paint lightPaint = new Paint();
    private final Paint darkPaint = new Paint();
    private final Paint lastMovePaint = new Paint();
    private final Paint selectedPaint = new Paint();
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint piecePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pieceStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ChessBoardView(Context context) {
        super(context);
        init();
    }

    public ChessBoardView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        lightPaint.setColor(Color.parseColor("#EEDCC2"));
        darkPaint.setColor(Color.parseColor("#7D945D"));
        lastMovePaint.setColor(Color.parseColor("#73F6F669"));
        selectedPaint.setColor(Color.parseColor("#7338A169"));
        dotPaint.setColor(Color.parseColor("#48141619"));

        piecePaint.setTextAlign(Paint.Align.CENTER);
        piecePaint.setTypeface(Typeface.DEFAULT_BOLD);

        pieceStrokePaint.setTextAlign(Paint.Align.CENTER);
        pieceStrokePaint.setTypeface(Typeface.DEFAULT_BOLD);
        pieceStrokePaint.setStyle(Paint.Style.STROKE);

        coordPaint.setTypeface(Typeface.DEFAULT_BOLD);

        arrowPaint.setColor(Color.parseColor("#CC38A169"));
        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setGame(ChessGame game) {
        this.game = game;
        invalidate();
    }

    public void setOnMoveListener(OnMoveListener listener) {
        this.onMoveListener = listener;
    }

    public void setFlipped(boolean flipped) {
        this.flipped = flipped;
        invalidate();
    }

    public boolean isFlipped() {
        return flipped;
    }

    public void setBestMoveUci(String uci) {
        this.bestMoveUci = uci;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(w, w);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (game == null) return;

        float size = Math.min(getWidth(), getHeight());
        float sq = size / 8f;
        ChessGame.Move lastMove = game.getLastMove();
        List<ChessGame.Move> legalMoves = game.getLegalMoves();

        coordPaint.setTextSize(sq * 0.2f);
        piecePaint.setTextSize(sq * 0.72f);
        pieceStrokePaint.setTextSize(sq * 0.72f);
        pieceStrokePaint.setStrokeWidth(sq * 0.045f);

        for (int gr = 0; gr < 8; gr++) {
            for (int gc = 0; gc < 8; gc++) {
                int r = flipped ? 7 - gr : gr;
                int c = flipped ? 7 - gc : gc;

                float left = gc * sq;
                float top = gr * sq;
                boolean isLight = (gr + gc) % 2 == 0;
                canvas.drawRect(left, top, left + sq, top + sq, isLight ? lightPaint : darkPaint);

                if (lastMove != null && ((r == lastMove.fromRow && c == lastMove.fromCol)
                        || (r == lastMove.toRow && c == lastMove.toCol))) {
                    canvas.drawRect(left, top, left + sq, top + sq, lastMovePaint);
                }

                if (r == selectedRow && c == selectedCol) {
                    canvas.drawRect(left, top, left + sq, top + sq, selectedPaint);
                }

                // Legal move dots for selected piece
                if (selectedRow >= 0) {
                    for (ChessGame.Move m : legalMoves) {
                        if (m.fromRow == selectedRow && m.fromCol == selectedCol
                                && m.toRow == r && m.toCol == c) {
                            canvas.drawCircle(left + sq / 2f, top + sq / 2f, sq * 0.16f, dotPaint);
                            break;
                        }
                    }
                }

                // Coordinates
                if (gc == 0) {
                    coordPaint.setColor(isLight ? Color.parseColor("#5B6D42") : Color.parseColor("#F3E8D2"));
                    canvas.drawText(String.valueOf(8 - r), left + sq * 0.08f, top + sq * 0.24f, coordPaint);
                }
                if (gr == 7) {
                    coordPaint.setColor(isLight ? Color.parseColor("#5B6D42") : Color.parseColor("#F3E8D2"));
                    canvas.drawText(String.valueOf((char) ('a' + c)), left + sq * 0.82f, top + sq * 0.93f, coordPaint);
                }

                char p = game.getPiece(r, c);
                if (p != '.') {
                    String glyph = unicodePiece(p);
                    float cx = left + sq / 2f;
                    float cy = top + sq * 0.74f;
                    boolean white = ChessGame.isWhitePiece(p);
                    pieceStrokePaint.setColor(white ? Color.parseColor("#1B1D21") : Color.parseColor("#F5F7FA"));
                    piecePaint.setColor(white ? Color.WHITE : Color.parseColor("#181A1F"));
                    canvas.drawText(glyph, cx, cy, pieceStrokePaint);
                    canvas.drawText(glyph, cx, cy, piecePaint);
                }
            }
        }

        // Draw Stockfish 19 best-move arrow
        if (bestMoveUci != null && bestMoveUci.length() >= 4) {
            int[] from = ChessGame.parseSq(bestMoveUci.substring(0, 2));
            int[] to = ChessGame.parseSq(bestMoveUci.substring(2, 4));
            if (from != null && to != null) {
                int fgr = flipped ? 7 - from[0] : from[0];
                int fgc = flipped ? 7 - from[1] : from[1];
                int tgr = flipped ? 7 - to[0] : to[0];
                int tgc = flipped ? 7 - to[1] : to[1];

                float x1 = (fgc + 0.5f) * sq;
                float y1 = (fgr + 0.5f) * sq;
                float x2 = (tgc + 0.5f) * sq;
                float y2 = (tgr + 0.5f) * sq;
                drawArrow(canvas, x1, y1, x2, y2, sq * 0.14f);
            }
        }
    }

    private void drawArrow(Canvas canvas, float x1, float y1, float x2, float y2, float width) {
        arrowPaint.setStrokeWidth(width);
        double angle = Math.atan2(y2 - y1, x2 - x1);
        float headLen = width * 2.2f;
        float lineEndX = (float) (x2 - Math.cos(angle) * headLen * 0.65);
        float lineEndY = (float) (y2 - Math.sin(angle) * headLen * 0.65);

        canvas.drawLine(x1, y1, lineEndX, lineEndY, arrowPaint);

        Path head = new Path();
        head.moveTo(x2, y2);
        head.lineTo((float) (x2 - headLen * Math.cos(angle - Math.PI / 6)),
                (float) (y2 - headLen * Math.sin(angle - Math.PI / 6)));
        head.lineTo((float) (x2 - headLen * Math.cos(angle + Math.PI / 6)),
                (float) (y2 - headLen * Math.sin(angle + Math.PI / 6)));
        head.close();

        Paint fillHead = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillHead.setColor(arrowPaint.getColor());
        fillHead.setStyle(Paint.Style.FILL);
        canvas.drawPath(head, fillHead);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() != MotionEvent.ACTION_UP || game == null) return true;
        float size = Math.min(getWidth(), getHeight());
        float sq = size / 8f;
        int gc = Math.max(0, Math.min(7, (int) (event.getX() / sq)));
        int gr = Math.max(0, Math.min(7, (int) (event.getY() / sq)));
        int r = flipped ? 7 - gr : gr;
        int c = flipped ? 7 - gc : gc;

        if (selectedRow >= 0) {
            for (ChessGame.Move m : game.getLegalMoves()) {
                if (m.fromRow == selectedRow && m.fromCol == selectedCol && m.toRow == r && m.toCol == c) {
                    if (m.promotion != '\0' && m.promotion != 'q') continue;
                    selectedRow = -1;
                    selectedCol = -1;
                    if (onMoveListener != null) onMoveListener.onUserMove(m);
                    invalidate();
                    return true;
                }
            }
        }

        char p = game.getPiece(r, c);
        if (p != '.' && ChessGame.isPieceOfColor(p, game.isWhiteTurn())) {
            selectedRow = r;
            selectedCol = c;
        } else {
            selectedRow = -1;
            selectedCol = -1;
        }
        invalidate();
        return true;
    }

    private static String unicodePiece(char p) {
        switch (Character.toLowerCase(p)) {
            case 'k': return "♚";
            case 'q': return "♛";
            case 'r': return "♜";
            case 'b': return "♝";
            case 'n': return "♞";
            case 'p': return "♟";
            default: return "";
        }
    }
}
