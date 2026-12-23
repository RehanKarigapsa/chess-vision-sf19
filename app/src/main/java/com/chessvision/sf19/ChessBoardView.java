package com.chessvision.sf19;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.List;

/**
 * Material 3 Expressive 8x8 interactive chessboard with coordinates,
 * legal-move indicators, last-move/check highlights, best-move arrow,
 * and Board Editor support.
 */
public class ChessBoardView extends View {

    public static final int THEME_WOOD = 0;
    public static final int THEME_GREEN = 1;
    public static final int THEME_INDIGO = 2;

    public interface OnBoardActionListener {
        void onMovePlayed(ChessGame.Move move);
        void onPromotionNeeded(int fromRow, int fromCol, int toRow, int toCol);
        void onEditorSquareTapped(int row, int col);
    }

    private ChessGame game;
    private OnBoardActionListener listener;
    private boolean flipped = false;
    private boolean showCoords = true;
    private boolean showArrow = true;
    private boolean editorMode = false;
    private int theme = THEME_WOOD;

    private int selRow = -1, selCol = -1;
    private List<ChessGame.Move> selMoves = null;
    private String bestMoveUci = "";

    private final Paint squarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pieceFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pieceStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowOutlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowHeadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Path arrowHeadPath = new Path();
    private final RectF boardRect = new RectF();

    public ChessBoardView(Context context) {
        super(context);
        this.coordPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.pieceFillPaint.setTextAlign(Paint.Align.CENTER);
        this.pieceStrokePaint.setTextAlign(Paint.Align.CENTER);
        this.pieceStrokePaint.setStyle(Paint.Style.STROKE);
        this.pieceStrokePaint.setStrokeJoin(Paint.Join.ROUND);

        this.ringPaint.setStyle(Paint.Style.STROKE);
        this.arrowOutlinePaint.setStyle(Paint.Style.STROKE);
        this.arrowOutlinePaint.setStrokeCap(Paint.Cap.ROUND);
        this.arrowOutlinePaint.setColor(Color.argb(165, 14, 17, 23));

        this.arrowPaint.setStyle(Paint.Style.STROKE);
        this.arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        this.arrowPaint.setColor(Color.argb(225, 109, 213, 140));

        this.arrowHeadPaint.setStyle(Paint.Style.FILL);
        this.arrowHeadPaint.setColor(Color.argb(235, 109, 213, 140));
    }

    public void setGame(ChessGame game) {
        this.game = game;
        clearSelection();
        invalidate();
    }

    public void setOnBoardActionListener(OnBoardActionListener l) {
        this.listener = l;
    }

    public void setFlipped(boolean flipped) {
        this.flipped = flipped;
        invalidate();
    }

    public boolean isFlipped() {
        return flipped;
    }

    public void setTheme(int theme) {
        this.theme = theme;
        invalidate();
    }

    public int getTheme() {
        return theme;
    }

    public void setShowCoords(boolean show) {
        this.showCoords = show;
        invalidate();
    }

    public void setShowArrow(boolean show) {
        this.showArrow = show;
        invalidate();
    }

    public void setEditorMode(boolean editor) {
        this.editorMode = editor;
        clearSelection();
        invalidate();
    }

    public void setBestMoveUci(String uci) {
        String next = uci == null ? "" : uci;
        if (!next.equals(this.bestMoveUci)) {
            this.bestMoveUci = next;
            invalidate();
        }
    }

    public void clearSelection() {
        selRow = -1;
        selCol = -1;
        selMoves = null;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(w, w);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0) return;

        float sq = size / 8f;
        boardRect.set(0, 0, size, size);
        float corner = M3Expressive.dp(getContext(), 12);
        clipPath.reset();
        clipPath.addRoundRect(boardRect, corner, corner, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);

        int lightColor, darkColor;
        if (theme == THEME_GREEN) {
            lightColor = Color.parseColor("#EEEED2");
            darkColor = Color.parseColor("#769656");
        } else if (theme == THEME_INDIGO) {
            lightColor = Color.parseColor("#DCE3EE");
            darkColor = Color.parseColor("#5C7194");
        } else {
            lightColor = Color.parseColor("#DFC09F");
            darkColor = Color.parseColor("#9C6B49");
        }

