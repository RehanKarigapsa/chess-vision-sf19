package com.chessvision.sf19;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Material 3 Expressive 8x8 chessboard supporting:
 * - Tap-to-move & Drag-and-drop piece movement
 * - 5 board themes & 3 piece styles
 * - Multiple candidate PV arrows (1st=emerald, 2nd=blue, 3rd=amber)
 * - Custom user square highlights & multi-color annotation arrows
 * - Threat indicators on attacked pieces
 * - Board Editor mode
 */
public class ChessBoardView extends View {

    public static final int THEME_WOOD = 0;
    public static final int THEME_GREEN = 1;
    public static final int THEME_INDIGO = 2;
    public static final int THEME_OBSIDIAN = 3;
    public static final int THEME_CORAL = 4;

    public static final int PIECE_CLASSIC = 0;
    public static final int PIECE_NEO = 1;
    public static final int PIECE_OUTLINE = 2;

    public static final int ANNO_GREEN = Color.argb(215, 109, 213, 140);
    public static final int ANNO_RED = Color.argb(215, 239, 83, 80);
    public static final int ANNO_BLUE = Color.argb(215, 100, 181, 246);
    public static final int ANNO_YELLOW = Color.argb(215, 255, 213, 79);

    public static class UserArrow {
        public final int fr, fc, tr, tc, color;
        public UserArrow(int fr, int fc, int tr, int tc, int color) {
            this.fr = fr; this.fc = fc; this.tr = tr; this.tc = tc; this.color = color;
        }
    }

    public static class UserSquare {
        public final int r, c, color;
        public UserSquare(int r, int c, int color) {
            this.r = r; this.c = c; this.color = color;
        }
    }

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
    private boolean showThreats = false;
    private boolean editorMode = false;
    private boolean annotationMode = false;
    private int annotationColor = ANNO_GREEN;
    private int theme = THEME_WOOD;
    private int pieceStyle = PIECE_CLASSIC;
    private Integer customLightColor = null;
    private Integer customDarkColor = null;
    private int animSpeedMs = 140;
    private boolean animActive = false;
    private int animFr, animFc, animTr, animTc;
    private char animPiece = '.';
    private float animProgress = 1f;
    private ValueAnimator moveAnimator;

    private int selRow = -1, selCol = -1;
    private int badgeRow = -1, badgeCol = -1;
    private String badgeText = null;
    private int badgeColor = Color.TRANSPARENT;
    private List<ChessGame.Move> selMoves = null;
    private final List<String> candidateUcis = new ArrayList<>();
    private final List<UserArrow> userArrows = new ArrayList<>();
    private final List<UserSquare> userSquares = new ArrayList<>();
    private final List<String> annoHistory = new ArrayList<>();

    // Drag-and-drop state
    private boolean dragging = false;
    private int dragStartRow = -1, dragStartCol = -1;
    private float dragDownX, dragDownY, dragCurX, dragCurY;
    private char dragPiece = '.';

    // Annotation drag state
    private int annoStartRow = -1, annoStartCol = -1;

    private final Paint squarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pieceFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pieceStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint threatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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
        this.threatPaint.setStyle(Paint.Style.STROKE);
        this.threatPaint.setColor(Color.argb(200, 239, 83, 80));

        this.arrowOutlinePaint.setStyle(Paint.Style.STROKE);
        this.arrowOutlinePaint.setStrokeCap(Paint.Cap.ROUND);
        this.arrowOutlinePaint.setColor(Color.argb(150, 14, 17, 23));

        this.arrowPaint.setStyle(Paint.Style.STROKE);
        this.arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        this.arrowHeadPaint.setStyle(Paint.Style.FILL);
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

    public boolean isFlipped() { return flipped; }

    public void setTheme(int theme) { this.theme = theme; this.customLightColor = null; this.customDarkColor = null; invalidate(); }
    public int getTheme() { return theme; }

