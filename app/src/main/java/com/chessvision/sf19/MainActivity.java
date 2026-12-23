package com.chessvision.sf19;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Chess Vision SF19 v2.1.0 — Comprehensive Material 3 Chess Analysis,
 * Bots, Opening Explorer, Game Reports, Tactical Training, Lichess Import,
 * and Screen-Based Board Detection.
 */
public class MainActivity extends Activity {

    private static final int REQ_CAPTURE = 1001;

    private static final String PREFS = "chess_vision_prefs";
    private static final String KEY_DEPTH = "depth";
    private static final String KEY_THREADS = "threads";
    private static final String KEY_HASH = "hash";
    private static final String KEY_MULTIPV = "multipv";
    private static final String KEY_THEME = "board_theme";
    private static final String KEY_PIECE_STYLE = "piece_style";
    private static final String KEY_DARK_MODE = "dark_mode";
    private static final String KEY_VERTICAL_EVAL = "vertical_eval";
    private static final String KEY_COORDS = "show_coords";
    private static final String KEY_ARROW = "show_arrow";
    private static final String KEY_THREATS = "show_threats";
    private static final String KEY_ARCHIVE = "games_archive";

    private static final int MODE_ANALYSIS = 0;
    private static final int MODE_PLAY_BOT = 1;
    private static final int MODE_EDITOR = 2;
    private static final int MODE_PUZZLE = 3;

    private final ChessGame game = new ChessGame();
    private final List<String> playedUci = new ArrayList<>();
    private final List<String> forwardUci = new ArrayList<>();
    private final StockfishEngine.AnalysisLine[] pvLines = new StockfishEngine.AnalysisLine[3];
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private StockfishEngine engine;
    private SharedPreferences prefs;

    private int appMode = MODE_ANALYSIS;
    private BotManager.BotProfile activeBot = BotManager.BOTS.get(2);
    private boolean playAsWhite = true;
    private PuzzleTrainer.Puzzle activePuzzle = null;
    private int puzzleStepIdx = 0;

    private boolean analysisRunning = true;
    private boolean showEngineLines = true;
    private boolean pvExpanded = true;
    private int multiPv = 2;
    private int maxDepth = 16;
    private int threads = 4;
    private int hashMb = 32;
    private int boardTheme = ChessBoardView.THEME_WOOD;
    private int pieceStyle = ChessBoardView.PIECE_CLASSIC;
    private boolean darkMode = true;
    private boolean verticalEval = false;
    private boolean showCoords = true;
    private boolean showArrow = true;
    private boolean showThreats = false;
    private char editorSelectedPiece = 'P';
    private String engineStatusText = "Starting Stockfish 19…";
    private String versionName = "2.1.0";

    // UI Views
    private FrameLayout rootFrame;
    private TextView openingTitleView;
    private TextView engineChipView;
    private HorizontalScrollView moveStripScroll;
    private LinearLayout moveStripContainer;
    private LinearLayout continuationRow;
    private TextView topPlayerView;
    private TextView bottomPlayerView;
    private ChessBoardView boardView;
    private EvalBarView evalBarView;
    private EvalGraphView evalGraphView;
    private TextView btnPlayPause;
    private TextView btnPvPlus;
    private TextView btnPvMinus;
    private LinearLayout pvCard;
    private LinearLayout pvContainer;
    private TextView btnToggleEye;
    private TextView btnExpandPv;
    private LinearLayout editorBar;
    private LinearLayout puzzleBanner;
    private TextView puzzleBannerText;

    // Navigation Drawer
    private View drawerScrim;
    private LinearLayout drawerPanel;
    private boolean drawerOpen = false;
    private final List<LinearLayout> drawerItems = new ArrayList<>();
    private int activeDrawerIdx = 0;