        ChessGame.Move lastMove = game != null ? game.getLastMove() : null;
        boolean inCheck = game != null && game.isKingInCheck(game.isWhiteTurn());
        char checkKing = game != null ? (game.isWhiteTurn() ? 'K' : 'k') : '\0';

        // 1. Draw 64 squares + highlights
        for (int vr = 0; vr < 8; vr++) {
            for (int vc = 0; vc < 8; vc++) {
                int r = flipped ? 7 - vr : vr;
                int c = flipped ? 7 - vc : vc;
                boolean isLight = (r + c) % 2 == 0;
                float x = vc * sq;
                float y = vr * sq;

                squarePaint.setColor(isLight ? lightColor : darkColor);
                canvas.drawRect(x, y, x + sq, y + sq, squarePaint);

                if (lastMove != null && ((lastMove.fromRow == r && lastMove.fromCol == c)
                        || (lastMove.toRow == r && lastMove.toCol == c))) {
                    highlightPaint.setColor(Color.argb(95, 130, 165, 240));
                    canvas.drawRect(x, y, x + sq, y + sq, highlightPaint);
                }

                if (r == selRow && c == selCol) {
                    highlightPaint.setColor(Color.argb(125, 168, 199, 250));
                    canvas.drawRect(x, y, x + sq, y + sq, highlightPaint);
                }

                if (game != null && inCheck && game.getPiece(r, c) == checkKing) {
                    highlightPaint.setColor(Color.argb(135, 239, 83, 80));
                    canvas.drawRect(x, y, x + sq, y + sq, highlightPaint);
                }

                if (showCoords) {
                    coordPaint.setTextSize(sq * 0.21f);
                    coordPaint.setColor(isLight ? darkColor : lightColor);
                    if (vc == 0) {
                        coordPaint.setTextAlign(Paint.Align.LEFT);
                        canvas.drawText(String.valueOf(8 - r), x + sq * 0.07f, y + sq * 0.25f, coordPaint);
                    }
                    if (vr == 7) {
                        coordPaint.setTextAlign(Paint.Align.RIGHT);
                        canvas.drawText(String.valueOf((char) ('a' + c)), x + sq * 0.93f, y + sq * 0.92f, coordPaint);
                    }
                }
            }
        }

        // 2. Draw pieces
        if (game != null) {
            pieceFillPaint.setTextSize(sq * 0.78f);
            pieceStrokePaint.setTextSize(sq * 0.78f);
            pieceStrokePaint.setStrokeWidth(Math.max(2f, sq * 0.045f));
            Paint.FontMetrics fm = pieceFillPaint.getFontMetrics();
            float yOff = -(fm.ascent + fm.descent) / 2f;

            for (int vr = 0; vr < 8; vr++) {
                for (int vc = 0; vc < 8; vc++) {
                    int r = flipped ? 7 - vr : vr;
                    int c = flipped ? 7 - vc : vc;
                    char p = game.getPiece(r, c);
                    if (p == '.') continue;
                    String glyph = pieceGlyph(p);
                    float cx = vc * sq + sq * 0.5f;
                    float cy = vr * sq + sq * 0.5f + yOff;
                    boolean isWhite = Character.isUpperCase(p);
                    if (isWhite) {
                        pieceStrokePaint.setColor(Color.parseColor("#1B202C"));
                        pieceFillPaint.setColor(Color.parseColor("#FFFFFF"));
                    } else {
                        pieceStrokePaint.setColor(Color.parseColor("#E6EAF2"));
                        pieceFillPaint.setColor(Color.parseColor("#171B24"));
                    }
                    canvas.drawText(glyph, cx, cy, pieceStrokePaint);
                    canvas.drawText(glyph, cx, cy, pieceFillPaint);
                }
            }
        }

        // 3. Legal move indicators
        if (!editorMode && selMoves != null && game != null) {
            dotPaint.setColor(Color.argb(115, 20, 26, 38));
            ringPaint.setColor(Color.argb(140, 20, 26, 38));
            ringPaint.setStrokeWidth(Math.max(3f, sq * 0.08f));
            for (ChessGame.Move m : selMoves) {
                int vr = flipped ? 7 - m.toRow : m.toRow;
                int vc = flipped ? 7 - m.toCol : m.toCol;
                float cx = vc * sq + sq * 0.5f;
                float cy = vr * sq + sq * 0.5f;
                if (game.getPiece(m.toRow, m.toCol) == '.') {
                    canvas.drawCircle(cx, cy, sq * 0.16f, dotPaint);
                } else {
                    canvas.drawCircle(cx, cy, sq * 0.42f, ringPaint);
                }
            }
        }

