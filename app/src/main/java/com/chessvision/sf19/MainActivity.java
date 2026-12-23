package com.chessvision.sf19;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Chess Vision v2.0.0 — Material 3 Expressive Standalone Chess Analysis App.
 */
public class MainActivity extends Activity {

    private static final String PREFS = "chess_vision_prefs";
    private static final String KEY_DEPTH = "depth";
    private static final String KEY_THREADS = "threads";
    private static final String KEY_HASH = "hash";
    private static final String KEY_MULTIPV = "multipv";
    private static final String KEY_THEME = "board_theme";
    private static final String KEY_COORDS = "show_coords";
    private static final String KEY_ARROW = "show_arrow";
    private static final String KEY_ARCHIVE = "games_archive";

    private static final int MODE_ANALYSIS = 0;
    private static final int MODE_PLAY = 1;
    private static final int MODE_EDITOR = 2;

    private final ChessGame game = new ChessGame();
    private final List<String> playedUci = new ArrayList<>();
    private final List<String> forwardUci = new ArrayList<>();
    private final StockfishEngine.AnalysisLine[] pvLines = new StockfishEngine.AnalysisLine[3];

    private StockfishEngine engine;
    private SharedPreferences prefs;

    private int appMode = MODE_ANALYSIS;
    private boolean playAsWhite = true;
    private boolean analysisRunning = true;
    private boolean showEngineLines = true;
    private int multiPv = 2;
    private int maxDepth = 16;
    private int threads = 4;
    private int hashMb = 32;
    private int boardTheme = ChessBoardView.THEME_WOOD;
    private boolean showCoords = true;
    private boolean showArrow = true;
    private char editorSelectedPiece = 'P';
    private String engineStatusText = "Starting Stockfish 19…";
    private String versionName = "2.0.0";

    // UI Views
    private TextView openingTitleView;
    private TextView engineChipView;
    private HorizontalScrollView moveStripScroll;
    private LinearLayout moveStripContainer;
    private TextView topPlayerView;
    private TextView bottomPlayerView;
    private ChessBoardView boardView;
    private EvalBarView evalBarView;
    private TextView btnPlayPause;
    private TextView btnPvPlus;
    private TextView btnPvMinus;
    private LinearLayout pvCard;
    private LinearLayout pvContainer;
    private TextView btnToggleEye;
    private LinearLayout editorBar;

    // Navigation Drawer
    private FrameLayout rootFrame;
    private View drawerScrim;
    private LinearLayout drawerPanel;
    private boolean drawerOpen = false;
    private final List<LinearLayout> drawerItems = new ArrayList<>();
    private int activeDrawerIdx = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadPreferences();
        try {
            this.versionName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {}

        buildUi();
        initEngine();
        refreshAllUi();
        triggerAnalysisIfActive();
    }

    private void loadPreferences() {
        this.maxDepth = prefs.getInt(KEY_DEPTH, 16);
        this.threads = prefs.getInt(KEY_THREADS, 4);
        this.hashMb = prefs.getInt(KEY_HASH, 32);
        this.multiPv = prefs.getInt(KEY_MULTIPV, 2);
        this.boardTheme = prefs.getInt(KEY_THEME, ChessBoardView.THEME_WOOD);
        this.showCoords = prefs.getBoolean(KEY_COORDS, true);
        this.showArrow = prefs.getBoolean(KEY_ARROW, true);
    }

    private void initEngine() {
        this.engine = new StockfishEngine(this);
        this.engine.setDepth(this.maxDepth);
        this.engine.setThreads(this.threads);
        this.engine.setHash(this.hashMb);
        this.engine.setMultiPv(this.multiPv);
        this.engine.setListener(new StockfishEngine.Listener() {
            @Override
            public void onEngineStatus(String status, boolean isStockfish19) {
                engineStatusText = status;
                if (engineChipView != null) {
                    engineChipView.setText(isStockfish19 ? "SF19" : "Engine");
                }
            }

            @Override
            public void onAnalysisUpdate(StockfishEngine.AnalysisLine line) {
                if (line == null || line.multipv < 1 || line.multipv > 3) return;
                pvLines[line.multipv - 1] = line;
                if (line.multipv == 1) {
                    evalBarView.setEval(line.scoreCp, line.scoreMate, line.depth);
                    if (showEngineLines && line.bestMoveUci != null && !line.bestMoveUci.isEmpty()) {
                        boardView.setBestMoveUci(line.bestMoveUci);
                    }
                }
                renderPvLines();
            }

            @Override
            public void onBestMove(String bestMoveUci) {
                if (appMode == MODE_PLAY && game.isWhiteTurn() != playAsWhite
                        && bestMoveUci != null && bestMoveUci.length() >= 4) {
                    if (game.makeUciMove(bestMoveUci)) {
                        playedUci.add(bestMoveUci);
                        forwardUci.clear();
                        refreshAllUi();
                    }
                }
            }
        });
        this.engine.start();
    }

