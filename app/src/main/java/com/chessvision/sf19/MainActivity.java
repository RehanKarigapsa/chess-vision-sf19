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
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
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

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Chess Vision SF19 v2.2.0 — Comprehensive Material 3 Chess Analysis,
 * Bots, Opening Explorer, Game Reports, Tactical Training, Chess960,
 * Engine-vs-Engine, Lichess/Chess.com Import, and Screen/Photo Board Detection.
 */
public class MainActivity extends Activity {

    private static final int REQ_CAPTURE = 1001;
    private static final int REQ_IMAGE_PICK = 1002;
    private static final int REQ_CAMERA = 1003;
    private static final int REQ_CUSTOM_ENGINE = 1004;
    private static final int REQ_BACKUP_RESTORE = 1005;
    private static final int REQ_IMPORT_PGN_ARCHIVE = 1006;
    private static final int REQ_IMPORT_MUSIC = 1007;
    private static final int REQ_ANALYZE_PGN_FILE = 1008;
    private static final int REQ_PERM_CAMERA = 2001;

    private static final String PREFS = "chess_vision_prefs";
    private static final String KEY_DEPTH = "depth";
    private static final String KEY_MOVETIME = "movetime_ms";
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
    private static final String KEY_SOUND = "sound_enabled";
    private static final String KEY_HAPTIC = "haptic_enabled";
    private static final String KEY_ANIM_SPEED = "anim_speed_ms";
    private static final String KEY_ASSIST_HINTS = "assist_hints";
    private static final String KEY_ASSIST_FEEDBACK = "assist_feedback";
    private static final String KEY_ARCHIVE = "games_archive";
    private static final String KEY_QUICK_USE_TIME = "quick_use_time";
    private static final String KEY_QUICK_DEPTH = "quick_depth";
    private static final String KEY_QUICK_TIME_MS = "quick_time_ms";
    private static final String KEY_DEEP_USE_TIME = "deep_use_time";
    private static final String KEY_DEEP_DEPTH = "deep_depth";
    private static final String KEY_DEEP_TIME_MS = "deep_time_ms";
    private static final String KEY_DEEP_LINES = "deep_lines";
    private static final String KEY_SMART_ANALYSIS = "smart_analysis";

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
    private EngineManager engineManager;
    private SoundFeedbackManager soundManager;
    private BackgroundMusicManager bgmManager;
    private ChessDataRepository dataRepo;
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
    private int moveTimeMs = 0;
    private int threads = 4;
    private int hashMb = 32;
    private int boardTheme = ChessBoardView.THEME_WOOD;
    private int pieceStyle = ChessBoardView.PIECE_CLASSIC;
    private boolean darkMode = true;
    private boolean verticalEval = false;
    private boolean showCoords = true;
    private boolean showArrow = true;
    private boolean showThreats = false;
    private boolean soundEnabled = true;
    private boolean hapticEnabled = true;
    private int animSpeedMs = 140;
    private boolean assistHints = true;
    private boolean assistFeedback = true;
    private boolean eveRunning = false;
    private boolean evePaused = false;
    private BotManager.BotProfile eveWhiteBot = BotManager.BOTS.get(3);
    private BotManager.BotProfile eveBlackBot = BotManager.BOTS.get(4);
    private GameAnalyzer.GameReport lastReport = null;
    private List<GameAnalyzer.MoveReport> retryMistakes = null;
    private int retryIdx = 0;
    private boolean retryActive = false;

    // Quick / Deep / Smart Game Review state
    private static final int REVIEW_NONE = 0;
    private static final int REVIEW_SETUP = 1;
    private static final int REVIEW_RUNNING = 2;
    private static final int REVIEW_DONE = 3;
    private int reviewUiState = REVIEW_NONE;
    private volatile boolean reviewCancelRequested = false;
    private volatile boolean reviewPaused = false;
    private final Object reviewPauseLock = new Object();
    private final java.util.concurrent.atomic.AtomicLong reviewSessionSeq = new java.util.concurrent.atomic.AtomicLong(0);
    private boolean reviewInBackground = false;
    private int reviewProgressPct = 0;
    private int reviewCompletedPlies = 0;
    private int reviewTotalPlies = 0;
    private int reviewFailedPlies = 0;
    private String reviewBannerText = "";
    private boolean quickUseTime = false;
    private int quickDepth = 18;
    private int quickTimeMs = 500;
    private boolean deepUseTime = false;
    private int deepTimeMs = 1200;
    private int deepDepth = 24;
    private int deepEngineLines = 1;
    private boolean smartAnalysis = false;
    private AlertDialog currentReportDialog = null;

    private char editorSelectedPiece = 'P';
    private String engineStatusText = "Starting Stockfish 19…";
    private String versionName = "2.9.2";