        // 4. Best move arrow
        if (!editorMode && showArrow && bestMoveUci.length() >= 4) {
            int[] from = ChessGame.parseSq(bestMoveUci.substring(0, 2));
            int[] to = ChessGame.parseSq(bestMoveUci.substring(2, 4));
            if (from != null && to != null) {
                int fvr = flipped ? 7 - from[0] : from[0];
                int fvc = flipped ? 7 - from[1] : from[1];
                int tvr = flipped ? 7 - to[0] : to[0];
                int tvc = flipped ? 7 - to[1] : to[1];
                drawArrow(canvas,
                        fvc * sq + sq * 0.5f, fvr * sq + sq * 0.5f,
                        tvc * sq + sq * 0.5f, tvr * sq + sq * 0.5f, sq);
            }
        }

        canvas.restore();
    }

    private void drawArrow(Canvas canvas, float x1, float y1, float x2, float y2, float sq) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dist = (float) Math.hypot(dx, dy);
        if (dist < 4f) return;
        float ux = dx / dist;
        float uy = dy / dist;
        float px = -uy;
        float py = ux;

        float strokeW = Math.max(6f, sq * 0.15f);
        float headLen = Math.max(16f, sq * 0.36f);
        float headHalfW = Math.max(12f, sq * 0.26f);
        float baseX = x2 - ux * headLen;
        float baseY = y2 - uy * headLen;

        arrowOutlinePaint.setStrokeWidth(strokeW + 4f);
        arrowPaint.setStrokeWidth(strokeW);
        canvas.drawLine(x1, y1, baseX, baseY, arrowOutlinePaint);
        canvas.drawLine(x1, y1, baseX, baseY, arrowPaint);

        arrowHeadPath.reset();
        arrowHeadPath.moveTo(x2, y2);
        arrowHeadPath.lineTo(baseX + px * headHalfW, baseY + py * headHalfW);
        arrowHeadPath.lineTo(baseX - px * headHalfW, baseY - py * headHalfW);
        arrowHeadPath.close();
        canvas.drawPath(arrowHeadPath, arrowHeadPaint);
    }

    private static String pieceGlyph(char p) {
        switch (Character.toUpperCase(p)) {
            case 'K': return "♚";
            case 'Q': return "♛";
            case 'R': return "♜";
            case 'B': return "♝";
            case 'N': return "♞";
            case 'P': return "♟";
            default: return "";
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() != MotionEvent.ACTION_DOWN || game == null) {
            return true;
        }
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0) return true;
        float sq = size / 8f;
        int vc = Math.max(0, Math.min(7, (int) (event.getX() / sq)));
        int vr = Math.max(0, Math.min(7, (int) (event.getY() / sq)));
        int r = flipped ? 7 - vr : vr;
        int c = flipped ? 7 - vc : vc;

        if (editorMode) {
            if (listener != null) listener.onEditorSquareTapped(r, c);
            return true;
        }

        if (selRow >= 0 && selMoves != null) {
            ChessGame.Move match = null;
            boolean needsPromo = false;
            for (ChessGame.Move m : selMoves) {
                if (m.toRow == r && m.toCol == c) {
                    if (m.promotion != '\0') {
                        needsPromo = true;
                        break;
                    }
                    match = m;
                    break;
                }
            }
            if (needsPromo && listener != null) {
                int fr = selRow, fc = selCol;
                clearSelection();
                invalidate();
                listener.onPromotionNeeded(fr, fc, r, c);
                return true;
            }
            if (match != null) {
                clearSelection();
                if (listener != null) listener.onMovePlayed(match);
                invalidate();
                return true;
            }
        }

        char piece = game.getPiece(r, c);
        if (piece != '.' && Character.isUpperCase(piece) == game.isWhiteTurn()) {
            if (r == selRow && c == selCol) {
                clearSelection();
            } else {
                selRow = r;
                selCol = c;
                selMoves = game.getLegalMovesForSquare(r, c);
            }
            invalidate();
        } else if (selRow >= 0) {
            clearSelection();
            invalidate();
        }
        return true;
    }
}