    public void setCustomColors(Integer lightColor, Integer darkColor) {
        this.customLightColor = lightColor;
        this.customDarkColor = darkColor;
        invalidate();
    }

    public void setAnimationSpeedMs(int ms) {
        this.animSpeedMs = Math.max(0, Math.min(500, ms));
    }

    public void animateMove(int fr, int fc, int tr, int tc, char piece) {
        if (animSpeedMs <= 0 || piece == '.') {
            invalidate();
            return;
        }
        if (moveAnimator != null) moveAnimator.cancel();
        this.animFr = fr;
        this.animFc = fc;
        this.animTr = tr;
        this.animTc = tc;
        this.animPiece = piece;
        this.animActive = true;
        this.animProgress = 0f;
        moveAnimator = ValueAnimator.ofFloat(0f, 1f);
        moveAnimator.setDuration(animSpeedMs);
        moveAnimator.addUpdateListener(a -> {
            animProgress = (float) a.getAnimatedValue();
            if (animProgress >= 1f) animActive = false;
            invalidate();
        });
        moveAnimator.start();
    }

    public void setPieceStyle(int style) { this.pieceStyle = style; invalidate(); }
    public int getPieceStyle() { return pieceStyle; }

    public void setShowCoords(boolean show) { this.showCoords = show; invalidate(); }
    public void setShowArrow(boolean show) { this.showArrow = show; invalidate(); }
    public void setShowThreats(boolean show) { this.showThreats = show; invalidate(); }

    public void setEditorMode(boolean editor) {
        this.editorMode = editor;
        if (editor) this.annotationMode = false;
        clearSelection();
        invalidate();
    }

    public void setAnnotationMode(boolean enabled) {
        this.annotationMode = enabled;
        if (enabled) clearSelection();
        invalidate();
    }

    public boolean isAnnotationMode() { return annotationMode; }

    public void setAnnotationColor(int color) { this.annotationColor = color; }

    public void undoAnnotation() {
        if (annoHistory.isEmpty()) return;
        String last = annoHistory.remove(annoHistory.size() - 1);
        if ("A".equals(last) && !userArrows.isEmpty()) {
            userArrows.remove(userArrows.size() - 1);
        } else if ("S".equals(last) && !userSquares.isEmpty()) {
            userSquares.remove(userSquares.size() - 1);
        }
        invalidate();
    }

    public void clearAnnotations() {
        this.userArrows.clear();
        this.userSquares.clear();
        this.annoHistory.clear();
        invalidate();
    }

    public void setMoveBadge(int row, int col, String symbol, int bgColor) {
        this.badgeRow = row;
        this.badgeCol = col;
        this.badgeText = symbol;
        this.badgeColor = bgColor;
        invalidate();
    }

    public void clearMoveBadge() {
        this.badgeRow = -1;
        this.badgeCol = -1;
        this.badgeText = null;
        invalidate();
    }

    public void setBestMoveUci(String uci) {
        this.candidateUcis.clear();
        if (uci != null && uci.length() >= 4) this.candidateUcis.add(uci);
        invalidate();
    }

    public void setCandidateMoves(List<String> ucis) {
        this.candidateUcis.clear();
        if (ucis != null) {
            for (String u : ucis) {
                if (u != null && u.length() >= 4) this.candidateUcis.add(u);
            }
        }
        invalidate();
    }