    private void buildUi() {
        this.rootFrame = new FrameLayout(this);
        this.rootFrame.setBackgroundColor(M3Expressive.SURFACE_BASE);

        LinearLayout mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 1. Top Opening & Engine Status Bar
        LinearLayout topHeader = new LinearLayout(this);
        topHeader.setOrientation(LinearLayout.HORIZONTAL);
        topHeader.setGravity(Gravity.CENTER_VERTICAL);
        topHeader.setPadding(dp(16), dp(12), dp(16), dp(6));

        this.openingTitleView = new TextView(this);
        this.openingTitleView.setText("A00: Starting Position");
        this.openingTitleView.setTextColor(M3Expressive.PRIMARY);
        this.openingTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        this.openingTitleView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.openingTitleView.setSingleLine(true);
        this.openingTitleView.setEllipsize(TextUtils.TruncateAt.END);
        topHeader.addView(this.openingTitleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        this.engineChipView = new TextView(this);
        this.engineChipView.setText("SF19");
        this.engineChipView.setTextColor(M3Expressive.SECONDARY);
        this.engineChipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        this.engineChipView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.engineChipView.setPadding(dp(10), dp(4), dp(10), dp(4));
        this.engineChipView.setBackground(M3Expressive.roundedSurface(
                this, M3Expressive.SECONDARY_CONTAINER, 999f));
        topHeader.addView(this.engineChipView);
        mainCol.addView(topHeader);

        // 2. Horizontal Move History Strip
        LinearLayout stripRow = new LinearLayout(this);
        stripRow.setOrientation(LinearLayout.HORIZONTAL);
        stripRow.setGravity(Gravity.CENTER_VERTICAL);
        stripRow.setPadding(dp(12), dp(2), dp(12), dp(6));

        this.moveStripScroll = new HorizontalScrollView(this);
        this.moveStripScroll.setHorizontalScrollBarEnabled(false);
        this.moveStripContainer = new LinearLayout(this);
        this.moveStripContainer.setOrientation(LinearLayout.HORIZONTAL);
        this.moveStripContainer.setGravity(Gravity.CENTER_VERTICAL);
        this.moveStripScroll.addView(this.moveStripContainer);
        stripRow.addView(this.moveStripScroll, new LinearLayout.LayoutParams(
                0, dp(34), 1f));

        TextView saveChip = new TextView(this);
        saveChip.setText("Save");
        saveChip.setTextColor(M3Expressive.ON_PRIMARY_CONTAINER);
        saveChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        saveChip.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        saveChip.setPadding(dp(10), dp(5), dp(10), dp(5));
        saveChip.setBackground(M3Expressive.ripplePill(
                this, M3Expressive.PRIMARY_CONTAINER, Color.argb(60, 255, 255, 255)));
        saveChip.setOnClickListener(v -> saveCurrentGameToArchive());
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.leftMargin = dp(8);
        stripRow.addView(saveChip, scLp);
        mainCol.addView(stripRow);

        // 3. Top Player / Material Row
        this.topPlayerView = new TextView(this);
        this.topPlayerView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.topPlayerView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.topPlayerView.setPadding(dp(16), dp(2), dp(16), dp(4));
        mainCol.addView(this.topPlayerView);

        // 4. 8x8 Chessboard
        LinearLayout boardWrap = new LinearLayout(this);
        boardWrap.setPadding(dp(8), 0, dp(8), 0);
        this.boardView = new ChessBoardView(this);
        this.boardView.setGame(this.game);
        this.boardView.setTheme(this.boardTheme);
        this.boardView.setShowCoords(this.showCoords);
        this.boardView.setShowArrow(this.showArrow);
        this.boardView.setOnBoardActionListener(new ChessBoardView.OnBoardActionListener() {
            @Override
            public void onMovePlayed(ChessGame.Move move) {
                playMoveOnBoard(move);
            }

            @Override
            public void onPromotionNeeded(int fromRow, int fromCol, int toRow, int toCol) {
                showPromotionDialog(fromRow, fromCol, toRow, toCol);
            }

            @Override
            public void onEditorSquareTapped(int row, int col) {
                if (editorSelectedPiece == '.') {
                    char cur = game.getPiece(row, col);
                    if (cur != 'K' && cur != 'k') {
                        game.setSquare(row, col, '.');
                    }
                } else {
                    game.setSquare(row, col, editorSelectedPiece);
                }
                boardView.invalidate();
            }
        });
        boardWrap.addView(this.boardView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mainCol.addView(boardWrap);

        // 5. Bottom Player / Material Row
        this.bottomPlayerView = new TextView(this);
        this.bottomPlayerView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.bottomPlayerView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.bottomPlayerView.setPadding(dp(16), dp(4), dp(16), dp(4));
        mainCol.addView(this.bottomPlayerView);

        // 6. Eval Bar + Play/Pause + MultiPV (+/-) Row
        LinearLayout evalRow = new LinearLayout(this);
        evalRow.setOrientation(LinearLayout.HORIZONTAL);
        evalRow.setGravity(Gravity.CENTER_VERTICAL);
        evalRow.setPadding(dp(12), dp(4), dp(12), dp(6));

        this.evalBarView = new EvalBarView(this);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(0, dp(30), 1f);
        evalRow.addView(this.evalBarView, ebLp);

        this.btnPlayPause = makeCircleIconBtn("⏸", M3Expressive.PRIMARY_CONTAINER, M3Expressive.ON_PRIMARY_CONTAINER);
        this.btnPlayPause.setOnClickListener(v -> toggleAnalysis());
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        ppLp.leftMargin = dp(8);
        evalRow.addView(this.btnPlayPause, ppLp);

        this.btnPvPlus = makeCircleIconBtn("+", M3Expressive.SURFACE_CONTAINER_HIGH, M3Expressive.PRIMARY);
        this.btnPvPlus.setOnClickListener(v -> changeMultiPv(1));
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        plusLp.leftMargin = dp(6);
        evalRow.addView(this.btnPvPlus, plusLp);

        this.btnPvMinus = makeCircleIconBtn("−", M3Expressive.SURFACE_CONTAINER_HIGH, M3Expressive.PRIMARY);
        this.btnPvMinus.setOnClickListener(v -> changeMultiPv(-1));
        LinearLayout.LayoutParams minusLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        minusLp.leftMargin = dp(6);
        evalRow.addView(this.btnPvMinus, minusLp);

        mainCol.addView(evalRow);

        // 7. Board Editor Palette (hidden unless in Board Editor mode)
        this.editorBar = buildEditorBar();
        this.editorBar.setVisibility(View.GONE);
        mainCol.addView(this.editorBar);

        // 8. Engine PV Lines Expressive Card
        this.pvCard = new LinearLayout(this);
        this.pvCard.setOrientation(LinearLayout.HORIZONTAL);
        this.pvCard.setGravity(Gravity.CENTER_VERTICAL);
        this.pvCard.setPadding(dp(14), dp(10), dp(12), dp(10));
        this.pvCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.SURFACE_CONTAINER, M3Expressive.OUTLINE_VARIANT, 1f, 20f));
        LinearLayout.LayoutParams pvCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        pvCardLp.leftMargin = dp(12);
        pvCardLp.rightMargin = dp(12);
        pvCardLp.bottomMargin = dp(8);

        ScrollView pvScroll = new ScrollView(this);
        this.pvContainer = new LinearLayout(this);
        this.pvContainer.setOrientation(LinearLayout.VERTICAL);
        pvScroll.addView(this.pvContainer);
        this.pvCard.addView(pvScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        this.btnToggleEye = makeCircleIconBtn("👁", M3Expressive.SURFACE_CONTAINER_HIGH, M3Expressive.PRIMARY);
        this.btnToggleEye.setOnClickListener(v -> {
            this.showEngineLines = !this.showEngineLines;
            this.boardView.setShowArrow(this.showArrow && this.showEngineLines);
            this.btnToggleEye.setAlpha(this.showEngineLines ? 1f : 0.45f);
            renderPvLines();
        });
        LinearLayout.LayoutParams eyeLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        eyeLp.leftMargin = dp(8);
        this.pvCard.addView(this.btnToggleEye, eyeLp);
        mainCol.addView(this.pvCard, pvCardLp);

        // 9. Material 3 Expressive Bottom Navigation / Action Bar
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setBackgroundColor(M3Expressive.SURFACE_CONTAINER_LOW);
        bottomBar.setPadding(dp(8), dp(8), dp(8), dp(10));

        bottomBar.addView(makeBottomNavItem("☰", "Menu", v -> setDrawerOpen(true)));
        bottomBar.addView(makeBottomNavItem("⇄", "Flip", v -> {
            this.boardView.setFlipped(!this.boardView.isFlipped());
            updatePlayerLabels();
        }));
        bottomBar.addView(makeBottomNavItem("◀◀", "Back", v -> stepBackward()));
        bottomBar.addView(makeBottomNavItem("▶▶", "Forward", v -> stepForward()));
        bottomBar.addView(makeBottomNavItem("⋯", "More", v -> showMoreSheet()));

        mainCol.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        this.rootFrame.addView(mainCol);

        // 10. Expressive Navigation Drawer Overlay
        buildNavigationDrawer();

        setContentView(this.rootFrame);
    }

    private LinearLayout buildEditorBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(6), dp(12), dp(8));
        wrap.setBackground(M3Expressive.roundedSurface(this, M3Expressive.SURFACE_CONTAINER, 18f));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.leftMargin = dp(12);
        wlp.rightMargin = dp(12);
        wlp.bottomMargin = dp(8);
        wrap.setLayoutParams(wlp);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout palette = new LinearLayout(this);
        palette.setOrientation(LinearLayout.HORIZONTAL);
        char[] pieces = {'K', 'Q', 'R', 'B', 'N', 'P', 'k', 'q', 'r', 'b', 'n', 'p', '.'};
        String[] labels = {"♔", "♕", "♖", "♗", "♘", "♙", "♚", "♛", "♜", "♝", "♞", "♟", "⌫"};
        for (int i = 0; i < pieces.length; i++) {
            final char pc = pieces[i];
            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(pc == '.' ? M3Expressive.ERROR : M3Expressive.ON_SURFACE);
            tv.setBackground(M3Expressive.rippleSurface(
                    this, M3Expressive.SURFACE_CONTAINER_HIGH, Color.argb(60, 255, 255, 255), 12f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            lp.rightMargin = dp(6);
            tv.setOnClickListener(v -> {
                editorSelectedPiece = pc;
                Toast.makeText(this, pc == '.' ? "Eraser selected" : "Piece selected", Toast.LENGTH_SHORT).show();
            });
            palette.addView(tv, lp);
        }
        scroll.addView(palette);
        wrap.addView(scroll);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actions.addView(makeSmallPill("Clear", M3Expressive.SURFACE_CONTAINER_HIGH, M3Expressive.ON_SURFACE, v -> {
            game.clearBoard();
            boardView.invalidate();
        }));
        actions.addView(makeSmallPill("Start Pos", M3Expressive.SURFACE_CONTAINER_HIGH, M3Expressive.ON_SURFACE, v -> {
            game.reset();
            boardView.invalidate();
        }));
        actions.addView(makeSmallPill("Flip Turn", M3Expressive.SURFACE_CONTAINER_HIGH, M3Expressive.PRIMARY, v -> {
            game.toggleTurn();
            updatePlayerLabels();
        }));
        actions.addView(makeSmallPill("Analyze", M3Expressive.SECONDARY, M3Expressive.ON_SECONDARY, v -> {
            setAppMode(MODE_ANALYSIS, 0);
            triggerAnalysisIfActive();
        }));
        wrap.addView(actions);
        return wrap;
    }

    private TextView makeSmallPill(String text, int bg, int fg, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        tv.setBackground(M3Expressive.ripplePill(this, bg, Color.argb(60, 255, 255, 255)));
        tv.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeCircleIconBtn(String icon, int bg, int fg) {
        TextView btn = new TextView(this);
        btn.setText(icon);
        btn.setTextColor(fg);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(M3Expressive.ripplePill(this, bg, Color.argb(70, 255, 255, 255)));
        return btn;
    }

    private LinearLayout makeBottomNavItem(String icon, String label, View.OnClickListener click) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(dp(4), dp(6), dp(4), dp(6));
        col.setBackground(M3Expressive.rippleSurface(
                this, Color.TRANSPARENT, Color.argb(50, 168, 199, 250), 16f));
        col.setOnClickListener(click);

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextColor(M3Expressive.ON_SURFACE);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        ic.setGravity(Gravity.CENTER);
        col.addView(ic);

        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextColor(M3Expressive.ON_SURFACE_VARIANT);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        lb.setGravity(Gravity.CENTER);
        col.addView(lb);

        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return col;
    }

    private void buildNavigationDrawer() {
        this.drawerScrim = new View(this);
        this.drawerScrim.setBackgroundColor(Color.argb(165, 0, 0, 0));
        this.drawerScrim.setVisibility(View.GONE);
        this.drawerScrim.setOnClickListener(v -> setDrawerOpen(false));
        this.rootFrame.addView(this.drawerScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int drawerW = dp(292);
        this.drawerPanel = new LinearLayout(this);
        this.drawerPanel.setOrientation(LinearLayout.VERTICAL);
        this.drawerPanel.setPadding(dp(16), dp(28), dp(16), dp(20));
        GradientDrawable drawerBg = new GradientDrawable();
        drawerBg.setColor(M3Expressive.SURFACE_CONTAINER_LOW);
        float r = dp(28);
        drawerBg.setCornerRadii(new float[]{0, 0, r, r, r, r, 0, 0});
        this.drawerPanel.setBackground(drawerBg);
        this.drawerPanel.setTranslationX(-drawerW);
        this.drawerPanel.setVisibility(View.GONE);

        // Expressive Drawer Header (inspired by Chessis Pro)
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(0, dp(8), 0, dp(18));

        TextView appIcon = new TextView(this);
        appIcon.setText("♞");
        appIcon.setTextColor(Color.WHITE);
        appIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        appIcon.setGravity(Gravity.CENTER);
        appIcon.setBackground(M3Expressive.gradientIconBg(
                this, Color.parseColor("#FF7A18"), Color.parseColor("#AF002D"), 20f));
        header.addView(appIcon, new LinearLayout.LayoutParams(dp(64), dp(64)));

        TextView title = new TextView(this);
        title.setText("Chess Vision");
        title.setTextColor(M3Expressive.ON_SURFACE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        title.setPadding(0, dp(10), 0, dp(2));
        header.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Material 3 Expressive · SF19 v" + this.versionName);
        sub.setTextColor(M3Expressive.ON_SURFACE_VARIANT);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        header.addView(sub);

        this.drawerPanel.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        this.drawerItems.clear();
        list.addView(makeDrawerItem(0, "🔍", "Analysis Board", v -> {
            setAppMode(MODE_ANALYSIS, 0);
            setDrawerOpen(false);
            triggerAnalysisIfActive();
        }));
        list.addView(makeDrawerItem(1, "♟", "Play Chess", v -> {
            setDrawerOpen(false);
            showPlayVsEngineDialog();
        }));
        list.addView(makeDrawerItem(2, "📋", "Analyze Game (PGN / FEN)", v -> {
            setDrawerOpen(false);
            showLoadFenPgnDialog();
        }));
        list.addView(makeDrawerItem(3, "✏", "Board Editor", v -> {
            setAppMode(MODE_EDITOR, 3);
            setDrawerOpen(false);
        }));
        list.addView(makeDrawerItem(4, "🗂", "Games Archive", v -> {
            setDrawerOpen(false);
            showArchiveDialog();
        }));
        list.addView(makeDrawerItem(5, "🎯", "Openings / Traps", v -> {
            setDrawerOpen(false);
            showOpeningsDialog();
        }));

        View div = new View(this);
        div.setBackgroundColor(M3Expressive.OUTLINE_VARIANT);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.topMargin = dp(10);
        divLp.bottomMargin = dp(10);
        list.addView(div, divLp);

        list.addView(makeDrawerItem(6, "⚙", "Settings", v -> {
            setDrawerOpen(false);
            showSettingsDialog();
        }));
        list.addView(makeDrawerItem(7, "ℹ", "About", v -> {
            setDrawerOpen(false);
            showAboutDialog();
        }));

        scroll.addView(list);
        this.drawerPanel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        this.rootFrame.addView(this.drawerPanel, new FrameLayout.LayoutParams(
                drawerW, ViewGroup.LayoutParams.MATCH_PARENT));
        highlightDrawerItem(0);
    }

    private LinearLayout makeDrawerItem(int idx, String icon, String title, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setOnClickListener(click);

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        ic.setTextColor(M3Expressive.ON_SURFACE_VARIANT);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT);
        row.addView(ic, icLp);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setTextColor(M3Expressive.ON_SURFACE);
        row.addView(tv);

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(4);
        row.setLayoutParams(rlp);
        this.drawerItems.add(row);
        return row;
    }

    private void highlightDrawerItem(int idx) {
        this.activeDrawerIdx = idx;
        for (int i = 0; i < this.drawerItems.size(); i++) {
            LinearLayout row = this.drawerItems.get(i);
            boolean active = (i == idx);
            row.setBackground(M3Expressive.ripplePill(
                    this,
                    active ? M3Expressive.PRIMARY_CONTAINER : Color.TRANSPARENT,
                    Color.argb(50, 168, 199, 250)));
            TextView tv = (TextView) row.getChildAt(1);
            tv.setTextColor(active ? M3Expressive.PRIMARY : M3Expressive.ON_SURFACE);
        }
    }

    private void setDrawerOpen(boolean open) {
        if (this.drawerOpen == open) return;
        this.drawerOpen = open;
        int w = dp(292);
        if (open) {
            this.drawerScrim.setVisibility(View.VISIBLE);
            this.drawerScrim.setAlpha(0f);
            this.drawerScrim.animate().alpha(1f).setDuration(200).start();
            this.drawerPanel.setVisibility(View.VISIBLE);
            this.drawerPanel.setTranslationX(-w);
            this.drawerPanel.animate().translationX(0f).setDuration(240).start();
        } else {
            this.drawerScrim.animate().alpha(0f).setDuration(180)
                    .withEndAction(() -> this.drawerScrim.setVisibility(View.GONE)).start();
            this.drawerPanel.animate().translationX(-w).setDuration(200)
                    .withEndAction(() -> this.drawerPanel.setVisibility(View.GONE)).start();
        }
    }

    private void setAppMode(int mode, int drawerIdx) {
        this.appMode = mode;
        highlightDrawerItem(drawerIdx);
        boolean isEd = (mode == MODE_EDITOR);
        this.boardView.setEditorMode(isEd);
        this.editorBar.setVisibility(isEd ? View.VISIBLE : View.GONE);
        this.pvCard.setVisibility(isEd ? View.GONE : View.VISIBLE);
        if (isEd && this.engine != null) {
            this.engine.stopAnalysis();
        }
        refreshAllUi();
    }

    private void playMoveOnBoard(ChessGame.Move move) {
        if (this.appMode == MODE_PLAY && this.game.isWhiteTurn() != this.playAsWhite) {
            return;
        }
        if (this.game.makeMove(move)) {
            this.playedUci.add(move.toUci());
            this.forwardUci.clear();
            refreshAllUi();
            triggerAnalysisIfActive();
        }
    }

    private void showPromotionDialog(int fr, int fc, int tr, int tc) {
        String[] names = {"Queen", "Rook", "Bishop", "Knight"};
        char[] promos = {'q', 'r', 'b', 'n'};
        new AlertDialog.Builder(this)
                .setTitle("Promote Pawn")
                .setItems(names, (d, idx) -> {
                    String uci = ChessGame.sqName(fr, fc) + ChessGame.sqName(tr, tc) + promos[idx];
                    if (game.makeUciMove(uci)) {
                        playedUci.add(uci);
                        forwardUci.clear();
                        refreshAllUi();
                        triggerAnalysisIfActive();
                    }
                })
                .show();
    }

    private void stepBackward() {
        if (this.game.undo()) {
            if (!this.playedUci.isEmpty()) {
                this.forwardUci.add(this.playedUci.remove(this.playedUci.size() - 1));
            }
            this.boardView.clearSelection();
            refreshAllUi();
            triggerAnalysisIfActive();
        }
    }

    private void stepForward() {
        if (!this.forwardUci.isEmpty()) {
            String uci = this.forwardUci.remove(this.forwardUci.size() - 1);
            if (this.game.makeUciMove(uci)) {
                this.playedUci.add(uci);
                refreshAllUi();
                triggerAnalysisIfActive();
            }
        } else if (this.pvLines[0] != null && this.pvLines[0].bestMoveUci != null) {
            String bm = this.pvLines[0].bestMoveUci;
            if (this.game.makeUciMove(bm)) {
                this.playedUci.add(bm);
                refreshAllUi();
                triggerAnalysisIfActive();
            }
        }
    }

    private void toggleAnalysis() {
        this.analysisRunning = !this.analysisRunning;
        this.btnPlayPause.setText(this.analysisRunning ? "⏸" : "▶");
        if (this.analysisRunning) {
            triggerAnalysisIfActive();
        } else if (this.engine != null) {
            this.engine.stopAnalysis();
        }
    }

    private void changeMultiPv(int delta) {
        int next = Math.max(1, Math.min(3, this.multiPv + delta));
        if (next != this.multiPv) {
            this.multiPv = next;
            this.prefs.edit().putInt(KEY_MULTIPV, next).apply();
            if (this.engine != null) {
                this.engine.setMultiPv(next);
            }
            for (int i = next; i < 3; i++) {
                this.pvLines[i] = null;
            }
            renderPvLines();
            triggerAnalysisIfActive();
        }
    }

    private void triggerAnalysisIfActive() {
        for (int i = 0; i < 3; i++) this.pvLines[i] = null;
        this.boardView.setBestMoveUci("");
        if (this.appMode == MODE_EDITOR) return;
        if (this.appMode == MODE_PLAY && this.game.isWhiteTurn() != this.playAsWhite) {
            if (this.engine != null) this.engine.analyzeFen(this.game.getFen());
            return;
        }
        if (this.analysisRunning && this.engine != null) {
            this.engine.analyzeFen(this.game.getFen());
        }
    }

    private void refreshAllUi() {
        this.openingTitleView.setText(OpeningsBook.identify(this.playedUci));
        this.boardView.invalidate();
        updatePlayerLabels();
        renderMoveStrip();
        renderPvLines();
    }

    private void updatePlayerLabels() {
        int bal = this.game.getMaterialBalance();
        boolean wTurn = this.game.isWhiteTurn();
        String wLabel = (wTurn ? "● " : "○ ") + "White" + (bal > 0 ? "  +" + bal : "");
        String bLabel = (!wTurn ? "● " : "○ ") + "Black" + (bal < 0 ? "  +" + (-bal) : "");
        if (this.boardView.isFlipped()) {
            this.topPlayerView.setText(wLabel);
            this.topPlayerView.setTextColor(wTurn ? M3Expressive.SECONDARY : M3Expressive.ON_SURFACE_VARIANT);
            this.bottomPlayerView.setText(bLabel);
            this.bottomPlayerView.setTextColor(!wTurn ? M3Expressive.SECONDARY : M3Expressive.ON_SURFACE_VARIANT);
        } else {
            this.topPlayerView.setText(bLabel);
            this.topPlayerView.setTextColor(!wTurn ? M3Expressive.SECONDARY : M3Expressive.ON_SURFACE_VARIANT);
            this.bottomPlayerView.setText(wLabel);
            this.bottomPlayerView.setTextColor(wTurn ? M3Expressive.SECONDARY : M3Expressive.ON_SURFACE_VARIANT);
        }
    }

    private void renderMoveStrip() {
        this.moveStripContainer.removeAllViews();
        List<String> sans = this.game.getSanHistory();
        if (sans.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Tap pieces to play or explore variations");
            empty.setTextColor(M3Expressive.ON_SURFACE_VARIANT);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            this.moveStripContainer.addView(empty);
            return;
        }
        for (int i = 0; i < sans.size(); i++) {
            boolean isWhiteMove = (i % 2 == 0);
            if (isWhiteMove) {
                TextView num = new TextView(this);
                num.setText(((i / 2) + 1) + ". ");
                num.setTextColor(M3Expressive.ON_SURFACE_VARIANT);
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                this.moveStripContainer.addView(num);
            }
            boolean isCurrent = (i == sans.size() - 1);
            TextView pill = new TextView(this);
            pill.setText(sans.get(i));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            pill.setTypeface(Typeface.create(Typeface.SANS_SERIF, isCurrent ? Typeface.BOLD : Typeface.NORMAL));
            pill.setTextColor(isCurrent ? M3Expressive.ON_PRIMARY_CONTAINER : M3Expressive.ON_SURFACE);
            pill.setPadding(dp(8), dp(3), dp(8), dp(3));
            if (isCurrent) {
                pill.setBackground(M3Expressive.roundedSurface(this, M3Expressive.PRIMARY_CONTAINER, 999f));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            this.moveStripContainer.addView(pill, lp);
        }
        this.moveStripScroll.post(() -> this.moveStripScroll.fullScroll(View.FOCUS_RIGHT));
    }

    private void renderPvLines() {
        this.pvContainer.removeAllViews();
        if (!this.showEngineLines) {
            TextView hidden = new TextView(this);
            hidden.setText("Engine lines hidden (tap eye to show)");
            hidden.setTextColor(M3Expressive.ON_SURFACE_VARIANT);
            hidden.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            this.pvContainer.addView(hidden);
            return;
        }
        boolean any = false;
        for (int i = 0; i < this.multiPv && i < 3; i++) {
            StockfishEngine.AnalysisLine line = this.pvLines[i];
            if (line == null) continue;
            any = true;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(3), 0, dp(3));
            final String bestUci = line.bestMoveUci;
            row.setOnClickListener(v -> {
                if (bestUci != null && game.makeUciMove(bestUci)) {
                    playedUci.add(bestUci);
                    forwardUci.clear();
                    refreshAllUi();
                    triggerAnalysisIfActive();
                }
            });

            TextView scoreTv = new TextView(this);
            String s = line.scoreMate != null
                    ? (line.scoreMate > 0 ? "+M" : "-M") + Math.abs(line.scoreMate)
                    : String.format(Locale.US, "%+.2f", (line.scoreCp != null ? line.scoreCp : 0) / 100.0);
            scoreTv.setText(s);
            scoreTv.setTextColor(M3Expressive.PRIMARY);
            scoreTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            scoreTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            scoreTv.setMinWidth(dp(54));
            row.addView(scoreTv);

            TextView pvTv = new TextView(this);
            pvTv.setText(line.pv != null ? line.pv : "");
            pvTv.setTextColor(M3Expressive.ON_SURFACE);
            pvTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pvTv.setSingleLine(true);
            pvTv.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(pvTv, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            this.pvContainer.addView(row);
        }
        if (!any) {
            TextView wait = new TextView(this);
            wait.setText(this.analysisRunning ? "Analyzing position…" : "Analysis paused (tap ▶ to resume)");
            wait.setTextColor(M3Expressive.ON_SURFACE_VARIANT);
            wait.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            this.pvContainer.addView(wait);
        }
    }

    private void showMoreSheet() {
        String[] opts = {"New Game (Reset)", "Load FEN / PGN", "Copy Current FEN", "Copy Move List", "Save Game to Archive", "Engine & Board Settings"};
        new AlertDialog.Builder(this)
                .setTitle("Board Options")
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        game.reset();
                        playedUci.clear();
                        forwardUci.clear();
                        evalBarView.reset();
                        setAppMode(MODE_ANALYSIS, 0);
                        triggerAnalysisIfActive();
                    } else if (which == 1) {
                        showLoadFenPgnDialog();
                    } else if (which == 2) {
                        copyText("FEN", game.getFen());
                    } else if (which == 3) {
                        copyText("Moves", TextUtils.join(" ", game.getSanHistory()));
                    } else if (which == 4) {
                        saveCurrentGameToArchive();
                    } else if (which == 5) {
                        showSettingsDialog();
                    }
                })
                .show();
    }