    private final BroadcastReceiver fenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ScreenCaptureService.ACTION_FEN_DETECTED.equals(intent.getAction())) {
                String fen = intent.getStringExtra(ScreenCaptureService.EXTRA_FEN);
                float conf = intent.getFloatExtra(ScreenCaptureService.EXTRA_CONFIDENCE, 0f);
                if (fen != null && game.loadFen(fen)) {
                    playedUci.clear();
                    forwardUci.clear();
                    setAppMode(MODE_ANALYSIS, 0);
                    Toast.makeText(MainActivity.this,
                            "Board scanned (" + Math.round(conf * 100) + "% conf)", Toast.LENGTH_SHORT).show();
                    triggerAnalysisIfActive();
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadPreferences();
        M3Expressive.darkMode = this.darkMode;
        try {
            this.versionName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {}

        buildUi();
        initEngine();
        handleIncomingIntent(getIntent());
        registerFenReceiver();
        checkPreviousCrash();
        refreshAllUi();
        triggerAnalysisIfActive();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        buildUi();
        refreshAllUi();
        triggerAnalysisIfActive();
    }

    private void registerFenReceiver() {
        IntentFilter f = new IntentFilter(ScreenCaptureService.ACTION_FEN_DETECTED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(fenReceiver, f, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(fenReceiver, f);
        }
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String txt = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (txt != null && !txt.trim().isEmpty()) {
                if (loadPgnOrFen(txt)) {
                    Toast.makeText(this, "Imported shared game/position", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void checkPreviousCrash() {
        String crash = ChessVisionApp.readAndClearCrash(this);
        if (crash != null && !crash.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Previous Crash Log")
                    .setMessage(crash.length() > 1200 ? crash.substring(0, 1200) + "\n…" : crash)
                    .setPositiveButton("Copy", (d, w) -> copyText("Crash Log", crash))
                    .setNegativeButton("Dismiss", null)
                    .show();
        }
    }

    private void loadPreferences() {
        this.maxDepth = prefs.getInt(KEY_DEPTH, 16);
        this.threads = prefs.getInt(KEY_THREADS, 4);
        this.hashMb = prefs.getInt(KEY_HASH, 32);
        this.multiPv = prefs.getInt(KEY_MULTIPV, 2);
        this.boardTheme = prefs.getInt(KEY_THEME, ChessBoardView.THEME_WOOD);
        this.pieceStyle = prefs.getInt(KEY_PIECE_STYLE, ChessBoardView.PIECE_CLASSIC);
        this.darkMode = prefs.getBoolean(KEY_DARK_MODE, true);
        this.verticalEval = prefs.getBoolean(KEY_VERTICAL_EVAL, false);
        this.showCoords = prefs.getBoolean(KEY_COORDS, true);
        this.showArrow = prefs.getBoolean(KEY_ARROW, true);
        this.showThreats = prefs.getBoolean(KEY_THREATS, false);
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
                    updateCandidateArrows();
                }
                renderPvLines();
            }

            @Override
            public void onBestMove(String bestMoveUci) {
                if (appMode == MODE_PLAY_BOT && game.isWhiteTurn() != playAsWhite
                        && bestMoveUci != null && bestMoveUci.length() >= 4) {
                    if (game.makeUciMove(bestMoveUci)) {
                        playedUci.add(bestMoveUci);
                        forwardUci.clear();
                        refreshAllUi();
                        if (game.isGameOver()) {
                            onBotGameFinished();
                        }
                    }
                }
            }
        });
        this.engine.start();
    }

    private void updateCandidateArrows() {
        if (!showEngineLines || !showArrow) {
            boardView.setCandidateMoves(null);
            return;
        }
        List<String> ucis = new ArrayList<>();
        for (int i = 0; i < multiPv && i < 3; i++) {
            if (pvLines[i] != null && pvLines[i].bestMoveUci != null) {
                ucis.add(pvLines[i].bestMoveUci);
            }
        }
        boardView.setCandidateMoves(ucis);
    }

    private void buildUi() {
        M3Expressive.darkMode = this.darkMode;
        this.rootFrame = new FrameLayout(this);
        this.rootFrame.setBackgroundColor(M3Expressive.surfaceBase());

        boolean isLandscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;

        LinearLayout rootCol = new LinearLayout(this);
        rootCol.setOrientation(LinearLayout.VERTICAL);
        rootCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Main content area (1 column in portrait, 2 panes in landscape/tablet)
        LinearLayout contentArea = new LinearLayout(this);
        contentArea.setOrientation(isLandscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        // Board Pane
        LinearLayout boardPane = new LinearLayout(this);
        boardPane.setOrientation(LinearLayout.VERTICAL);
        boardPane.setGravity(Gravity.CENTER_HORIZONTAL);

        // Board + optional vertical Eval Bar row
        LinearLayout boardAndVertEval = new LinearLayout(this);
        boardAndVertEval.setOrientation(LinearLayout.HORIZONTAL);
        boardAndVertEval.setPadding(dp(8), dp(2), dp(8), dp(2));

        this.evalBarView = new EvalBarView(this);
        this.evalBarView.setVertical(this.verticalEval);

        if (this.verticalEval) {
            LinearLayout.LayoutParams veLp = new LinearLayout.LayoutParams(dp(22), ViewGroup.LayoutParams.MATCH_PARENT);
            veLp.rightMargin = dp(6);
            boardAndVertEval.addView(this.evalBarView, veLp);
        }

        this.boardView = new ChessBoardView(this);
        this.boardView.setGame(this.game);
        this.boardView.setTheme(this.boardTheme);
        this.boardView.setPieceStyle(this.pieceStyle);
        this.boardView.setShowCoords(this.showCoords);
        this.boardView.setShowArrow(this.showArrow);
        this.boardView.setShowThreats(this.showThreats);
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
                    if (cur != 'K' && cur != 'k') game.setSquare(row, col, '.');
                } else {
                    game.setSquare(row, col, editorSelectedPiece);
                }
                boardView.invalidate();
            }
        });
        boardAndVertEval.addView(this.boardView, new LinearLayout.LayoutParams(
                isLandscape ? ViewGroup.LayoutParams.WRAP_CONTENT : 0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                isLandscape ? 0f : 1f));

        // Analysis/Controls Pane
        LinearLayout infoPane = new LinearLayout(this);
        infoPane.setOrientation(LinearLayout.VERTICAL);

        // 1. Top Opening & Engine Status Bar
        LinearLayout topHeader = new LinearLayout(this);
        topHeader.setOrientation(LinearLayout.HORIZONTAL);
        topHeader.setGravity(Gravity.CENTER_VERTICAL);
        topHeader.setPadding(dp(14), dp(10), dp(14), dp(4));

        this.openingTitleView = new TextView(this);
        this.openingTitleView.setText("A00: Starting Position");
        this.openingTitleView.setTextColor(M3Expressive.primary());
        this.openingTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        this.openingTitleView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.openingTitleView.setSingleLine(true);
        this.openingTitleView.setEllipsize(TextUtils.TruncateAt.END);
        topHeader.addView(this.openingTitleView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        this.engineChipView = new TextView(this);
        this.engineChipView.setText("SF19");
        this.engineChipView.setTextColor(M3Expressive.secondary());
        this.engineChipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        this.engineChipView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.engineChipView.setPadding(dp(10), dp(4), dp(10), dp(4));
        this.engineChipView.setBackground(M3Expressive.roundedSurface(
                this, M3Expressive.secondaryContainer(), 999f));
        topHeader.addView(this.engineChipView);
        infoPane.addView(topHeader);

        // 2. Move History Strip + Save
        LinearLayout stripRow = new LinearLayout(this);
        stripRow.setOrientation(LinearLayout.HORIZONTAL);
        stripRow.setGravity(Gravity.CENTER_VERTICAL);
        stripRow.setPadding(dp(12), dp(2), dp(12), dp(4));

        this.moveStripScroll = new HorizontalScrollView(this);
        this.moveStripScroll.setHorizontalScrollBarEnabled(false);
        this.moveStripContainer = new LinearLayout(this);
        this.moveStripContainer.setOrientation(LinearLayout.HORIZONTAL);
        this.moveStripContainer.setGravity(Gravity.CENTER_VERTICAL);
        this.moveStripScroll.addView(this.moveStripContainer);
        stripRow.addView(this.moveStripScroll, new LinearLayout.LayoutParams(0, dp(32), 1f));

        TextView saveChip = new TextView(this);
        saveChip.setText("Save");
        saveChip.setTextColor(M3Expressive.onPrimaryContainer());
        saveChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        saveChip.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        saveChip.setPadding(dp(10), dp(5), dp(10), dp(5));
        saveChip.setBackground(M3Expressive.ripplePill(
                this, M3Expressive.primaryContainer(), Color.argb(60, 255, 255, 255)));
        saveChip.setOnClickListener(v -> saveCurrentGameToArchive());
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.leftMargin = dp(8);
        stripRow.addView(saveChip, scLp);
        infoPane.addView(stripRow);

        // 3. Popular Opening Continuations Strip
        this.continuationRow = new LinearLayout(this);
        this.continuationRow.setOrientation(LinearLayout.HORIZONTAL);
        this.continuationRow.setPadding(dp(12), 0, dp(12), dp(4));
        infoPane.addView(this.continuationRow);

        // 4. Player / Material Bars
        this.topPlayerView = new TextView(this);
        this.topPlayerView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.topPlayerView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.topPlayerView.setPadding(dp(14), dp(2), dp(14), dp(2));

        this.bottomPlayerView = new TextView(this);
        this.bottomPlayerView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.bottomPlayerView.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.bottomPlayerView.setPadding(dp(14), dp(2), dp(14), dp(2));

        if (!isLandscape) {
            boardPane.addView(infoPane);
            boardPane.addView(this.topPlayerView);
            boardPane.addView(boardAndVertEval);
            boardPane.addView(this.bottomPlayerView);
        } else {
            boardPane.addView(this.topPlayerView);
            boardPane.addView(boardAndVertEval, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0, 1f));
            boardPane.addView(this.bottomPlayerView);
        }

        // 5. Eval Bar (if horizontal) + Play/Pause + MultiPV (+/-) + Expand
        LinearLayout evalRow = new LinearLayout(this);
        evalRow.setOrientation(LinearLayout.HORIZONTAL);
        evalRow.setGravity(Gravity.CENTER_VERTICAL);
        evalRow.setPadding(dp(12), dp(4), dp(12), dp(6));

        if (!this.verticalEval) {
            evalRow.addView(this.evalBarView, new LinearLayout.LayoutParams(0, dp(30), 1f));
        } else {
            TextView spacerLabel = new TextView(this);
            spacerLabel.setText("Engine Controls");
            spacerLabel.setTextColor(M3Expressive.onSurfaceVariant());
            spacerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            evalRow.addView(spacerLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        this.btnPlayPause = makeCircleIconBtn(this.analysisRunning ? "⏸" : "▶",
                M3Expressive.primaryContainer(), M3Expressive.onPrimaryContainer());
        this.btnPlayPause.setOnClickListener(v -> toggleAnalysis());
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        ppLp.leftMargin = dp(8);
        evalRow.addView(this.btnPlayPause, ppLp);

        this.btnPvPlus = makeCircleIconBtn("+", M3Expressive.surfaceHigh(), M3Expressive.primary());
        this.btnPvPlus.setOnClickListener(v -> changeMultiPv(1));
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        plusLp.leftMargin = dp(6);
        evalRow.addView(this.btnPvPlus, plusLp);

        this.btnPvMinus = makeCircleIconBtn("−", M3Expressive.surfaceHigh(), M3Expressive.primary());
        this.btnPvMinus.setOnClickListener(v -> changeMultiPv(-1));
        LinearLayout.LayoutParams minusLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        minusLp.leftMargin = dp(6);
        evalRow.addView(this.btnPvMinus, minusLp);

        this.btnExpandPv = makeCircleIconBtn(this.pvExpanded ? "▾" : "▸",
                M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        this.btnExpandPv.setOnClickListener(v -> {
            this.pvExpanded = !this.pvExpanded;
            this.btnExpandPv.setText(this.pvExpanded ? "▾" : "▸");
            this.pvCard.setVisibility(this.pvExpanded && this.appMode != MODE_EDITOR ? View.VISIBLE : View.GONE);
        });
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        exLp.leftMargin = dp(6);
        evalRow.addView(this.btnExpandPv, exLp);

        // 6. Puzzle Banner (visible only in Puzzle mode)
        this.puzzleBanner = new LinearLayout(this);
        this.puzzleBanner.setOrientation(LinearLayout.HORIZONTAL);
        this.puzzleBanner.setGravity(Gravity.CENTER_VERTICAL);
        this.puzzleBanner.setPadding(dp(12), dp(6), dp(12), dp(6));
        this.puzzleBanner.setBackground(M3Expressive.roundedSurface(
                this, M3Expressive.primaryContainer(), 14f));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbLp.leftMargin = dp(12);
        pbLp.rightMargin = dp(12);
        pbLp.bottomMargin = dp(6);
        this.puzzleBannerText = new TextView(this);
        this.puzzleBannerText.setTextColor(M3Expressive.onPrimaryContainer());
        this.puzzleBannerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.puzzleBanner.addView(this.puzzleBannerText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        this.puzzleBanner.addView(makeSmallPill("Hint", M3Expressive.surfaceHigh(), M3Expressive.primary(), v -> {
            if (activePuzzle != null) Toast.makeText(this, activePuzzle.hint, Toast.LENGTH_LONG).show();
        }));
        this.puzzleBanner.setVisibility(this.appMode == MODE_PUZZLE ? View.VISIBLE : View.GONE);

        // 7. Editor Palette
        this.editorBar = buildEditorBar();
        this.editorBar.setVisibility(this.appMode == MODE_EDITOR ? View.VISIBLE : View.GONE);

        // 8. Expandable Engine PV Lines & Eval Graph Card
        this.pvCard = new LinearLayout(this);
        this.pvCard.setOrientation(LinearLayout.VERTICAL);
        this.pvCard.setPadding(dp(12), dp(8), dp(12), dp(8));
        this.pvCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceContainer(), M3Expressive.outlineVariant(), 1f, 20f));
        LinearLayout.LayoutParams pvCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        pvCardLp.leftMargin = dp(12);
        pvCardLp.rightMargin = dp(12);
        pvCardLp.bottomMargin = dp(6);

        LinearLayout pvBodyRow = new LinearLayout(this);
        pvBodyRow.setOrientation(LinearLayout.HORIZONTAL);
        pvBodyRow.setGravity(Gravity.CENTER_VERTICAL);
        ScrollView pvScroll = new ScrollView(this);
        this.pvContainer = new LinearLayout(this);
        this.pvContainer.setOrientation(LinearLayout.VERTICAL);
        pvScroll.addView(this.pvContainer);
        pvBodyRow.addView(pvScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        this.btnToggleEye = makeCircleIconBtn("👁", M3Expressive.surfaceHigh(), M3Expressive.primary());
        this.btnToggleEye.setAlpha(this.showEngineLines ? 1f : 0.45f);
        this.btnToggleEye.setOnClickListener(v -> {
            this.showEngineLines = !this.showEngineLines;
            this.btnToggleEye.setAlpha(this.showEngineLines ? 1f : 0.45f);
            updateCandidateArrows();
            renderPvLines();
        });
        LinearLayout.LayoutParams eyeLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        eyeLp.leftMargin = dp(8);
        pvBodyRow.addView(this.btnToggleEye, eyeLp);
        this.pvCard.addView(pvBodyRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        this.evalGraphView = new EvalGraphView(this);
        LinearLayout.LayoutParams egLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
        egLp.topMargin = dp(6);
        this.pvCard.addView(this.evalGraphView, egLp);
        this.pvCard.setVisibility(this.pvExpanded && this.appMode != MODE_EDITOR ? View.VISIBLE : View.GONE);

        if (isLandscape) {
            LinearLayout rightPane = new LinearLayout(this);
            rightPane.setOrientation(LinearLayout.VERTICAL);
            rightPane.addView(infoPane);
            rightPane.addView(evalRow);
            rightPane.addView(this.puzzleBanner, pbLp);
            rightPane.addView(this.editorBar);
            rightPane.addView(this.pvCard, pvCardLp);

            contentArea.addView(boardPane, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f));
            contentArea.addView(rightPane, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        } else {
            boardPane.addView(evalRow);
            boardPane.addView(this.puzzleBanner, pbLp);
            boardPane.addView(this.editorBar);
            boardPane.addView(this.pvCard, pvCardLp);
            contentArea.addView(boardPane, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        rootCol.addView(contentArea, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 9. Bottom Navigation Bar
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setBackgroundColor(M3Expressive.surfaceLow());
        bottomBar.setPadding(dp(8), dp(6), dp(8), dp(8));

        bottomBar.addView(makeBottomNavItem("☰", "Menu", v -> setDrawerOpen(true)));
        bottomBar.addView(makeBottomNavItem("⇄", "Flip", v -> {
            this.boardView.setFlipped(!this.boardView.isFlipped());
            updatePlayerLabels();
        }));
        bottomBar.addView(makeBottomNavItem("◀◀", "Back", v -> stepBackward()));
        bottomBar.addView(makeBottomNavItem("▶▶", "Forward", v -> stepForward()));
        bottomBar.addView(makeBottomNavItem("⋯", "More", v -> showMoreSheet()));

        rootCol.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        this.rootFrame.addView(rootCol);
        buildNavigationDrawer();
        setContentView(this.rootFrame);
    }

    private LinearLayout buildEditorBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(6), dp(12), dp(8));
        wrap.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceContainer(), 18f));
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
            tv.setTextColor(pc == '.' ? M3Expressive.error() : M3Expressive.onSurface());
            tv.setBackground(M3Expressive.rippleSurface(
                    this, M3Expressive.surfaceHigh(), Color.argb(60, 255, 255, 255), 12f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            lp.rightMargin = dp(6);
            tv.setOnClickListener(v -> editorSelectedPiece = pc);
            palette.addView(tv, lp);
        }
        scroll.addView(palette);
        wrap.addView(scroll);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actions.addView(makeSmallPill("Clear", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> {
            game.clearBoard();
            boardView.invalidate();
        }));
        actions.addView(makeSmallPill("Start Pos", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> {
            game.reset();
            boardView.invalidate();
        }));
        actions.addView(makeSmallPill("Flip Turn", M3Expressive.surfaceHigh(), M3Expressive.primary(), v -> {
            game.toggleTurn();
            updatePlayerLabels();
        }));
        actions.addView(makeSmallPill("Analyze", M3Expressive.secondary(), M3Expressive.onSecondary(), v -> {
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
        tv.setPadding(dp(10), dp(7), dp(10), dp(7));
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
        col.setPadding(dp(4), dp(5), dp(4), dp(5));
        col.setBackground(M3Expressive.rippleSurface(
                this, Color.TRANSPARENT, Color.argb(50, 168, 199, 250), 16f));
        col.setOnClickListener(click);

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextColor(M3Expressive.onSurface());
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        ic.setGravity(Gravity.CENTER);
        col.addView(ic);

        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextColor(M3Expressive.onSurfaceVariant());
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        lb.setGravity(Gravity.CENTER);
        col.addView(lb);

        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return col;
    }

    private void buildNavigationDrawer() {
        this.drawerScrim = new View(this);
        this.drawerScrim.setBackgroundColor(Color.argb(165, 0, 0, 0));
        this.drawerScrim.setVisibility(View.GONE);
        this.drawerScrim.setOnClickListener(v -> setDrawerOpen(false));
        this.rootFrame.addView(this.drawerScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int drawerW = dp(296);
        this.drawerPanel = new LinearLayout(this);
        this.drawerPanel.setOrientation(LinearLayout.VERTICAL);
        this.drawerPanel.setPadding(dp(16), dp(26), dp(16), dp(18));
        GradientDrawable drawerBg = new GradientDrawable();
        drawerBg.setColor(M3Expressive.surfaceLow());
        float r = dp(28);
        drawerBg.setCornerRadii(new float[]{0, 0, r, r, r, r, 0, 0});
        this.drawerPanel.setBackground(drawerBg);
        this.drawerPanel.setTranslationX(-drawerW);
        this.drawerPanel.setVisibility(View.GONE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(0, dp(6), 0, dp(14));

        TextView appIcon = new TextView(this);
        appIcon.setText("♞");
        appIcon.setTextColor(Color.WHITE);
        appIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        appIcon.setGravity(Gravity.CENTER);
        appIcon.setBackground(M3Expressive.gradientIconBg(
                this, Color.parseColor("#FF7A18"), Color.parseColor("#AF002D"), 20f));
        header.addView(appIcon, new LinearLayout.LayoutParams(dp(58), dp(58)));

        TextView title = new TextView(this);
        title.setText("Chess Vision SF19");
        title.setTextColor(M3Expressive.onSurface());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        title.setPadding(0, dp(8), 0, dp(2));
        header.addView(title);

        TextView sub = new TextView(this);
        sub.setText("v" + this.versionName + " · " + this.engineStatusText);
        sub.setTextColor(M3Expressive.onSurfaceVariant());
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
        list.addView(makeDrawerItem(1, "🤖", "Play vs Chess Bots", v -> {
            setDrawerOpen(false);
            showBotPickerDialog();
        }));
        list.addView(makeDrawerItem(2, "📊", "Game Report (PGN Analysis)", v -> {
            setDrawerOpen(false);
            runGameReport();
        }));
        list.addView(makeDrawerItem(3, "🎯", "Openings & Traps", v -> {
            setDrawerOpen(false);
            showOpeningsDialog();
        }));
        list.addView(makeDrawerItem(4, "⚡", "Tactical Training", v -> {
            setDrawerOpen(false);
            showPuzzlePickerDialog();
        }));
        list.addView(makeDrawerItem(5, "✏", "Board Editor", v -> {
            setAppMode(MODE_EDITOR, 5);
            setDrawerOpen(false);
        }));
        list.addView(makeDrawerItem(6, "📷", "Screen Vision (Capture)", v -> {
            setDrawerOpen(false);
            startScreenVision();
        }));
        list.addView(makeDrawerItem(7, "🌐", "Lichess & PGN Import", v -> {
            setDrawerOpen(false);
            showLichessAndImportDialog();
        }));
        list.addView(makeDrawerItem(8, "🗂", "Games Archive", v -> {
            setDrawerOpen(false);
            showArchiveDialog();
        }));

        View div = new View(this);
        div.setBackgroundColor(M3Expressive.outlineVariant());
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.topMargin = dp(8);
        divLp.bottomMargin = dp(8);
        list.addView(div, divLp);

        list.addView(makeDrawerItem(9, "⚙", "Settings", v -> {
            setDrawerOpen(false);
            showSettingsDialog();
        }));
        list.addView(makeDrawerItem(10, "ℹ", "About", v -> {
            setDrawerOpen(false);
            showAboutDialog();
        }));

        scroll.addView(list);
        this.drawerPanel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        this.rootFrame.addView(this.drawerPanel, new FrameLayout.LayoutParams(
                drawerW, ViewGroup.LayoutParams.MATCH_PARENT));
        highlightDrawerItem(this.activeDrawerIdx);
    }

    private LinearLayout makeDrawerItem(int idx, String icon, String title, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setOnClickListener(click);

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        ic.setTextColor(M3Expressive.onSurfaceVariant());
        row.addView(ic, new LinearLayout.LayoutParams(dp(26), ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setTextColor(M3Expressive.onSurface());
        row.addView(tv);

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(3);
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
                    active ? M3Expressive.primaryContainer() : Color.TRANSPARENT,
                    Color.argb(50, 168, 199, 250)));
            TextView tv = (TextView) row.getChildAt(1);
            tv.setTextColor(active ? M3Expressive.primary() : M3Expressive.onSurface());
        }
    }

    private void setDrawerOpen(boolean open) {
        if (this.drawerOpen == open) return;
        this.drawerOpen = open;
        int w = dp(296);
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
        this.puzzleBanner.setVisibility(mode == MODE_PUZZLE ? View.VISIBLE : View.GONE);
        this.pvCard.setVisibility(!isEd && this.pvExpanded ? View.VISIBLE : View.GONE);
        if (mode != MODE_PLAY_BOT && this.engine != null) {
            this.engine.setSkillLevel(20);
            this.engine.setDepth(this.maxDepth);
        }
        if (isEd && this.engine != null) {
            this.engine.stopAnalysis();
        }
        refreshAllUi();
    }

    private void playMoveOnBoard(ChessGame.Move move) {
        if (this.appMode == MODE_PLAY_BOT && this.game.isWhiteTurn() != this.playAsWhite) {
            return;
        }
        if (this.appMode == MODE_PUZZLE && this.activePuzzle != null) {
            handlePuzzleMove(move.toUci());
            return;
        }
        if (this.game.makeMove(move)) {
            this.playedUci.add(move.toUci());
            this.forwardUci.clear();
            refreshAllUi();
            if (this.appMode == MODE_PLAY_BOT && this.game.isGameOver()) {
                onBotGameFinished();
                return;
            }
            triggerAnalysisIfActive();
        }
    }

    private void handlePuzzleMove(String uci) {
        if (activePuzzle == null || puzzleStepIdx >= activePuzzle.solutionUci.size()) return;
        String expected = activePuzzle.solutionUci.get(puzzleStepIdx);
        if (uci.equalsIgnoreCase(expected)) {
            game.makeUciMove(uci);
            playedUci.add(uci);
            puzzleStepIdx++;
            if (puzzleStepIdx < activePuzzle.solutionUci.size()) {
                String reply = activePuzzle.solutionUci.get(puzzleStepIdx++);
                game.makeUciMove(reply);
                playedUci.add(reply);
                puzzleBannerText.setText("Good! Continue: " + activePuzzle.title);
            } else {
                PuzzleTrainer.recordResult(prefs, activePuzzle.id, true);
                puzzleBannerText.setText("Solved! " + PuzzleTrainer.getStatsSummary(prefs));
                Toast.makeText(this, "Puzzle Solved!", Toast.LENGTH_SHORT).show();
            }
            refreshAllUi();
        } else {
            PuzzleTrainer.recordResult(prefs, activePuzzle.id, false);
            puzzleBannerText.setText("Not the best move — try again! (" + activePuzzle.category + ")");
            Toast.makeText(this, "Try another move", Toast.LENGTH_SHORT).show();
        }
    }

    private void onBotGameFinished() {
        String status = game.getGameStatusText();
        BotManager.recordMatch(prefs, activeBot, playAsWhite, game.getGameResult(), playedUci.size());
        new AlertDialog.Builder(this)
                .setTitle("Game Over")
                .setMessage(status)
                .setPositiveButton("Analyze Game", (d, w) -> {
                    setAppMode(MODE_ANALYSIS, 0);
                    runGameReport();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showPromotionDialog(int fr, int fc, int tr, int tc) {
        String[] names = {"Queen", "Rook", "Bishop", "Knight"};
        char[] promos = {'q', 'r', 'b', 'n'};
        new AlertDialog.Builder(this)
                .setTitle("Promote Pawn")
                .setItems(names, (d, idx) -> {
                    String uci = ChessGame.sqName(fr, fc) + ChessGame.sqName(tr, tc) + promos[idx];
                    if (appMode == MODE_PUZZLE) {
                        handlePuzzleMove(uci);
                    } else if (game.makeUciMove(uci)) {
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
            if (this.engine != null) this.engine.setMultiPv(next);
            for (int i = next; i < 3; i++) this.pvLines[i] = null;
            updateCandidateArrows();
            renderPvLines();
            triggerAnalysisIfActive();
        }
    }

    private void triggerAnalysisIfActive() {
        for (int i = 0; i < 3; i++) this.pvLines[i] = null;
        this.boardView.setCandidateMoves(null);
        if (this.appMode == MODE_EDITOR || this.appMode == MODE_PUZZLE) return;
        if (this.appMode == MODE_PLAY_BOT && this.game.isWhiteTurn() != this.playAsWhite) {
            String book = BotManager.pickBookMove(this.activeBot, this.playedUci);
            if (book != null && this.game.makeUciMove(book)) {
                this.playedUci.add(book);
                this.forwardUci.clear();
                refreshAllUi();
                return;
            }
            if (this.engine != null) {
                this.engine.setSkillLevel(this.activeBot.skillLevel);
                this.engine.setDepth(this.activeBot.searchDepth);
                this.engine.analyzeFen(this.game.getFen());
            }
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
        renderContinuations();
        renderPvLines();
    }

    private void updatePlayerLabels() {
        int bal = this.game.getMaterialBalance();
        boolean wTurn = this.game.isWhiteTurn();
        String wLabel = (wTurn ? "● " : "○ ") + "White" + (bal > 0 ? "  +" + bal : "");
        String bLabel = (!wTurn ? "● " : "○ ") + "Black" + (bal < 0 ? "  +" + (-bal) : "");
        if (this.appMode == MODE_PLAY_BOT && this.activeBot != null) {
            if (this.playAsWhite) bLabel += " (" + this.activeBot.name + ")";
            else wLabel += " (" + this.activeBot.name + ")";
        }
        if (this.boardView.isFlipped()) {
            this.topPlayerView.setText(wLabel);
            this.topPlayerView.setTextColor(wTurn ? M3Expressive.secondary() : M3Expressive.onSurfaceVariant());
            this.bottomPlayerView.setText(bLabel);
            this.bottomPlayerView.setTextColor(!wTurn ? M3Expressive.secondary() : M3Expressive.onSurfaceVariant());
        } else {
            this.topPlayerView.setText(bLabel);
            this.topPlayerView.setTextColor(!wTurn ? M3Expressive.secondary() : M3Expressive.onSurfaceVariant());
            this.bottomPlayerView.setText(wLabel);
            this.bottomPlayerView.setTextColor(wTurn ? M3Expressive.secondary() : M3Expressive.onSurfaceVariant());
        }
    }

    private void renderMoveStrip() {
        this.moveStripContainer.removeAllViews();
        List<String> sans = this.game.getSanHistory();
        if (sans.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(this.game.getGameStatusText());
            empty.setTextColor(M3Expressive.onSurfaceVariant());
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            this.moveStripContainer.addView(empty);
            return;
        }
        for (int i = 0; i < sans.size(); i++) {
            if (i % 2 == 0) {
                TextView num = new TextView(this);
                num.setText(((i / 2) + 1) + ". ");
                num.setTextColor(M3Expressive.onSurfaceVariant());
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                this.moveStripContainer.addView(num);
            }
            boolean isCurrent = (i == sans.size() - 1);
            TextView pill = new TextView(this);
            pill.setText(sans.get(i));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            pill.setTypeface(Typeface.create(Typeface.SANS_SERIF, isCurrent ? Typeface.BOLD : Typeface.NORMAL));
            pill.setTextColor(isCurrent ? M3Expressive.onPrimaryContainer() : M3Expressive.onSurface());
            pill.setPadding(dp(8), dp(2), dp(8), dp(2));
            if (isCurrent) {
                pill.setBackground(M3Expressive.roundedSurface(this, M3Expressive.primaryContainer(), 999f));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(5);
            this.moveStripContainer.addView(pill, lp);
        }
        this.moveStripScroll.post(() -> this.moveStripScroll.fullScroll(View.FOCUS_RIGHT));
    }

    private void renderContinuations() {
        this.continuationRow.removeAllViews();
        if (this.appMode != MODE_ANALYSIS) {
            this.continuationRow.setVisibility(View.GONE);
            return;
        }
        List<String> nexts = OpeningsBook.getContinuations(this.playedUci, this.prefs);
        if (nexts.isEmpty()) {
            this.continuationRow.setVisibility(View.GONE);
            return;
        }
        this.continuationRow.setVisibility(View.VISIBLE);
        int limit = Math.min(4, nexts.size());
        for (int i = 0; i < limit; i++) {
            final String uci = nexts.get(i);
            String san = this.game.uciToSan(uci);
            TextView chip = new TextView(this);
            chip.setText("Book: " + san);
            chip.setTextColor(M3Expressive.tertiary());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            chip.setPadding(dp(8), dp(3), dp(8), dp(3));
            chip.setBackground(M3Expressive.ripplePill(
                    this, M3Expressive.surfaceHigh(), Color.argb(60, 255, 255, 255)));
            chip.setOnClickListener(v -> {
                if (game.makeUciMove(uci)) {
                    playedUci.add(uci);
                    forwardUci.clear();
                    refreshAllUi();
                    triggerAnalysisIfActive();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            this.continuationRow.addView(chip, lp);
        }
    }

    private void renderPvLines() {
        this.pvContainer.removeAllViews();
        if (!this.showEngineLines) {
            TextView hidden = new TextView(this);
            hidden.setText("Engine lines hidden (tap eye to show)");
            hidden.setTextColor(M3Expressive.onSurfaceVariant());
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
            scoreTv.setTextColor(i == 0 ? M3Expressive.secondary() : M3Expressive.primary());
            scoreTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            scoreTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            scoreTv.setMinWidth(dp(54));
            row.addView(scoreTv);

            TextView pvTv = new TextView(this);
            pvTv.setText(line.pv != null ? line.pv : "");
            pvTv.setTextColor(M3Expressive.onSurface());
            pvTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pvTv.setSingleLine(true);
            pvTv.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(pvTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            this.pvContainer.addView(row);
        }
        if (!any) {
            TextView wait = new TextView(this);
            wait.setText(this.analysisRunning ? "Analyzing position…" : "Analysis paused (tap ▶ to resume)");
            wait.setTextColor(M3Expressive.onSurfaceVariant());
            wait.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            this.pvContainer.addView(wait);
        }
    }

    // ==================== MORE SHEET & ANNOTATIONS ====================

    private void showMoreSheet() {
        String[] opts = {
                "New Game (Reset)",
                "Load FEN / PGN",
                "Copy FEN",
                "Copy / Share PGN",
                "Game Report (Analyze All Moves)",
                "Annotation Mode: " + (boardView.isAnnotationMode() ? "ON (Tap to exit)" : "OFF"),
                "Annotation Color (Green / Red / Blue / Yellow)",
                "Clear Board Annotations",
                "Save Current Line to Opening Book",
                "Engine & Board Settings"
        };
        new AlertDialog.Builder(this)
                .setTitle("Board & Analysis Options")
                .setItems(opts, (d, which) -> {
                    switch (which) {
                        case 0:
                            game.reset();
                            playedUci.clear();
                            forwardUci.clear();
                            evalBarView.reset();
                            evalGraphView.setEvals(null);
                            setAppMode(MODE_ANALYSIS, 0);
                            triggerAnalysisIfActive();
                            break;
                        case 1:
                            showLoadFenPgnDialog();
                            break;
                        case 2:
                            copyText("FEN", game.getFen());
                            break;
                        case 3:
                            sharePgn(game.toPgn("Chess Vision SF19", "White", "Black"));
                            break;
                        case 4:
                            runGameReport();
                            break;
                        case 5:
                            boardView.setAnnotationMode(!boardView.isAnnotationMode());
                            Toast.makeText(this, boardView.isAnnotationMode()
                                    ? "Annotation Mode ON: tap squares or drag arrows"
                                    : "Annotation Mode OFF", Toast.LENGTH_SHORT).show();
                            break;
                        case 6:
                            String[] cols = {"Green", "Red", "Blue", "Yellow"};
                            int[] vals = {ChessBoardView.ANNO_GREEN, ChessBoardView.ANNO_RED,
                                    ChessBoardView.ANNO_BLUE, ChessBoardView.ANNO_YELLOW};
                            new AlertDialog.Builder(this).setTitle("Annotation Color")
                                    .setItems(cols, (dd, cIdx) -> {
                                        boardView.setAnnotationColor(vals[cIdx]);
                                        boardView.setAnnotationMode(true);
                                    }).show();
                            break;
                        case 7:
                            boardView.clearAnnotations();
                            break;
                        case 8:
                            showSaveCustomOpeningDialog();
                            break;
                        case 9:
                            showSettingsDialog();
                            break;
                    }
                })
                .show();
    }

    // ==================== GAME REPORT ====================

    private void runGameReport() {
        if (playedUci.isEmpty()) {
            Toast.makeText(this, "Play or load a game first to generate a report.", Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog progress = new AlertDialog.Builder(this)
                .setTitle("Analyzing Game with Stockfish 19")
                .setMessage("Evaluating move 0 / " + playedUci.size() + "…")
                .setCancelable(false)
                .show();

        final List<String> movesCopy = new ArrayList<>(playedUci);
        bgExecutor.execute(() -> {
            GameAnalyzer.GameReport rep = GameAnalyzer.analyzeMoves(
                    engine, movesCopy, 8, 250,
                    (done, total) -> uiHandler.post(() ->
                            progress.setMessage("Evaluating move " + done + " / " + total + "…")));
            uiHandler.post(() -> {
                progress.dismiss();
                evalGraphView.setEvals(rep.evalGraphCp);
                StringBuilder details = new StringBuilder();
                details.append(rep.summaryText()).append("\n\nCritical Moves:\n");
                int shown = 0;
                for (GameAnalyzer.MoveReport mr : rep.moves) {
                    if (mr.critical || mr.classification != GameAnalyzer.Classification.BEST) {
                        details.append(mr.whiteMove ? ((mr.ply + 1) / 2 + ". ") : ((mr.ply + 1) / 2 + "... "))
                                .append(mr.playedSan).append(" [").append(mr.classification.label)
                                .append("] · Best: ").append(mr.bestSan).append("\n");
                        if (++shown >= 12) break;
                    }
                }
                new AlertDialog.Builder(this)
                        .setTitle("Game Analysis Report")
                        .setMessage(details.toString())
                        .setPositiveButton("Share Annotated PGN", (dd, w) -> sharePgn(rep.annotatedPgn))
                        .setNeutralButton("Copy PGN", (dd, w) -> copyText("Annotated PGN", rep.annotatedPgn))
                        .setNegativeButton("Close", null)
                        .show();
            });
        });
    }

    // ==================== BOTS ====================

    private void showBotPickerDialog() {
        String[] labels = new String[BotManager.BOTS.size() + 1];
        for (int i = 0; i < BotManager.BOTS.size(); i++) {
            BotManager.BotProfile b = BotManager.BOTS.get(i);
            labels[i] = b.name + " (" + b.elo + ") · " + b.style;
        }
        labels[BotManager.BOTS.size()] = "View Bot Match History";

        new AlertDialog.Builder(this)
                .setTitle("Play vs Chess Bots")
                .setItems(labels, (d, idx) -> {
                    if (idx == BotManager.BOTS.size()) {
                        List<String> hist = BotManager.getMatchHistory(prefs);
                        new AlertDialog.Builder(this)
                                .setTitle("Bot Match History")
                                .setMessage(hist.isEmpty() ? "No bot matches played yet." : TextUtils.join("\n", hist))
                                .setPositiveButton("OK", null).show();
                        return;
                    }
                    activeBot = BotManager.BOTS.get(idx);
                    String[] sides = {"Play as White", "Play as Black"};
                    new AlertDialog.Builder(this)
                            .setTitle(activeBot.name + " (" + activeBot.elo + ")")
                            .setItems(sides, (dd, sideIdx) -> {
                                playAsWhite = (sideIdx == 0);
                                game.reset();
                                playedUci.clear();
                                forwardUci.clear();
                                boardView.setFlipped(!playAsWhite);
                                setAppMode(MODE_PLAY_BOT, 1);
                                triggerAnalysisIfActive();
                            }).show();
                })
                .show();
    }

    // ==================== OPENING EXPLORER ====================

    private void showOpeningsDialog() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(8), dp(16), 0);

        EditText search = new EditText(this);
        search.setHint("Search opening or ECO (e.g. Sicilian, C50, Trap)");
        wrap.addView(search);

        ScrollView sc = new ScrollView(this);
        LinearLayout listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        sc.addView(listCol);
        wrap.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(340)));

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Opening Explorer")
                .setView(wrap)
                .setNegativeButton("Close", null)
                .create();

        Runnable populate = () -> {
            listCol.removeAllViews();
            for (OpeningsBook.Entry e : OpeningsBook.search(search.getText().toString(), prefs)) {
                TextView row = new TextView(this);
                row.setText(e.eco + " · " + e.name + (e.isTrap ? " [TRAP]" : "") + "\n" + e.statsSummary());
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                row.setPadding(dp(8), dp(10), dp(8), dp(10));
                row.setOnClickListener(v -> {
                    game.reset();
                    playedUci.clear();
                    forwardUci.clear();
                    if (!e.movesUci.isEmpty()) {
                        for (String u : e.movesUci.split("\\s+")) {
                            if (game.makeUciMove(u)) playedUci.add(u);
                        }
                    }
                    dlg.dismiss();
                    setAppMode(MODE_ANALYSIS, 0);
                    triggerAnalysisIfActive();
                });
                listCol.addView(row);
            }
        };
        populate.run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { populate.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        dlg.show();
    }

    private void showSaveCustomOpeningDialog() {
        if (playedUci.isEmpty()) {
            Toast.makeText(this, "Play some moves first", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = new EditText(this);
        input.setHint("Opening line name");
        new AlertDialog.Builder(this)
                .setTitle("Save Custom Opening Line")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String n = input.getText().toString().trim();
                    if (!n.isEmpty()) {
                        OpeningsBook.saveCustomLine(prefs, n, TextUtils.join(" ", playedUci));
                        Toast.makeText(this, "Saved to Opening Explorer", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==================== TACTICAL TRAINING ====================

    private void showPuzzlePickerDialog() {
        String[] diffs = {"All Puzzles", "Easy", "Medium", "Hard"};
        new AlertDialog.Builder(this)
                .setTitle("Tactical Training · " + PuzzleTrainer.getStatsSummary(prefs))
                .setItems(diffs, (d, idx) -> {
                    String filter = idx == 0 ? "All" : diffs[idx];
                    List<PuzzleTrainer.Puzzle> list = PuzzleTrainer.byDifficulty(filter);
                    String[] titles = new String[list.size()];
                    for (int i = 0; i < list.size(); i++) {
                        PuzzleTrainer.Puzzle p = list.get(i);
                        titles[i] = "[" + p.difficulty + " · " + p.category + "] " + p.title;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Select Exercise")
                            .setItems(titles, (dd, pIdx) -> {
                                activePuzzle = list.get(pIdx);
                                puzzleStepIdx = 0;
                                game.loadFen(activePuzzle.fen);
                                playedUci.clear();
                                forwardUci.clear();
                                boardView.setFlipped(!game.isWhiteTurn());
                                puzzleBannerText.setText(activePuzzle.title + " (" + (game.isWhiteTurn() ? "White" : "Black") + " to move)");
                                setAppMode(MODE_PUZZLE, 4);
                            }).show();
                })
                .show();
    }

    // ==================== SCREEN VISION (CAPTURE) ====================

    private void startScreenVision() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Please grant Draw Over Apps permission", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        }
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAPTURE && resultCode == RESULT_OK && data != null) {
            Intent svc = new Intent(this, ScreenCaptureService.class);
            svc.putExtra("code", resultCode);
            svc.putExtra("data", data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
            Toast.makeText(this, "Screen Vision overlay started", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== LICHESS & PGN IMPORT ====================

    private void showLichessAndImportDialog() {
        String[] opts = {"Import Recent Lichess Games (by Username)", "Import Lichess Game (ID or URL)", "Paste FEN or PGN"};
        new AlertDialog.Builder(this)
                .setTitle("Lichess & External Import")
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        EditText inp = new EditText(this);
                        inp.setHint("Lichess username");
                        new AlertDialog.Builder(this).setTitle("Lichess Username").setView(inp)
                                .setPositiveButton("Fetch", (dd, w) -> fetchLichessUser(inp.getText().toString()))
                                .setNegativeButton("Cancel", null).show();
                    } else if (which == 1) {
                        EditText inp = new EditText(this);
                        inp.setHint("e.g. https://lichess.org/abcdef12");
                        new AlertDialog.Builder(this).setTitle("Lichess Game ID / URL").setView(inp)
                                .setPositiveButton("Import", (dd, w) -> fetchLichessGame(inp.getText().toString()))
                                .setNegativeButton("Cancel", null).show();
                    } else {
                        showLoadFenPgnDialog();
                    }
                })
                .show();
    }

    private void fetchLichessUser(String user) {
        if (user == null || user.trim().isEmpty()) return;
        Toast.makeText(this, "Fetching Lichess games…", Toast.LENGTH_SHORT).show();
        bgExecutor.execute(() -> {
            try {
                List<LichessClient.LichessGame> games = LichessClient.fetchRecentGames(user, 10);
                uiHandler.post(() -> {
                    if (games.isEmpty()) {
                        Toast.makeText(this, "No games found for " + user, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String[] labels = new String[games.size()];
                    for (int i = 0; i < games.size(); i++) labels[i] = games.get(i).label;
                    new AlertDialog.Builder(this).setTitle("Select Lichess Game")
                            .setItems(labels, (d, idx) -> loadPgnOrFen(games.get(idx).pgn))
                            .show();
                });
            } catch (Exception e) {
                uiHandler.post(() -> Toast.makeText(this, "Lichess error: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void fetchLichessGame(String idOrUrl) {
        if (idOrUrl == null || idOrUrl.trim().isEmpty()) return;
        bgExecutor.execute(() -> {
            try {
                String pgn = LichessClient.fetchGamePgnById(idOrUrl);
                uiHandler.post(() -> loadPgnOrFen(pgn));
            } catch (Exception e) {
                uiHandler.post(() -> Toast.makeText(this, "Lichess error: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showLoadFenPgnDialog() {
        EditText input = new EditText(this);
        input.setHint("Paste FEN, PGN, or UCI moves");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
                .setTitle("Load FEN or PGN")
                .setView(input)
                .setPositiveButton("Load", (d, w) -> loadPgnOrFen(input.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private boolean loadPgnOrFen(String raw) {
        String txt = raw == null ? "" : raw.trim();
        if (txt.isEmpty()) return false;
        if (txt.contains("/") && !txt.contains("[") && game.loadFen(txt)) {
            playedUci.clear();
            forwardUci.clear();
            setAppMode(MODE_ANALYSIS, 0);
            triggerAnalysisIfActive();
            return true;
        }
        if (game.loadPgn(txt)) {
            playedUci.clear();
            forwardUci.clear();
            setAppMode(MODE_ANALYSIS, 0);
            triggerAnalysisIfActive();
            return true;
        }
        Toast.makeText(this, "Could not parse FEN/PGN", Toast.LENGTH_SHORT).show();
        return false;
    }

    // ==================== ARCHIVE & SETTINGS ====================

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
        String[] themeNames = {"Walnut Wood", "Tournament Green", "Slate Indigo", "Obsidian Dark", "Coral Marble"};
        String[] pieceNames = {"Classic Staunton", "Neo Bold", "Outlined"};
        String[] items = {
                "App Theme: " + (darkMode ? "Dark" : "Light"),
                "Board Theme: " + themeNames[boardTheme % themeNames.length],
                "Piece Style: " + pieceNames[pieceStyle % pieceNames.length],
                "Eval Bar Layout: " + (verticalEval ? "Vertical" : "Horizontal"),
                "Max Depth: " + maxDepth,
                "Threads: " + threads,
                "Hash Memory: " + hashMb + " MB",
                "Coordinates: " + (showCoords ? "ON" : "OFF"),
                "Best Move Arrows: " + (showArrow ? "ON" : "OFF"),
                "Threat Indicators: " + (showThreats ? "ON" : "OFF")
        };
        new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            darkMode = !darkMode;
                            prefs.edit().putBoolean(KEY_DARK_MODE, darkMode).apply();
                            buildUi();
                            refreshAllUi();
                            break;
                        case 1:
                            boardTheme = (boardTheme + 1) % 5;
                            prefs.edit().putInt(KEY_THEME, boardTheme).apply();
                            boardView.setTheme(boardTheme);
                            break;
                        case 2:
                            pieceStyle = (pieceStyle + 1) % 3;
                            prefs.edit().putInt(KEY_PIECE_STYLE, pieceStyle).apply();
                            boardView.setPieceStyle(pieceStyle);
                            break;
                        case 3:
                            verticalEval = !verticalEval;
                            prefs.edit().putBoolean(KEY_VERTICAL_EVAL, verticalEval).apply();
                            buildUi();
                            refreshAllUi();
                            break;
                        case 4:
                            maxDepth = nextInArray(new int[]{8, 12, 16, 18, 20, 22, 25}, maxDepth);
                            prefs.edit().putInt(KEY_DEPTH, maxDepth).apply();
                            engine.setDepth(maxDepth);
                            triggerAnalysisIfActive();
                            break;
                        case 5:
                            threads = nextInArray(new int[]{1, 2, 4, 6}, threads);
                            prefs.edit().putInt(KEY_THREADS, threads).apply();
                            engine.setThreads(threads);
                            break;
                        case 6:
                            hashMb = nextInArray(new int[]{16, 32, 64, 128, 256}, hashMb);
                            prefs.edit().putInt(KEY_HASH, hashMb).apply();
                            engine.setHash(hashMb);
                            break;
                        case 7:
                            showCoords = !showCoords;
                            prefs.edit().putBoolean(KEY_COORDS, showCoords).apply();
                            boardView.setShowCoords(showCoords);
                            break;
                        case 8:
                            showArrow = !showArrow;
                            prefs.edit().putBoolean(KEY_ARROW, showArrow).apply();
                            boardView.setShowArrow(showArrow && showEngineLines);
                            updateCandidateArrows();
                            break;
                        case 9:
                            showThreats = !showThreats;
                            prefs.edit().putBoolean(KEY_THREATS, showThreats).apply();
                            boardView.setShowThreats(showThreats);
                            break;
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
                .setTitle("Chess Vision SF19 v" + versionName)
                .setMessage("Complete Android Chess Analysis, Bots, Opening Explorer, Tactical Training, Game Reports, Lichess Import & Screen Vision.\n\nEngine: " + engineStatusText)
                .setPositiveButton("OK", null)
                .show();
    }

    private void sharePgn(String pgn) {
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, "Chess Vision Game PGN");
        share.putExtra(Intent.EXTRA_TEXT, pgn);
        startActivity(Intent.createChooser(share, "Share PGN"));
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
        try { unregisterReceiver(fenReceiver); } catch (Exception ignored) {}
        if (this.engine != null) this.engine.destroy();
        this.bgExecutor.shutdownNow();
        super.onDestroy();
    }
}