    // UI Views
    private FrameLayout rootFrame;
    private TextView openingTitleView;
    private TextView engineChipView;
    private HorizontalScrollView moveStripScroll;
    private LinearLayout moveStripContainer;
    private int renderedStripPlies = 0;
    private TextView lastMovePill = null;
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
    private LinearLayout reviewBanner;
    private TextView reviewBannerTextView;
    private TextView whyBlunderBtn;
    private LinearLayout gameReviewBar;
    private TextView reviewPctView = null;
    private int renderedReviewBarState = -1;
    private long lastReviewUiDrawMs = 0L;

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
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        this.renderedReviewBarState = -1;
        this.reviewPctView = null;
        this.renderedStripPlies = 0;
        this.lastMovePill = null;
        buildUi();
        if (this.reviewUiState == REVIEW_RUNNING && this.reviewBanner != null && this.reviewBannerTextView != null) {
            this.reviewBannerTextView.setText(this.reviewBannerText);
            this.reviewBanner.setVisibility(View.VISIBLE);
        }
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
        String action = intent.getAction();
        String txt = null;
        if (Intent.ACTION_SEND.equals(action)) {
            txt = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (txt == null || txt.trim().isEmpty()) {
                android.net.Uri streamUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                if (streamUri != null) txt = readTextFromUri(streamUri);
            }
        } else if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            txt = readTextFromUri(intent.getData());
        }
        if (txt != null && !txt.trim().isEmpty()) {
            intent.setAction(null);
            openSharedPgnInAnalyzeGame(txt);
        }
    }

    private String readTextFromUri(android.net.Uri uri) {
        if (uri == null) return null;
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            return readAllStream(is);
        } catch (Exception e) {
            Toast.makeText(this, "Could not open file: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            return null;
        }
    }

    private void openSharedPgnInAnalyzeGame(String raw) {
        String txt = raw == null ? "" : raw.trim();
        if (txt.isEmpty()) return;

        // Clean up any existing floating window, drawer, report dialog, or running review
        this.reviewCancelRequested = true;
        this.reviewSessionSeq.incrementAndGet();
        this.analysisRunning = false;
        this.eveRunning = false;
        this.retryActive = false;
        if (this.engine != null) this.engine.stopAnalysis();
        if (this.drawerOpen) setDrawerOpen(false);
        if (this.currentReportDialog != null && this.currentReportDialog.isShowing()) {
            this.currentReportDialog.dismiss();
            this.currentReportDialog = null;
        }
        try {
            stopService(new Intent(this, ScreenCaptureService.class));
        } catch (Exception ignored) {}

        List<String> multi = ChessGame.splitPgnGames(txt);
        if (multi.size() > 1) {
            String[] titles = new String[multi.size()];
            for (int i = 0; i < multi.size(); i++) {
                ChessGame tmp = new ChessGame();
                tmp.loadPgn(multi.get(i));
                titles[i] = "Game " + (i + 1) + ": " + tmp.getHeaderWhite() + " vs " + tmp.getHeaderBlack()
                        + " (" + tmp.getUciHistory().size() + " plies)";
            }
            showM3MenuDialog("Select Game (" + multi.size() + ")", titles, idx -> {
                if (loadSinglePgn(multi.get(idx))) {
                    setAppMode(MODE_ANALYSIS, 2);
                    this.lastReport = null;
                    this.reviewUiState = REVIEW_SETUP;
                    this.reviewInBackground = false;
                    this.reviewProgressPct = 0;
                    if (!this.playedUci.isEmpty()) startLiveGameReview(false);
                    else refreshAllUi();
                }
            });
            return;
        }
        String single = multi.isEmpty() ? txt : multi.get(0);

        boolean loaded;
        if (single.contains("/") && !single.contains("[") && this.game.loadFen(single)) {
            this.engine.setChess960(this.game.isChess960());
            this.playedUci.clear();
            this.forwardUci.clear();
            loaded = true;
        } else {
            loaded = this.game.loadPgn(single);
            if (loaded) {
                this.engine.setChess960(this.game.isChess960());
                this.playedUci.clear();
                this.playedUci.addAll(this.game.getUciHistory());
                this.forwardUci.clear();
            }
        }

        if (!loaded) {
            Toast.makeText(this, "Could not parse shared PGN", Toast.LENGTH_SHORT).show();
            return;
        }

        // Switch to Analyze Game (drawer index 2), show Quick/Deep Report buttons, and start Quick Report
        setAppMode(MODE_ANALYSIS, 2);
        this.lastReport = null;
        this.reviewUiState = REVIEW_SETUP;
        this.reviewInBackground = false;
        this.reviewProgressPct = 0;
        if (!this.playedUci.isEmpty()) {
            startLiveGameReview(false);
        } else {
            refreshAllUi();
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
        this.moveTimeMs = prefs.getInt(KEY_MOVETIME, 0);
        this.threads = prefs.getInt(KEY_THREADS, 4);
        this.hashMb = prefs.getInt(KEY_HASH, 64);
        this.multiPv = prefs.getInt(KEY_MULTIPV, 2);
        this.boardTheme = prefs.getInt(KEY_THEME, ChessBoardView.THEME_WOOD);
        this.pieceStyle = prefs.getInt(KEY_PIECE_STYLE, ChessBoardView.PIECE_CLASSIC);
        this.darkMode = prefs.getBoolean(KEY_DARK_MODE, true);
        this.verticalEval = prefs.getBoolean(KEY_VERTICAL_EVAL, false);
        this.showCoords = prefs.getBoolean(KEY_COORDS, true);
        this.showArrow = prefs.getBoolean(KEY_ARROW, true);
        this.showThreats = prefs.getBoolean(KEY_THREATS, false);
        this.soundEnabled = prefs.getBoolean(KEY_SOUND, true);
        this.hapticEnabled = prefs.getBoolean(KEY_HAPTIC, true);
        this.animSpeedMs = prefs.getInt(KEY_ANIM_SPEED, 140);
        this.assistHints = prefs.getBoolean(KEY_ASSIST_HINTS, true);
        this.assistFeedback = prefs.getBoolean(KEY_ASSIST_FEEDBACK, true);
        this.quickUseTime = prefs.getBoolean(KEY_QUICK_USE_TIME, false);
        this.quickDepth = Math.max(1, Math.min(30, prefs.getInt(KEY_QUICK_DEPTH, 18)));
        this.quickTimeMs = Math.max(50, prefs.getInt(KEY_QUICK_TIME_MS, 500));
        this.deepUseTime = prefs.getBoolean(KEY_DEEP_USE_TIME, false);
        this.deepDepth = Math.max(1, Math.min(30, prefs.getInt(KEY_DEEP_DEPTH, 24)));
        this.deepTimeMs = Math.max(50, prefs.getInt(KEY_DEEP_TIME_MS, 1200));
        this.deepEngineLines = Math.max(1, Math.min(5, prefs.getInt(KEY_DEEP_LINES, 1)));
        this.smartAnalysis = prefs.getBoolean(KEY_SMART_ANALYSIS, false);

        this.soundManager = new SoundFeedbackManager(this);
        this.soundManager.setSoundEnabled(this.soundEnabled);
        this.soundManager.setHapticEnabled(this.hapticEnabled);
        this.bgmManager = new BackgroundMusicManager(this);
        this.bgmManager.resume();
        this.engineManager = new EngineManager(this);
        this.dataRepo = new ChessDataRepository(this);
        this.bgExecutor.execute(() -> this.dataRepo.ensureInitialized());
    }

    private void initEngine() {
        this.engine = new StockfishEngine(this);
        EngineManager.EngineProfile active = this.engineManager.getActiveEngine();
        if (active != null && !active.bundled && active.available) {
            this.engine.setCustomBinaryPath(active.binaryPath);
        }
        this.engine.setDepth(this.maxDepth);
        this.engine.setMoveTimeMs(this.moveTimeMs);
        this.engine.setThreads(this.threads);
        this.engine.setHash(this.hashMb);
        this.engine.setMultiPv(this.multiPv);
        this.engine.setChess960(this.game.isChess960());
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
                if (eveRunning && !evePaused && bestMoveUci != null && bestMoveUci.length() >= 4) {
                    playBestMoveAndContinueEve(bestMoveUci);
                    return;
                }
                if (appMode == MODE_PLAY_BOT && game.isWhiteTurn() != playAsWhite
                        && bestMoveUci != null && bestMoveUci.length() >= 4) {
                    int[] fr = ChessGame.parseSq(bestMoveUci.substring(0, 2));
                    int[] to = ChessGame.parseSq(bestMoveUci.substring(2, 4));
                    char movingP = fr != null ? game.getPiece(fr[0], fr[1]) : '.';
                    boolean wasCap = to != null && game.getPiece(to[0], to[1]) != '.';
                    if (game.makeUciMove(bestMoveUci)) {
                        playedUci.add(bestMoveUci);
                        forwardUci.clear();
                        if (fr != null && to != null && boardView != null) {
                            boardView.animateMove(fr[0], fr[1], to[0], to[1], movingP);
                        }
                        playMoveSound(wasCap);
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

        // 5b. Live Game Review Banner + Why Blunder pill + Game Review Action Bar
        this.reviewBanner = new LinearLayout(this);
        this.reviewBanner.setOrientation(LinearLayout.HORIZONTAL);
        this.reviewBanner.setGravity(Gravity.CENTER_VERTICAL);
        this.reviewBanner.setPadding(dp(12), dp(8), dp(12), dp(8));
        this.reviewBanner.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, Color.parseColor("#162A47"), Color.parseColor("#3B6BB3"), 1f, 16f));
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rbLp.leftMargin = dp(12);
        rbLp.rightMargin = dp(12);
        rbLp.bottomMargin = dp(6);
        TextView rbIcon = new TextView(this);
        rbIcon.setText("ℹ");
        rbIcon.setTextColor(Color.parseColor("#7FB3FF"));
        rbIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        rbIcon.setPadding(0, 0, dp(8), 0);
        this.reviewBanner.addView(rbIcon);
        this.reviewBannerTextView = new TextView(this);
        this.reviewBannerTextView.setTextColor(Color.WHITE);
        this.reviewBannerTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.reviewBanner.addView(this.reviewBannerTextView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView rbClose = new TextView(this);
        rbClose.setText("✕");
        rbClose.setTextColor(Color.parseColor("#B0C4DE"));
        rbClose.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        rbClose.setPadding(dp(8), dp(2), dp(4), dp(2));
        rbClose.setOnClickListener(v -> this.reviewBanner.setVisibility(View.GONE));
        this.reviewBanner.addView(rbClose);
        this.reviewBanner.setVisibility(View.GONE);

        this.whyBlunderBtn = new TextView(this);
        this.whyBlunderBtn.setText("ⓘ Why Blunder?");
        this.whyBlunderBtn.setTextColor(Color.WHITE);
        this.whyBlunderBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.whyBlunderBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.whyBlunderBtn.setPadding(dp(12), dp(5), dp(12), dp(5));
        this.whyBlunderBtn.setBackground(M3Expressive.rippleSurface(
                this, Color.parseColor("#C62828"), Color.argb(60, 255, 255, 255), 14f));
        this.whyBlunderBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams wbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wbLp.gravity = Gravity.END;
        wbLp.rightMargin = dp(12);
        wbLp.bottomMargin = dp(4);

        this.gameReviewBar = new LinearLayout(this);
        this.gameReviewBar.setOrientation(LinearLayout.HORIZONTAL);
        this.gameReviewBar.setGravity(Gravity.CENTER_VERTICAL);
        this.gameReviewBar.setPadding(dp(10), dp(8), dp(10), dp(8));
        this.gameReviewBar.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceContainer(), M3Expressive.outlineVariant(), 1f, 24f));
        LinearLayout.LayoutParams grLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        grLp.leftMargin = dp(12);
        grLp.rightMargin = dp(12);
        grLp.bottomMargin = dp(8);
        this.gameReviewBar.setVisibility(View.GONE);

        if (isLandscape) {
            LinearLayout rightPane = new LinearLayout(this);
            rightPane.setOrientation(LinearLayout.VERTICAL);
            rightPane.addView(this.reviewBanner, rbLp);
            rightPane.addView(infoPane);
            rightPane.addView(this.whyBlunderBtn, wbLp);
            rightPane.addView(evalRow);
            rightPane.addView(this.puzzleBanner, pbLp);
            rightPane.addView(this.editorBar);
            rightPane.addView(this.pvCard, pvCardLp);
            rightPane.addView(this.gameReviewBar, grLp);

            contentArea.addView(boardPane, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f));
            contentArea.addView(rightPane, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        } else {
            boardPane.addView(this.reviewBanner, 0, rbLp);
            boardPane.addView(this.whyBlunderBtn, wbLp);
            boardPane.addView(evalRow);
            boardPane.addView(this.puzzleBanner, pbLp);
            boardPane.addView(this.editorBar);
            boardPane.addView(this.pvCard, pvCardLp);
            boardPane.addView(this.gameReviewBar, grLp);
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
        this.rootFrame.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            int left = insets.getSystemWindowInsetLeft();
            int right = insets.getSystemWindowInsetRight();
            rootCol.setPadding(left, top, right, bottom);
            if (drawerPanel != null) {
                drawerPanel.setPadding(dp(16), top + dp(14), dp(16), bottom + dp(14));
            }
            return insets;
        });
        setContentView(this.rootFrame);
        this.rootFrame.requestApplyInsets();
    }

    private LinearLayout buildEditorBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(8), dp(12), dp(8));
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
        final List<PieceIconView> iconViews = new ArrayList<>();
        for (char pc : pieces) {
            PieceIconView piv = new PieceIconView(this, pc);
            piv.setPieceStyle(this.pieceStyle);
            piv.setSelectedPiece(this.editorSelectedPiece == pc);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
            lp.rightMargin = dp(6);
            piv.setOnClickListener(v -> {
                editorSelectedPiece = pc;
                for (PieceIconView item : iconViews) {
                    item.setSelectedPiece(item.getPiece() == pc);
                }
            });
            iconViews.add(piv);
            palette.addView(piv, lp);
        }
        scroll.addView(palette);
        wrap.addView(scroll);

        HorizontalScrollView actScroll = new HorizontalScrollView(this);
        actScroll.setHorizontalScrollBarEnabled(false);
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
        actions.addView(makeSmallPill("Rights/EP", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v ->
                showEditorMetadataDialog()));
        actions.addView(makeSmallPill("Save Pos", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v ->
                showSavePositionDialog()));
        actions.addView(makeSmallPill("Analyze", Color.parseColor("#4C8DF6"), Color.WHITE, v -> {
            String f = game.getFen();
            if (!f.contains("K") || !f.contains("k")) {
                Toast.makeText(this, "Invalid position (need both kings)", Toast.LENGTH_SHORT).show();
                return;
            }
            setAppMode(MODE_ANALYSIS, 0);
            triggerAnalysisIfActive();
        }));
        actScroll.addView(actions);
        wrap.addView(actScroll);
        return wrap;
    }

    private void openBoardEditorScreen() {
        final int accentBlue = M3Expressive.primary();
        final android.app.Dialog dlg = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);

        final ChessGame edGame = new ChessGame();
        edGame.loadFen(this.game.getFen());
        final List<String> undoFens = new ArrayList<>();
        final List<String> redoFens = new ArrayList<>();
        final char[] selectedPc = {this.editorSelectedPiece};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(M3Expressive.surfaceBase());

        // 1. Top Controls: Reset/Clear | To Move (W/B) | Castle (K Q k q)
        LinearLayout topCtrl = new LinearLayout(this);
        topCtrl.setOrientation(LinearLayout.HORIZONTAL);
        topCtrl.setGravity(Gravity.CENTER_VERTICAL);
        topCtrl.setPadding(dp(12), dp(10), dp(12), dp(8));

        LinearLayout rcCol = new LinearLayout(this);
        rcCol.setOrientation(LinearLayout.VERTICAL);
        TextView resetBtn = makeSmallPill("↺ Reset", M3Expressive.primaryContainer(), M3Expressive.onPrimaryContainer(), null);
        resetBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(86), dp(32)));
        TextView clearBtn = makeSmallPill("🗑 Clear", 0xFF3A1D22, M3Expressive.error(), null);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(86), dp(32));
        clp.topMargin = dp(6);
        rcCol.addView(resetBtn);
        rcCol.addView(clearBtn, clp);
        topCtrl.addView(rcCol);

        // To Move
        LinearLayout turnCol = new LinearLayout(this);
        turnCol.setOrientation(LinearLayout.VERTICAL);
        turnCol.setGravity(Gravity.CENTER_HORIZONTAL);
        turnCol.setPadding(dp(10), 0, dp(10), 0);
        TextView tmLbl = new TextView(this);
        tmLbl.setText("To Move");
        tmLbl.setTextColor(M3Expressive.onSurfaceVariant());
        tmLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        turnCol.addView(tmLbl);
        TextView turnBtn = makeSmallPill(edGame.isWhiteTurn() ? "White" : "Black",
                M3Expressive.surfaceHigh(), M3Expressive.onSurface(), null);
        turnBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(74), dp(34)));
        turnCol.addView(turnBtn);
        topCtrl.addView(turnCol);

        // Castle (K Q k q)
        LinearLayout castleCol = new LinearLayout(this);
        castleCol.setOrientation(LinearLayout.VERTICAL);
        TextView cLbl = new TextView(this);
        cLbl.setText("Castle");
        cLbl.setTextColor(M3Expressive.onSurfaceVariant());
        cLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        castleCol.addView(cLbl);

        LinearLayout cRow = new LinearLayout(this);
        cRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] cNames = {"K", "Q", "k", "q"};
        final TextView[] cBtns = new TextView[4];
        for (int i = 0; i < 4; i++) {
            TextView cb = new TextView(this);
            cb.setText(cNames[i]);
            cb.setGravity(Gravity.CENTER);
            cb.setSingleLine(true);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            cb.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams cbp = new LinearLayout.LayoutParams(dp(34), dp(32));
            cbp.rightMargin = dp(4);
            cRow.addView(cb, cbp);
            cBtns[i] = cb;
        }
        castleCol.addView(cRow);
        topCtrl.addView(castleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(topCtrl);

        // 2. Full-width Board
        ChessBoardView edBoard = new ChessBoardView(this);
        edBoard.setGame(edGame);
        edBoard.setTheme(this.boardTheme);
        edBoard.setPieceStyle(this.pieceStyle);
        edBoard.setShowCoords(this.showCoords);
        edBoard.setShowArrow(false);
        edBoard.setEditorMode(true);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bLp.leftMargin = dp(8);
        bLp.rightMargin = dp(8);
        root.addView(edBoard, bLp);

        // 3. 2-Row Piece Palette (Row 1: White KQRBNP + Flip, Row 2: Black kqrbnp + Delete)
        LinearLayout paletteCard = new LinearLayout(this);
        paletteCard.setOrientation(LinearLayout.VERTICAL);
        paletteCard.setPadding(dp(10), dp(8), dp(10), dp(8));
        paletteCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceContainer(), M3Expressive.outlineVariant(), 1f, 18f));
        LinearLayout.LayoutParams pCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pCardLp.leftMargin = dp(10);
        pCardLp.rightMargin = dp(10);
        pCardLp.topMargin = dp(6);

        final List<PieceIconView> allIcons = new ArrayList<>();
        char[] whiteRow = {'K', 'Q', 'R', 'B', 'N', 'P'};
        char[] blackRow = {'k', 'q', 'r', 'b', 'n', 'p', '.'};

        LinearLayout rowW = new LinearLayout(this);
        rowW.setOrientation(LinearLayout.HORIZONTAL);
        rowW.setGravity(Gravity.CENTER);
        for (char pc : whiteRow) {
            PieceIconView piv = new PieceIconView(this, pc);
            piv.setPieceStyle(this.pieceStyle);
            piv.setSelectedPiece(selectedPc[0] == pc);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            ilp.rightMargin = dp(5);
            rowW.addView(piv, ilp);
            allIcons.add(piv);
        }
        TextView flipEdBtn = makeCircleIconBtn("⇄", M3Expressive.surfaceHigh(), accentBlue);
        rowW.addView(flipEdBtn, new LinearLayout.LayoutParams(dp(42), dp(42)));
        paletteCard.addView(rowW);

        LinearLayout rowB = new LinearLayout(this);
        rowB.setOrientation(LinearLayout.HORIZONTAL);
        rowB.setGravity(Gravity.CENTER);
        rowB.setPadding(0, dp(6), 0, 0);
        for (int i = 0; i < blackRow.length; i++) {
            char pc = blackRow[i];
            PieceIconView piv = new PieceIconView(this, pc);
            piv.setPieceStyle(this.pieceStyle);
            piv.setSelectedPiece(selectedPc[0] == pc);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            if (i < blackRow.length - 1) ilp.rightMargin = dp(5);
            rowB.addView(piv, ilp);
            allIcons.add(piv);
        }
        paletteCard.addView(rowB);
        root.addView(paletteCard, pCardLp);

        // 4. FEN Box + Copy/Paste
        LinearLayout fenRow = new LinearLayout(this);
        fenRow.setOrientation(LinearLayout.HORIZONTAL);
        fenRow.setGravity(Gravity.CENTER_VERTICAL);
        fenRow.setPadding(dp(10), dp(8), dp(10), dp(4));

        TextView pasteFenBtn = makeSmallPill("Paste FEN", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), null);
        TextView copyFenBtn = makeSmallPill("Copy FEN", M3Expressive.surfaceHigh(), accentBlue, null);
        fenRow.addView(pasteFenBtn);
        fenRow.addView(copyFenBtn);
        root.addView(fenRow);

        HorizontalScrollView fenScroll = new HorizontalScrollView(this);
        fenScroll.setHorizontalScrollBarEnabled(false);
        TextView fenText = new TextView(this);
        fenText.setTextColor(M3Expressive.onSurfaceVariant());
        fenText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        fenText.setTypeface(Typeface.MONOSPACE);
        fenText.setSingleLine(true);
        fenText.setPadding(dp(12), dp(8), dp(12), dp(8));
        fenScroll.addView(fenText);
        fenScroll.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 12f));
        LinearLayout.LayoutParams fslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fslp.leftMargin = dp(10);
        fslp.rightMargin = dp(10);
        root.addView(fenScroll, fslp);

        // 5. Scan, Undo, Redo Row
        LinearLayout toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setGravity(Gravity.CENTER_VERTICAL);
        toolsRow.setPadding(dp(10), dp(8), dp(10), dp(8));

        TextView scanBtn = makeSmallPill("📷 Scan", M3Expressive.surfaceHigh(), accentBlue, null);
        TextView undoEdBtn = makeSmallPill("↶ Undo", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), null);
        TextView redoEdBtn = makeSmallPill("↷ Redo", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), null);
        toolsRow.addView(scanBtn);
        toolsRow.addView(undoEdBtn);
        toolsRow.addView(redoEdBtn);
        root.addView(toolsRow);

        // 6. Large Cancel & Done Buttons
        LinearLayout ctaRow = new LinearLayout(this);
        ctaRow.setOrientation(LinearLayout.HORIZONTAL);
        ctaRow.setPadding(dp(10), dp(4), dp(10), dp(12));

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText("Cancel");
        cancelBtn.setTextColor(M3Expressive.onSurface());
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        cancelBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setSingleLine(true);
        cancelBtn.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 24f));
        LinearLayout.LayoutParams canLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        canLp.rightMargin = dp(8);
        ctaRow.addView(cancelBtn, canLp);

        TextView doneBtn = new TextView(this);
        doneBtn.setText("Done");
        doneBtn.setTextColor(Color.WHITE);
        doneBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        doneBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        doneBtn.setGravity(Gravity.CENTER);
        doneBtn.setSingleLine(true);
        doneBtn.setBackground(M3Expressive.rippleSurface(this, accentBlue, Color.argb(60, 255, 255, 255), 24f));
        ctaRow.addView(doneBtn, new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(ctaRow);

        Runnable syncEditorUi = () -> {
            String f = edGame.getFen();
            fenText.setText(f);
            turnBtn.setText(edGame.isWhiteTurn() ? "White" : "Black");
            boolean[] rights = {
                    edGame.isWhiteKingsideCastle(), edGame.isWhiteQueensideCastle(),
                    edGame.isBlackKingsideCastle(), edGame.isBlackQueensideCastle()
            };
            for (int i = 0; i < 4; i++) {
                cBtns[i].setBackground(M3Expressive.roundedSurface(
                        this, rights[i] ? accentBlue : M3Expressive.surfaceHigh(), 10f));
                cBtns[i].setTextColor(rights[i] ? Color.WHITE : M3Expressive.onSurfaceVariant());
            }
            edBoard.invalidate();
        };

        Runnable pushUndo = () -> {
            undoFens.add(edGame.getFen());
            redoFens.clear();
        };

        for (PieceIconView piv : allIcons) {
            piv.setOnClickListener(v -> {
                selectedPc[0] = piv.getPiece();
                this.editorSelectedPiece = selectedPc[0];
                for (PieceIconView item : allIcons) {
                    item.setSelectedPiece(item.getPiece() == selectedPc[0]);
                }
            });
        }

        edBoard.setOnBoardActionListener(new ChessBoardView.OnBoardActionListener() {
            @Override public void onMovePlayed(ChessGame.Move move) {}
            @Override public void onPromotionNeeded(int fr, int fc, int tr, int tc) {}
            @Override public void onEditorSquareTapped(int row, int col) {
                pushUndo.run();
                if (selectedPc[0] == '.') {
                    edGame.setSquare(row, col, '.');
                } else {
                    edGame.setSquare(row, col, selectedPc[0]);
                }
                syncEditorUi.run();
            }
        });

        resetBtn.setOnClickListener(v -> { pushUndo.run(); edGame.reset(); syncEditorUi.run(); });
        clearBtn.setOnClickListener(v -> { pushUndo.run(); edGame.clearBoard(); syncEditorUi.run(); });
        turnBtn.setOnClickListener(v -> { pushUndo.run(); edGame.toggleTurn(); syncEditorUi.run(); });
        flipEdBtn.setOnClickListener(v -> edBoard.setFlipped(!edBoard.isFlipped()));

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            cBtns[i].setOnClickListener(v -> {
                pushUndo.run();
                boolean wk = edGame.isWhiteKingsideCastle();
                boolean wq = edGame.isWhiteQueensideCastle();
                boolean bk = edGame.isBlackKingsideCastle();
                boolean bq = edGame.isBlackQueensideCastle();
                if (idx == 0) wk = !wk;
                else if (idx == 1) wq = !wq;
                else if (idx == 2) bk = !bk;
                else bq = !bq;
                edGame.setCastlingRights(wk, wq, bk, bq);
                syncEditorUi.run();
            });
        }

        pasteFenBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (clip != null) {
                    pushUndo.run();
                    if (edGame.loadFen(clip.toString().trim())) {
                        syncEditorUi.run();
                        Toast.makeText(this, "FEN loaded", Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
            }
            Toast.makeText(this, "No valid FEN in clipboard", Toast.LENGTH_SHORT).show();
        });
        copyFenBtn.setOnClickListener(v -> copyText("FEN", edGame.getFen()));

        undoEdBtn.setOnClickListener(v -> {
            if (!undoFens.isEmpty()) {
                redoFens.add(edGame.getFen());
                edGame.loadFen(undoFens.remove(undoFens.size() - 1));
                syncEditorUi.run();
            }
        });
        redoEdBtn.setOnClickListener(v -> {
            if (!redoFens.isEmpty()) {
                undoFens.add(edGame.getFen());
                edGame.loadFen(redoFens.remove(redoFens.size() - 1));
                syncEditorUi.run();
            }
        });

        scanBtn.setOnClickListener(v -> {
            String[] scanOpts = {"Live Screen Vision (Capture)", "Pick Screenshot / Photo", "Capture Camera Photo"};
            showM3MenuDialog("Scan Chessboard", scanOpts, which -> {
                dlg.dismiss();
                if (which == 0) startScreenVision();
                else showPhotoRecognitionDialog();
            });
        });

        cancelBtn.setOnClickListener(v -> dlg.dismiss());
        doneBtn.setOnClickListener(v -> {
            String f = edGame.getFen();
            if (!f.contains("K") || !f.contains("k")) {
                Toast.makeText(this, "Position must contain both White and Black kings", Toast.LENGTH_SHORT).show();
                return;
            }
            this.game.loadFen(f);
            this.playedUci.clear();
            this.forwardUci.clear();
            this.lastReport = null;
            this.reviewUiState = REVIEW_NONE;
            dlg.dismiss();
            setAppMode(MODE_ANALYSIS, 0);
            triggerAnalysisIfActive();
        });

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });

        dlg.setContentView(root);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dlg.getWindow().setStatusBarColor(M3Expressive.surfaceBase());
            dlg.getWindow().setNavigationBarColor(M3Expressive.surfaceBase());
        }
        syncEditorUi.run();
        dlg.show();
    }

    private TextView makeSmallPill(String text, int bg, int fg, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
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
        list.addView(makeDrawerItem(1, "♟", "Play", v -> {
            setDrawerOpen(false);
            showPlayHubDialog();
        }));
        list.addView(makeDrawerItem(2, "📈", "Analyze Game", v -> {
            setDrawerOpen(false);
            analysisGame();
        }));
        list.addView(makeDrawerItem(3, "✏", "Board Editor / Scan", v -> {
            setDrawerOpen(false);
            openBoardEditorScreen();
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
        div.setBackgroundColor(M3Expressive.outlineVariant());
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.topMargin = dp(8);
        divLp.bottomMargin = dp(8);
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
        highlightDrawerItem(this.activeDrawerIdx);
    }

    private void showPlayHubDialog() {
        String[] items = {
                "🤖  Play vs Chess Bots",
                "⚡  Tactical Training",
                "⚔  Engine vs Engine Match",
                "🎲  Chess960 (Fischer Random)"
        };
        showM3MenuDialog("Play", items, which -> {
            if (which == 0) showBotPickerDialog();
            else if (which == 1) showPuzzlePickerDialog();
            else if (which == 2) showEngineVsEngineDialog();
            else showChess960Dialog();
        });
    }

    private interface OnM3MenuClick {
        void onClick(int index);
    }

    private void showM3MenuDialog(String title, String[] items, OnM3MenuClick onSelect) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(M3Expressive.surfaceContainer());
        bg.setCornerRadius(dp(26));
        bg.setStroke(dp(1), M3Expressive.outlineVariant());
        card.setBackground(bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(10));
        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(M3Expressive.onSurface());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titleTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        header.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(M3Expressive.onSurfaceVariant());
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        close.setPadding(dp(8), dp(2), dp(4), dp(2));
        header.addView(close);
        card.addView(header);

        ScrollView sc = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sc.addView(col);
        card.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dlg = new AlertDialog.Builder(this).setView(card).create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }
        close.setOnClickListener(v -> dlg.dismiss());

        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView row = new TextView(this);
            row.setText(items[i]);
            row.setTextColor(M3Expressive.onSurface());
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackground(M3Expressive.rippleSurface(this, M3Expressive.surfaceLow(),
                    Color.argb(40, 255, 255, 255), 14f));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setOnClickListener(v -> {
                dlg.dismiss();
                onSelect.onClick(idx);
            });
            col.addView(row, rlp);
        }
        dlg.show();
    }

    private void showM3MessageDialog(String title, String message, String neutralLabel, Runnable neutralAction) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(M3Expressive.surfaceContainer());
        bg.setCornerRadius(dp(26));
        bg.setStroke(dp(1), M3Expressive.outlineVariant());
        card.setBackground(bg);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(M3Expressive.onSurface());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titleTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        titleTv.setPadding(0, 0, 0, dp(10));
        card.addView(titleTv);

        ScrollView sc = new ScrollView(this);
        TextView msgTv = new TextView(this);
        msgTv.setText(message);
        msgTv.setTextColor(M3Expressive.onSurfaceVariant());
        msgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sc.addView(msgTv);
        card.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);
        btnRow.setPadding(0, dp(12), 0, 0);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(card).create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }

        if (neutralLabel != null && neutralAction != null) {
            TextView nBtn = makeSmallPill(neutralLabel, M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> {
                dlg.dismiss();
                neutralAction.run();
            });
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.rightMargin = dp(8);
            btnRow.addView(nBtn, nlp);
        }
        TextView okBtn = makeSmallPill("OK", M3Expressive.primary(), M3Expressive.onPrimary(), v -> dlg.dismiss());
        okBtn.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        btnRow.addView(okBtn);
        card.addView(btnRow);
        dlg.show();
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
        if (this.retryActive && this.retryMistakes != null && this.retryIdx < this.retryMistakes.size()) {
            handleMistakeRetryMove(move);
            return;
        }
        char movingPiece = this.game.getPiece(move.fromRow, move.fromCol);
        boolean wasCapture = this.game.getPiece(move.toRow, move.toCol) != '.' || move.isEnPassant;
        if (this.game.makeMove(move)) {
            this.playedUci.add(move.toUci());
            this.forwardUci.clear();
            if (this.boardView != null) {
                this.boardView.animateMove(move.fromRow, move.fromCol, move.toRow, move.toCol, movingPiece);
            }
            playMoveSound(wasCapture);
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
        if (this.reviewUiState == REVIEW_RUNNING) return;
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
        updateMoveBadgeAndWhyBlunder();
        renderGameReviewBar();
    }

    private void updatePlayerLabels() {
        int bal = this.game.getMaterialBalance();
        boolean wTurn = this.game.isWhiteTurn();
        String wName = this.game.getHeaderWhite();
        String bName = this.game.getHeaderBlack();
        String wElo = this.game.getHeaderWhiteElo();
        String bElo = this.game.getHeaderBlackElo();
        String res = this.game.getHeaderResult();

        StringBuilder wSb = new StringBuilder(wTurn ? "● " : "○ ").append(wName);
        if (wElo != null && !wElo.isEmpty() && !"?".equals(wElo)) wSb.append(" (").append(wElo).append(")");
        if ("1-0".equals(res)) wSb.append("  🏆");
        if (bal > 0) wSb.append("  +").append(bal);

        StringBuilder bSb = new StringBuilder(!wTurn ? "● " : "○ ").append(bName);
        if (bElo != null && !bElo.isEmpty() && !"?".equals(bElo)) bSb.append(" (").append(bElo).append(")");
        if ("0-1".equals(res)) bSb.append("  🏆");
        if (bal < 0) bSb.append("  +").append(-bal);

        String wLabel = wSb.toString();
        String bLabel = bSb.toString();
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
        List<String> sans = this.game.getSanHistory();
        if (sans.isEmpty()) {
            this.moveStripContainer.removeAllViews();
            this.renderedStripPlies = 0;
            this.lastMovePill = null;
            TextView empty = new TextView(this);
            empty.setText(this.game.getGameStatusText());
            empty.setTextColor(M3Expressive.onSurfaceVariant());
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            this.moveStripContainer.addView(empty);
            return;
        }
        int startIdx;
        if (this.renderedStripPlies > 0 && sans.size() >= this.renderedStripPlies
                && this.moveStripContainer.getChildCount() > 0) {
            if (sans.size() == this.renderedStripPlies) {
                return;
            }
            if (this.lastMovePill != null) {
                this.lastMovePill.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
                this.lastMovePill.setTextColor(M3Expressive.onSurface());
                this.lastMovePill.setBackground(null);
            }
            startIdx = this.renderedStripPlies;
        } else {
            this.moveStripContainer.removeAllViews();
            this.renderedStripPlies = 0;
            this.lastMovePill = null;
            startIdx = 0;
        }
        for (int i = startIdx; i < sans.size(); i++) {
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
                this.lastMovePill = pill;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(5);
            this.moveStripContainer.addView(pill, lp);
        }
        this.renderedStripPlies = sans.size();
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
        StockfishEngine.AnalysisLine first = this.pvLines[0];
        if (first != null && (first.depth > 0 || first.nodes > 0)) {
            TextView meta = new TextView(this);
            String npsStr = first.nps > 0 ? String.format(Locale.US, " · %.1fk nps", first.nps / 1000.0) : "";
            String nodesStr = first.nodes > 0 ? String.format(Locale.US, " · %.1fk nodes", first.nodes / 1000.0) : "";
            meta.setText(engine.getEngineName() + " · d" + first.depth + nodesStr + npsStr);
            meta.setTextColor(M3Expressive.onSurfaceVariant());
            meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            meta.setPadding(0, 0, 0, dp(2));
            this.pvContainer.addView(meta);
        }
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
        List<String> optList = new ArrayList<>();
        optList.add("New Game (Reset)");
        optList.add("Load FEN / PGN");
        optList.add("Copy FEN");
        optList.add("Copy / Share PGN");
        optList.add("Game Report (Analyze All Moves)");
        optList.add("Save Position to Library");
        optList.add("Position Library (FEN)");
        optList.add("Screen Vision (Live Capture)");
        optList.add("Photo / Camera Board Scan");
        optList.add("Annotation Mode: " + (boardView.isAnnotationMode() ? "ON (Tap to exit)" : "OFF"));
        optList.add("Annotation Color (Green / Red / Blue / Yellow)");
        optList.add("Undo Last Annotation");
        optList.add("Clear Board Annotations");
        optList.add("Save Current Line to Opening Book");
        if (appMode == MODE_PLAY_BOT) {
            if (assistHints) optList.add("Get Move Hint");
            optList.add("Resign vs Bot");
            optList.add("Offer Draw");
        }
        if (eveRunning) {
            optList.add(evePaused ? "Resume Engine Match" : "Pause Engine Match");
            optList.add("Stop Engine Match");
        }
        optList.add("Engine & Board Settings");
        String[] opts = optList.toArray(new String[0]);
        showM3MenuDialog("Board & Analysis Options", opts, which -> {
                    String sel = opts[which];
                    if (sel.equals("Position Library (FEN)")) {
                        showPositionLibraryDialog();
                        return;
                    } else if (sel.equals("Screen Vision (Live Capture)")) {
                        startScreenVision();
                        return;
                    } else if (sel.equals("Photo / Camera Board Scan")) {
                        showPhotoRecognitionDialog();
                        return;
                    }
                    if (sel.startsWith("New Game")) {
                        retryActive = false;
                        eveRunning = false;
                        game.reset();
                        engine.setChess960(false);
                        playedUci.clear();
                        forwardUci.clear();
                        evalBarView.reset();
                        evalGraphView.setEvals(null);
                        setAppMode(MODE_ANALYSIS, 0);
                        triggerAnalysisIfActive();
                    } else if (sel.startsWith("Load FEN")) {
                        showLoadFenPgnDialog();
                    } else if (sel.equals("Copy FEN")) {
                        copyText("FEN", game.getFen());
                    } else if (sel.startsWith("Copy / Share")) {
                        sharePgn(game.toPgn("Chess Vision SF19", "White", "Black"));
                    } else if (sel.startsWith("Game Report")) {
                        runGameReport();
                    } else if (sel.startsWith("Save Position")) {
                        showSavePositionDialog();
                    } else if (sel.startsWith("Annotation Mode")) {
                        boardView.setAnnotationMode(!boardView.isAnnotationMode());
                        Toast.makeText(this, boardView.isAnnotationMode()
                                ? "Annotation Mode ON: tap squares or drag arrows"
                                : "Annotation Mode OFF", Toast.LENGTH_SHORT).show();
                    } else if (sel.startsWith("Annotation Color")) {
                        String[] cols = {"Green", "Red", "Blue", "Yellow"};
                        int[] vals = {ChessBoardView.ANNO_GREEN, ChessBoardView.ANNO_RED,
                                ChessBoardView.ANNO_BLUE, ChessBoardView.ANNO_YELLOW};
                        new AlertDialog.Builder(this).setTitle("Annotation Color")
                                .setItems(cols, (dd, cIdx) -> {
                                    boardView.setAnnotationColor(vals[cIdx]);
                                    boardView.setAnnotationMode(true);
                                }).show();
                    } else if (sel.equals("Undo Last Annotation")) {
                        boardView.undoAnnotation();
                    } else if (sel.equals("Clear Board Annotations")) {
                        boardView.clearAnnotations();
                    } else if (sel.startsWith("Save Current Line")) {
                        showSaveCustomOpeningDialog();
                    } else if (sel.equals("Get Move Hint")) {
                        showMoveHint();
                    } else if (sel.equals("Resign vs Bot")) {
                        BotManager.recordMatch(prefs, activeBot, playAsWhite, playAsWhite ? "0-1" : "1-0", playedUci.size());
                        setAppMode(MODE_ANALYSIS, 0);
                        Toast.makeText(this, "You resigned.", Toast.LENGTH_SHORT).show();
                    } else if (sel.equals("Offer Draw")) {
                        StockfishEngine.AnalysisLine l = pvLines[0];
                        int cp = (l != null && l.scoreCp != null) ? l.scoreCp : 0;
                        boolean botAccepts = playAsWhite ? cp >= -30 : cp <= 30;
                        if (botAccepts) {
                            BotManager.recordMatch(prefs, activeBot, playAsWhite, "1/2-1/2", playedUci.size());
                            setAppMode(MODE_ANALYSIS, 0);
                            Toast.makeText(this, activeBot.name + " accepted the draw!", Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(this, activeBot.name + " declined the draw.", Toast.LENGTH_SHORT).show();
                        }
                    } else if (sel.equals("Pause Engine Match") || sel.equals("Resume Engine Match")) {
                        evePaused = !evePaused;
                        if (!evePaused) triggerEveNextMove();
                    } else if (sel.equals("Stop Engine Match")) {
                        eveRunning = false;
                        evePaused = false;
                        Toast.makeText(this, "Engine match stopped.", Toast.LENGTH_SHORT).show();
                    } else {
                        showSettingsDialog();
                    }
                });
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
                lastReport = rep;
                evalGraphView.setEvals(rep.evalGraphCp);
                StringBuilder details = new StringBuilder();
                details.append(rep.summaryText()).append("\n\nCritical Moments:\n");
                int shown = 0;
                for (GameAnalyzer.MoveReport mr : rep.moves) {
                    if (mr.critical || mr.classification != GameAnalyzer.Classification.BEST) {
                        details.append(mr.whiteMove ? ((mr.ply + 1) / 2 + ". ") : ((mr.ply + 1) / 2 + "... "))
                                .append(mr.playedSan).append(" [").append(mr.classification.label)
                                .append("] · Best: ").append(mr.bestSan).append("\n");
                        if (++shown >= 12) break;
                    }
                }
                AlertDialog.Builder dlg = new AlertDialog.Builder(this)
                        .setTitle("Game Analysis Report")
                        .setMessage(details.toString())
                        .setPositiveButton("Why Blunder?", (dd, w) -> showBlunderExplanationsDialog(rep))
                        .setNeutralButton("Share PGN", (dd, w) -> sharePgn(rep.annotatedPgn));
                if (!rep.getMistakeRetryPositions().isEmpty()) {
                    dlg.setNegativeButton("Retry Mistakes (" + rep.getMistakeRetryPositions().size() + ")",
                            (dd, w) -> startMistakeRetry(rep));
                } else {
                    dlg.setNegativeButton("Close", null);
                }
                dlg.show();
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
                    String[] sides = {"Play as White", "Play as Black", "Random Color"};
                    new AlertDialog.Builder(this)
                            .setTitle(activeBot.name + " (" + activeBot.elo + ")")
                            .setItems(sides, (dd, sideIdx) -> {
                                playAsWhite = (sideIdx == 0) || (sideIdx == 2 && new Random().nextBoolean());
                                game.reset();
                                engine.setChess960(false);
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
        final int accentBlue = M3Expressive.primary();
        final android.app.Dialog dlg = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(M3Expressive.surfaceBase());

        // Top Bar: Title + Search toggle + Close
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(18), dp(12), dp(14), dp(8));

        TextView titleTv = new TextView(this);
        titleTv.setText("Openings / Traps");
        titleTv.setTextColor(M3Expressive.onSurface());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        topBar.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView searchIcon = makeCircleIconBtn("🔍", M3Expressive.surfaceHigh(), accentBlue);
        LinearLayout.LayoutParams silp = new LinearLayout.LayoutParams(dp(36), dp(36));
        silp.rightMargin = dp(8);
        topBar.addView(searchIcon, silp);

        TextView closeBtn = makeCircleIconBtn("✕", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        topBar.addView(closeBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));
        root.addView(topBar);

        // Search input
        EditText search = new EditText(this);
        search.setHint("Search ECO, opening name, or moves…");
        search.setHintTextColor(M3Expressive.onSurfaceVariant());
        search.setTextColor(M3Expressive.onSurface());
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 16f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(16);
        slp.rightMargin = dp(16);
        slp.bottomMargin = dp(8);
        root.addView(search, slp);

        // 3 Tabs: OPENINGS | TRAPS | EXPLORER
        LinearLayout tabsRow = new LinearLayout(this);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setPadding(dp(16), 0, dp(16), 0);
        String[] tabNames = {"OPENINGS", "TRAPS", "EXPLORER"};
        final TextView[] tabViews = new TextView[3];
        final View[] tabLines = new View[3];
        for (int i = 0; i < 3; i++) {
            LinearLayout tabCol = new LinearLayout(this);
            tabCol.setOrientation(LinearLayout.VERTICAL);
            tabCol.setGravity(Gravity.CENTER);
            TextView tv = new TextView(this);
            tv.setText(tabNames[i]);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            tv.setPadding(0, dp(10), 0, dp(8));
            View line = new View(this);
            tabCol.addView(tv);
            tabCol.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2.5f)));
            tabsRow.addView(tabCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tabViews[i] = tv;
            tabLines[i] = line;
        }
        root.addView(tabsRow);

        // All / White / Black filter pill row
        LinearLayout filterWrap = new LinearLayout(this);
        filterWrap.setOrientation(LinearLayout.HORIZONTAL);
        filterWrap.setPadding(dp(4), dp(4), dp(4), dp(4));
        filterWrap.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 22f));
        LinearLayout.LayoutParams fwLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        fwLp.leftMargin = dp(16);
        fwLp.rightMargin = dp(16);
        fwLp.topMargin = dp(8);
        fwLp.bottomMargin = dp(8);
        String[] filterNames = {"All", "White", "Black"};
        final TextView[] filterViews = new TextView[3];
        for (int i = 0; i < 3; i++) {
            TextView fv = new TextView(this);
            fv.setText(filterNames[i]);
            fv.setGravity(Gravity.CENTER);
            fv.setSingleLine(true);
            fv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            fv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            filterWrap.addView(fv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            filterViews[i] = fv;
        }
        root.addView(filterWrap, fwLp);

        ScrollView sc = new ScrollView(this);
        LinearLayout listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        listCol.setPadding(dp(16), dp(4), dp(16), dp(16));
        sc.addView(listCol);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final int[] activeTab = {0};     // 0=Openings, 1=Traps, 2=Explorer
        final int[] activeFilter = {0};  // 0=All, 1=White, 2=Black

        Runnable populate = () -> {
            for (int i = 0; i < 3; i++) {
                boolean tSel = (i == activeTab[0]);
                tabViews[i].setTextColor(tSel ? accentBlue : M3Expressive.onSurfaceVariant());
                tabLines[i].setBackgroundColor(tSel ? accentBlue : Color.TRANSPARENT);

                boolean fSel = (i == activeFilter[0]);
                filterViews[i].setBackground(fSel ? M3Expressive.roundedSurface(this, accentBlue, 18f) : null);
                filterViews[i].setTextColor(fSel ? Color.WHITE : M3Expressive.onSurfaceVariant());
            }
            filterWrap.setVisibility(activeTab[0] == 2 ? View.GONE : View.VISIBLE);
            listCol.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.US);

            if (activeTab[0] == 0) {
                List<ChessDataRepository.OpeningRecord> recs = dataRepo.searchOpenings(q, 120);
                int shown = 0;
                for (ChessDataRepository.OpeningRecord e : recs) {
                    int plies = e.uci.isEmpty() ? 0 : e.uci.split("\\s+").length;
                    boolean isBlackLine = (plies % 2 == 0) && plies > 0;
                    if (activeFilter[0] == 1 && isBlackLine) continue;
                    if (activeFilter[0] == 2 && !isBlackLine) continue;

                    listCol.addView(buildCleanOpeningRow(
                            isBlackLine ? 'p' : 'P',
                            e.eco + ": " + e.name,
                            e.pgn,
                            v -> {
                                game.reset();
                                playedUci.clear();
                                forwardUci.clear();
                                if (!e.uci.isEmpty()) {
                                    for (String u : e.uci.split("\\s+")) {
                                        if (game.makeUciMove(u)) playedUci.add(u);
                                    }
                                }
                                dlg.dismiss();
                                setAppMode(MODE_ANALYSIS, 0);
                                triggerAnalysisIfActive();
                            }));
                    shown++;
                }
                if (shown == 0) {
                    TextView empty = new TextView(this);
                    empty.setText("No matching openings.");
                    empty.setTextColor(M3Expressive.onSurfaceVariant());
                    empty.setPadding(dp(8), dp(16), dp(8), dp(16));
                    listCol.addView(empty);
                }
            } else if (activeTab[0] == 1) {
                List<ChessDataRepository.TrapRecord> traps = dataRepo.getAllTraps();
                int shown = 0;
                for (ChessDataRepository.TrapRecord t : traps) {
                    if (!q.isEmpty() && !t.name.toLowerCase(Locale.US).contains(q)
                            && !t.eco.toLowerCase(Locale.US).contains(q)
                            && !t.movesSan.toLowerCase(Locale.US).contains(q)) continue;
                    boolean isBlackTrap = "Black".equalsIgnoreCase(t.sideToMove);
                    if (activeFilter[0] == 1 && isBlackTrap) continue;
                    if (activeFilter[0] == 2 && !isBlackTrap) continue;

                    String tag = t.isForcedMate ? "Checkmate Pattern" : "Trap Setup";
                    listCol.addView(buildCleanOpeningRow(
                            isBlackTrap ? 'n' : 'N',
                            t.eco + ": " + t.name + " · " + tag,
                            t.movesSan,
                            v -> {
                                dlg.dismiss();
                                game.reset();
                                playedUci.clear();
                                forwardUci.clear();
                                for (String u : t.movesUci.split("\\s+")) {
                                    if (!u.isEmpty() && game.makeUciMove(u)) playedUci.add(u);
                                }
                                setAppMode(MODE_ANALYSIS, 0);
                                triggerAnalysisIfActive();
                                Toast.makeText(this, t.note, Toast.LENGTH_LONG).show();
                            }));
                    shown++;
                }
                if (shown == 0) {
                    TextView empty = new TextView(this);
                    empty.setText("No matching traps.");
                    empty.setTextColor(M3Expressive.onSurfaceVariant());
                    empty.setPadding(dp(8), dp(16), dp(8), dp(16));
                    listCol.addView(empty);
                }
            } else {
                // Explorer tab: current position match + continuations + Save Custom Line
                ChessDataRepository.OpeningRecord match = dataRepo.lookupOpeningByFen(game.getFen());
                String curTitle = match != null ? (match.eco + ": " + match.name) : OpeningsBook.identify(playedUci);
                LinearLayout curCard = new LinearLayout(this);
                curCard.setOrientation(LinearLayout.VERTICAL);
                curCard.setPadding(dp(14), dp(12), dp(14), dp(12));
                curCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                        this, M3Expressive.surfaceContainer(), accentBlue, 1f, 18f));
                TextView ct = new TextView(this);
                ct.setText("Current Position");
                ct.setTextColor(accentBlue);
                ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                ct.setTypeface(Typeface.DEFAULT_BOLD);
                curCard.addView(ct);
                TextView cn = new TextView(this);
                cn.setText(curTitle);
                cn.setTextColor(M3Expressive.onSurface());
                cn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                cn.setTypeface(Typeface.DEFAULT_BOLD);
                cn.setPadding(0, dp(4), 0, dp(8));
                curCard.addView(cn);
                TextView saveLineBtn = makeSmallPill("Save Current Line to Book", accentBlue, Color.WHITE, v -> {
                    dlg.dismiss();
                    showSaveCustomOpeningDialog();
                });
                saveLineBtn.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                curCard.addView(saveLineBtn);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.bottomMargin = dp(12);
                listCol.addView(curCard, clp);

                List<String> conts = OpeningsBook.getContinuations(playedUci, prefs);
                for (String uci : conts) {
                    String san = game.uciToSan(uci);
                    listCol.addView(buildCleanOpeningRow(
                            game.isWhiteTurn() ? 'P' : 'p',
                            san,
                            "Popular book continuation",
                            v -> {
                                if (game.makeUciMove(uci)) {
                                    playedUci.add(uci);
                                    forwardUci.clear();
                                    dlg.dismiss();
                                    setAppMode(MODE_ANALYSIS, 0);
                                    triggerAnalysisIfActive();
                                }
                            }));
                }
            }
        };

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            tabViews[i].setOnClickListener(v -> { activeTab[0] = idx; populate.run(); });
            filterViews[i].setOnClickListener(v -> { activeFilter[0] = idx; populate.run(); });
        }
        searchIcon.setOnClickListener(v -> {
            search.setVisibility(search.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            if (search.getVisibility() == View.VISIBLE) search.requestFocus();
        });
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { populate.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });

        dlg.setContentView(root);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dlg.getWindow().setStatusBarColor(M3Expressive.surfaceBase());
            dlg.getWindow().setNavigationBarColor(M3Expressive.surfaceBase());
        }
        populate.run();
        dlg.show();
    }

    private LinearLayout buildCleanOpeningRow(char pieceChar, String title, String moves, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(M3Expressive.rippleSurface(this, M3Expressive.surfaceLow(),
                Color.argb(40, 255, 255, 255), 14f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(6);
        row.setLayoutParams(rlp);
        row.setOnClickListener(onClick);

        PieceIconView icon = new PieceIconView(this, pieceChar);
        icon.setPieceStyle(this.pieceStyle);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(34), dp(34));
        ilp.rightMargin = dp(12);
        row.addView(icon, ilp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(M3Expressive.onSurface());
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTitle.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        textCol.addView(tvTitle);

        TextView tvMoves = new TextView(this);
        tvMoves.setText(moves);
        tvMoves.setTextColor(M3Expressive.onSurfaceVariant());
        tvMoves.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        textCol.addView(tvMoves);

        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private void showTrapTrainerDialog() {
        List<ChessDataRepository.TrapRecord> traps = dataRepo.getAllTraps();
        if (traps.isEmpty()) {
            Toast.makeText(this, "No traps loaded.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[traps.size()];
        for (int i = 0; i < traps.size(); i++) {
            ChessDataRepository.TrapRecord t = traps.get(i);
            String kind = t.isForcedMate ? "Checkmate Pattern" : "Trap Setup (Not Forced Win)";
            labels[i] = t.id + " [" + t.eco + "] " + t.name + "\n" + t.sideToMove + " · " + kind;
        }
        new AlertDialog.Builder(this)
                .setTitle("Opening Trap Trainer")
                .setItems(labels, (d, idx) -> {
                    ChessDataRepository.TrapRecord t = traps.get(idx);
                    String kindDesc = t.isForcedMate
                            ? "Type: Checkmate Pattern (verified legal checkmate)"
                            : "Type: Trap Setup — NOT a guaranteed forced win; verify best continuation with Stockfish.";
                    new AlertDialog.Builder(this)
                            .setTitle(t.name + " (" + t.eco + ")")
                            .setMessage("Side to move: " + t.sideToMove + "\n" + kindDesc + "\n\nMoves: " + t.movesSan
                                    + "\n\nHint / Note: " + t.note + "\n\nDerived FEN:\n" + t.finalFen)
                            .setPositiveButton("Load & Verify with Engine", (dd, w) -> {
                                game.reset();
                                playedUci.clear();
                                forwardUci.clear();
                                for (String u : t.movesUci.split("\\s+")) {
                                    if (!u.isEmpty() && game.makeUciMove(u)) playedUci.add(u);
                                }
                                setAppMode(MODE_ANALYSIS, 0);
                                triggerAnalysisIfActive();
                                bgExecutor.execute(() -> {
                                    StockfishEngine.AnalysisLine line = engine.evaluatePositionSync(game.getFen(), 10, 400);
                                    if (line != null && line.bestMoveUci != null) {
                                        String san = game.uciToSan(line.bestMoveUci);
                                        uiHandler.post(() -> Toast.makeText(this,
                                                "Engine-verified continuation: " + san, Toast.LENGTH_LONG).show());
                                    }
                                });
                            })
                            .setNeutralButton("Copy FEN", (dd, w) -> copyText("Trap FEN", t.finalFen))
                            .setNegativeButton("Back", (dd, w) -> showTrapTrainerDialog())
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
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
                                setAppMode(MODE_PUZZLE, 1);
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
        if (resultCode != RESULT_OK) return;
        if (requestCode == REQ_CAPTURE && data != null) {
            Intent svc = new Intent(this, ScreenCaptureService.class);
            svc.putExtra("code", resultCode);
            svc.putExtra("data", data);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
            Toast.makeText(this, "Screen Vision overlay started", Toast.LENGTH_SHORT).show();
        } else if (requestCode == REQ_IMAGE_PICK && data != null && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData())) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) recognizeBitmapIntoEditor(bmp, "Screenshot");
            } catch (Exception e) {
                Toast.makeText(this, "Image error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQ_CAMERA && data != null && data.getExtras() != null) {
            Object extra = data.getExtras().get("data");
            if (extra instanceof Bitmap) {
                recognizeBitmapIntoEditor((Bitmap) extra, "Camera Photo");
            }
        } else if (requestCode == REQ_CUSTOM_ENGINE && data != null && data.getData() != null) {
            Uri uri = data.getData();
            bgExecutor.execute(() -> {
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    EngineManager.EngineProfile p = engineManager.importCustomBinary("Custom UCI", is);
                    engineManager.setActiveEngine(p.id);
                    uiHandler.post(() -> {
                        engine.setCustomBinaryPath(p.binaryPath);
                        engine.restart();
                        Toast.makeText(this, "Imported UCI engine: " + p.name, Toast.LENGTH_SHORT).show();
                    });
                } catch (Exception e) {
                    uiHandler.post(() -> Toast.makeText(this, "Engine import failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            });
        } else if (requestCode == REQ_BACKUP_RESTORE && data != null && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData())) {
                String json = readAllStream(is);
                String summary = BackupManager.validateBackup(json);
                new AlertDialog.Builder(this)
                        .setTitle("Confirm Restore")
                        .setMessage(summary + "\n\nOverwrite current saved data?")
                        .setPositiveButton("Restore", (d, w) -> {
                            try {
                                BackupManager.restoreBackupJson(this, json);
                                loadPreferences();
                                buildUi();
                                refreshAllUi();
                                Toast.makeText(this, "Backup restored!", Toast.LENGTH_SHORT).show();
                            } catch (Exception e) {
                                Toast.makeText(this, "Restore error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            } catch (Exception e) {
                Toast.makeText(this, "Invalid backup: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_IMPORT_PGN_ARCHIVE && data != null && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData())) {
                String pgn = readAllStream(is);
                bgExecutor.execute(() -> {
                    ChessDataRepository.ImportStats st = dataRepo.importPgnIntoArchive(pgn);
                    uiHandler.post(() -> Toast.makeText(this,
                            "Imported: " + st.imported + ", Duplicates skipped: " + st.duplicates,
                            Toast.LENGTH_LONG).show());
                });
            } catch (Exception e) {
                Toast.makeText(this, "PGN import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_IMPORT_MUSIC && data != null && data.getData() != null) {
            Uri uri = data.getData();
            String displayName = getFileDisplayName(uri);
            bgExecutor.execute(() -> {
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    if (is == null) {
                        throw new java.io.IOException("Could not open selected audio file");
                    }
                    BackgroundMusicManager.MusicTrack added = bgmManager.importTrack(displayName, is);
                    uiHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        bgmManager.selectTrack(added.id);
                        Toast.makeText(this, "Imported & playing: " + added.name, Toast.LENGTH_SHORT).show();
                        showMusicLibraryDialog();
                    });
                } catch (Exception e) {
                    uiHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(this, "Music import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                }
            });
        } else if (requestCode == REQ_ANALYZE_PGN_FILE && data != null && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData())) {
                String pgn = readAllStream(is);
                if (pgn != null && !pgn.trim().isEmpty() && loadPgnOrFen(pgn)) {
                    enterGameReviewSetup();
                } else {
                    Toast.makeText(this, "Could not parse selected PGN file", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "PGN file error: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    // ==================== ANALYZE GAME (M3 EXPRESSIVE POP-UP) ====================

    private void analysisGame() {
        final int accentBlue = Color.parseColor("#4C8DF6");
        final int accentBlueContainer = Color.parseColor("#1B2D4B");
        final int onAccentBlue = Color.parseColor("#FFFFFF");

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(16));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(M3Expressive.surfaceContainer());
        cardBg.setCornerRadius(dp(28));
        cardBg.setStroke(dp(1), M3Expressive.outlineVariant());
        card.setBackground(cardBg);

        // 1. Header: icon badge + title/subtitle + X close
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(16));

        TextView iconBadge = new TextView(this);
        iconBadge.setText("📈");
        iconBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        iconBadge.setGravity(Gravity.CENTER);
        iconBadge.setBackground(M3Expressive.roundedSurface(this, accentBlueContainer, 14f));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        iconLp.rightMargin = dp(12);
        header.addView(iconBadge, iconLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText("Analyze Game");
        titleTv.setTextColor(M3Expressive.onSurface());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        titleTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        titleCol.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText("Import a game to review it move by move");
        subTv.setTextColor(M3Expressive.onSurfaceVariant());
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        titleCol.addView(subTv);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setTextColor(M3Expressive.onSurfaceVariant());
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setPadding(dp(8), dp(4), dp(4), dp(4));
        header.addView(closeBtn);
        card.addView(header);

        // 2. Segmented Pill Toggle: PGN | Lichess Games
        LinearLayout segWrap = new LinearLayout(this);
        segWrap.setOrientation(LinearLayout.HORIZONTAL);
        segWrap.setPadding(dp(4), dp(4), dp(4), dp(4));
        segWrap.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceHigh(), 24f));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        segLp.bottomMargin = dp(14);
        segWrap.setLayoutParams(segLp);

        TextView tabPgn = new TextView(this);
        tabPgn.setText("PGN");
        tabPgn.setGravity(Gravity.CENTER);
        tabPgn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tabPgn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        TextView tabLichess = new TextView(this);
        tabLichess.setText("Lichess Games");
        tabLichess.setGravity(Gravity.CENTER);
        tabLichess.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tabLichess.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        segWrap.addView(tabPgn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        segWrap.addView(tabLichess, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        card.addView(segWrap);

        // 3A. PGN Tab Container
        LinearLayout pgnPanel = new LinearLayout(this);
        pgnPanel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout pgnBox = new LinearLayout(this);
        pgnBox.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setColor(M3Expressive.surfaceLow());
        boxBg.setCornerRadius(dp(20));
        boxBg.setStroke(dp(1), M3Expressive.outlineVariant());
        pgnBox.setBackground(boxBg);

        EditText pgnInput = new EditText(this);
        pgnInput.setHint("Paste or type PGN moves here...");
        pgnInput.setHintTextColor(M3Expressive.onSurfaceVariant());
        pgnInput.setTextColor(M3Expressive.onSurface());
        pgnInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        pgnInput.setBackgroundColor(Color.TRANSPARENT);
        pgnInput.setGravity(Gravity.TOP | Gravity.START);
        pgnInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        pgnInput.setMinLines(4);
        pgnInput.setMaxLines(6);
        pgnInput.setPadding(dp(14), dp(14), dp(14), dp(14));
        pgnBox.addView(pgnInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View d1 = new View(this);
        d1.setBackgroundColor(M3Expressive.outlineVariant());
        pgnBox.addView(d1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout pasteRow = buildAnalyzeOptionRow("📋", "Paste copied PGN", accentBlue);
        pgnBox.addView(pasteRow);

        View d2 = new View(this);
        d2.setBackgroundColor(M3Expressive.outlineVariant());
        pgnBox.addView(d2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout fileRow = buildAnalyzeOptionRow("📄", "Choose PGN File", accentBlue);
        pgnBox.addView(fileRow);

        LinearLayout.LayoutParams pgnBoxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pgnBoxLp.bottomMargin = dp(14);
        pgnPanel.addView(pgnBox, pgnBoxLp);

        TextView loadPgnBtn = new TextView(this);
        loadPgnBtn.setText("Load PGN");
        loadPgnBtn.setTextColor(onAccentBlue);
        loadPgnBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        loadPgnBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        loadPgnBtn.setGravity(Gravity.CENTER);
        loadPgnBtn.setBackground(M3Expressive.rippleSurface(this, accentBlue, Color.argb(60, 255, 255, 255), 26f));
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        ctaLp.bottomMargin = dp(10);
        pgnPanel.addView(loadPgnBtn, ctaLp);

        card.addView(pgnPanel);

        // 3B. Lichess Games Tab Container
        LinearLayout lichessPanel = new LinearLayout(this);
        lichessPanel.setOrientation(LinearLayout.VERTICAL);
        lichessPanel.setVisibility(View.GONE);

        EditText lichessUserInp = new EditText(this);
        lichessUserInp.setHint("Enter Lichess username...");
        lichessUserInp.setHintTextColor(M3Expressive.onSurfaceVariant());
        lichessUserInp.setTextColor(M3Expressive.onSurface());
        lichessUserInp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        lichessUserInp.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable inpBg = new GradientDrawable();
        inpBg.setColor(M3Expressive.surfaceLow());
        inpBg.setCornerRadius(dp(16));
        inpBg.setStroke(dp(1), M3Expressive.outlineVariant());
        lichessUserInp.setBackground(inpBg);
        List<String> savedLichess = ChessComClient.getSavedUsernames(this, false);
        if (!savedLichess.isEmpty()) lichessUserInp.setText(savedLichess.get(0));
        LinearLayout.LayoutParams luLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        luLp.bottomMargin = dp(12);
        lichessPanel.addView(lichessUserInp, luLp);

        TextView fetchLichessBtn = new TextView(this);
        fetchLichessBtn.setText("Fetch Lichess Games");
        fetchLichessBtn.setTextColor(onAccentBlue);
        fetchLichessBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        fetchLichessBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        fetchLichessBtn.setGravity(Gravity.CENTER);
        fetchLichessBtn.setBackground(M3Expressive.rippleSurface(this, accentBlue, Color.argb(60, 255, 255, 255), 26f));
        LinearLayout.LayoutParams flLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        flLp.bottomMargin = dp(10);
        lichessPanel.addView(fetchLichessBtn, flLp);
        card.addView(lichessPanel);

        // 4. Secondary Outlined Button: Load from recent games >
        LinearLayout recentBtn = new LinearLayout(this);
        recentBtn.setOrientation(LinearLayout.HORIZONTAL);
        recentBtn.setGravity(Gravity.CENTER_VERTICAL);
        recentBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable recBg = new GradientDrawable();
        recBg.setColor(M3Expressive.surfaceLow());
        recBg.setCornerRadius(dp(22));
        recBg.setStroke(dp(1), M3Expressive.outlineVariant());
        recentBtn.setBackground(recBg);

        TextView recIcon = new TextView(this);
        recIcon.setText("🕒");
        recIcon.setTextColor(accentBlue);
        recIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        recIcon.setPadding(0, 0, dp(10), 0);
        recentBtn.addView(recIcon);

        TextView recText = new TextView(this);
        recText.setText("Load from recent games");
        recText.setTextColor(M3Expressive.onSurface());
        recText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        recText.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        recentBtn.addView(recText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView recChevron = new TextView(this);
        recChevron.setText("›");
        recChevron.setTextColor(M3Expressive.onSurfaceVariant());
        recChevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        recentBtn.addView(recChevron);

        LinearLayout.LayoutParams recLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        recLp.bottomMargin = dp(14);
        card.addView(recentBtn, recLp);

        // 5. Footer: Load game from Chess.com or Lichess app
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER);
        TextView f1 = new TextView(this);
        f1.setText("Load game from ");
        f1.setTextColor(M3Expressive.onSurfaceVariant());
        f1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        TextView fChessCom = new TextView(this);
        fChessCom.setText("Chess.com");
        fChessCom.setTextColor(accentBlue);
        fChessCom.setTypeface(Typeface.DEFAULT_BOLD);
        fChessCom.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        TextView f2 = new TextView(this);
        f2.setText(" or ");
        f2.setTextColor(M3Expressive.onSurfaceVariant());
        f2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        TextView fLichess = new TextView(this);
        fLichess.setText("Lichess");
        fLichess.setTextColor(accentBlue);
        fLichess.setTypeface(Typeface.DEFAULT_BOLD);
        fLichess.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        TextView f3 = new TextView(this);
        f3.setText(" app");
        f3.setTextColor(M3Expressive.onSurfaceVariant());
        f3.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footer.addView(f1);
        footer.addView(fChessCom);
        footer.addView(f2);
        footer.addView(fLichess);
        footer.addView(f3);
        card.addView(footer);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(card)
                .create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }

        Runnable selectPgnTab = () -> {
            pgnPanel.setVisibility(View.VISIBLE);
            lichessPanel.setVisibility(View.GONE);
            tabPgn.setBackground(M3Expressive.roundedSurface(this, accentBlue, 20f));
            tabPgn.setTextColor(onAccentBlue);
            tabLichess.setBackgroundColor(Color.TRANSPARENT);
            tabLichess.setTextColor(M3Expressive.onSurfaceVariant());
        };
        Runnable selectLichessTab = () -> {
            pgnPanel.setVisibility(View.GONE);
            lichessPanel.setVisibility(View.VISIBLE);
            tabLichess.setBackground(M3Expressive.roundedSurface(this, accentBlue, 20f));
            tabLichess.setTextColor(onAccentBlue);
            tabPgn.setBackgroundColor(Color.TRANSPARENT);
            tabPgn.setTextColor(M3Expressive.onSurfaceVariant());
        };
        selectPgnTab.run();

        tabPgn.setOnClickListener(v -> selectPgnTab.run());
        tabLichess.setOnClickListener(v -> selectLichessTab.run());
        closeBtn.setOnClickListener(v -> dlg.dismiss());

        pasteRow.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (clip != null && clip.length() > 0) {
                    pgnInput.setText(clip.toString());
                    Toast.makeText(this, "Pasted PGN from clipboard", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show();
        });

        fileRow.setOnClickListener(v -> {
            dlg.dismiss();
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("*/*");
            startActivityForResult(Intent.createChooser(pick, "Choose PGN File"), REQ_ANALYZE_PGN_FILE);
        });

        loadPgnBtn.setOnClickListener(v -> {
            String raw = pgnInput.getText().toString().trim();
            if (raw.isEmpty()) {
                Toast.makeText(this, "Paste or type PGN moves first", Toast.LENGTH_SHORT).show();
                return;
            }
            loadPgnOrFen(raw, () -> {
                if (dlg.isShowing()) dlg.dismiss();
                enterGameReviewSetup();
            });
        });

        fetchLichessBtn.setOnClickListener(v -> {
            String user = lichessUserInp.getText().toString().trim();
            if (user.isEmpty()) {
                Toast.makeText(this, "Enter a Lichess username", Toast.LENGTH_SHORT).show();
                return;
            }
            ChessComClient.saveUsername(this, false, user);
            dlg.dismiss();
            fetchLichessUser(user);
        });

        recentBtn.setOnClickListener(v -> {
            dlg.dismiss();
            showArchiveDialog();
        });

        fChessCom.setOnClickListener(v -> {
            dlg.dismiss();
            promptSavedUsername(true, this::fetchChessComUser);
        });
        fLichess.setOnClickListener(v -> selectLichessTab.run());

        dlg.show();
    }

    private LinearLayout buildAnalyzeOptionRow(String icon, String label, int iconColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextColor(iconColor);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        ic.setPadding(0, 0, dp(12), 0);
        row.addView(ic);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(M3Expressive.onSurface());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private void enterGameReviewSetup() {
        this.analysisRunning = false;
        if (this.engine != null) this.engine.stopAnalysis();
        if (this.btnPlayPause != null) this.btnPlayPause.setText("▶");
        this.lastReport = null;
        this.reviewUiState = REVIEW_SETUP;
        this.reviewInBackground = false;
        this.reviewProgressPct = 0;
        if (this.boardView != null) this.boardView.clearMoveBadge();
        if (this.reviewBanner != null) this.reviewBanner.setVisibility(View.GONE);
        refreshAllUi();
    }

    private void renderGameReviewBar() {
        if (this.gameReviewBar == null) return;
        if (this.reviewUiState == REVIEW_NONE || this.appMode == MODE_EDITOR) {
            this.gameReviewBar.setVisibility(View.GONE);
            this.renderedReviewBarState = -1;
            this.reviewPctView = null;
            return;
        }
        this.gameReviewBar.setVisibility(View.VISIBLE);
        if (this.reviewUiState == REVIEW_RUNNING && this.renderedReviewBarState == REVIEW_RUNNING && this.reviewPctView != null) {
            this.reviewPctView.setText(this.reviewProgressPct + "%");
            return;
        }
        this.renderedReviewBarState = this.reviewUiState;
        this.reviewPctView = null;
        this.gameReviewBar.removeAllViews();
        final int accentBlue = Color.parseColor("#4C8DF6");

        if (this.reviewUiState == REVIEW_SETUP) {
            this.gameReviewBar.setOrientation(LinearLayout.HORIZONTAL);
            TextView quickBtn = new TextView(this);
            quickBtn.setText("⚡ Quick Report");
            quickBtn.setTextColor(Color.WHITE);
            quickBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            quickBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            quickBtn.setGravity(Gravity.CENTER);
            quickBtn.setSingleLine(true);
            quickBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
            quickBtn.setBackground(M3Expressive.rippleSurface(this, accentBlue, Color.argb(60, 255, 255, 255), 22f));
            quickBtn.setOnClickListener(v -> startLiveGameReview(false));
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            qlp.rightMargin = dp(8);
            this.gameReviewBar.addView(quickBtn, qlp);

            TextView deepBtn = new TextView(this);
            deepBtn.setText("⛶ Deep Report");
            deepBtn.setTextColor(M3Expressive.onSurface());
            deepBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            deepBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            deepBtn.setGravity(Gravity.CENTER);
            deepBtn.setSingleLine(true);
            deepBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
            deepBtn.setBackground(M3Expressive.roundedSurfaceWithStroke(
                    this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 22f));
            deepBtn.setOnClickListener(v -> startLiveGameReview(true));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            dlp.rightMargin = dp(8);
            this.gameReviewBar.addView(deepBtn, dlp);

            TextView gearBtn = makeCircleIconBtn("⚙", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
            gearBtn.setOnClickListener(v -> showGameAnalysisSettingsDialog());
            this.gameReviewBar.addView(gearBtn, new LinearLayout.LayoutParams(dp(42), dp(42)));
        } else if (this.reviewUiState == REVIEW_RUNNING) {
            this.gameReviewBar.setOrientation(LinearLayout.HORIZONTAL);
            TextView pctView = new TextView(this);
            this.reviewPctView = pctView;
            pctView.setText(this.reviewProgressPct + "%");
            pctView.setTextColor(Color.parseColor("#FFD54F"));
            pctView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pctView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            pctView.setGravity(Gravity.CENTER);
            pctView.setBackground(M3Expressive.roundedSurfaceWithStroke(
                    this, M3Expressive.surfaceLow(), Color.parseColor("#FFD54F"), 1.5f, 21f));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(46), dp(42));
            plp.rightMargin = dp(6);
            this.gameReviewBar.addView(pctView, plp);

            TextView pauseBtn = new TextView(this);
            pauseBtn.setText(this.reviewPaused ? "▶ Resume" : "⏸ Pause");
            pauseBtn.setTextColor(Color.WHITE);
            pauseBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pauseBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            pauseBtn.setGravity(Gravity.CENTER);
            pauseBtn.setSingleLine(true);
            pauseBtn.setBackground(M3Expressive.rippleSurface(this,
                    this.reviewPaused ? Color.parseColor("#2E7D32") : M3Expressive.surfaceHigh(),
                    Color.argb(60, 255, 255, 255), 22f));
            pauseBtn.setOnClickListener(v -> {
                this.reviewPaused = !this.reviewPaused;
                if (this.reviewPaused) {
                    if (this.engine != null) this.engine.stopAnalysis();
                    if (this.reviewBannerTextView != null) {
                        this.reviewBannerTextView.setText("Paused at move " + this.reviewCompletedPlies + "/"
                                + this.reviewTotalPlies + " (" + this.reviewProgressPct + "%)");
                    }
                } else {
                    synchronized (this.reviewPauseLock) {
                        this.reviewPauseLock.notifyAll();
                    }
                }
                this.renderedReviewBarState = -1;
                renderGameReviewBar();
            });
            LinearLayout.LayoutParams pslp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            pslp.rightMargin = dp(6);
            this.gameReviewBar.addView(pauseBtn, pslp);

            TextView bgBtn = new TextView(this);
            bgBtn.setText(this.reviewInBackground ? "⏳ BG…" : "⊟ BG");
            bgBtn.setTextColor(Color.WHITE);
            bgBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            bgBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            bgBtn.setGravity(Gravity.CENTER);
            bgBtn.setSingleLine(true);
            bgBtn.setBackground(M3Expressive.rippleSurface(this, accentBlue, Color.argb(60, 255, 255, 255), 22f));
            bgBtn.setOnClickListener(v -> {
                this.reviewInBackground = true;
                this.renderedReviewBarState = -1;
                Toast.makeText(this, "Continuing analysis in background…", Toast.LENGTH_SHORT).show();
                renderGameReviewBar();
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(42), 0.85f);
            blp.rightMargin = dp(6);
            this.gameReviewBar.addView(bgBtn, blp);

            TextView stopBtn = new TextView(this);
            stopBtn.setText("■ Stop");
            stopBtn.setTextColor(M3Expressive.onSurface());
            stopBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            stopBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            stopBtn.setGravity(Gravity.CENTER);
            stopBtn.setSingleLine(true);
            stopBtn.setBackground(M3Expressive.roundedSurfaceWithStroke(
                    this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 22f));
            stopBtn.setOnClickListener(v -> {
                this.reviewCancelRequested = true;
                this.reviewPaused = false;
                synchronized (this.reviewPauseLock) {
                    this.reviewPauseLock.notifyAll();
                }
                this.reviewSessionSeq.incrementAndGet();
                if (this.engine != null) this.engine.setReportActive(false);
                this.reviewUiState = REVIEW_SETUP;
                if (this.reviewBanner != null) this.reviewBanner.setVisibility(View.GONE);
                renderGameReviewBar();
                Toast.makeText(this, "Game analysis cancelled", Toast.LENGTH_SHORT).show();
            });
            this.gameReviewBar.addView(stopBtn, new LinearLayout.LayoutParams(0, dp(42), 0.8f));
        } else if (this.reviewUiState == REVIEW_DONE && this.lastReport != null) {
            this.gameReviewBar.setOrientation(LinearLayout.VERTICAL);

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            topRow.setPadding(0, 0, 0, dp(6));

            TextView accSummary = new TextView(this);
            accSummary.setText(String.format(Locale.US, "W: %.1f%% · B: %.1f%%",
                    lastReport.whiteAccuracy, lastReport.blackAccuracy));
            accSummary.setTextColor(M3Expressive.onSurface());
            accSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            accSummary.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            topRow.addView(accSummary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (!lastReport.getMistakeRetryPositions().isEmpty()) {
                TextView retryBtn = makeSmallPill("↺ Retry", accentBlue, Color.WHITE,
                        v -> startMistakeRetry(lastReport));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.rightMargin = dp(6);
                topRow.addView(retryBtn, rlp);
            }
            TextView fullBtn = makeSmallPill("📋 Full Report", M3Expressive.surfaceHigh(), M3Expressive.primary(),
                    v -> showFullGameReportSheet(lastReport));
            topRow.addView(fullBtn);
            this.gameReviewBar.addView(topRow);

            // Classification counts strip (like Screenshot 6)
            int bestC = 0, excC = 0, goodC = 0, inaccC = 0, misC = 0, blunC = 0, mwC = 0;
            for (GameAnalyzer.MoveReport m : lastReport.moves) {
                switch (m.classification) {
                    case BEST:
                    case FORCED: bestC++; break;
                    case EXCELLENT: excC++; break;
                    case GOOD: goodC++; break;
                    case INACCURACY: inaccC++; break;
                    case MISTAKE: misC++; break;
                    case BLUNDER: blunC++; break;
                    case MISSED_WIN: mwC++; break;
                }
            }
            LinearLayout countsRow = new LinearLayout(this);
            countsRow.setOrientation(LinearLayout.HORIZONTAL);
            countsRow.setGravity(Gravity.CENTER);
            countsRow.addView(makeClassBadge("★", bestC, "#6DD58C"));
            countsRow.addView(makeClassBadge("!", excC, "#4FC3F7"));
            countsRow.addView(makeClassBadge("✓", goodC, "#81C784"));
            countsRow.addView(makeClassBadge("?!", inaccC, "#FFD54F"));
            countsRow.addView(makeClassBadge("?", misC, "#FFB74D"));
            countsRow.addView(makeClassBadge("??", blunC, "#EF5350"));
            countsRow.addView(makeClassBadge("🏆", mwC, "#CE93D8"));
            this.gameReviewBar.addView(countsRow);

            LinearLayout reportBtnsRow = new LinearLayout(this);
            reportBtnsRow.setOrientation(LinearLayout.HORIZONTAL);
            reportBtnsRow.setPadding(0, dp(8), 0, 0);
            TextView quickBtn = new TextView(this);
            quickBtn.setText("⚡ Quick Report");
            quickBtn.setTextColor(Color.WHITE);
            quickBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            quickBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            quickBtn.setGravity(Gravity.CENTER);
            quickBtn.setSingleLine(true);
            quickBtn.setPadding(dp(10), dp(8), dp(10), dp(8));
            quickBtn.setBackground(M3Expressive.rippleSurface(this, accentBlue, Color.argb(60, 255, 255, 255), 20f));
            quickBtn.setOnClickListener(v -> startLiveGameReview(false));
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            qlp.rightMargin = dp(8);
            reportBtnsRow.addView(quickBtn, qlp);

            TextView deepBtn = new TextView(this);
            deepBtn.setText("⛶ Deep Report");
            deepBtn.setTextColor(M3Expressive.onSurface());
            deepBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            deepBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            deepBtn.setGravity(Gravity.CENTER);
            deepBtn.setSingleLine(true);
            deepBtn.setPadding(dp(10), dp(8), dp(10), dp(8));
            deepBtn.setBackground(M3Expressive.roundedSurfaceWithStroke(
                    this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 20f));
            deepBtn.setOnClickListener(v -> startLiveGameReview(true));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            dlp.rightMargin = dp(8);
            reportBtnsRow.addView(deepBtn, dlp);

            TextView gearBtn = makeCircleIconBtn("⚙", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
            gearBtn.setOnClickListener(v -> showGameAnalysisSettingsDialog());
            reportBtnsRow.addView(gearBtn, new LinearLayout.LayoutParams(dp(38), dp(38)));
            this.gameReviewBar.addView(reportBtnsRow);
        }
    }

    private LinearLayout makeClassBadge(String sym, int count, String hex) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        col.setLayoutParams(lp);

        TextView dot = new TextView(this);
        dot.setText(sym);
        dot.setTextColor(Color.WHITE);
        dot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        dot.setTypeface(Typeface.DEFAULT_BOLD);
        dot.setGravity(Gravity.CENTER);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(Color.parseColor(hex));
        dot.setBackground(gd);
        col.addView(dot, new LinearLayout.LayoutParams(dp(24), dp(24)));

        TextView num = new TextView(this);
        num.setText(String.valueOf(count));
        num.setTextColor(M3Expressive.onSurface());
        num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        num.setGravity(Gravity.CENTER);
        col.addView(num);
        return col;
    }

    private void saveGameAnalysisSettings() {
        this.prefs.edit()
                .putBoolean(KEY_QUICK_USE_TIME, this.quickUseTime)
                .putInt(KEY_QUICK_DEPTH, this.quickDepth)
                .putInt(KEY_QUICK_TIME_MS, this.quickTimeMs)
                .putBoolean(KEY_DEEP_USE_TIME, this.deepUseTime)
                .putInt(KEY_DEEP_DEPTH, this.deepDepth)
                .putInt(KEY_DEEP_TIME_MS, this.deepTimeMs)
                .putInt(KEY_DEEP_LINES, this.deepEngineLines)
                .putBoolean(KEY_SMART_ANALYSIS, this.smartAnalysis)
                .apply();
        this.lastReport = null;
        for (int i = 0; i < 3; i++) this.pvLines[i] = null;
        if (this.analysisRunning && this.engine != null) {
            triggerAnalysisIfActive();
        }
    }

    private static String formatSecondsValue(int ms) {
        double sec = ms / 1000.0;
        if (Math.abs(sec - Math.rint(sec)) < 0.001) {
            return String.format(Locale.US, "%.0fs", sec);
        }
        String s = String.format(Locale.US, "%.2f", sec).replaceAll("0+$", "").replaceAll("\\.$", "");
        return s + "s";
    }

    private void showGameAnalysisSettingsDialog() {
        final int accentBlue = Color.parseColor("#4C8DF6");
        final int accentBlueContainer = Color.parseColor("#1B2D4B");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setColor(M3Expressive.surfaceContainer());
        rootBg.setCornerRadius(dp(28));
        rootBg.setStroke(dp(1), M3Expressive.outlineVariant());
        root.setBackground(rootBg);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(14));

        TextView iconBadge = new TextView(this);
        iconBadge.setText("⚙");
        iconBadge.setTextColor(accentBlue);
        iconBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        iconBadge.setGravity(Gravity.CENTER);
        iconBadge.setBackground(M3Expressive.roundedSurface(this, accentBlueContainer, 12f));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        iconLp.rightMargin = dp(12);
        header.addView(iconBadge, iconLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Game Analysis Settings");
        title.setTextColor(M3Expressive.onSurface());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        titleCol.addView(title);
        TextView subTitle = new TextView(this);
        subTitle.setText("Choose how deeply your games are analyzed");
        subTitle.setTextColor(M3Expressive.onSurfaceVariant());
        subTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        titleCol.addView(subTitle);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(M3Expressive.onSurfaceVariant());
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        close.setPadding(dp(8), dp(4), dp(4), dp(4));
        header.addView(close);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout cardsCol = new LinearLayout(this);
        cardsCol.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(cardsCol);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 1. Quick Report card
        LinearLayout quickCard = new LinearLayout(this);
        quickCard.setOrientation(LinearLayout.VERTICAL);
        quickCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        quickCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 20f));

        TextView qt = new TextView(this);
        qt.setText("⚡ Quick Report");
        qt.setTextColor(M3Expressive.onSurface());
        qt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        qt.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        quickCard.addView(qt);

        TextView qs = new TextView(this);
        qs.setText("Fast, reliably spots big mistakes");
        qs.setTextColor(M3Expressive.onSurfaceVariant());
        qs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        qs.setPadding(0, dp(2), 0, dp(10));
        quickCard.addView(qs);

        LinearLayout qSeg = new LinearLayout(this);
        qSeg.setOrientation(LinearLayout.HORIZONTAL);
        qSeg.setPadding(dp(3), dp(3), dp(3), dp(3));
        qSeg.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceHigh(), 22f));
        TextView qTimeSeg = makeSegOption("Time");
        TextView qDepthSeg = makeSegOption("Depth");
        qSeg.addView(qTimeSeg, new LinearLayout.LayoutParams(0, dp(36), 1f));
        qSeg.addView(qDepthSeg, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams qSegLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qSegLp.bottomMargin = dp(10);
        quickCard.addView(qSeg, qSegLp);

        TextView[] qValRefs = new TextView[2];
        LinearLayout qValRow = buildSettingValueRow(qValRefs);
        quickCard.addView(qValRow);

        LinearLayout.LayoutParams qclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qclp.bottomMargin = dp(12);
        cardsCol.addView(quickCard, qclp);

        // 2. Deep Report card
        LinearLayout deepCard = new LinearLayout(this);
        deepCard.setOrientation(LinearLayout.VERTICAL);
        deepCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        deepCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 20f));

        TextView dt = new TextView(this);
        dt.setText("⛶ Deep Report");
        dt.setTextColor(M3Expressive.onSurface());
        dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        dt.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        deepCard.addView(dt);

        TextView ds = new TextView(this);
        ds.setText("Slower, also catches small mistakes");
        ds.setTextColor(M3Expressive.onSurfaceVariant());
        ds.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ds.setPadding(0, dp(2), 0, dp(10));
        deepCard.addView(ds);

        LinearLayout dSeg = new LinearLayout(this);
        dSeg.setOrientation(LinearLayout.HORIZONTAL);
        dSeg.setPadding(dp(3), dp(3), dp(3), dp(3));
        dSeg.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceHigh(), 22f));
        TextView dTimeSeg = makeSegOption("Time");
        TextView dDepthSeg = makeSegOption("Depth");
        dSeg.addView(dTimeSeg, new LinearLayout.LayoutParams(0, dp(36), 1f));
        dSeg.addView(dDepthSeg, new LinearLayout.LayoutParams(0, dp(36), 1f));
        LinearLayout.LayoutParams dSegLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dSegLp.bottomMargin = dp(10);
        deepCard.addView(dSeg, dSegLp);

        TextView[] dValRefs = new TextView[2];
        LinearLayout dValRow = buildSettingValueRow(dValRefs);
        LinearLayout.LayoutParams dValLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dValLp.bottomMargin = dp(10);
        deepCard.addView(dValRow, dValLp);

        View div = new View(this);
        div.setBackgroundColor(M3Expressive.outlineVariant());
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.bottomMargin = dp(10);
        deepCard.addView(div, divLp);

        TextView[] dLinesRefs = new TextView[2];
        LinearLayout dLinesRow = buildSettingValueRow(dLinesRefs);
        dLinesRefs[0].setText("Engine lines");
        LinearLayout.LayoutParams dLinesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLinesLp.bottomMargin = dp(8);
        deepCard.addView(dLinesRow, dLinesLp);

        TextView dNote = new TextView(this);
        dNote.setText("Applies only to Deep Report. More engine lines show alternatives but make analysis slower.");
        dNote.setTextColor(M3Expressive.onSurfaceVariant());
        dNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        deepCard.addView(dNote);

        LinearLayout.LayoutParams dclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dclp.bottomMargin = dp(12);
        cardsCol.addView(deepCard, dclp);

        // 3. Smart Analysis card
        LinearLayout smartCard = new LinearLayout(this);
        smartCard.setOrientation(LinearLayout.HORIZONTAL);
        smartCard.setGravity(Gravity.CENTER_VERTICAL);
        smartCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        smartCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 20f));

        LinearLayout stCol = new LinearLayout(this);
        stCol.setOrientation(LinearLayout.VERTICAL);
        TextView stTitle = new TextView(this);
        stTitle.setText("✨ Smart Analysis");
        stTitle.setTextColor(M3Expressive.onSurface());
        stTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        stTitle.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        stCol.addView(stTitle);
        TextView stSub = new TextView(this);
        stSub.setText("Automatically adjusts analysis depth per position. Uses deeper analysis for complex positions and faster analysis for simple ones.");
        stSub.setTextColor(M3Expressive.onSurfaceVariant());
        stSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        stSub.setPadding(0, dp(2), dp(10), 0);
        stCol.addView(stSub);
        smartCard.addView(stCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Switch pill track + thumb
        FrameLayout switchTrack = new FrameLayout(this);
        View switchThumb = new View(this);
        FrameLayout.LayoutParams thumbLp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER_VERTICAL);
        switchTrack.addView(switchThumb, thumbLp);
        smartCard.addView(switchTrack, new LinearLayout.LayoutParams(dp(48), dp(28)));
        cardsCol.addView(smartCard);

        Runnable syncUi = () -> {
            // Quick
            qTimeSeg.setBackground(quickUseTime ? M3Expressive.roundedSurface(this, accentBlue, 18f) : null);
            qTimeSeg.setTextColor(quickUseTime ? Color.WHITE : M3Expressive.onSurfaceVariant());
            qDepthSeg.setBackground(!quickUseTime ? M3Expressive.roundedSurface(this, accentBlue, 18f) : null);
            qDepthSeg.setTextColor(!quickUseTime ? Color.WHITE : M3Expressive.onSurfaceVariant());
            qValRefs[0].setText(quickUseTime ? "Analysis time" : "Analysis depth");
            qValRefs[1].setText(quickUseTime ? formatSecondsValue(quickTimeMs) : String.valueOf(quickDepth));

            // Deep
            dTimeSeg.setBackground(deepUseTime ? M3Expressive.roundedSurface(this, accentBlue, 18f) : null);
            dTimeSeg.setTextColor(deepUseTime ? Color.WHITE : M3Expressive.onSurfaceVariant());
            dDepthSeg.setBackground(!deepUseTime ? M3Expressive.roundedSurface(this, accentBlue, 18f) : null);
            dDepthSeg.setTextColor(!deepUseTime ? Color.WHITE : M3Expressive.onSurfaceVariant());
            dValRefs[0].setText(deepUseTime ? "Analysis time" : "Analysis depth");
            dValRefs[1].setText(deepUseTime ? formatSecondsValue(deepTimeMs) : String.valueOf(deepDepth));
            dLinesRefs[1].setText(String.valueOf(deepEngineLines));

            // Smart switch
            switchTrack.setBackground(M3Expressive.roundedSurface(
                    this, smartAnalysis ? accentBlue : Color.parseColor("#3A4050"), 14f));
            GradientDrawable thumbBg = new GradientDrawable();
            thumbBg.setShape(GradientDrawable.OVAL);
            thumbBg.setColor(smartAnalysis ? Color.WHITE : Color.parseColor("#C4C7C5"));
            switchThumb.setBackground(thumbBg);
            FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) switchThumb.getLayoutParams();
            tlp.leftMargin = smartAnalysis ? dp(23) : dp(3);
            switchThumb.setLayoutParams(tlp);
        };
        syncUi.run();

        AlertDialog dlg = new AlertDialog.Builder(this).setView(root).create();
        this.currentReportDialog = dlg;
        dlg.setOnDismissListener(d -> {
            if (this.currentReportDialog == dlg) this.currentReportDialog = null;
        });
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }

        close.setOnClickListener(v -> dlg.dismiss());
        qTimeSeg.setOnClickListener(v -> {
            quickUseTime = true;
            saveGameAnalysisSettings();
            syncUi.run();
        });
        qDepthSeg.setOnClickListener(v -> {
            quickUseTime = false;
            saveGameAnalysisSettings();
            syncUi.run();
        });
        dTimeSeg.setOnClickListener(v -> {
            deepUseTime = true;
            saveGameAnalysisSettings();
            syncUi.run();
        });
        dDepthSeg.setOnClickListener(v -> {
            deepUseTime = false;
            saveGameAnalysisSettings();
            syncUi.run();
        });

        qValRow.setOnClickListener(v -> {
            if (quickUseTime) {
                promptDecimalSecondsInput("Quick Report Time (seconds)", quickTimeMs, newMs -> {
                    quickTimeMs = newMs;
                    saveGameAnalysisSettings();
                    syncUi.run();
                });
            } else {
                promptWholeNumberInput("Quick Report Depth (1 - 30)", quickDepth, 1, 30, newD -> {
                    quickDepth = newD;
                    saveGameAnalysisSettings();
                    syncUi.run();
                });
            }
        });

        dValRow.setOnClickListener(v -> {
            if (deepUseTime) {
                promptDecimalSecondsInput("Deep Report Time (seconds)", deepTimeMs, newMs -> {
                    deepTimeMs = newMs;
                    saveGameAnalysisSettings();
                    syncUi.run();
                });
            } else {
                promptWholeNumberInput("Deep Report Depth (1 - 30)", deepDepth, 1, 30, newD -> {
                    deepDepth = newD;
                    saveGameAnalysisSettings();
                    syncUi.run();
                });
            }
        });

        dLinesRow.setOnClickListener(v -> promptWholeNumberInput("Engine Lines (1 - 5)", deepEngineLines, 1, 5, newLines -> {
            deepEngineLines = newLines;
            saveGameAnalysisSettings();
            syncUi.run();
        }));

        View.OnClickListener toggleSmart = v -> {
            smartAnalysis = !smartAnalysis;
            saveGameAnalysisSettings();
            syncUi.run();
        };
        switchTrack.setOnClickListener(toggleSmart);
        smartCard.setOnClickListener(toggleSmart);

        dlg.show();
    }

    private TextView makeSegOption(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        return tv;
    }

    private LinearLayout buildSettingValueRow(TextView[] outRefs) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceHigh(), 14f));

        TextView labelTv = new TextView(this);
        labelTv.setTextColor(M3Expressive.onSurface());
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        labelTv.setSingleLine(true);
        row.addView(labelTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valTv = new TextView(this);
        valTv.setTextColor(Color.parseColor("#4C8DF6"));
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        valTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        valTv.setSingleLine(true);
        valTv.setPadding(0, 0, dp(8), 0);
        row.addView(valTv);

        TextView pencilTv = new TextView(this);
        pencilTv.setText("✎");
        pencilTv.setTextColor(M3Expressive.onSurfaceVariant());
        pencilTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        row.addView(pencilTv);

        outRefs[0] = labelTv;
        outRefs[1] = valTv;
        return row;
    }

    private interface IntConsumer {
        void accept(int val);
    }

    private void promptWholeNumberInput(String titleText, int current, int min, int max, IntConsumer onValid) {
        promptNumericDialog(titleText, String.valueOf(current), false, raw -> {
            if (raw.isEmpty()) {
                Toast.makeText(this, "Value cannot be empty", Toast.LENGTH_SHORT).show();
                return false;
            }
            try {
                int v = Integer.parseInt(raw);
                if (v < min || v > max) {
                    Toast.makeText(this, "Enter a whole number from " + min + " to " + max, Toast.LENGTH_SHORT).show();
                    return false;
                }
                onValid.accept(v);
                return true;
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Enter a valid whole number", Toast.LENGTH_SHORT).show();
                return false;
            }
        });
    }

    private void promptDecimalSecondsInput(String titleText, int currentMs, IntConsumer onValidMs) {
        String init = String.format(Locale.US, "%.2f", currentMs / 1000.0).replaceAll("0+$", "").replaceAll("\\.$", "");
        promptNumericDialog(titleText, init, true, raw -> {
            if (raw.isEmpty()) {
                Toast.makeText(this, "Time cannot be empty", Toast.LENGTH_SHORT).show();
                return false;
            }
            try {
                double sec = Double.parseDouble(raw);
                if (Double.isNaN(sec) || Double.isInfinite(sec) || sec <= 0.0) {
                    Toast.makeText(this, "Time must be greater than 0", Toast.LENGTH_SHORT).show();
                    return false;
                }
                int ms = Math.max(50, (int) Math.round(sec * 1000.0));
                onValidMs.accept(ms);
                return true;
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Enter a valid number of seconds", Toast.LENGTH_SHORT).show();
                return false;
            }
        });
    }

    private interface StringValidator {
        boolean validate(String raw);
    }

    private void promptNumericDialog(String titleText, String initialValue, boolean allowDecimal, StringValidator validator) {
        final int accentBlue = Color.parseColor("#4C8DF6");
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(M3Expressive.surfaceContainer());
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), M3Expressive.outlineVariant());
        card.setBackground(bg);

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(M3Expressive.onSurface());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        title.setPadding(0, 0, 0, dp(12));
        card.addView(title);

        EditText input = new EditText(this);
        input.setText(initialValue);
        input.setSelection(initialValue.length());
        input.setTextColor(M3Expressive.onSurface());
        input.setHintTextColor(M3Expressive.onSurfaceVariant());
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        input.setSingleLine(true);
        input.setInputType(allowDecimal
                ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL)
                : InputType.TYPE_CLASS_NUMBER);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), accentBlue, 1.5f, 14f));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.bottomMargin = dp(16);
        card.addView(input, ilp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText("Cancel");
        cancelBtn.setTextColor(M3Expressive.onSurfaceVariant());
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        cancelBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        cancelBtn.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceHigh(), 20f));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.rightMargin = dp(10);
        btnRow.addView(cancelBtn, clp);

        TextView okBtn = new TextView(this);
        okBtn.setText("OK");
        okBtn.setTextColor(Color.WHITE);
        okBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        okBtn.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        okBtn.setGravity(Gravity.CENTER);
        okBtn.setPadding(dp(22), dp(10), dp(22), dp(10));
        okBtn.setBackground(M3Expressive.rippleSurface(this, accentBlue, Color.argb(60, 255, 255, 255), 20f));
        btnRow.addView(okBtn);
        card.addView(btnRow);

        AlertDialog numDlg = new AlertDialog.Builder(this).setView(card).create();
        if (numDlg.getWindow() != null) {
            numDlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            numDlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        cancelBtn.setOnClickListener(v -> numDlg.dismiss());
        okBtn.setOnClickListener(v -> {
            String raw = input.getText() == null ? "" : input.getText().toString().trim();
            if (validator.validate(raw)) {
                numDlg.dismiss();
            }
        });
        numDlg.show();
        input.requestFocus();
    }

    private void startLiveGameReview(boolean isDeep) {
        if (this.playedUci.isEmpty()) {
            Toast.makeText(this, "No moves to analyze.", Toast.LENGTH_SHORT).show();
            return;
        }
        this.quickUseTime = this.prefs.getBoolean(KEY_QUICK_USE_TIME, this.quickUseTime);
        this.quickDepth = Math.max(1, Math.min(30, this.prefs.getInt(KEY_QUICK_DEPTH, this.quickDepth)));
        this.quickTimeMs = Math.max(50, this.prefs.getInt(KEY_QUICK_TIME_MS, this.quickTimeMs));
        this.deepUseTime = this.prefs.getBoolean(KEY_DEEP_USE_TIME, this.deepUseTime);
        this.deepDepth = Math.max(1, Math.min(30, this.prefs.getInt(KEY_DEEP_DEPTH, this.deepDepth)));
        this.deepTimeMs = Math.max(50, this.prefs.getInt(KEY_DEEP_TIME_MS, this.deepTimeMs));
        this.deepEngineLines = Math.max(1, Math.min(5, this.prefs.getInt(KEY_DEEP_LINES, this.deepEngineLines)));
        this.smartAnalysis = this.prefs.getBoolean(KEY_SMART_ANALYSIS, false);

        final List<String> movesCopy = new ArrayList<>(this.playedUci);
        final boolean useTime = isDeep ? deepUseTime : quickUseTime;
        final int targetDepth = isDeep ? deepDepth : quickDepth;
        final int targetTimeMs = isDeep ? deepTimeMs : quickTimeMs;
        final int linesCount = isDeep ? deepEngineLines : 1;

        this.analysisRunning = false;
        if (this.engine != null) this.engine.setReportActive(true);
        this.reviewCancelRequested = false;
        this.reviewPaused = false;
        final long sessionId = this.reviewSessionSeq.incrementAndGet();
        this.reviewInBackground = false;
        this.reviewUiState = REVIEW_RUNNING;
        this.reviewProgressPct = 0;
        this.reviewCompletedPlies = 0;
        this.reviewTotalPlies = movesCopy.size();
        this.reviewFailedPlies = 0;

        this.reviewBannerText = useTime
                ? String.format(Locale.US, "Analyzing 0/%d moves · Time %s/move, %d lines", movesCopy.size(), formatSecondsValue(targetTimeMs), linesCount)
                : String.format(Locale.US, "Analyzing 0/%d moves · Depth %d, %d lines", movesCopy.size(), targetDepth, linesCount);
        if (this.reviewBanner != null && this.reviewBannerTextView != null) {
            this.reviewBannerTextView.setText(this.reviewBannerText);
            this.reviewBanner.setVisibility(View.VISIBLE);
        }

        // Reset board to start position (preserving PGN player names, ratings & result) so we auto-play move-by-move
        this.game.resetToStartPreservingHeaders();
        this.playedUci.clear();
        this.forwardUci.clear();
        this.boardView.clearMoveBadge();
        this.evalBarView.reset();
        refreshAllUi();
        final String startFen = this.game.getInitialFen();

        bgExecutor.execute(() -> {
            try {
                GameAnalyzer.GameReport rep = new GameAnalyzer.GameReport();
                ChessGame sim = new ChessGame();
                if (startFen != null && !startFen.isEmpty()) sim.loadFen(startFen);
                int total = movesCopy.size();
                int prevCp = 20;
                rep.evalGraphCp.add(prevCp);
                double wAccSum = 0, bAccSum = 0;
                long wLossSum = 0, bLossSum = 0;
                int wCount = 0, bCount = 0;
                double openSum = 0, midSum = 0, endSum = 0;
                int openN = 0, midN = 0, endN = 0;

                StringBuilder pgn = new StringBuilder();
                pgn.append("[Event \"Chess Vision SF19 Game Report\"]\n\n");

                StockfishEngine.AnalysisLine carriedLine = null;
                for (int i = 0; i < total; i++) {
                    synchronized (this.reviewPauseLock) {
                        while (this.reviewPaused && !this.reviewCancelRequested && this.reviewSessionSeq.get() == sessionId) {
                            try { this.reviewPauseLock.wait(500L); } catch (InterruptedException e) { break; }
                        }
                    }
                    if (reviewCancelRequested || reviewSessionSeq.get() != sessionId) return;
                    String uci = movesCopy.get(i);
                    boolean white = sim.isWhiteTurn();
                    String fenBefore = sim.getFen();
                    boolean onlyOne = sim.getLegalMoves().size() == 1;
                    int evalD = targetDepth;
                    int evalT = targetTimeMs;
                    if (smartAnalysis) {
                        int legals = sim.getLegalMoves().size();
                        if (useTime) {
                            evalT = legals > 30 ? Math.min(10000, (int) (evalT * 1.25)) : Math.max(200, (int) (evalT * 0.85));
                        } else {
                            evalD = legals > 30 ? Math.min(30, evalD + 2) : Math.max(1, evalD - 1);
                        }
                    }

                    StockfishEngine.AnalysisLine bestBefore = (carriedLine != null && !smartAnalysis)
                            ? carriedLine
                            : engine.evaluatePositionSync(fenBefore, evalD, evalT, useTime, linesCount);
                    if (reviewCancelRequested || reviewSessionSeq.get() != sessionId) return;

                    String playedSan = sim.uciToSan(uci);
                    sim.makeUciMove(uci);

                    StockfishEngine.AnalysisLine afterLine = engine.evaluatePositionSync(sim.getFen(), evalD, evalT, useTime, linesCount);
                    if (reviewCancelRequested || reviewSessionSeq.get() != sessionId) return;
                    carriedLine = afterLine;

                    final int completed = i + 1;
                    final int pct = (completed == total) ? 100 : Math.min(99, (completed * 100) / total);

                    if (bestBefore == null || afterLine == null) {
                        this.reviewFailedPlies++;
                        final int fFailed = this.reviewFailedPlies;
                        final String fUciSkip = uci;
                        uiHandler.post(() -> {
                            if (reviewCancelRequested || reviewSessionSeq.get() != sessionId || isFinishing() || isDestroyed()) return;
                            if (game.makeUciMove(fUciSkip)) playedUci.add(fUciSkip);
                            reviewCompletedPlies = completed;
                            reviewProgressPct = pct;
                            if (reviewBannerTextView != null) {
                                reviewBannerTextView.setText("Analyzing move " + completed + "/" + total + " (" + playedSan + ") · "
                                        + pct + "% (" + fFailed + " skipped)");
                            }
                            renderGameReviewBar();
                        });
                        continue;
                    }

                    String bestUci = bestBefore.bestMoveUci != null ? bestBefore.bestMoveUci : uci;
                    String bestSan = uci.equalsIgnoreCase(bestUci) ? playedSan : bestUci;
                    String bestPv = bestBefore.pv != null ? bestBefore.pv : bestUci;
                    int evalBefore = bestBefore.scoreMate != null
                            ? (bestBefore.scoreMate > 0 ? 1500 : -1500)
                            : (bestBefore.scoreCp != null ? bestBefore.scoreCp : prevCp);

                    int evalAfter = afterLine.scoreMate != null
                            ? (afterLine.scoreMate > 0 ? 1500 : -1500)
                            : (afterLine.scoreCp != null ? afterLine.scoreCp : evalBefore);

                    int evalBeforeMover = white ? evalBefore : -evalBefore;
                    int evalAfterMover = white ? evalAfter : -evalAfter;
                    int loss = uci.equalsIgnoreCase(bestUci) ? 0 : Math.max(0, evalBeforeMover - evalAfterMover);

                    GameAnalyzer.Classification cls = GameAnalyzer.classify(loss, uci.equalsIgnoreCase(bestUci),
                            onlyOne, evalBeforeMover, evalAfterMover);

                    GameAnalyzer.MoveReport mr = new GameAnalyzer.MoveReport();
                    mr.ply = completed;
                    mr.whiteMove = white;
                    mr.fenBefore = fenBefore;
                    mr.playedSan = playedSan;
                    mr.playedUci = uci;
                    mr.bestUci = bestUci;
                    mr.bestSan = bestSan;
                    mr.bestPv = bestPv;
                    mr.evalBeforeCp = evalBefore;
                    mr.evalAfterCp = evalAfter;
                    mr.cpLoss = loss;
                    mr.classification = cls;
                    mr.critical = loss >= 100 || cls == GameAnalyzer.Classification.MISSED_WIN;
                    mr.explanation = GameAnalyzer.buildExplanation(mr);
                    rep.moves.add(mr);
                    rep.evalGraphCp.add(evalAfter);

                    double moveAcc = Math.max(0.0, Math.min(100.0, 103.1668 * Math.exp(-0.0045 * loss) - 3.1668));
                    if (i < 20) { openSum += moveAcc; openN++; }
                    else if (i < 50) { midSum += moveAcc; midN++; }
                    else { endSum += moveAcc; endN++; }

                    if (white) {
                        wAccSum += moveAcc; wLossSum += loss; wCount++;
                        if (cls == GameAnalyzer.Classification.INACCURACY) rep.whiteInaccuracies++;
                        else if (cls == GameAnalyzer.Classification.MISTAKE) rep.whiteMistakes++;
                        else if (cls == GameAnalyzer.Classification.MISSED_WIN) rep.whiteMissedWins++;
                        else if (cls == GameAnalyzer.Classification.BLUNDER) rep.whiteBlunders++;
                    } else {
                        bAccSum += moveAcc; bLossSum += loss; bCount++;
                        if (cls == GameAnalyzer.Classification.INACCURACY) rep.blackInaccuracies++;
                        else if (cls == GameAnalyzer.Classification.MISTAKE) rep.blackMistakes++;
                        else if (cls == GameAnalyzer.Classification.MISSED_WIN) rep.blackMissedWins++;
                        else if (cls == GameAnalyzer.Classification.BLUNDER) rep.blackBlunders++;
                    }

                    if (white) pgn.append((i / 2) + 1).append(". ");
                    pgn.append(playedSan);
                    if (cls == GameAnalyzer.Classification.INACCURACY) pgn.append("?! {Best: ").append(bestSan).append("}");
                    else if (cls == GameAnalyzer.Classification.MISTAKE) pgn.append("? {Best: ").append(bestSan).append("}");
                    else if (cls == GameAnalyzer.Classification.MISSED_WIN) pgn.append("? {Missed win, best: ").append(bestSan).append("}");
                    else if (cls == GameAnalyzer.Classification.BLUNDER) pgn.append("?? {Best: ").append(bestSan).append("}");
                    pgn.append(' ');

                    prevCp = evalAfter;

                    final int fEval = evalAfter;
                    final int fDepth = afterLine.depth > 0 ? afterLine.depth : evalD;
                    final String fUci = uci;
                    final String fBest = bestUci;
                    final GameAnalyzer.MoveReport fMr = mr;
                    final int fFailed = this.reviewFailedPlies;
                    uiHandler.post(() -> {
                        if (reviewCancelRequested || reviewSessionSeq.get() != sessionId || isFinishing() || isDestroyed()) return;
                        int[] to = ChessGame.parseSq(fUci.substring(2, 4));
                        if (game.makeUciMove(fUci)) {
                            playedUci.add(fUci);
                            if (to != null && boardView != null) {
                                boardView.setMoveBadge(to[0], to[1], badgeSymbol(fMr.classification),
                                        Color.parseColor(fMr.classification.colorHex));
                            }
                            if (fBest != null && !fBest.equalsIgnoreCase(fUci) && boardView != null) {
                                boardView.setBestMoveUci(fBest);
                            }
                        }
                        evalBarView.setEval(fEval, null, fDepth);
                        reviewCompletedPlies = completed;
                        reviewProgressPct = pct;
                        if (!reviewPaused && reviewBannerTextView != null) {
                            String errSuffix = fFailed > 0 ? (" · " + fFailed + " skipped") : "";
                            reviewBannerTextView.setText("Analyzing move " + completed + "/" + total + " (" + playedSan + ") · " + pct + "%" + errSuffix);
                        }
                        renderGameReviewBar();
                        long nowUi = System.currentTimeMillis();
                        if (pct == 100 || nowUi - lastReviewUiDrawMs >= 140) {
                            lastReviewUiDrawMs = nowUi;
                            if (boardView != null) boardView.invalidate();
                            renderMoveStrip();
                            updatePlayerLabels();
                        }
                    });
                }

                if (reviewCancelRequested || reviewSessionSeq.get() != sessionId) return;
                rep.whiteAccuracy = wCount > 0 ? wAccSum / wCount : 100.0;
                rep.blackAccuracy = bCount > 0 ? bAccSum / bCount : 100.0;
                rep.whiteAcpl = wCount > 0 ? (double) wLossSum / wCount : 0.0;
                rep.blackAcpl = bCount > 0 ? (double) bLossSum / bCount : 0.0;
                rep.openingAcc = openN > 0 ? openSum / openN : 100.0;
                rep.middlegameAcc = midN > 0 ? midSum / midN : 100.0;
                rep.endgameAcc = endN > 0 ? endSum / endN : 100.0;
                pgn.append(sim.getGameResult());
                rep.annotatedPgn = pgn.toString().trim();

                final int fFailedTotal = this.reviewFailedPlies;
                uiHandler.post(() -> {
                    if (reviewCancelRequested || reviewSessionSeq.get() != sessionId || isFinishing() || isDestroyed()) return;
                    lastReport = rep;
                    reviewUiState = REVIEW_DONE;
                    if (reviewBanner != null) reviewBanner.setVisibility(View.GONE);
                    evalGraphView.setEvals(rep.evalGraphCp);
                    refreshAllUi();
                    if (fFailedTotal > 0) {
                        Toast.makeText(this, "Completed with " + fFailedTotal + " skipped position(s)", Toast.LENGTH_LONG).show();
                    }
                    if (!reviewInBackground) {
                        showFullGameReportSheet(rep);
                    } else {
                        Toast.makeText(this, "Game analysis complete! Tap Full Report.", Toast.LENGTH_LONG).show();
                    }
                });
            } finally {
                if (this.engine != null && reviewSessionSeq.get() == sessionId) {
                    this.engine.setReportActive(false);
                }
            }
        });
    }

    private static String badgeSymbol(GameAnalyzer.Classification cls) {
        switch (cls) {
            case BEST: return "★";
            case FORCED: return "✓";
            case EXCELLENT: return "!";
            case GOOD: return "✓";
            case INACCURACY: return "?!";
            case MISTAKE: return "?";
            case MISSED_WIN: return "🏆";
            case BLUNDER: return "??";
            default: return "★";
        }
    }

    private void updateMoveBadgeAndWhyBlunder() {
        if (this.whyBlunderBtn == null || this.boardView == null) return;
        if (this.lastReport == null || this.playedUci.isEmpty() || this.playedUci.size() > this.lastReport.moves.size()) {
            this.whyBlunderBtn.setVisibility(View.GONE);
            if (this.reviewUiState != REVIEW_RUNNING) this.boardView.clearMoveBadge();
            return;
        }
        GameAnalyzer.MoveReport mr = this.lastReport.moves.get(this.playedUci.size() - 1);
        int[] to = ChessGame.parseSq(mr.playedUci.substring(2, 4));
        if (to != null) {
            this.boardView.setMoveBadge(to[0], to[1], badgeSymbol(mr.classification),
                    Color.parseColor(mr.classification.colorHex));
        }
        if (mr.classification == GameAnalyzer.Classification.BLUNDER
                || mr.classification == GameAnalyzer.Classification.MISTAKE
                || mr.classification == GameAnalyzer.Classification.INACCURACY
                || mr.classification == GameAnalyzer.Classification.MISSED_WIN) {
            this.whyBlunderBtn.setText("ⓘ Why " + mr.classification.label + "?");
            this.whyBlunderBtn.setVisibility(View.VISIBLE);
            this.whyBlunderBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle(mr.playedSan + " (" + mr.classification.label + ")")
                    .setMessage(mr.explanation)
                    .setPositiveButton("Show Best Move", (d, w) -> {
                        if (mr.fenBefore != null && game.loadFen(mr.fenBefore)) {
                            boardView.setBestMoveUci(mr.bestUci);
                            refreshAllUi();
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show());
        } else {
            this.whyBlunderBtn.setVisibility(View.GONE);
        }
    }

    private void showFullGameReportSheet(GameAnalyzer.GameReport rep) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(14));
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setColor(M3Expressive.surfaceContainer());
        rootBg.setCornerRadius(dp(28));
        rootBg.setStroke(dp(1), M3Expressive.outlineVariant());
        root.setBackground(rootBg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(10));
        TextView title = new TextView(this);
        title.setText("Game Analysis Report");
        title.setTextColor(M3Expressive.onSurface());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(M3Expressive.onSurfaceVariant());
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        header.addView(close);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));

        // Key Moment card
        GameAnalyzer.MoveReport worst = null;
        for (GameAnalyzer.MoveReport m : rep.moves) {
            if (worst == null || m.cpLoss > worst.cpLoss) worst = m;
        }
        if (worst != null && worst.cpLoss >= 100) {
            LinearLayout kmCard = new LinearLayout(this);
            kmCard.setOrientation(LinearLayout.VERTICAL);
            kmCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            kmCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                    this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 18f));
            TextView kmTitle = new TextView(this);
            kmTitle.setText("Key Turning Point: " + (worst.whiteMove ? ((worst.ply + 1) / 2 + ". ") : ((worst.ply + 1) / 2 + "... "))
                    + worst.playedSan + " [" + worst.classification.label + "]");
            kmTitle.setTextColor(Color.parseColor("#EF5350"));
            kmTitle.setTypeface(Typeface.DEFAULT_BOLD);
            kmTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            kmCard.addView(kmTitle);
            TextView kmBody = new TextView(this);
            kmBody.setText(worst.explanation);
            kmBody.setTextColor(M3Expressive.onSurface());
            kmBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            kmCard.addView(kmBody);
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            klp.bottomMargin = dp(10);
            col.addView(kmCard, klp);
        }

        // Eval Graph
        EvalGraphView graph = new EvalGraphView(this);
        graph.setEvals(rep.evalGraphCp);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100));
        glp.bottomMargin = dp(10);
        col.addView(graph, glp);

        // Accuracy + Phase summary card
        LinearLayout accCard = new LinearLayout(this);
        accCard.setOrientation(LinearLayout.VERTICAL);
        accCard.setPadding(dp(12), dp(10), dp(12), dp(10));
        accCard.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 18f));
        TextView accTv = new TextView(this);
        accTv.setText(rep.summaryText());
        accTv.setTextColor(M3Expressive.onSurface());
        accTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        accCard.addView(accTv);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.bottomMargin = dp(10);
        col.addView(accCard, alp);

        // Action pills
        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setPadding(0, dp(8), 0, 0);
        TextView whyBtn = makeSmallPill("Why Blunder?", Color.parseColor("#C62828"), Color.WHITE, null);
        TextView shareBtn = makeSmallPill("Share PGN", Color.parseColor("#4C8DF6"), Color.WHITE, null);
        actRow.addView(whyBtn);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        actRow.addView(shareBtn, slp);
        if (!rep.getMistakeRetryPositions().isEmpty()) {
            TextView retryBtn = makeSmallPill("Retry Mistakes", M3Expressive.surfaceHigh(), M3Expressive.primary(), null);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.leftMargin = dp(8);
            actRow.addView(retryBtn, rlp);
            retryBtn.setOnClickListener(v -> startMistakeRetry(rep));
        }
        root.addView(actRow);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(root).create();
        this.currentReportDialog = dlg;
        dlg.setOnDismissListener(d -> {
            if (this.currentReportDialog == dlg) this.currentReportDialog = null;
        });
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }
        close.setOnClickListener(v -> dlg.dismiss());
        whyBtn.setOnClickListener(v -> { dlg.dismiss(); showBlunderExplanationsDialog(rep); });
        shareBtn.setOnClickListener(v -> sharePgn(rep.annotatedPgn));
        dlg.show();
    }

    // ==================== LICHESS, CHESS.COM & PGN IMPORT ====================

    private void showLichessAndImportDialog() {
        String[] opts = {
                "Import Lichess Games (by Username)",
                "Import Lichess Game (ID or URL)",
                "Import Chess.com Games (by Username)",
                "Paste FEN or PGN (Multi-game supported)"
        };
        new AlertDialog.Builder(this)
                .setTitle("External Game Import")
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        promptSavedUsername(false, this::fetchLichessUser);
                    } else if (which == 1) {
                        EditText inp = new EditText(this);
                        inp.setHint("e.g. https://lichess.org/abcdef12");
                        new AlertDialog.Builder(this).setTitle("Lichess Game ID / URL").setView(inp)
                                .setPositiveButton("Import", (dd, w) -> fetchLichessGame(inp.getText().toString()))
                                .setNegativeButton("Cancel", null).show();
                    } else if (which == 2) {
                        promptSavedUsername(true, this::fetchChessComUser);
                    } else {
                        showLoadFenPgnDialog();
                    }
                })
                .show();
    }

    private interface UsernameCallback {
        void onSelected(String username);
    }

    private void promptSavedUsername(boolean chessCom, UsernameCallback cb) {
        List<String> saved = ChessComClient.getSavedUsernames(this, chessCom);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), 0);
        EditText inp = new EditText(this);
        inp.setHint(chessCom ? "Chess.com username" : "Lichess username");
        if (!saved.isEmpty()) inp.setText(saved.get(0));
        box.addView(inp);
        if (!saved.isEmpty()) {
            TextView lbl = new TextView(this);
            lbl.setText("Saved: " + TextUtils.join(", ", saved));
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            lbl.setTextColor(M3Expressive.onSurfaceVariant());
            lbl.setPadding(0, dp(6), 0, 0);
            box.addView(lbl);
        }
        new AlertDialog.Builder(this)
                .setTitle(chessCom ? "Chess.com Username" : "Lichess Username")
                .setView(box)
                .setPositiveButton("Fetch", (dd, w) -> {
                    String u = inp.getText().toString().trim();
                    if (!u.isEmpty()) {
                        ChessComClient.saveUsername(this, chessCom, u);
                        cb.onSelected(u);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void fetchChessComUser(String user) {
        if (user == null || user.trim().isEmpty()) return;
        Toast.makeText(this, "Fetching Chess.com games…", Toast.LENGTH_SHORT).show();
        bgExecutor.execute(() -> {
            try {
                List<ChessComClient.ImportedGame> games = ChessComClient.fetchRecentGames(user, 12);
                uiHandler.post(() -> {
                    if (games.isEmpty()) {
                        Toast.makeText(this, "No games found for " + user, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String[] labels = new String[games.size()];
                    for (int i = 0; i < games.size(); i++) labels[i] = games.get(i).summary();
                    new AlertDialog.Builder(this).setTitle("Select Chess.com Game")
                            .setItems(labels, (d, idx) -> loadPgnOrFen(games.get(idx).pgn))
                            .show();
                });
            } catch (Exception e) {
                uiHandler.post(() -> Toast.makeText(this, "Chess.com error: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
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
        return loadPgnOrFen(raw, null);
    }

    private boolean loadPgnOrFen(String raw, Runnable onLoaded) {
        String txt = raw == null ? "" : raw.trim();
        if (txt.isEmpty()) return false;
        if (txt.contains("/") && !txt.contains("[") && game.loadFen(txt)) {
            engine.setChess960(game.isChess960());
            playedUci.clear();
            forwardUci.clear();
            setAppMode(MODE_ANALYSIS, 0);
            triggerAnalysisIfActive();
            if (onLoaded != null) onLoaded.run();
            return true;
        }
        List<String> multi = ChessGame.splitPgnGames(txt);
        if (multi.size() > 1) {
            String[] titles = new String[multi.size()];
            for (int i = 0; i < multi.size(); i++) {
                ChessGame tmp = new ChessGame();
                tmp.loadPgn(multi.get(i));
                titles[i] = "Game " + (i + 1) + ": " + tmp.getHeaderWhite() + " vs " + tmp.getHeaderBlack()
                        + " (" + tmp.getUciHistory().size() + " plies)";
            }
            showM3MenuDialog("Select PGN Game (" + multi.size() + ")", titles, idx -> {
                if (loadSinglePgn(multi.get(idx)) && onLoaded != null) {
                    onLoaded.run();
                }
            });
            return true;
        }
        boolean ok = loadSinglePgn(txt);
        if (ok && onLoaded != null) onLoaded.run();
        return ok;
    }

    private boolean loadSinglePgn(String txt) {
        if (game.loadPgn(txt)) {
            engine.setChess960(game.isChess960());
            playedUci.clear();
            playedUci.addAll(game.getUciHistory());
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
        List<ChessDataRepository.ArchiveGameRecord> dbGames = dataRepo.getArchiveGames();
        if (dbGames.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("PGN Games Archive")
                    .setMessage("No PGN archive games imported yet.\n\nThe bundled starter archive is intentionally empty (no fabricated games). Import a lawful .pgn file or view your saved board games.")
                    .setPositiveButton("Import .pgn File", (d, w) -> {
                        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                        pick.setType("*/*");
                        startActivityForResult(Intent.createChooser(pick, "Select PGN File"), REQ_IMPORT_PGN_ARCHIVE);
                    })
                    .setNeutralButton("My Saved Games", (d, w) -> showUserSavedGamesDialog())
                    .setNegativeButton("Close", null)
                    .show();
            return;
        }
        String[] labels = new String[dbGames.size()];
        for (int i = 0; i < dbGames.size(); i++) {
            ChessDataRepository.ArchiveGameRecord g = dbGames.get(i);
            labels[i] = g.white + " vs " + g.black + " (" + g.result + ", " + g.moveCount + " plies)";
        }
        new AlertDialog.Builder(this)
                .setTitle("PGN Games Archive (" + dbGames.size() + ")")
                .setItems(labels, (d, idx) -> loadSinglePgn(dbGames.get(idx).pgn))
                .setPositiveButton("Import .pgn", (d, w) -> {
                    Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                    pick.setType("*/*");
                    startActivityForResult(Intent.createChooser(pick, "Select PGN File"), REQ_IMPORT_PGN_ARCHIVE);
                })
                .setNeutralButton("My Saved Games", (d, w) -> showUserSavedGamesDialog())
                .setNegativeButton("Close", null)
                .show();
    }

    private void showUserSavedGamesDialog() {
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
                    .setTitle("My Saved Games")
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
                "Board Theme: " + themeNames[boardTheme % themeNames.length],
                "Custom Board Square Colors…",
                "Piece Style: " + pieceNames[pieceStyle % pieceNames.length],
                "Move Animation Speed: " + (animSpeedMs == 0 ? "OFF" : animSpeedMs + " ms"),
                "Eval Bar Layout: " + (verticalEval ? "Vertical" : "Horizontal"),
                "Max Depth: " + maxDepth,
                "Thinking Time Limit: " + (moveTimeMs == 0 ? "Depth only" : (moveTimeMs / 1000.0) + "s"),
                "Threads: " + threads,
                "Hash Memory: " + hashMb + " MB",
                "Active UCI Engine / Import Binary…",
                "Music…",
                "Sound Effects: " + (soundEnabled ? "ON" : "OFF"),
                "Haptic Feedback: " + (hapticEnabled ? "ON" : "OFF"),
                "Play Assistance (Hints): " + (assistHints ? "ON" : "OFF"),
                "Coordinates: " + (showCoords ? "ON" : "OFF"),
                "Best Move Arrows: " + (showArrow ? "ON" : "OFF"),
                "Threat Indicators: " + (showThreats ? "ON" : "OFF"),
                "Position Library (FEN)…",
                "Hardware Board (Bluetooth)…",
                "Backup & Restore Data…"
        };
        showM3MenuDialog("Settings", items, which -> {
            switch (which) {
                case 0:
                    boardTheme = (boardTheme + 1) % 5;
                    prefs.edit().putInt(KEY_THEME, boardTheme).apply();
                    boardView.setTheme(boardTheme);
                    break;
                case 1:
                    showCustomBoardColorsDialog();
                    return;
                case 2:
                    pieceStyle = (pieceStyle + 1) % 3;
                    prefs.edit().putInt(KEY_PIECE_STYLE, pieceStyle).apply();
                    boardView.setPieceStyle(pieceStyle);
                    break;
                case 3:
                    animSpeedMs = nextInArray(new int[]{0, 80, 140, 240}, animSpeedMs);
                    prefs.edit().putInt(KEY_ANIM_SPEED, animSpeedMs).apply();
                    boardView.setAnimationSpeedMs(animSpeedMs);
                    break;
                case 4:
                    verticalEval = !verticalEval;
                    prefs.edit().putBoolean(KEY_VERTICAL_EVAL, verticalEval).apply();
                    buildUi();
                    refreshAllUi();
                    break;
                case 5:
                    maxDepth = nextInArray(new int[]{8, 12, 16, 18, 20, 22, 25, 30}, maxDepth);
                    prefs.edit().putInt(KEY_DEPTH, maxDepth).apply();
                    engine.setDepth(maxDepth);
                    triggerAnalysisIfActive();
                    break;
                case 6:
                    moveTimeMs = nextInArray(new int[]{0, 500, 1000, 1500, 3000, 5000}, moveTimeMs);
                    prefs.edit().putInt(KEY_MOVETIME, moveTimeMs).apply();
                    engine.setMoveTimeMs(moveTimeMs);
                    triggerAnalysisIfActive();
                    break;
                case 7:
                    threads = nextInArray(new int[]{1, 2, 4, 6}, threads);
                    prefs.edit().putInt(KEY_THREADS, threads).apply();
                    engine.setThreads(threads);
                    break;
                case 8:
                    hashMb = nextInArray(new int[]{16, 32, 64, 128, 256}, hashMb);
                    prefs.edit().putInt(KEY_HASH, hashMb).apply();
                    engine.setHash(hashMb);
                    break;
                case 9:
                    showEngineSelectorDialog();
                    return;
                case 10:
                    showMusicLibraryDialog();
                    return;
                case 11:
                    soundEnabled = !soundEnabled;
                    prefs.edit().putBoolean(KEY_SOUND, soundEnabled).apply();
                    if (soundManager != null) soundManager.setSoundEnabled(soundEnabled);
                    break;
                case 12:
                    hapticEnabled = !hapticEnabled;
                    prefs.edit().putBoolean(KEY_HAPTIC, hapticEnabled).apply();
                    if (soundManager != null) soundManager.setHapticEnabled(hapticEnabled);
                    break;
                case 13:
                    assistHints = !assistHints;
                    prefs.edit().putBoolean(KEY_ASSIST_HINTS, assistHints).apply();
                    break;
                case 14:
                    showCoords = !showCoords;
                    prefs.edit().putBoolean(KEY_COORDS, showCoords).apply();
                    boardView.setShowCoords(showCoords);
                    break;
                case 15:
                    showArrow = !showArrow;
                    prefs.edit().putBoolean(KEY_ARROW, showArrow).apply();
                    boardView.setShowArrow(showArrow && showEngineLines);
                    updateCandidateArrows();
                    break;
                case 16:
                    showThreats = !showThreats;
                    prefs.edit().putBoolean(KEY_THREATS, showThreats).apply();
                    boardView.setShowThreats(showThreats);
                    break;
                case 17:
                    showPositionLibraryDialog();
                    return;
                case 18:
                    showHardwareBoardDialog();
                    return;
                case 19:
                    showBackupRestoreDialog();
                    return;
            }
            showSettingsDialog();
        });
    }

    // ==================== V2.2.0 FEATURE DIALOGS & HANDLERS ====================

    private void showBlunderExplanationsDialog(GameAnalyzer.GameReport rep) {
        List<GameAnalyzer.MoveReport> items = new ArrayList<>();
        for (GameAnalyzer.MoveReport mr : rep.moves) {
            if (mr.classification == GameAnalyzer.Classification.INACCURACY
                    || mr.classification == GameAnalyzer.Classification.MISTAKE
                    || mr.classification == GameAnalyzer.Classification.MISSED_WIN
                    || mr.classification == GameAnalyzer.Classification.BLUNDER) {
                items.add(mr);
            }
        }
        if (items.isEmpty()) {
            Toast.makeText(this, "No inaccuracies, mistakes, or blunders found!", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            GameAnalyzer.MoveReport m = items.get(i);
            labels[i] = (m.whiteMove ? ((m.ply + 1) / 2 + ". ") : ((m.ply + 1) / 2 + "... "))
                    + m.playedSan + " [" + m.classification.label + "] (-" + String.format(Locale.US, "%.2f", m.cpLoss / 100.0) + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Why Was This a Blunder?")
                .setItems(labels, (d, idx) -> {
                    GameAnalyzer.MoveReport m = items.get(idx);
                    new AlertDialog.Builder(this)
                            .setTitle(m.playedSan + " (" + m.classification.label + ")")
                            .setMessage(m.explanation)
                            .setPositiveButton("Jump to Position", (dd, w) -> {
                                if (m.fenBefore != null && game.loadFen(m.fenBefore)) {
                                    setAppMode(MODE_ANALYSIS, 0);
                                    boardView.setBestMoveUci(m.bestUci);
                                    refreshAllUi();
                                    triggerAnalysisIfActive();
                                }
                            })
                            .setNegativeButton("Back", (dd, w) -> showBlunderExplanationsDialog(rep))
                            .show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void startMistakeRetry(GameAnalyzer.GameReport rep) {
        this.retryMistakes = rep.getMistakeRetryPositions();
        if (this.retryMistakes.isEmpty()) {
            Toast.makeText(this, "No mistakes to retry!", Toast.LENGTH_SHORT).show();
            return;
        }
        this.retryIdx = 0;
        this.retryActive = true;
        loadCurrentRetryPosition();
    }

    private void loadCurrentRetryPosition() {
        if (retryMistakes == null || retryIdx >= retryMistakes.size()) {
            retryActive = false;
            Toast.makeText(this, "Mistake Retry complete!", Toast.LENGTH_LONG).show();
            setAppMode(MODE_ANALYSIS, 0);
            return;
        }
        GameAnalyzer.MoveReport m = retryMistakes.get(retryIdx);
        if (m.fenBefore != null && game.loadFen(m.fenBefore)) {
            playedUci.clear();
            forwardUci.clear();
            setAppMode(MODE_ANALYSIS, 0);
            boardView.setFlipped(!m.whiteMove);
            refreshAllUi();
            Toast.makeText(this, "Retry " + (retryIdx + 1) + "/" + retryMistakes.size()
                    + ": Find better than " + m.playedSan, Toast.LENGTH_LONG).show();
        }
    }

    private void handleMistakeRetryMove(ChessGame.Move move) {
        GameAnalyzer.MoveReport m = retryMistakes.get(retryIdx);
        String uci = move.toUci();
        if (uci.equalsIgnoreCase(m.bestUci)) {
            playMoveSound(false);
            Toast.makeText(this, "Correct! " + m.bestSan + " was best.", Toast.LENGTH_SHORT).show();
            retryIdx++;
            loadCurrentRetryPosition();
        } else {
            if (soundManager != null) soundManager.play(SoundFeedbackManager.SoundType.ILLEGAL, boardView);
            Toast.makeText(this, "Try again (engine preferred " + m.bestSan + ")", Toast.LENGTH_SHORT).show();
        }
    }

    private void showMoveHint() {
        StockfishEngine.AnalysisLine l = pvLines[0];
        if (l != null && l.bestMoveUci != null) {
            boardView.setBestMoveUci(l.bestMoveUci);
            Toast.makeText(this, "Hint: " + game.uciToSan(l.bestMoveUci), Toast.LENGTH_SHORT).show();
        } else {
            triggerAnalysisIfActive();
            Toast.makeText(this, "Calculating hint…", Toast.LENGTH_SHORT).show();
        }
    }

    private void playMoveSound(boolean wasCapture) {
        if (soundManager == null) return;
        if (game.isCheckmate()) {
            soundManager.play(SoundFeedbackManager.SoundType.CHECKMATE, boardView);
        } else if (game.isKingInCheck(game.isWhiteTurn())) {
            soundManager.play(SoundFeedbackManager.SoundType.CHECK, boardView);
        } else if (wasCapture) {
            soundManager.play(SoundFeedbackManager.SoundType.CAPTURE, boardView);
        } else {
            soundManager.play(SoundFeedbackManager.SoundType.MOVE, boardView);
        }
    }

    private void showEditorMetadataDialog() {
        String[] opts = {
                "Toggle White O-O",
                "Toggle White O-O-O",
                "Toggle Black O-O",
                "Toggle Black O-O-O",
                "Clear En Passant Square",
                "Reset Halfmove / Fullmove Counters"
        };
        new AlertDialog.Builder(this)
                .setTitle("Position Rights & Counters")
                .setItems(opts, (d, w) -> {
                    String[] parts = game.getFen().split("\\s+");
                    String castling = parts.length > 2 ? parts[2] : "-";
                    boolean wk = castling.contains("K"), wq = castling.contains("Q");
                    boolean bk = castling.contains("k"), bq = castling.contains("q");
                    if (w == 0) wk = !wk;
                    else if (w == 1) wq = !wq;
                    else if (w == 2) bk = !bk;
                    else if (w == 3) bq = !bq;
                    else if (w == 4) game.setEnPassantSquare(-1, -1);
                    else if (w == 5) game.setMoveCounters(0, 1);
                    if (w <= 3) game.setCastlingRights(wk, wq, bk, bq);
                    Toast.makeText(this, "FEN updated: " + game.getFen(), Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showSavePositionDialog() {
        EditText inp = new EditText(this);
        inp.setHint("Position name (e.g. Lucena Endgame)");
        new AlertDialog.Builder(this)
                .setTitle("Save FEN Position")
                .setView(inp)
                .setPositiveButton("Save", (d, w) -> {
                    PositionLibrary.save(this, inp.getText().toString(), game.getFen());
                    Toast.makeText(this, "Saved to Position Library", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPositionLibraryDialog() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(8), dp(16), 0);
        EditText search = new EditText(this);
        search.setHint("Search saved positions…");
        wrap.addView(search);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        wrap.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Position Library (FEN)")
                .setView(wrap)
                .setPositiveButton("Save Current FEN", (d, w) -> showSavePositionDialog())
                .setNegativeButton("Close", null)
                .create();

        Runnable populate = () -> {
            list.removeAllViews();
            List<PositionLibrary.SavedPosition> items = PositionLibrary.search(this, search.getText().toString());
            if (items.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("No saved positions yet.");
                empty.setPadding(dp(4), dp(12), dp(4), dp(12));
                list.addView(empty);
                return;
            }
            for (PositionLibrary.SavedPosition p : items) {
                TextView row = new TextView(this);
                row.setText("📌 " + p.name + "\n" + p.fen);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                row.setPadding(dp(6), dp(8), dp(6), dp(8));
                row.setOnClickListener(v -> {
                    dlg.dismiss();
                    loadPgnOrFen(p.fen);
                });
                row.setOnLongClickListener(v -> {
                    PositionLibrary.delete(this, p.id);
                    Toast.makeText(this, "Deleted " + p.name, Toast.LENGTH_SHORT).show();
                    dlg.dismiss();
                    showPositionLibraryDialog();
                    return true;
                });
                list.addView(row);
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { populate.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        populate.run();
        dlg.show();
    }

    private void showChess960Dialog() {
        String[] opts = {"Random Chess960 Position", "Enter Chess960 ID (0–959)"};
        new AlertDialog.Builder(this)
                .setTitle("Chess960 (Fischer Random)")
                .setItems(opts, (d, w) -> {
                    if (w == 0) {
                        int id = new Random().nextInt(960);
                        game.startChess960(id);
                        engine.setChess960(true);
                        playedUci.clear();
                        forwardUci.clear();
                        setAppMode(MODE_ANALYSIS, 0);
                        triggerAnalysisIfActive();
                        Toast.makeText(this, "Started Chess960 #" + id, Toast.LENGTH_SHORT).show();
                    } else {
                        EditText inp = new EditText(this);
                        inp.setInputType(InputType.TYPE_CLASS_NUMBER);
                        inp.setHint("0 – 959 (518 = standard)");
                        new AlertDialog.Builder(this)
                                .setTitle("Chess960 Position ID")
                                .setView(inp)
                                .setPositiveButton("Start", (dd, ww) -> {
                                    int id = 518;
                                    try { id = Integer.parseInt(inp.getText().toString().trim()); } catch (Exception ignored) {}
                                    id = Math.max(0, Math.min(959, id));
                                    game.startChess960(id);
                                    engine.setChess960(true);
                                    playedUci.clear();
                                    forwardUci.clear();
                                    setAppMode(MODE_ANALYSIS, 0);
                                    triggerAnalysisIfActive();
                                    Toast.makeText(this, "Started Chess960 #" + id, Toast.LENGTH_SHORT).show();
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                })
                .show();
    }

    private void showEngineVsEngineDialog() {
        String[] names = new String[BotManager.BOTS.size()];
        for (int i = 0; i < BotManager.BOTS.size(); i++) {
            BotManager.BotProfile b = BotManager.BOTS.get(i);
            names[i] = b.name + " (" + b.elo + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Engine vs Engine: Select White")
                .setItems(names, (d, wIdx) -> {
                    eveWhiteBot = BotManager.BOTS.get(wIdx);
                    new AlertDialog.Builder(this)
                            .setTitle("Engine vs Engine: Select Black")
                            .setItems(names, (dd, bIdx) -> {
                                eveBlackBot = BotManager.BOTS.get(bIdx);
                                game.reset();
                                engine.setChess960(false);
                                playedUci.clear();
                                forwardUci.clear();
                                eveRunning = true;
                                evePaused = false;
                                setAppMode(MODE_ANALYSIS, 0);
                                Toast.makeText(this, eveWhiteBot.name + " vs " + eveBlackBot.name + " started!", Toast.LENGTH_SHORT).show();
                                triggerEveNextMove();
                            })
                            .show();
                })
                .show();
    }

    private void triggerEveNextMove() {
        if (!eveRunning || evePaused || game.isGameOver()) {
            if (game.isGameOver() && eveRunning) {
                eveRunning = false;
                Toast.makeText(this, "EvE Match Over: " + game.getGameStatusText(), Toast.LENGTH_LONG).show();
            }
            return;
        }
        BotManager.BotProfile sideBot = game.isWhiteTurn() ? eveWhiteBot : eveBlackBot;
        engine.setSkillLevel(sideBot.skillLevel);
        engine.setDepth(Math.min(12, Math.max(4, sideBot.searchDepth)));
        engine.analyzeFen(game.getFen());
    }

    private void playBestMoveAndContinueEve(String bestMoveUci) {
        if (game.makeUciMove(bestMoveUci)) {
            playedUci.add(bestMoveUci);
            forwardUci.clear();
            playMoveSound(false);
            refreshAllUi();
            uiHandler.postDelayed(this::triggerEveNextMove, 350);
        } else {
            eveRunning = false;
        }
    }

    private void showPhotoRecognitionDialog() {
        String[] opts = {"Pick Screenshot / Photo from Gallery", "Capture Photo with Camera"};
        new AlertDialog.Builder(this)
                .setTitle("Photo / Camera Board Recognition")
                .setItems(opts, (d, w) -> {
                    if (w == 0) {
                        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                        pick.setType("image/*");
                        startActivityForResult(Intent.createChooser(pick, "Select Chessboard Image"), REQ_IMAGE_PICK);
                    } else {
                        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_PERM_CAMERA);
                            return;
                        }
                        Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        if (cam.resolveActivity(getPackageManager()) != null) {
                            startActivityForResult(cam, REQ_CAMERA);
                        } else {
                            Toast.makeText(this, "No camera app available", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    private void recognizeBitmapIntoEditor(Bitmap bmp, String sourceLabel) {
        Toast.makeText(this, "Scanning " + sourceLabel + "…", Toast.LENGTH_SHORT).show();
        bgExecutor.execute(() -> {
            ScreenBoardDetector.DetectionResult det = ScreenBoardDetector.detectBoard(bmp, null);
            String fen = null;
            if (det != null && det.rect != null && det.rect.width() > 32 && det.rect.height() > 32) {
                Bitmap cropped = Bitmap.createBitmap(bmp, det.rect.left, det.rect.top,
                        det.rect.width(), det.rect.height());
                PieceClassifier.Templates tmpl = PieceClassifier.learnFromCroppedBoard(cropped);
                PieceClassifier.RecognitionResult rec = PieceClassifier.recognize(cropped, tmpl, true);
                if (rec != null && rec.fen != null && !rec.fen.isEmpty()) {
                    fen = rec.fen;
                }
            }
            final String finalFen = fen;
            uiHandler.post(() -> {
                if (finalFen != null && game.loadFen(finalFen)) {
                    playedUci.clear();
                    forwardUci.clear();
                    setAppMode(MODE_EDITOR, 3);
                    Toast.makeText(this, sourceLabel + " loaded into Board Editor — verify & tap Analyze", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "Could not reliably detect a chessboard in " + sourceLabel, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void showHardwareBoardDialog() {
        HardwareBoardManager hbm = new HardwareBoardManager(this);
        HardwareBoardManager.Status st = hbm.inspectEnvironment();
        StringBuilder sb = new StringBuilder(st.message);
        if (!st.bondedDevices.isEmpty()) {
            sb.append("\n\nPaired Devices:\n• ").append(TextUtils.join("\n• ", st.bondedDevices));
        }
        new AlertDialog.Builder(this)
                .setTitle("External Electronic Chessboard")
                .setMessage(sb.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    private void showCustomBoardColorsDialog() {
        String[] presets = {"Reset to Theme Default", "Midnight Blue & Ice", "Rosewood & Cream", "Emerald & Ivory"};
        int[][] colors = {
                {0, 0},
                {Color.parseColor("#D8E2EC"), Color.parseColor("#4A6B8A")},
                {Color.parseColor("#F5E6D3"), Color.parseColor("#7D3C3C")},
                {Color.parseColor("#EDF3EA"), Color.parseColor("#3B7A57")}
        };
        new AlertDialog.Builder(this)
                .setTitle("Custom Board Colors")
                .setItems(presets, (d, w) -> {
                    if (w == 0) boardView.setTheme(boardTheme);
                    else boardView.setCustomColors(colors[w][0], colors[w][1]);
                })
                .show();
    }

    private void showEngineSelectorDialog() {
        List<EngineManager.EngineProfile> engines = engineManager.getEngines();
        String[] labels = new String[engines.size() + 1];
        for (int i = 0; i < engines.size(); i++) {
            EngineManager.EngineProfile p = engines.get(i);
            labels[i] = p.name + (p.available ? " [Ready]" : " [Missing Binary]");
        }
        labels[engines.size()] = "+ Import Custom UCI Engine Binary…";
        new AlertDialog.Builder(this)
                .setTitle("Select UCI Engine")
                .setItems(labels, (d, w) -> {
                    if (w == engines.size()) {
                        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                        pick.setType("*/*");
                        startActivityForResult(Intent.createChooser(pick, "Select ARM64 UCI Engine Binary"), REQ_CUSTOM_ENGINE);
                        return;
                    }
                    EngineManager.EngineProfile chosen = engines.get(w);
                    if (!chosen.available) {
                        Toast.makeText(this, "Engine binary not available on device", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    engineManager.setActiveEngine(chosen.id);
                    engine.setCustomBinaryPath(chosen.binaryPath);
                    engine.restart();
                    Toast.makeText(this, "Switched to " + chosen.name, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showBackupRestoreDialog() {
        String[] opts = {"Export Backup JSON (Share / Copy)", "Restore Backup from JSON File"};
        new AlertDialog.Builder(this)
                .setTitle("Backup & Restore")
                .setItems(opts, (d, w) -> {
                    if (w == 0) {
                        try {
                            String json = BackupManager.createBackupJson(this);
                            sharePgn(json);
                        } catch (Exception e) {
                            Toast.makeText(this, "Backup failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    } else {
                        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                        pick.setType("application/json");
                        startActivityForResult(Intent.createChooser(pick, "Select Backup JSON"), REQ_BACKUP_RESTORE);
                    }
                })
                .show();
    }

    private static String readAllStream(InputStream is) throws Exception {
        if (is == null) return "";
        BufferedReader br = new BufferedReader(new InputStreamReader(is));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        return sb.toString();
    }

    private static int nextInArray(int[] arr, int cur) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == cur) return arr[(i + 1) % arr.length];
        }
        return arr[0];
    }

    private void showAboutDialog() {
        showM3MessageDialog(
                "Chess Vision SF19 v" + versionName,
                "Complete Android Chess Analysis, Bots, Offline Opening Explorer, Trap Trainer, Tactical Training, Game Reports, Chess960, EvE, Lichess/Chess.com Import & Screen/Photo Vision.\n\nEngine: " + engineStatusText,
                "Data Sources & Licenses",
                () -> showM3MessageDialog("Data Sources & Licenses",
                        dataRepo.getSourcesAndLicensesText(), null, null));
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

    private void showMusicLibraryDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(10));
        root.setBackgroundColor(M3Expressive.surfaceContainer());

        // Top bar: "Music" on left, "Import" button at top right
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(10));

        TextView titleTv = new TextView(this);
        titleTv.setText("Music");
        titleTv.setTextColor(M3Expressive.onSurface());
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        header.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView importBtn = makeSmallPill("+ Import", M3Expressive.primary(), M3Expressive.onPrimary(), null);
        importBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.leftMargin = dp(10);
        header.addView(importBtn, ilp);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listCol);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));

        // Volume row
        TextView volBtn = makeSmallPill("Volume: " + Math.round(bgmManager.getVolume() * 100) + "%",
                M3Expressive.surfaceHigh(), M3Expressive.onSurface(), null);
        volBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(10);
        root.addView(volBtn, vlp);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(root)
                .setNegativeButton("Done", null)
                .create();

        importBtn.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("audio/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                dlg.dismiss();
                startActivityForResult(Intent.createChooser(pick, "Import Music File"), REQ_IMPORT_MUSIC);
            } catch (Exception e) {
                Toast.makeText(this, "No audio file picker available", Toast.LENGTH_SHORT).show();
            }
        });

        Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            listCol.removeAllViews();
            String activeId = bgmManager.getActiveTrackId();

            List<BackgroundMusicManager.MusicTrack> tracks = bgmManager.getTracks();
            for (BackgroundMusicManager.MusicTrack t : tracks) {
                boolean selected = t.id.equals(activeId);
                listCol.addView(buildMusicRow(t.name,
                        t.isDefault ? "Default · Plays on launch" : "Imported track",
                        selected, v -> {
                            bgmManager.selectTrack(t.id);
                            renderRef[0].run();
                        }));
            }
            boolean muted = BackgroundMusicManager.TRACK_NONE.equals(activeId);
            listCol.addView(buildMusicRow("Off (Mute Music)", "Silence background music", muted, v -> {
                bgmManager.selectTrack(BackgroundMusicManager.TRACK_NONE);
                renderRef[0].run();
            }));
        };
        volBtn.setOnClickListener(v -> {
            int cur = Math.round(bgmManager.getVolume() * 100);
            int next = nextInArray(new int[]{25, 50, 75, 100}, cur);
            bgmManager.setVolume(next / 100f);
            volBtn.setText("Volume: " + next + "%");
        });
        renderRef[0].run();
        dlg.show();
    }

    private LinearLayout buildMusicRow(String title, String subtitle, boolean selected, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setBackground(M3Expressive.rippleSurface(this,
                selected ? M3Expressive.surfaceHigh() : M3Expressive.surfaceLow(),
                Color.argb(40, 255, 255, 255), 14f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(8);
        row.setLayoutParams(rlp);
        row.setOnClickListener(onClick);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(M3Expressive.onSurface());
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTitle.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(M3Expressive.onSurfaceVariant());
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        textCol.addView(tvSub);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = dp(10);
        row.addView(textCol, tlp);

        // Right-side circle that lights up with a tick when selected
        TextView circle = new TextView(this);
        circle.setGravity(Gravity.CENTER);
        circle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        circle.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        if (selected) {
            gd.setColor(Color.parseColor("#6DD58C"));
            gd.setStroke(dp(2), Color.parseColor("#A5F3BE"));
            circle.setText("✓");
            circle.setTextColor(Color.parseColor("#0B2616"));
        } else {
            gd.setColor(Color.TRANSPARENT);
            gd.setStroke(dp(2), M3Expressive.outlineVariant());
            circle.setText("");
        }
        circle.setBackground(gd);
        row.addView(circle, new LinearLayout.LayoutParams(dp(26), dp(26)));
        return row;
    }

    private String getFileDisplayName(Uri uri) {
        if (uri == null) return "Imported Music";
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (n != null && !n.trim().isEmpty()) return n;
                }
            }
        } catch (Exception ignored) {}
        String last = uri.getLastPathSegment();
        return (last != null && !last.isEmpty()) ? last : "Imported Music";
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (this.bgmManager != null) this.bgmManager.resume();
    }

    @Override
    protected void onPause() {
        if (this.bgmManager != null) this.bgmManager.pause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(fenReceiver); } catch (Exception ignored) {}
        if (this.bgmManager != null) this.bgmManager.release();
        if (this.soundManager != null) this.soundManager.shutdown();
        if (this.dataRepo != null) this.dataRepo.close();
        if (this.engine != null) this.engine.destroy();
        this.bgExecutor.shutdownNow();
        super.onDestroy();
    }
}