    private void showPlayVsEngineDialog() {
        String[] sides = {"Play as White vs Stockfish 19", "Play as Black vs Stockfish 19"};
        new AlertDialog.Builder(this)
                .setTitle("Play Chess")
                .setItems(sides, (d, which) -> {
                    this.playAsWhite = (which == 0);
                    this.game.reset();
                    this.playedUci.clear();
                    this.forwardUci.clear();
                    this.boardView.setFlipped(!this.playAsWhite);
                    setAppMode(MODE_PLAY, 1);
                    triggerAnalysisIfActive();
                })
                .show();
    }

    private void showLoadFenPgnDialog() {
        EditText input = new EditText(this);
        input.setHint("Paste FEN string or space-separated UCI moves");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
                .setTitle("Load FEN or Moves")
                .setView(input)
                .setPositiveButton("Load", (d, w) -> {
                    String txt = input.getText().toString().trim();
                    if (txt.contains("/") && game.loadFen(txt)) {
                        playedUci.clear();
                        forwardUci.clear();
                        setAppMode(MODE_ANALYSIS, 0);
                        triggerAnalysisIfActive();
                    } else {
                        game.reset();
                        playedUci.clear();
                        forwardUci.clear();
                        for (String tok : txt.split("\\s+")) {
                            if (game.makeUciMove(tok)) playedUci.add(tok);
                        }
                        setAppMode(MODE_ANALYSIS, 0);
                        triggerAnalysisIfActive();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showOpeningsDialog() {
        String[] labels = new String[OpeningsBook.CATALOG.size()];
        for (int i = 0; i < OpeningsBook.CATALOG.size(); i++) {
            OpeningsBook.Entry e = OpeningsBook.CATALOG.get(i);
            labels[i] = e.eco + " · " + e.name + (e.isTrap ? " [TRAP]" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("Openings & Traps")
                .setItems(labels, (d, idx) -> {
                    OpeningsBook.Entry e = OpeningsBook.CATALOG.get(idx);
                    game.reset();
                    playedUci.clear();
                    forwardUci.clear();
                    if (!e.movesUci.isEmpty()) {
                        for (String uci : e.movesUci.split("\\s+")) {
                            if (game.makeUciMove(uci)) playedUci.add(uci);
                        }
                    }
                    setAppMode(MODE_ANALYSIS, 0);
                    triggerAnalysisIfActive();
                })
                .show();
    }

    private void saveCurrentGameToArchive() {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_ARCHIVE, "[]"));
            JSONObject obj = new JSONObject();
            obj.put("title", OpeningsBook.identify(playedUci));
            obj.put("date", new SimpleDateFormat("MMM d, HH:mm", Locale.US).format(new Date()));
            obj.put("fen", game.getFen());
            obj.put("uci", TextUtils.join(" ", playedUci));
            arr.put(obj);
            prefs.edit().putString(KEY_ARCHIVE, arr.toString()).apply();
            Toast.makeText(this, "Saved to Games Archive", Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {}
    }

    private void showArchiveDialog() {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_ARCHIVE, "[]"));
            if (arr.length() == 0) {
                Toast.makeText(this, "No saved games yet. Tap Save above the board.", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] labels = new String[arr.length()];
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                labels[i] = o.optString("date") + " — " + o.optString("title");
            }
            new AlertDialog.Builder(this)
                    .setTitle("Games Archive")
                    .setItems(labels, (d, idx) -> {
                        try {
                            JSONObject o = arr.getJSONObject(idx);
                            String uciStr = o.optString("uci", "");
                            game.reset();
                            playedUci.clear();
                            forwardUci.clear();
                            if (!uciStr.isEmpty()) {
                                for (String u : uciStr.split("\\s+")) {
                                    if (game.makeUciMove(u)) playedUci.add(u);
                                }
                            } else {
                                game.loadFen(o.optString("fen"));
                            }
                            setAppMode(MODE_ANALYSIS, 0);
                            triggerAnalysisIfActive();
                        } catch (Exception ignored) {}
                    })
                    .setNeutralButton("Clear All", (d, w) -> prefs.edit().remove(KEY_ARCHIVE).apply())
                    .setNegativeButton("Close", null)
                    .show();
        } catch (Exception ignored) {}
    }

    private void showSettingsDialog() {
        String[] items = {
                "Board Theme: " + (boardTheme == 0 ? "Walnut Wood" : boardTheme == 1 ? "Tournament Green" : "Slate Indigo"),
                "Max Depth: " + maxDepth,
                "Threads: " + threads,
                "Hash Memory: " + hashMb + " MB",
                "Coordinates: " + (showCoords ? "ON" : "OFF"),
                "Best Move Arrow: " + (showArrow ? "ON" : "OFF")
        };
        new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        boardTheme = (boardTheme + 1) % 3;
                        prefs.edit().putInt(KEY_THEME, boardTheme).apply();
                        boardView.setTheme(boardTheme);
                    } else if (which == 1) {
                        int[] depths = {10, 12, 16, 18, 20, 22, 25};
                        maxDepth = nextInArray(depths, maxDepth);
                        prefs.edit().putInt(KEY_DEPTH, maxDepth).apply();
                        engine.setDepth(maxDepth);
                        triggerAnalysisIfActive();
                    } else if (which == 2) {
                        int[] ts = {1, 2, 4, 6};
                        threads = nextInArray(ts, threads);
                        prefs.edit().putInt(KEY_THREADS, threads).apply();
                        engine.setThreads(threads);
                    } else if (which == 3) {
                        int[] hs = {16, 32, 64, 128, 256};
                        hashMb = nextInArray(hs, hashMb);
                        prefs.edit().putInt(KEY_HASH, hashMb).apply();
                        engine.setHash(hashMb);
                    } else if (which == 4) {
                        showCoords = !showCoords;
                        prefs.edit().putBoolean(KEY_COORDS, showCoords).apply();
                        boardView.setShowCoords(showCoords);
                    } else if (which == 5) {
                        showArrow = !showArrow;
                        prefs.edit().putBoolean(KEY_ARROW, showArrow).apply();
                        boardView.setShowArrow(showArrow && showEngineLines);
                    }
                    showSettingsDialog();
                })
                .setPositiveButton("Done", null)
                .show();
    }

    private static int nextInArray(int[] arr, int cur) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == cur) return arr[(i + 1) % arr.length];
        }
        return arr[0];
    }

    private void showAboutDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Chess Vision v" + versionName)
                .setMessage("Material 3 Expressive standalone chess analyzer powered by Stockfish 19.\n\nEngine: " + engineStatusText)
                .setPositiveButton("OK", null)
                .show();
    }

    private void copyText(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(this, label + " copied", Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float v) {
        return M3Expressive.dp(this, v);
    }

    @Override
    public void onBackPressed() {
        if (this.drawerOpen) {
            setDrawerOpen(false);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (this.engine != null) {
            this.engine.destroy();
        }
        super.onDestroy();
    }
}