    public void clearSelection() {
        selRow = -1;
        selCol = -1;
        selMoves = null;
        dragging = false;
        dragPiece = '.';
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        int hm = MeasureSpec.getMode(heightMeasureSpec);
        int size = (hm == MeasureSpec.EXACTLY || hm == MeasureSpec.AT_MOST) && h > 0
                ? Math.min(w, h) : w;
        setMeasuredDimension(size, size);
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
        switch (theme) {
            case THEME_GREEN:
                lightColor = Color.parseColor("#EEEED2");
                darkColor = Color.parseColor("#769656");
                break;
            case THEME_INDIGO:
                lightColor = Color.parseColor("#DCE3EE");
                darkColor = Color.parseColor("#5C7194");
                break;
            case THEME_OBSIDIAN:
                lightColor = Color.parseColor("#474E5D");
                darkColor = Color.parseColor("#262B36");
                break;
            case THEME_CORAL:
                lightColor = Color.parseColor("#F1E2D8");
                darkColor = Color.parseColor("#B56C6C");
                break;
            default:
                lightColor = Color.parseColor("#DFC09F");
                darkColor = Color.parseColor("#9C6B49");
                break;
        }

        if (customLightColor != null && customDarkColor != null) {
            lightColor = customLightColor;
            darkColor = customDarkColor;
        }

        ChessGame.Move lastMove = game != null ? game.getLastMove() : null;
        boolean inCheck = game != null && game.isKingInCheck(game.isWhiteTurn());
        char checkKing = game != null ? (game.isWhiteTurn() ? 'K' : 'k') : '\0';
        boolean[][] attacked = (showThreats && game != null) ? game.getAttackedSquares(!game.isWhiteTurn()) : null;

        // 1. Squares + highlights + user square annotations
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

                for (UserSquare us : userSquares) {
                    if (us.r == r && us.c == c) {
                        highlightPaint.setColor(Color.argb(120, Color.red(us.color), Color.green(us.color), Color.blue(us.color)));
                        canvas.drawRect(x, y, x + sq, y + sq, highlightPaint);
                    }
                }

                if (r == selRow && c == selCol) {
                    highlightPaint.setColor(Color.argb(130, 168, 199, 250));
                    canvas.drawRect(x, y, x + sq, y + sq, highlightPaint);
                }

                if (game != null && inCheck && game.getPiece(r, c) == checkKing) {
                    highlightPaint.setColor(Color.argb(145, 239, 83, 80));
                    canvas.drawRect(x, y, x + sq, y + sq, highlightPaint);
                }

                if (attacked != null && attacked[r][c] && game.getPiece(r, c) != '.'
                        && ChessGame.isPieceOfColor(game.getPiece(r, c), game.isWhiteTurn())) {
                    threatPaint.setStrokeWidth(Math.max(3f, sq * 0.06f));
                    canvas.drawCircle(x + sq * 0.5f, y + sq * 0.5f, sq * 0.44f, threatPaint);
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

        // 2. Pieces (skipping dragged source square or animating target square)
        if (game != null) {
            float textSize = pieceStyle == PIECE_NEO ? sq * 0.82f : sq * 0.76f;
            pieceFillPaint.setTextSize(textSize);
            pieceStrokePaint.setTextSize(textSize);
            pieceStrokePaint.setStrokeWidth(Math.max(2f, sq * (pieceStyle == PIECE_OUTLINE ? 0.06f : 0.045f)));
            Paint.FontMetrics fm = pieceFillPaint.getFontMetrics();
            float yOff = -(fm.ascent + fm.descent) / 2f;

            for (int vr = 0; vr < 8; vr++) {
                for (int vc = 0; vc < 8; vc++) {
                    int r = flipped ? 7 - vr : vr;
                    int c = flipped ? 7 - vc : vc;
                    if (dragging && r == dragStartRow && c == dragStartCol) continue;
                    if (animActive && r == animTr && c == animTc) continue;
                    char p = game.getPiece(r, c);
                    if (p == '.') continue;
                    drawPieceAt(canvas, p, vc * sq + sq * 0.5f, vr * sq + sq * 0.5f + yOff);
                }
            }

            if (animActive && animPiece != '.') {
                int fvr = flipped ? 7 - animFr : animFr;
                int fvc = flipped ? 7 - animFc : animFc;
                int tvr = flipped ? 7 - animTr : animTr;
                int tvc = flipped ? 7 - animTc : animTc;
                float cx = (fvc + (tvc - fvc) * animProgress) * sq + sq * 0.5f;
                float cy = (fvr + (tvr - fvr) * animProgress) * sq + sq * 0.5f + yOff;
                drawPieceAt(canvas, animPiece, cx, cy);
            }
        }

        // 3. Legal move indicators
        if (!editorMode && !annotationMode && selMoves != null && game != null) {
            dotPaint.setColor(Color.argb(120, 20, 26, 38));
            ringPaint.setColor(Color.argb(145, 20, 26, 38));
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

        // 4. Candidate PV arrows (drawn back-to-front so best move is on top)
        if (!editorMode && showArrow && !candidateUcis.isEmpty()) {
            int[] pvColors = {
                    Color.argb(225, 109, 213, 140),
                    Color.argb(165, 100, 181, 246),
                    Color.argb(150, 255, 213, 128)
            };
            for (int i = Math.min(2, candidateUcis.size() - 1); i >= 0; i--) {
                String uci = candidateUcis.get(i);
                int[] from = ChessGame.parseSq(uci.substring(0, 2));
                int[] to = ChessGame.parseSq(uci.substring(2, 4));
                if (from != null && to != null) {
                    float scale = (i == 0) ? 1.0f : 0.72f;
                    drawArrow(canvas, from[0], from[1], to[0], to[1], sq, pvColors[i], scale);
                }
            }
        }

        // 5. User annotation arrows
        for (UserArrow ua : userArrows) {
            drawArrow(canvas, ua.fr, ua.fc, ua.tr, ua.tc, sq, ua.color, 0.92f);
        }

        // 5b. Move classification badge (e.g. ★, ??, ?, ?!, 📖)
        if (!editorMode && badgeRow >= 0 && badgeCol >= 0 && badgeText != null && !badgeText.isEmpty()) {
            int bvr = flipped ? 7 - badgeRow : badgeRow;
            int bvc = flipped ? 7 - badgeCol : badgeCol;
            float rBadge = sq * 0.20f;
            float bx = (bvc + 1) * sq - rBadge * 0.95f;
            float by = bvr * sq + rBadge * 0.95f;
            dotPaint.setColor(badgeColor);
            canvas.drawCircle(bx, by, rBadge, dotPaint);
            coordPaint.setColor(Color.WHITE);
            coordPaint.setTextAlign(Paint.Align.CENTER);
            coordPaint.setTextSize(sq * 0.21f);
            Paint.FontMetrics fm = coordPaint.getFontMetrics();
            canvas.drawText(badgeText, bx, by - (fm.ascent + fm.descent) / 2f, coordPaint);
        }

        // 6. Dragged piece floating under finger
        if (dragging && dragPiece != '.') {
            float dragSize = sq * 0.92f;
            pieceFillPaint.setTextSize(dragSize);
            pieceStrokePaint.setTextSize(dragSize);
            Paint.FontMetrics fm = pieceFillPaint.getFontMetrics();
            float yOff = -(fm.ascent + fm.descent) / 2f;
            drawPieceAt(canvas, dragPiece, dragCurX, dragCurY + yOff);
        }

        canvas.restore();
    }

    private void drawPieceAt(Canvas canvas, char p, float cx, float cy) {
        String glyph = pieceGlyph(p, pieceStyle == PIECE_OUTLINE);
        boolean isWhite = Character.isUpperCase(p);
        if (pieceStyle == PIECE_OUTLINE) {
            pieceStrokePaint.setColor(isWhite ? Color.parseColor("#FFFFFF") : Color.parseColor("#161A24"));
            pieceFillPaint.setColor(isWhite ? Color.parseColor("#FFF8E8") : Color.parseColor("#1E2433"));
        } else if (isWhite) {
            pieceStrokePaint.setColor(Color.parseColor("#1B202C"));
            pieceFillPaint.setColor(Color.parseColor("#FFFFFF"));
        } else {
            pieceStrokePaint.setColor(Color.parseColor("#E6EAF2"));
            pieceFillPaint.setColor(Color.parseColor("#171B24"));
        }
        canvas.drawText(glyph, cx, cy, pieceStrokePaint);
        canvas.drawText(glyph, cx, cy, pieceFillPaint);
    }

    private void drawArrow(Canvas canvas, int fr, int fc, int tr, int tc, float sq, int color, float widthScale) {
        int fvr = flipped ? 7 - fr : fr;
        int fvc = flipped ? 7 - fc : fc;
        int tvr = flipped ? 7 - tr : tr;
        int tvc = flipped ? 7 - tc : tc;
        float x1 = fvc * sq + sq * 0.5f;
        float y1 = fvr * sq + sq * 0.5f;
        float x2 = tvc * sq + sq * 0.5f;
        float y2 = tvr * sq + sq * 0.5f;

        float dx = x2 - x1;
        float dy = y2 - y1;
        float dist = (float) Math.hypot(dx, dy);
        if (dist < 4f) return;
        float ux = dx / dist;
        float uy = dy / dist;
        float px = -uy;
        float py = ux;

        float strokeW = Math.max(5f, sq * 0.14f * widthScale);
        float headLen = Math.max(14f, sq * 0.34f * widthScale);
        float headHalfW = Math.max(10f, sq * 0.25f * widthScale);
        float baseX = x2 - ux * headLen;
        float baseY = y2 - uy * headLen;

        arrowOutlinePaint.setStrokeWidth(strokeW + 3.5f);
        arrowPaint.setStrokeWidth(strokeW);
        arrowPaint.setColor(color);
        arrowHeadPaint.setColor(color);

        canvas.drawLine(x1, y1, baseX, baseY, arrowOutlinePaint);
        canvas.drawLine(x1, y1, baseX, baseY, arrowPaint);

        arrowHeadPath.reset();
        arrowHeadPath.moveTo(x2, y2);
        arrowHeadPath.lineTo(baseX + px * headHalfW, baseY + py * headHalfW);
        arrowHeadPath.lineTo(baseX - px * headHalfW, baseY - py * headHalfW);
        arrowHeadPath.close();
        canvas.drawPath(arrowHeadPath, arrowHeadPaint);
    }

    private static String pieceGlyph(char p, boolean outlineStyle) {
        if (outlineStyle && Character.isUpperCase(p)) {
            switch (p) {
                case 'K': return "♔";
                case 'Q': return "♕";
                case 'R': return "♖";
                case 'B': return "♗";
                case 'N': return "♘";
                case 'P': return "♙";
            }
        }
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

    public static void drawPieceStatic(Canvas canvas, char p, float cx, float cy, float sq, int pieceStyle,
                                       Paint fillPaint, Paint strokePaint) {
        if (p == '.') return;
        float textSize = pieceStyle == PIECE_NEO ? sq * 0.82f : sq * 0.76f;
        fillPaint.setTextAlign(Paint.Align.CENTER);
        strokePaint.setTextAlign(Paint.Align.CENTER);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setTextSize(textSize);
        strokePaint.setTextSize(textSize);
        strokePaint.setStrokeWidth(Math.max(2f, sq * (pieceStyle == PIECE_OUTLINE ? 0.06f : 0.045f)));

        String glyph = pieceGlyph(p, pieceStyle == PIECE_OUTLINE);
        boolean isWhite = Character.isUpperCase(p);
        if (pieceStyle == PIECE_OUTLINE) {
            strokePaint.setColor(isWhite ? Color.parseColor("#FFFFFF") : Color.parseColor("#161A24"));
            fillPaint.setColor(isWhite ? Color.parseColor("#FFF8E8") : Color.parseColor("#1E2433"));
        } else if (isWhite) {
            strokePaint.setColor(Color.parseColor("#1B202C"));
            fillPaint.setColor(Color.parseColor("#FFFFFF"));
        } else {
            strokePaint.setColor(Color.parseColor("#E6EAF2"));
            fillPaint.setColor(Color.parseColor("#171B24"));
        }
        Paint.FontMetrics fm = fillPaint.getFontMetrics();
        float yOff = -(fm.ascent + fm.descent) / 2f;
        canvas.drawText(glyph, cx, cy + yOff, strokePaint);
        canvas.drawText(glyph, cx, cy + yOff, fillPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null) return true;
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0) return true;
        float sq = size / 8f;

        int vc = Math.max(0, Math.min(7, (int) (event.getX() / sq)));
        int vr = Math.max(0, Math.min(7, (int) (event.getY() / sq)));
        int r = flipped ? 7 - vr : vr;
        int c = flipped ? 7 - vc : vc;

        if (editorMode) {
            if (event.getAction() == MotionEvent.ACTION_DOWN && listener != null) {
                listener.onEditorSquareTapped(r, c);
            }
            return true;
        }

        if (annotationMode) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                annoStartRow = r;
                annoStartCol = c;
            } else if (event.getAction() == MotionEvent.ACTION_UP && annoStartRow >= 0) {
                if (annoStartRow == r && annoStartCol == c) {
                    toggleUserSquare(r, c, annotationColor);
                } else {
                    toggleUserArrow(annoStartRow, annoStartCol, r, c, annotationColor);
                }
                annoStartRow = -1;
                annoStartCol = -1;
            }
            return true;
        }

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                dragDownX = event.getX();
                dragDownY = event.getY();
                dragCurX = dragDownX;
                dragCurY = dragDownY;
                char piece = game.getPiece(r, c);
                if (piece != '.' && Character.isUpperCase(piece) == game.isWhiteTurn()) {
                    dragStartRow = r;
                    dragStartCol = c;
                    dragPiece = piece;
                    selRow = r;
                    selCol = c;
                    selMoves = game.getLegalMovesForSquare(r, c);
                    invalidate();
                } else if (selRow >= 0 && selMoves != null) {
                    tryPlayTargetSquare(r, c);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (dragPiece != '.') {
                    float dist = (float) Math.hypot(event.getX() - dragDownX, event.getY() - dragDownY);
                    if (dist > sq * 0.18f) {
                        dragging = true;
                    }
                    if (dragging) {
                        dragCurX = event.getX();
                        dragCurY = event.getY();
                        invalidate();
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    dragPiece = '.';
                    if (r != dragStartRow || c != dragStartCol) {
                        tryPlayTargetSquare(r, c);
                    }
                    invalidate();
                } else {
                    dragPiece = '.';
                }
                return true;
        }
        return true;
    }

    private void tryPlayTargetSquare(int r, int c) {
        if (selRow < 0 || selMoves == null) return;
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
        } else if (match != null) {
            clearSelection();
            if (listener != null) listener.onMovePlayed(match);
            invalidate();
        } else {
            clearSelection();
            invalidate();
        }
    }

    private void toggleUserSquare(int r, int c, int color) {
        Iterator<UserSquare> it = userSquares.iterator();
        while (it.hasNext()) {
            UserSquare u = it.next();
            if (u.r == r && u.c == c) {
                it.remove();
                invalidate();
                return;
            }
        }
        userSquares.add(new UserSquare(r, c, color));
        annoHistory.add("S");
        invalidate();
    }

    private void toggleUserArrow(int fr, int fc, int tr, int tc, int color) {
        Iterator<UserArrow> it = userArrows.iterator();
        while (it.hasNext()) {
            UserArrow u = it.next();
            if (u.fr == fr && u.fc == fc && u.tr == tr && u.tc == tc) {
                it.remove();
                invalidate();
                return;
            }
        }
        userArrows.add(new UserArrow(fr, fc, tr, tc, color));
        annoHistory.add("A");
        invalidate();
    }
}
