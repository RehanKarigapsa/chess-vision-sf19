package com.chessvision.sf19;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Chess Vision Revamp (v3.0.0) — 100% Offline Lichess-style Chess Suite powered by Stockfish 19.
 * Features:
 * - Clean 5-tab mobile UI (Home, Analysis, Play, Learn, More)
 * - Live Analysis Board with Stockfish 19 MultiPV, eval bar, eval graph, arrows, threats, PGN/FEN import/export
 * - Full Game Review (Quick & Deep) with Lichess Win% & Accuracy model, Pause/Resume/Cancel, Mistake Retry
 * - Full-screen Opening Explorer & Traps Catalog (offline CC0 data)
 * - Play vs Stockfish (Levels 1-8 + personalities) & Pass-and-Play with dual Chess Clock
 * - Standalone Dual Chess Clock with presets & custom min+inc
 * - Interactive Chess Basics Lessons with saved progress
 * - Practice Drills vs Stockfish (Checkmates, Tactics, Endgames)
 * - Offline Puzzles (Lichess CC0 CSV loader + built-in fallback)
 * - Coordinates Trainer (30s timed speed drill, saved high score)
 * - Offline Studies (multi-chapter PGN/FEN notebooks with notes)
 * - Full-screen Board Editor with exact board piece palette (PieceIconView)
 * - Background Music Library & Import (kept from Chess Vision)
 * - Chess960, Local Backup/Restore, Saved Games & Positions
 */
public class MainActivity extends Activity {

    private static final String PREFS = "chess_vision_revamp_prefs";
    private static final int REQ_IMPORT_PGN_FILE = 2001;
    private static final int REQ_IMPORT_MUSIC = 2002;
    private static final int REQ_RESTORE_BACKUP = 2003;

    // Tabs
    private static final int TAB_HOME = 0;
    private static final int TAB_ANALYSIS = 1;
    private static final int TAB_PLAY = 2;
    private static final int TAB_LEARN = 3;
    private static final int TAB_MORE = 4;

    // Board modes
    private static final int MODE_ANALYSIS = 0;
    private static final int MODE_PLAY_AI = 1;
    private static final int MODE_PLAY_OTB = 2;
    private static final int MODE_LESSON = 3;
    private static final int MODE_PUZZLE = 4;
    private static final int MODE_PRACTICE = 5;
    private static final int MODE_COORDS = 6;
    private static final int MODE_RETRY = 7;

    // Review states
    private static final int REVIEW_NONE = 0;
    private static final int REVIEW_RUNNING = 1;
    private static final int REVIEW_DONE = 2;

    // Prefs keys
    private static final String KEY_DEPTH = "sf_depth";
    private static final String KEY_MOVETIME_MS = "sf_movetime_ms";
    private static final String KEY_THREADS = "sf_threads";
    private static final String KEY_HASH = "sf_hash_mb";
    private static final String KEY_MULTIPV = "sf_multipv";
    private static final String KEY_THEME = "board_theme";
    private static final String KEY_PIECE_STYLE = "piece_style";
    private static final String KEY_COORDS = "show_coords";
    private static final String KEY_ARROW = "show_arrow";
    private static final String KEY_THREATS = "show_threats";
    private static final String KEY_SOUND = "sound_enabled";
    private static final String KEY_HAPTIC = "haptic_enabled";
    private static final String KEY_ANIM_SPEED = "anim_speed_ms";
    private static final String KEY_QUICK_USE_TIME = "quick_use_time";
    private static final String KEY_QUICK_DEPTH = "quick_depth";
    private static final String KEY_QUICK_TIME_MS = "quick_time_ms";
    private static final String KEY_DEEP_USE_TIME = "deep_use_time";
    private static final String KEY_DEEP_DEPTH = "deep_depth";
    private static final String KEY_DEEP_TIME_MS = "deep_time_ms";
    private static final String KEY_DEEP_LINES = "deep_lines";
    private static final String KEY_SMART_ANALYSIS = "smart_analysis";

    private SharedPreferences prefs;
    private final ChessGame game = new ChessGame();
    private final List<String> playedUci = new ArrayList<>();
    private final List<String> forwardUci = new ArrayList<>();
    private final StockfishEngine.AnalysisLine[] pvLines = new StockfishEngine.AnalysisLine[5];
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private StockfishEngine engine;
    private SoundFeedbackManager soundManager;
    private BackgroundMusicManager bgmManager;
    private ChessDataRepository dataRepo;

    // Settings
    private int maxDepth = 18;
    private int moveTimeMs = 0;
    private int threads = 4;
    private int hashMb = 64;
    private int multiPv = 2;
    private int boardTheme = ChessBoardView.THEME_WOOD;
    private int pieceStyle = ChessBoardView.PIECE_CLASSIC;
    private boolean showCoords = true;
    private boolean showArrow = true;
    private boolean showThreats = false;
    private boolean soundEnabled = true;
    private boolean hapticEnabled = true;
    private int animSpeedMs = 120;
    private boolean quickUseTime = false;
    private int quickDepth = 16;
    private int quickTimeMs = 500;
    private boolean deepUseTime = false;
    private int deepDepth = 22;
    private int deepTimeMs = 1500;
    private int deepEngineLines = 1;
    private boolean smartAnalysis = false;
    private String versionName = "3.0.0";
    private String engineStatus = "Starting Stockfish 19…";

    // Runtime state
    private int activeTab = TAB_HOME;
    private int boardMode = MODE_ANALYSIS;
    private boolean liveAnalysisOn = true;
    private BotManager.BotProfile activeBot = BotManager.BOTS.get(3);
    private boolean userPlaysWhite = true;

    // Review state
    private int reviewState = REVIEW_NONE;
    private volatile boolean reviewCancel = false;
    private volatile boolean reviewPaused = false;
    private final Object reviewPauseLock = new Object();
    private final AtomicLong reviewSeq = new AtomicLong(0);
    private int reviewPct = 0;
    private int reviewDone = 0;
    private int reviewTotal = 0;
    private int reviewSkipped = 0;
    private String reviewText = "";
    private GameAnalyzer.GameReport lastReport = null;
    private List<GameAnalyzer.MoveReport> retryList = null;
    private int retryIndex = 0;

    // Lesson / Puzzle / Practice / Coords state
    private ChessLessons.Lesson activeLesson = null;
    private int activeStageIdx = 0;
    private PuzzleTrainer.Puzzle activePuzzle = null;
    private int puzzleMoveIdx = 0;
    private List<PuzzleTrainer.Puzzle> allPuzzles = new ArrayList<>();
    private PracticeDrills.Drill activeDrill = null;
    private boolean coordsRunning = false;
    private boolean coordsWhite = true;
    private String coordsTarget = "e4";
    private int coordsScore = 0;
    private int coordsMisses = 0;
    private int coordsSecondsLeft = 30;
    private Runnable coordsTickRunnable = null;

    // Game clock state (for Play AI / OTB)
    private long whiteTimeMs = 0;
    private long blackTimeMs = 0;
    private long clockIncMs = 0;
    private boolean clockEnabled = false;
    private long lastClockTickMs = 0;
    private Runnable gameClockRunnable = null;

    // Root views
    private LinearLayout rootCol;
    private FrameLayout contentFrame;
    private LinearLayout navBar;
    private final TextView[] navLabels = new TextView[5];
    private final TextView[] navIcons = new TextView[5];

    // Board screen refs
    private TextView boardHeaderTitle;
    private TextView boardHeaderBadge;
    private TextView modeBannerTv;
    private LinearLayout modeBanner;
    private TextView topPlayerTv;
    private TextView bottomPlayerTv;
    private TextView topClockTv;
    private TextView bottomClockTv;
    private ChessBoardView boardView;
    private EvalBarView evalBarView;
    private EvalGraphView evalGraphView;
    private HorizontalScrollView moveStripScroll;
    private LinearLayout moveStripContainer;
    private int renderedStripPlies = 0;
    private TextView lastMovePill = null;
    private LinearLayout pvContainer;
    private TextView btnPlayLive;
    private LinearLayout reviewBar;
    private TextView reviewPctTv;
    private int renderedReviewBarState = -1;
    private long lastReviewUiMs = 0L;
    private AlertDialog currentDialog = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadPrefs();
        try {
            this.versionName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {}

        this.soundManager = new SoundFeedbackManager(this);
        this.soundManager.setSoundEnabled(this.soundEnabled);
        this.soundManager.setHapticEnabled(this.hapticEnabled);
        this.bgmManager = new BackgroundMusicManager(this);
        this.bgmManager.resume();
        this.dataRepo = new ChessDataRepository(this);
        this.bgExecutor.execute(() -> {
            this.dataRepo.ensureInitialized();
            this.allPuzzles = LichessPuzzlesLoader.load(this);
        });

        initEngine();
        buildShellUi();
        checkPreviousCrash();
        if (!handleIncomingIntent(getIntent())) {
            switchTab(TAB_HOME);
        }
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
        buildShellUi();
        switchTab(this.activeTab);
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
        stopCoordsTimer();
        stopGameClockTimer();
        this.reviewCancel = true;
        this.reviewSeq.incrementAndGet();
        synchronized (this.reviewPauseLock) { this.reviewPauseLock.notifyAll(); }
        if (this.bgmManager != null) this.bgmManager.release();
        if (this.soundManager != null) this.soundManager.shutdown();
        if (this.dataRepo != null) this.dataRepo.close();
        if (this.engine != null) this.engine.destroy();
        this.bgExecutor.shutdownNow();
        super.onDestroy();
    }

    private void loadPrefs() {
        maxDepth = Math.max(1, Math.min(30, prefs.getInt(KEY_DEPTH, 18)));
        moveTimeMs = Math.max(0, prefs.getInt(KEY_MOVETIME_MS, 0));
        threads = Math.max(1, Math.min(6, prefs.getInt(KEY_THREADS, 4)));
        hashMb = Math.max(16, Math.min(512, prefs.getInt(KEY_HASH, 64)));
        multiPv = Math.max(1, Math.min(5, prefs.getInt(KEY_MULTIPV, 2)));
        boardTheme = prefs.getInt(KEY_THEME, ChessBoardView.THEME_WOOD);
        pieceStyle = prefs.getInt(KEY_PIECE_STYLE, ChessBoardView.PIECE_CLASSIC);
        showCoords = prefs.getBoolean(KEY_COORDS, true);
        showArrow = prefs.getBoolean(KEY_ARROW, true);
        showThreats = prefs.getBoolean(KEY_THREATS, false);
        soundEnabled = prefs.getBoolean(KEY_SOUND, true);
        hapticEnabled = prefs.getBoolean(KEY_HAPTIC, true);
        animSpeedMs = prefs.getInt(KEY_ANIM_SPEED, 120);
        quickUseTime = prefs.getBoolean(KEY_QUICK_USE_TIME, false);
        quickDepth = Math.max(1, Math.min(30, prefs.getInt(KEY_QUICK_DEPTH, 16)));
        quickTimeMs = Math.max(50, prefs.getInt(KEY_QUICK_TIME_MS, 500));
        deepUseTime = prefs.getBoolean(KEY_DEEP_USE_TIME, false);
        deepDepth = Math.max(1, Math.min(30, prefs.getInt(KEY_DEEP_DEPTH, 22)));
        deepTimeMs = Math.max(50, prefs.getInt(KEY_DEEP_TIME_MS, 1500));
        deepEngineLines = Math.max(1, Math.min(5, prefs.getInt(KEY_DEEP_LINES, 1)));
        smartAnalysis = prefs.getBoolean(KEY_SMART_ANALYSIS, false);
    }

    private void initEngine() {
        this.engine = new StockfishEngine(this);
        this.engine.setThreads(this.threads);
        this.engine.setHash(this.hashMb);
        this.engine.setMultiPv(this.multiPv);
        this.engine.setDepth(this.maxDepth);
        this.engine.setMoveTimeMs(this.moveTimeMs);
        this.engine.setListener(new StockfishEngine.Listener() {
            @Override
            public void onEngineStatus(String status, boolean isSf19) {
                engineStatus = status;
                if (boardHeaderBadge != null) {
                    boardHeaderBadge.setText(isSf19 ? "SF19" : "AI");
                }
            }

            @Override
            public void onAnalysisUpdate(StockfishEngine.AnalysisLine line) {
                if (line == null || line.multipv < 1 || line.multipv > 5) return;
                pvLines[line.multipv - 1] = line;
                if (line.multipv == 1 && evalBarView != null) {
                    evalBarView.setEval(line.scoreCp, line.scoreMate, line.depth);
                    updateEngineArrows();
                }
                if (boardMode == MODE_ANALYSIS && pvContainer != null) {
                    renderPvLines();
                }
            }

            @Override
            public void onBestMove(String bestMoveUci) {
                if (boardMode == MODE_PLAY_AI || boardMode == MODE_PRACTICE) {
                    boolean aiTurn = (game.isWhiteTurn() != userPlaysWhite);
                    if (aiTurn && bestMoveUci != null && bestMoveUci.length() >= 4 && !game.isGameOver()) {
                        applyMoveOnBoard(bestMoveUci, true);
                    }
                }
            }
        });
        this.engine.start();
    }

    private void checkPreviousCrash() {
        String crash = ChessVisionApp.readAndClearCrash(this);
        if (crash != null && !crash.isEmpty()) {
            showSimpleDialog("Previous Crash Log",
                    crash.length() > 1400 ? crash.substring(0, 1400) + "\n…" : crash,
                    "Copy", () -> copyText("Crash Log", crash));
        }
    }

    private boolean handleIncomingIntent(Intent intent) {
        if (intent == null) return false;
        String action = intent.getAction();
        String txt = null;
        if (Intent.ACTION_SEND.equals(action)) {
            txt = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (txt == null || txt.trim().isEmpty()) {
                Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                if (stream != null) txt = readUriText(stream);
            }
        } else if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            txt = readUriText(intent.getData());
        }
        if (txt != null && !txt.trim().isEmpty()) {
            intent.setAction(null);
            importPgnAndAnalyze(txt, true);
            return true;
        }
        return false;
    }

    private String readUriText(Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return null;
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) >= 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            toast("Could not read file: " + e.getMessage());
            return null;
        }
    }

    // ==================== SHELL & NAVIGATION ====================

    private void buildShellUi() {
        this.rootCol = new LinearLayout(this);
        this.rootCol.setOrientation(LinearLayout.VERTICAL);
        this.rootCol.setBackgroundColor(M3Expressive.surfaceBase());
        this.rootCol.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(),
                    insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),
                    insets.getSystemWindowInsetBottom());
            return insets;
        });

        this.contentFrame = new FrameLayout(this);
        this.rootCol.addView(this.contentFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom Lichess-style Navigation Bar
        View div = new View(this);
        div.setBackgroundColor(M3Expressive.outlineVariant());
        this.rootCol.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        this.navBar = new LinearLayout(this);
        this.navBar.setOrientation(LinearLayout.HORIZONTAL);
        this.navBar.setBackgroundColor(M3Expressive.surfaceContainer());
        this.navBar.setPadding(dp(4), dp(6), dp(4), dp(6));

        String[] icons = {"⌂", "∿", "♟", "⚑", "☰"};
        String[] labels = {"Home", "Analysis", "Play", "Learn", "More"};
        for (int i = 0; i < 5; i++) {
            final int tab = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(4), dp(4), dp(4), dp(4));

            TextView ic = new TextView(this);
            ic.setText(icons[i]);
            ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
            ic.setGravity(Gravity.CENTER);
            item.addView(ic);

            TextView lbl = new TextView(this);
            lbl.setText(labels[i]);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            lbl.setSingleLine(true);
            lbl.setGravity(Gravity.CENTER);
            item.addView(lbl);

            item.setOnClickListener(v -> switchTab(tab));
            this.navIcons[i] = ic;
            this.navLabels[i] = lbl;
            this.navBar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        this.rootCol.addView(this.navBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(this.rootCol);
    }

    private void switchTab(int tab) {
        this.activeTab = tab;
        for (int i = 0; i < 5; i++) {
            int col = (i == tab) ? M3Expressive.primary() : M3Expressive.onSurfaceVariant();
            if (this.navIcons[i] != null) this.navIcons[i].setTextColor(col);
            if (this.navLabels[i] != null) {
                this.navLabels[i].setTextColor(col);
                this.navLabels[i].setTypeface(Typeface.create(Typeface.SANS_SERIF, i == tab ? Typeface.BOLD : Typeface.NORMAL));
            }
        }
        if (tab != TAB_LEARN) stopCoordsTimer();
        this.contentFrame.removeAllViews();
        if (tab == TAB_HOME) this.contentFrame.addView(buildHomeScreen());
        else if (tab == TAB_ANALYSIS) {
            this.boardMode = MODE_ANALYSIS;
            this.contentFrame.addView(buildBoardScreen());
            refreshBoardUi();
            triggerLiveAnalysis();
        } else if (tab == TAB_PLAY) this.contentFrame.addView(buildPlayHubScreen());
        else if (tab == TAB_LEARN) this.contentFrame.addView(buildLearnHubScreen());
        else this.contentFrame.addView(buildMoreHubScreen());
    }

    // ==================== TAB 0: HOME ====================

    private View buildHomeScreen() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(M3Expressive.surfaceBase());
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(16), dp(16), dp(20));
        sv.addView(col);

        // Hero Header
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(16), dp(16), dp(16), dp(16));
        hero.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.surfaceLow(), M3Expressive.outlineVariant(), 1f, 20f));

        TextView logo = new TextView(this);
        logo.setText("♞");
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        logo.setTextColor(Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(M3Expressive.gradientIconBg(this, 0xFF3692E7, 0xFF1F5D99, 16f));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(52), dp(52));
        llp.rightMargin = dp(14);
        hero.addView(logo, llp);

        LinearLayout hTxt = new LinearLayout(this);
        hTxt.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Chess Vision Revamp");
        title.setTextColor(M3Expressive.onSurface());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        hTxt.addView(title);
        TextView sub = new TextView(this);
        sub.setText("v" + versionName + " · 100% Offline · " + engineStatus);
        sub.setTextColor(M3Expressive.onSurfaceVariant());
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hTxt.addView(sub);
        hero.addView(hTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(hero, lpBottom(16));

        // 2-Column Feature Grid
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        grid.setUseDefaultMargins(false);

        addHubCard(grid, "Play Stockfish", "Levels 1–8 · Timed", "🤖", 0xFF629924, v -> showPlayBotDialog());
        addHubCard(grid, "Analysis Board", "Live SF19 MultiPV", "∿", 0xFF3692E7, v -> switchTab(TAB_ANALYSIS));
        addHubCard(grid, "Opening Explorer", "ECO, lines & traps", "📖", 0xFF7B61FF, v -> openOpeningExplorerScreen());
        addHubCard(grid, "Offline Puzzles", "Tactics & mates", "⚡", 0xFFE6A23C, v -> startPuzzleTrainer("All"));
        addHubCard(grid, "Lessons", "Pieces & chess rules", "⚑", 0xFF26A69A, v -> openLessonsDialog());
        addHubCard(grid, "Practice", "Mates & endgames", "◎", 0xFFEF5350, v -> openPracticeDialog());
        addHubCard(grid, "Coordinates", "30s square drill", "⌗", 0xFF42A5F5, v -> startCoordinatesTrainer());
        addHubCard(grid, "Chess Clock", "Over-the-board timer", "⏱", 0xFF8D6E63, v -> openStandaloneClockDialog());
        addHubCard(grid, "Board Editor", "Custom FEN setup", "✎", 0xFFAB47BC, v -> openBoardEditorScreen());
        addHubCard(grid, "Studies", "Multi-chapter PGN", "▤", 0xFF29B6F6, v -> openStudiesDialog());
        addHubCard(grid, "Music", "Default & custom BGM", "♪", 0xFFEC407A, v -> showMusicLibraryDialog());
        addHubCard(grid, "Import PGN", "Paste or load file", "⤓", 0xFF66BB6A, v -> showImportPgnDialog());

        col.addView(grid);
        return sv;
    }

    private void addHubCard(GridLayout grid, String title, String subtitle, String icon, int color, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(M3Expressive.rippleSurface(this, M3Expressive.surfaceLow(), Color.argb(40, 255, 255, 255), 16f));

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextColor(color);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        ic.setPadding(0, 0, 0, dp(6));
        card.addView(ic);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(M3Expressive.onSurface());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        t.setSingleLine(true);
        card.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(M3Expressive.onSurfaceVariant());
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        s.setSingleLine(true);
        card.addView(s);

        card.setOnClickListener(click);
        GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
        gp.width = 0;
        gp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        gp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        gp.setMargins(dp(4), dp(4), dp(4), dp(4));
        grid.addView(card, gp);
    }

    // ==================== TAB 1: ANALYSIS & UNIFIED BOARD SCREEN ====================

    private View buildBoardScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(M3Expressive.surfaceBase());

        // Top Bar: Opening / Mode Title + Engine Badge + Explorer Shortcut
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(8), dp(12), dp(6));
        top.setBackgroundColor(M3Expressive.surfaceContainer());

        this.boardHeaderTitle = new TextView(this);
        this.boardHeaderTitle.setTextColor(M3Expressive.onSurface());
        this.boardHeaderTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        this.boardHeaderTitle.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.boardHeaderTitle.setSingleLine(true);
        this.boardHeaderTitle.setEllipsize(TextUtils.TruncateAt.END);
        this.boardHeaderTitle.setOnClickListener(v -> openOpeningExplorerScreen());
        top.addView(this.boardHeaderTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        this.boardHeaderBadge = new TextView(this);
        this.boardHeaderBadge.setText("SF19");
        this.boardHeaderBadge.setTextColor(M3Expressive.onSecondaryContainer());
        this.boardHeaderBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        this.boardHeaderBadge.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        this.boardHeaderBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        this.boardHeaderBadge.setBackground(M3Expressive.roundedSurface(this, M3Expressive.secondaryContainer(), 999f));
        this.boardHeaderBadge.setOnClickListener(v -> showEngineSettingsDialog());
        top.addView(this.boardHeaderBadge);
        root.addView(top);

        // Mode Banner (Lessons / Puzzles / Practice / Coords / Review)
        this.modeBanner = new LinearLayout(this);
        this.modeBanner.setOrientation(LinearLayout.HORIZONTAL);
        this.modeBanner.setGravity(Gravity.CENTER_VERTICAL);
        this.modeBanner.setPadding(dp(12), dp(6), dp(12), dp(6));
        this.modeBanner.setBackgroundColor(M3Expressive.primaryContainer());
        this.modeBanner.setVisibility(View.GONE);
        this.modeBannerTv = new TextView(this);
        this.modeBannerTv.setTextColor(M3Expressive.onPrimaryContainer());
        this.modeBannerTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.modeBanner.addView(this.modeBannerTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(this.modeBanner);

        // Move Strip (O(1) incremental)
        this.moveStripScroll = new HorizontalScrollView(this);
        this.moveStripScroll.setHorizontalScrollBarEnabled(false);
        this.moveStripScroll.setBackgroundColor(M3Expressive.surfaceLow());
        this.moveStripScroll.setPadding(dp(8), dp(4), dp(8), dp(4));
        this.moveStripContainer = new LinearLayout(this);
        this.moveStripContainer.setOrientation(LinearLayout.HORIZONTAL);
        this.moveStripContainer.setGravity(Gravity.CENTER_VERTICAL);
        this.renderedStripPlies = 0;
        this.lastMovePill = null;
        this.moveStripScroll.addView(this.moveStripContainer);
        root.addView(this.moveStripScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));

        // Top Player Row + Clock
        LinearLayout topPlayerRow = new LinearLayout(this);
        topPlayerRow.setOrientation(LinearLayout.HORIZONTAL);
        topPlayerRow.setGravity(Gravity.CENTER_VERTICAL);
        topPlayerRow.setPadding(dp(12), dp(4), dp(12), dp(2));
        this.topPlayerTv = new TextView(this);
        this.topPlayerTv.setTextColor(M3Expressive.onSurfaceVariant());
        this.topPlayerTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.topPlayerTv.setTypeface(Typeface.DEFAULT_BOLD);
        topPlayerRow.addView(this.topPlayerTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        this.topClockTv = makeClockChip();
        topPlayerRow.addView(this.topClockTv);
        root.addView(topPlayerRow);

        // Board + Vertical Eval Bar
        LinearLayout boardRow = new LinearLayout(this);
        boardRow.setOrientation(LinearLayout.HORIZONTAL);
        boardRow.setGravity(Gravity.CENTER_VERTICAL);

        this.evalBarView = new EvalBarView(this);
        this.evalBarView.setVertical(true);
        boardRow.addView(this.evalBarView, new LinearLayout.LayoutParams(dp(18), ViewGroup.LayoutParams.MATCH_PARENT));

        this.boardView = new ChessBoardView(this);
        this.boardView.setGame(this.game);
        this.boardView.setTheme(this.boardTheme);
        this.boardView.setPieceStyle(this.pieceStyle);
        this.boardView.setShowCoords(this.showCoords);
        this.boardView.setShowArrow(this.showArrow);
        this.boardView.setShowThreats(this.showThreats);
        this.boardView.setAnimationSpeedMs(this.animSpeedMs);
        this.boardView.setOnBoardActionListener(new ChessBoardView.OnBoardActionListener() {
            @Override
            public void onMovePlayed(ChessGame.Move move) {
                handleUserBoardMove(move, false);
            }
            @Override
            public void onPromotionNeeded(int fromRow, int fromCol, int toRow, int toCol) {
                showPromotionDialog(fromRow, fromCol, toRow, toCol);
            }
            @Override
            public void onEditorSquareTapped(int row, int col) {
                if (boardMode == MODE_COORDS) {
                    handleCoordsTap(row, col);
                }
            }
        });
        boardRow.addView(this.boardView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(boardRow);

        // Bottom Player Row + Clock
        LinearLayout botPlayerRow = new LinearLayout(this);
        botPlayerRow.setOrientation(LinearLayout.HORIZONTAL);
        botPlayerRow.setGravity(Gravity.CENTER_VERTICAL);
        botPlayerRow.setPadding(dp(12), dp(2), dp(12), dp(4));
        this.bottomPlayerTv = new TextView(this);
        this.bottomPlayerTv.setTextColor(M3Expressive.onSurface());
        this.bottomPlayerTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.bottomPlayerTv.setTypeface(Typeface.DEFAULT_BOLD);
        botPlayerRow.addView(this.bottomPlayerTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        this.bottomClockTv = makeClockChip();
        botPlayerRow.addView(this.bottomClockTv);
        root.addView(botPlayerRow);

        // Scrollable Lower Area: Engine PV Lines, Eval Graph, Review Bar, Actions
        ScrollView lowerScroll = new ScrollView(this);
        lowerScroll.setVerticalScrollBarEnabled(false);
        LinearLayout lower = new LinearLayout(this);
        lower.setOrientation(LinearLayout.VERTICAL);
        lower.setPadding(dp(10), dp(4), dp(10), dp(8));
        lowerScroll.addView(lower);

        // PV Lines card
        this.pvContainer = new LinearLayout(this);
        this.pvContainer.setOrientation(LinearLayout.VERTICAL);
        this.pvContainer.setPadding(dp(10), dp(6), dp(10), dp(6));
        this.pvContainer.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceLow(), 12f));
        lower.addView(this.pvContainer, lpBottom(6));

        // Eval Graph
        this.evalGraphView = new EvalGraphView(this);
        lower.addView(this.evalGraphView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        // Review / Report Bar
        this.reviewBar = new LinearLayout(this);
        this.reviewBar.setOrientation(LinearLayout.HORIZONTAL);
        this.reviewBar.setPadding(0, dp(6), 0, dp(4));
        this.renderedReviewBarState = -1;
        this.reviewPctTv = null;
        lower.addView(this.reviewBar);

        // Quick Action Row
        HorizontalScrollView actScroll = new HorizontalScrollView(this);
        actScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setPadding(0, dp(4), 0, dp(4));

        addActionChip(actRow, "⚡ Quick Report", M3Expressive.primary(), Color.WHITE, v -> startGameReview(false));
        addActionChip(actRow, "⛶ Deep Report", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> startGameReview(true));
        addActionChip(actRow, "⚙ Report Settings", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> showGameAnalysisSettingsDialog());
        addActionChip(actRow, "📖 Explorer", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> openOpeningExplorerScreen());
        addActionChip(actRow, "⚠ Threats", showThreats ? M3Expressive.error() : M3Expressive.surfaceHigh(), Color.WHITE, v -> {
            showThreats = !showThreats;
            prefs.edit().putBoolean(KEY_THREATS, showThreats).apply();
            boardView.setShowThreats(showThreats);
            toast(showThreats ? "Threats ON" : "Threats OFF");
        });
        addActionChip(actRow, "⤓ Import PGN", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> showImportPgnDialog());
        addActionChip(actRow, "↗ Share PGN", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> shareText(game.toPgn("Chess Vision Revamp", game.getHeaderWhite(), game.getHeaderBlack())));
        addActionChip(actRow, "▤ Save Study", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> promptSaveToStudy());
        addActionChip(actRow, "✎ Editor", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> openBoardEditorScreen());
        actScroll.addView(actRow);
        lower.addView(actScroll);

        root.addView(lowerScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom Transport Controls
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(M3Expressive.surfaceContainer());
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));

        this.btnPlayLive = makeControlBtn(liveAnalysisOn ? "⏸" : "▶", v -> {
            liveAnalysisOn = !liveAnalysisOn;
            btnPlayLive.setText(liveAnalysisOn ? "⏸" : "▶");
            if (liveAnalysisOn) triggerLiveAnalysis();
            else if (engine != null) engine.stopAnalysis();
        });
        bar.addView(this.btnPlayLive, new LinearLayout.LayoutParams(0, dp(38), 1f));
        bar.addView(makeControlBtn("⇄", v -> {
            boardView.setFlipped(!boardView.isFlipped());
            updatePlayerViews();
        }), new LinearLayout.LayoutParams(0, dp(38), 1f));
        bar.addView(makeControlBtn("⏮", v -> jumpToPly(0)), new LinearLayout.LayoutParams(0, dp(38), 1f));
        bar.addView(makeControlBtn("◀", v -> stepBack()), new LinearLayout.LayoutParams(0, dp(38), 1f));
        bar.addView(makeControlBtn("▶", v -> stepForward()), new LinearLayout.LayoutParams(0, dp(38), 1f));
        bar.addView(makeControlBtn("⏭", v -> jumpToPly(playedUci.size() + forwardUci.size())), new LinearLayout.LayoutParams(0, dp(38), 1f));
        root.addView(bar);

        return root;
    }

    private TextView makeClockChip() {
        TextView tv = new TextView(this);
        tv.setText("00:00");
        tv.setTextColor(M3Expressive.onSurface());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(dp(8), dp(2), dp(8), dp(2));
        tv.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceHigh(), 6f));
        tv.setVisibility(this.clockEnabled ? View.VISIBLE : View.GONE);
        return tv;
    }

    private TextView makeControlBtn(String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(M3Expressive.onSurface());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setOnClickListener(click);
        return tv;
    }

    private void addActionChip(LinearLayout parent, String text, int bg, int fg, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setSingleLine(true);
        tv.setPadding(dp(11), dp(7), dp(11), dp(7));
        tv.setBackground(M3Expressive.rippleSurface(this, bg, Color.argb(50, 255, 255, 255), 14f));
        tv.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        parent.addView(tv, lp);
    }

    private void handleUserBoardMove(ChessGame.Move move, boolean isCapture) {
        if (boardMode == MODE_COORDS) return;
        String uci = move.toUci();
        if (boardMode == MODE_LESSON && activeLesson != null) {
            ChessLessons.Stage st = activeLesson.stages.get(activeStageIdx);
            if (uci.equalsIgnoreCase(st.expectedUci) || (uci.length() == 5 && st.expectedUci.startsWith(uci.substring(0, 4)))) {
                soundManager.play(SoundFeedbackManager.SoundType.MOVE, boardView);
                ChessLessons.markStageComplete(prefs, st.id);
                if (activeStageIdx + 1 < activeLesson.stages.size()) {
                    activeStageIdx++;
                    toast("✓ Stage complete! Next stage…");
                    loadCurrentLessonStage();
                } else {
                    toast("★ Lesson complete: " + activeLesson.title + "!");
                    showSimpleDialog("Lesson Complete!", "You finished all stages of " + activeLesson.title + ".", "More Lessons", this::openLessonsDialog);
                }
            } else {
                game.undo();
                soundManager.play(SoundFeedbackManager.SoundType.ILLEGAL, boardView);
                toast("Hint: " + st.hint);
                boardView.invalidate();
            }
            return;
        }
        if (boardMode == MODE_PUZZLE && activePuzzle != null) {
            String expected = activePuzzle.solutionUci.get(puzzleMoveIdx);
            if (uci.equalsIgnoreCase(expected)) {
                playedUci.add(uci);
                puzzleMoveIdx++;
                soundManager.play(isCapture ? SoundFeedbackManager.SoundType.CAPTURE : SoundFeedbackManager.SoundType.MOVE, boardView);
                if (puzzleMoveIdx >= activePuzzle.solutionUci.size()) {
                    PuzzleTrainer.recordResult(prefs, activePuzzle.id, true);
                    toast("✓ Puzzle solved! " + PuzzleTrainer.getStatsSummary(prefs));
                    refreshBoardUi();
                } else {
                    String reply = activePuzzle.solutionUci.get(puzzleMoveIdx);
                    uiHandler.postDelayed(() -> {
                        if (game.makeUciMove(reply)) {
                            playedUci.add(reply);
                            puzzleMoveIdx++;
                            refreshBoardUi();
                        }
                    }, 260);
                }
            } else {
                game.undo();
                soundManager.play(SoundFeedbackManager.SoundType.ILLEGAL, boardView);
                toast("Try again! " + activePuzzle.hint);
                boardView.invalidate();
            }
            return;
        }
        if (boardMode == MODE_RETRY && retryList != null && retryIndex < retryList.size()) {
            GameAnalyzer.MoveReport mr = retryList.get(retryIndex);
            if (uci.equalsIgnoreCase(mr.bestUci)) {
                soundManager.play(SoundFeedbackManager.SoundType.MOVE, boardView);
                toast("✓ Best move found!");
                retryIndex++;
                if (retryIndex < retryList.size()) loadRetryPosition();
                else showSimpleDialog("All Mistakes Corrected!", "You solved every mistake in this game.", "Done", () -> switchTab(TAB_ANALYSIS));
            } else {
                game.undo();
                soundManager.play(SoundFeedbackManager.SoundType.ILLEGAL, boardView);
                toast("Not quite. Best move was " + mr.bestSan);
                boardView.invalidate();
            }
            return;
        }

        // Standard Analysis / Play AI / Play OTB / Practice
        playedUci.add(uci);
        forwardUci.clear();
        if (clockEnabled) {
            if (!game.isWhiteTurn()) whiteTimeMs += clockIncMs;
            else blackTimeMs += clockIncMs;
        }
        soundManager.play(game.isCheckmate() ? SoundFeedbackManager.SoundType.CHECKMATE
                : (game.isKingInCheck(game.isWhiteTurn()) ? SoundFeedbackManager.SoundType.CHECK
                : (isCapture ? SoundFeedbackManager.SoundType.CAPTURE : SoundFeedbackManager.SoundType.MOVE)), boardView);
        refreshBoardUi();
        if (game.isGameOver()) {
            stopGameClockTimer();
            if (boardMode == MODE_PRACTICE && activeDrill != null) {
                PracticeDrills.markCompleted(prefs, activeDrill.id);
                showSimpleDialog("Drill Complete!", activeDrill.title + " finished: " + game.getGameStatusText(), "More Drills", this::openPracticeDialog);
            } else {
                showSimpleDialog("Game Over", game.getGameStatusText(), "Analyze", () -> switchTab(TAB_ANALYSIS));
            }
            return;
        }
        if (boardMode == MODE_ANALYSIS && liveAnalysisOn) triggerLiveAnalysis();
        else if ((boardMode == MODE_PLAY_AI || boardMode == MODE_PRACTICE) && game.isWhiteTurn() != userPlaysWhite) {
            triggerAiReply();
        }
    }

    private void applyMoveOnBoard(String uci, boolean fromAi) {
        int[] to = ChessGame.parseSq(uci.substring(2, 4));
        boolean cap = to != null && game.getPiece(to[0], to[1]) != '.';
        if (!game.makeUciMove(uci)) return;
        playedUci.add(uci);
        forwardUci.clear();
        if (clockEnabled) {
            if (!game.isWhiteTurn()) whiteTimeMs += clockIncMs;
            else blackTimeMs += clockIncMs;
        }
        soundManager.play(game.isCheckmate() ? SoundFeedbackManager.SoundType.CHECKMATE
                : (game.isKingInCheck(game.isWhiteTurn()) ? SoundFeedbackManager.SoundType.CHECK
                : (cap ? SoundFeedbackManager.SoundType.CAPTURE : SoundFeedbackManager.SoundType.MOVE)), boardView);
        refreshBoardUi();
        if (game.isGameOver()) {
            stopGameClockTimer();
            if (boardMode == MODE_PRACTICE && activeDrill != null && (game.isCheckmate() || "Philidor Defense (Draw)".equals(activeDrill.title))) {
                PracticeDrills.markCompleted(prefs, activeDrill.id);
            }
            showSimpleDialog("Game Over", game.getGameStatusText(), "Analyze", () -> switchTab(TAB_ANALYSIS));
        }
    }

    private void triggerAiReply() {
        if (engine == null) return;
        if (boardMode == MODE_PLAY_AI && activeBot != null) {
            String book = BotManager.pickBookMove(activeBot, playedUci);
            if (book != null) {
                uiHandler.postDelayed(() -> applyMoveOnBoard(book, true), 250);
                return;
            }
            engine.setSkillLevel(activeBot.skillLevel);
            engine.setDepth(activeBot.searchDepth);
            engine.setMoveTimeMs(0);
        } else {
            engine.setSkillLevel(20);
            engine.setDepth(12);
            engine.setMoveTimeMs(0);
        }
        engine.analyzeFen(game.getFen());
    }

    private void triggerLiveAnalysis() {
        if (reviewState == REVIEW_RUNNING || boardMode != MODE_ANALYSIS || !liveAnalysisOn || engine == null) return;
        for (int i = 0; i < 5; i++) pvLines[i] = null;
        engine.setSkillLevel(20);
        engine.setDepth(this.maxDepth);
        engine.setMoveTimeMs(this.moveTimeMs);
        engine.setMultiPv(this.multiPv);
        engine.analyzeFen(game.getFen());
    }

    private void updateEngineArrows() {
        if (boardView == null) return;
        if (!showArrow || boardMode != MODE_ANALYSIS) {
            boardView.setCandidateMoves(null);
            return;
        }
        List<String> list = new ArrayList<>();
        for (int i = 0; i < Math.min(multiPv, pvLines.length); i++) {
            if (pvLines[i] != null && pvLines[i].bestMoveUci != null) {
                list.add(pvLines[i].bestMoveUci);
            }
        }
        boardView.setCandidateMoves(list);
    }

    private void renderPvLines() {
        if (pvContainer == null) return;
        pvContainer.removeAllViews();
        boolean any = false;
        for (int i = 0; i < Math.min(multiPv, pvLines.length); i++) {
            StockfishEngine.AnalysisLine l = pvLines[i];
            if (l == null) continue;
            any = true;
            TextView tv = new TextView(this);
            String score = l.scoreMate != null ? ("M" + l.scoreMate)
                    : String.format(Locale.US, "%+.2f", (l.scoreCp != null ? l.scoreCp : 0) / 100.0);
            tv.setText(score + "  d" + l.depth + "  " + (l.pv != null ? l.pv : l.bestMoveUci));
            tv.setTextColor(i == 0 ? M3Expressive.onSurface() : M3Expressive.onSurfaceVariant());
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tv.setTypeface(Typeface.MONOSPACE, i == 0 ? Typeface.BOLD : Typeface.NORMAL);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            pvContainer.addView(tv);
        }
        if (!any) {
            TextView idle = new TextView(this);
            idle.setText(liveAnalysisOn ? ("Analyzing… (" + engineStatus + ")") : "Engine paused");
            idle.setTextColor(M3Expressive.onSurfaceVariant());
            idle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pvContainer.addView(idle);
        }
    }

    private void refreshBoardUi() {
        if (boardHeaderTitle != null) {
            if (boardMode == MODE_ANALYSIS) {
                boardHeaderTitle.setText(OpeningsBook.identify(playedUci));
            } else if (boardMode == MODE_PLAY_AI && activeBot != null) {
                boardHeaderTitle.setText("vs " + activeBot.name);
            } else if (boardMode == MODE_PLAY_OTB) {
                boardHeaderTitle.setText("Over the Board");
            } else if (boardMode == MODE_LESSON && activeLesson != null) {
                boardHeaderTitle.setText("Lesson: " + activeLesson.title);
            } else if (boardMode == MODE_PUZZLE && activePuzzle != null) {
                boardHeaderTitle.setText(activePuzzle.title);
            } else if (boardMode == MODE_PRACTICE && activeDrill != null) {
                boardHeaderTitle.setText("Practice: " + activeDrill.title);
            } else if (boardMode == MODE_COORDS) {
                boardHeaderTitle.setText("Coordinates Trainer");
            }
        }
        updatePlayerViews();
        renderMoveStrip();
        renderPvLines();
        renderReviewBar();
        if (boardView != null) boardView.invalidate();
    }

    private void updatePlayerViews() {
        if (topPlayerTv == null || bottomPlayerTv == null) return;
        boolean wTurn = game.isWhiteTurn();
        String wLabel = (wTurn ? "● " : "○ ") + game.getHeaderWhite()
                + (game.getHeaderWhiteElo().isEmpty() ? "" : " (" + game.getHeaderWhiteElo() + ")");
        String bLabel = (!wTurn ? "● " : "○ ") + game.getHeaderBlack()
                + (game.getHeaderBlackElo().isEmpty() ? "" : " (" + game.getHeaderBlackElo() + ")");
        if (boardView != null && boardView.isFlipped()) {
            topPlayerTv.setText(wLabel);
            bottomPlayerTv.setText(bLabel);
            if (topClockTv != null) topClockTv.setText(formatClock(whiteTimeMs));
            if (bottomClockTv != null) bottomClockTv.setText(formatClock(blackTimeMs));
        } else {
            topPlayerTv.setText(bLabel);
            bottomPlayerTv.setText(wLabel);
            if (topClockTv != null) topClockTv.setText(formatClock(blackTimeMs));
            if (bottomClockTv != null) bottomClockTv.setText(formatClock(whiteTimeMs));
        }
        if (topClockTv != null) topClockTv.setVisibility(clockEnabled ? View.VISIBLE : View.GONE);
        if (bottomClockTv != null) bottomClockTv.setVisibility(clockEnabled ? View.VISIBLE : View.GONE);
    }

    private void renderMoveStrip() {
        if (moveStripContainer == null) return;
        List<String> sans = game.getSanHistory();
        if (sans.isEmpty()) {
            moveStripContainer.removeAllViews();
            renderedStripPlies = 0;
            lastMovePill = null;
            TextView tv = new TextView(this);
            tv.setText(game.getGameStatusText());
            tv.setTextColor(M3Expressive.onSurfaceVariant());
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            moveStripContainer.addView(tv);
            return;
        }
        int start = 0;
        if (renderedStripPlies > 0 && sans.size() >= renderedStripPlies && moveStripContainer.getChildCount() > 0) {
            if (sans.size() == renderedStripPlies) return;
            if (lastMovePill != null) {
                lastMovePill.setTypeface(Typeface.DEFAULT);
                lastMovePill.setTextColor(M3Expressive.onSurface());
                lastMovePill.setBackground(null);
            }
            start = renderedStripPlies;
        } else {
            moveStripContainer.removeAllViews();
            renderedStripPlies = 0;
            lastMovePill = null;
        }
        for (int i = start; i < sans.size(); i++) {
            if (i % 2 == 0) {
                TextView num = new TextView(this);
                num.setText(((i / 2) + 1) + ". ");
                num.setTextColor(M3Expressive.onSurfaceVariant());
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                moveStripContainer.addView(num);
            }
            boolean cur = (i == sans.size() - 1);
            TextView pill = new TextView(this);
            pill.setText(sans.get(i));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pill.setTypeface(Typeface.create(Typeface.SANS_SERIF, cur ? Typeface.BOLD : Typeface.NORMAL));
            pill.setTextColor(cur ? M3Expressive.onPrimaryContainer() : M3Expressive.onSurface());
            pill.setPadding(dp(7), dp(2), dp(7), dp(2));
            if (cur) {
                pill.setBackground(M3Expressive.roundedSurface(this, M3Expressive.primaryContainer(), 999f));
                lastMovePill = pill;
            }
            moveStripContainer.addView(pill);
        }
        renderedStripPlies = sans.size();
        moveStripScroll.post(() -> moveStripScroll.fullScroll(View.FOCUS_RIGHT));
    }

    private void stepBack() {
        if (!playedUci.isEmpty() && game.undo()) {
            forwardUci.add(0, playedUci.remove(playedUci.size() - 1));
            refreshBoardUi();
            triggerLiveAnalysis();
        }
    }

    private void stepForward() {
        if (!forwardUci.isEmpty()) {
            String uci = forwardUci.remove(0);
            if (game.makeUciMove(uci)) {
                playedUci.add(uci);
                refreshBoardUi();
                triggerLiveAnalysis();
            }
        }
    }

    private void jumpToPly(int target) {
        while (playedUci.size() > target && game.undo()) {
            forwardUci.add(0, playedUci.remove(playedUci.size() - 1));
        }
        while (playedUci.size() < target && !forwardUci.isEmpty()) {
            String uci = forwardUci.remove(0);
            if (game.makeUciMove(uci)) playedUci.add(uci);
        }
        refreshBoardUi();
        triggerLiveAnalysis();
    }

    // ==================== GAME REVIEW (LICHESS WIN% & ACCURACY) ====================

    private void startGameReview(boolean isDeep) {
        if (playedUci.isEmpty()) {
            toast("Load or play a game first.");
            return;
        }
        loadPrefs();
        final List<String> movesCopy = new ArrayList<>(playedUci);
        final boolean useTime = isDeep ? deepUseTime : quickUseTime;
        final int targetDepth = isDeep ? deepDepth : quickDepth;
        final int targetTimeMs = isDeep ? deepTimeMs : quickTimeMs;
        final int linesCount = isDeep ? deepEngineLines : 1;

        this.reviewCancel = false;
        this.reviewPaused = false;
        final long sessionId = this.reviewSeq.incrementAndGet();
        this.reviewState = REVIEW_RUNNING;
        this.reviewPct = 0;
        this.reviewDone = 0;
        this.reviewTotal = movesCopy.size();
        this.reviewSkipped = 0;
        this.reviewText = useTime
                ? ("Analyzing 0/" + reviewTotal + " · Time " + formatSec(targetTimeMs))
                : ("Analyzing 0/" + reviewTotal + " · Depth " + targetDepth);
        if (this.engine != null) this.engine.setReportActive(true);
        if (this.modeBanner != null && this.modeBannerTv != null) {
            this.modeBanner.setVisibility(View.VISIBLE);
            this.modeBannerTv.setText(this.reviewText);
        }
        this.renderedReviewBarState = -1;
        this.game.resetToStartPreservingHeaders();
        this.playedUci.clear();
        this.forwardUci.clear();
        this.renderedStripPlies = 0;
        refreshBoardUi();
        final String startFen = this.game.getInitialFen();

        bgExecutor.execute(() -> {
            try {
                GameAnalyzer.GameReport rep = new GameAnalyzer.GameReport();
                ChessGame sim = new ChessGame();
                if (startFen != null && !startFen.isEmpty()) sim.loadFen(startFen);
                int total = movesCopy.size();
                rep.evalGraphCp.add(20);
                double wAccSum = 0, bAccSum = 0, openSum = 0, midSum = 0, endSum = 0;
                long wLoss = 0, bLoss = 0;
                int wCnt = 0, bCnt = 0, oCnt = 0, mCnt = 0, eCnt = 0;
                StringBuilder pgn = new StringBuilder("[Event \"Chess Vision Revamp Report\"]\n\n");
                StockfishEngine.AnalysisLine carried = null;

                for (int i = 0; i < total; i++) {
                    synchronized (reviewPauseLock) {
                        while (reviewPaused && !reviewCancel && reviewSeq.get() == sessionId) {
                            try { reviewPauseLock.wait(400); } catch (InterruptedException ignored) { break; }
                        }
                    }
                    if (reviewCancel || reviewSeq.get() != sessionId) return;
                    String uci = movesCopy.get(i);
                    boolean white = sim.isWhiteTurn();
                    String fenBefore = sim.getFen();
                    boolean forced = sim.getLegalMoves().size() == 1;
                    int evalD = targetDepth;
                    int evalT = targetTimeMs;
                    if (smartAnalysis) {
                        int n = sim.getLegalMoves().size();
                        if (useTime) evalT = n > 30 ? (int) (evalT * 1.25) : Math.max(150, (int) (evalT * 0.85));
                        else evalD = n > 30 ? Math.min(30, evalD + 2) : Math.max(1, evalD - 1);
                    }

                    StockfishEngine.AnalysisLine beforeLine = (carried != null && !smartAnalysis)
                            ? carried
                            : engine.evaluatePositionSync(fenBefore, evalD, evalT, useTime, linesCount);
                    if (reviewCancel || reviewSeq.get() != sessionId) return;

                    String playedSan = sim.uciToSan(uci);
                    sim.makeUciMove(uci);
                    StockfishEngine.AnalysisLine afterLine = engine.evaluatePositionSync(sim.getFen(), evalD, evalT, useTime, linesCount);
                    if (reviewCancel || reviewSeq.get() != sessionId) return;
                    carried = afterLine;

                    final int completed = i + 1;
                    final int pct = (completed == total) ? 100 : Math.min(99, (completed * 100) / total);
                    if (beforeLine == null || afterLine == null) {
                        reviewSkipped++;
                        final String fUci = uci;
                        uiHandler.post(() -> {
                            if (reviewCancel || reviewSeq.get() != sessionId) return;
                            if (game.makeUciMove(fUci)) playedUci.add(fUci);
                            reviewDone = completed;
                            reviewPct = pct;
                            renderReviewBar();
                        });
                        continue;
                    }

                    int evalBefore = beforeLine.scoreMate != null ? (beforeLine.scoreMate > 0 ? 1500 : -1500)
                            : (beforeLine.scoreCp != null ? beforeLine.scoreCp : 0);
                    int evalAfter = afterLine.scoreMate != null ? (afterLine.scoreMate > 0 ? 1500 : -1500)
                            : (afterLine.scoreCp != null ? afterLine.scoreCp : evalBefore);
                    int ebMover = white ? evalBefore : -evalBefore;
                    int eaMover = white ? evalAfter : -evalAfter;
                    double winBefore = GameAnalyzer.winPercent(ebMover);
                    double winAfter = GameAnalyzer.winPercent(eaMover);
                    String bestUci = beforeLine.bestMoveUci != null ? beforeLine.bestMoveUci : uci;
                    if (uci.equalsIgnoreCase(bestUci)) winAfter = Math.max(winAfter, winBefore);
                    int loss = uci.equalsIgnoreCase(bestUci) ? 0 : Math.max(0, ebMover - eaMover);
                    GameAnalyzer.Classification cls = GameAnalyzer.classifyByWinLoss(winBefore, winAfter, uci.equalsIgnoreCase(bestUci), forced);
                    double moveAcc = GameAnalyzer.accuracyFromWinLoss(winBefore, winAfter);

                    GameAnalyzer.MoveReport mr = new GameAnalyzer.MoveReport();
                    mr.ply = completed;
                    mr.whiteMove = white;
                    mr.fenBefore = fenBefore;
                    mr.playedSan = playedSan;
                    mr.playedUci = uci;
                    mr.bestUci = bestUci;
                    mr.bestSan = uci.equalsIgnoreCase(bestUci) ? playedSan : bestUci;
                    mr.bestPv = beforeLine.pv != null ? beforeLine.pv : bestUci;
                    mr.evalBeforeCp = evalBefore;
                    mr.evalAfterCp = evalAfter;
                    mr.winBefore = winBefore;
                    mr.winAfter = winAfter;
                    mr.cpLoss = loss;
                    mr.classification = cls;
                    mr.critical = (winBefore - winAfter) >= 18.0 || cls == GameAnalyzer.Classification.MISSED_WIN;
                    mr.explanation = GameAnalyzer.buildExplanation(mr);
                    rep.moves.add(mr);
                    rep.evalGraphCp.add(evalAfter);

                    if (i < 20) { openSum += moveAcc; oCnt++; }
                    else if (i < 50) { midSum += moveAcc; mCnt++; }
                    else { endSum += moveAcc; eCnt++; }

                    if (white) {
                        wAccSum += moveAcc; wLoss += loss; wCnt++;
                        if (cls == GameAnalyzer.Classification.INACCURACY) rep.whiteInaccuracies++;
                        else if (cls == GameAnalyzer.Classification.MISTAKE) rep.whiteMistakes++;
                        else if (cls == GameAnalyzer.Classification.MISSED_WIN) rep.whiteMissedWins++;
                        else if (cls == GameAnalyzer.Classification.BLUNDER) rep.whiteBlunders++;
                    } else {
                        bAccSum += moveAcc; bLoss += loss; bCnt++;
                        if (cls == GameAnalyzer.Classification.INACCURACY) rep.blackInaccuracies++;
                        else if (cls == GameAnalyzer.Classification.MISTAKE) rep.blackMistakes++;
                        else if (cls == GameAnalyzer.Classification.MISSED_WIN) rep.blackMissedWins++;
                        else if (cls == GameAnalyzer.Classification.BLUNDER) rep.blackBlunders++;
                    }

                    if (white) pgn.append((i / 2) + 1).append(". ");
                    pgn.append(playedSan).append(' ');

                    final String fUci = uci;
                    final int fEval = evalAfter;
                    final int fDepth = afterLine.depth > 0 ? afterLine.depth : evalD;
                    final String fSan = playedSan;
                    uiHandler.post(() -> {
                        if (reviewCancel || reviewSeq.get() != sessionId) return;
                        if (game.makeUciMove(fUci)) playedUci.add(fUci);
                        if (evalBarView != null) evalBarView.setEval(fEval, null, fDepth);
                        reviewDone = completed;
                        reviewPct = pct;
                        reviewText = "Analyzing " + completed + "/" + total + " (" + fSan + ") · " + pct + "%"
                                + (reviewSkipped > 0 ? " · " + reviewSkipped + " skipped" : "");
                        if (!reviewPaused && modeBannerTv != null) modeBannerTv.setText(reviewText);
                        renderReviewBar();
                        long now = System.currentTimeMillis();
                        if (pct == 100 || now - lastReviewUiMs >= 150) {
                            lastReviewUiMs = now;
                            if (boardView != null) boardView.invalidate();
                            renderMoveStrip();
                        }
                    });
                }

                if (reviewCancel || reviewSeq.get() != sessionId) return;
                rep.whiteAccuracy = wCnt > 0 ? wAccSum / wCnt : 100.0;
                rep.blackAccuracy = bCnt > 0 ? bAccSum / bCnt : 100.0;
                rep.whiteAcpl = wCnt > 0 ? (double) wLoss / wCnt : 0.0;
                rep.blackAcpl = bCnt > 0 ? (double) bLoss / bCnt : 0.0;
                rep.openingAcc = oCnt > 0 ? openSum / oCnt : 100.0;
                rep.middlegameAcc = mCnt > 0 ? midSum / mCnt : 100.0;
                rep.endgameAcc = eCnt > 0 ? endSum / eCnt : 100.0;
                pgn.append(sim.getGameResult());
                rep.annotatedPgn = pgn.toString().trim();

                uiHandler.post(() -> {
                    if (reviewCancel || reviewSeq.get() != sessionId) return;
                    lastReport = rep;
                    reviewState = REVIEW_DONE;
                    renderedReviewBarState = -1;
                    if (modeBanner != null) modeBanner.setVisibility(View.GONE);
                    if (evalGraphView != null) evalGraphView.setEvals(rep.evalGraphCp);
                    refreshBoardUi();
                    showReportDialog(rep);
                });
            } finally {
                if (engine != null && reviewSeq.get() == sessionId) {
                    engine.setReportActive(false);
                }
            }
        });
    }

    private void renderReviewBar() {
        if (reviewBar == null) return;
        if (reviewState == REVIEW_NONE) {
            reviewBar.setVisibility(View.GONE);
            renderedReviewBarState = -1;
            reviewPctTv = null;
            return;
        }
        reviewBar.setVisibility(View.VISIBLE);
        if (reviewState == REVIEW_RUNNING && renderedReviewBarState == REVIEW_RUNNING && reviewPctTv != null) {
            reviewPctTv.setText(reviewPct + "%");
            return;
        }
        renderedReviewBarState = reviewState;
        reviewPctTv = null;
        reviewBar.removeAllViews();
        if (reviewState == REVIEW_RUNNING) {
            TextView pct = new TextView(this);
            reviewPctTv = pct;
            pct.setText(reviewPct + "%");
            pct.setTextColor(M3Expressive.warn());
            pct.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            pct.setPadding(dp(12), dp(6), dp(12), dp(6));
            pct.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceLow(), 14f));
            reviewBar.addView(pct);

            addActionChip(reviewBar, reviewPaused ? "▶ Resume" : "⏸ Pause",
                    reviewPaused ? M3Expressive.secondary() : M3Expressive.surfaceHigh(), Color.WHITE, v -> {
                        reviewPaused = !reviewPaused;
                        if (reviewPaused) {
                            if (engine != null) engine.stopAnalysis();
                            if (modeBannerTv != null) modeBannerTv.setText("Paused at " + reviewDone + "/" + reviewTotal);
                        } else {
                            synchronized (reviewPauseLock) { reviewPauseLock.notifyAll(); }
                        }
                        renderedReviewBarState = -1;
                        renderReviewBar();
                    });
            addActionChip(reviewBar, "■ Stop", M3Expressive.errorContainer(), M3Expressive.error(), v -> {
                reviewCancel = true;
                reviewPaused = false;
                synchronized (reviewPauseLock) { reviewPauseLock.notifyAll(); }
                reviewSeq.incrementAndGet();
                if (engine != null) engine.setReportActive(false);
                reviewState = REVIEW_NONE;
                if (modeBanner != null) modeBanner.setVisibility(View.GONE);
                renderReviewBar();
                toast("Analysis cancelled");
            });
        } else if (reviewState == REVIEW_DONE && lastReport != null) {
            TextView sum = new TextView(this);
            sum.setText(String.format(Locale.US, "W %.1f%% · B %.1f%%", lastReport.whiteAccuracy, lastReport.blackAccuracy));
            sum.setTextColor(M3Expressive.onSurface());
            sum.setTypeface(Typeface.DEFAULT_BOLD);
            sum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            reviewBar.addView(sum, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (!lastReport.getMistakeRetryPositions().isEmpty()) {
                addActionChip(reviewBar, "↺ Learn Mistakes", M3Expressive.primary(), Color.WHITE, v -> startMistakeRetry(lastReport));
            }
            addActionChip(reviewBar, "📋 Report", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> showReportDialog(lastReport));
        }
    }

    private void showReportDialog(GameAnalyzer.GameReport rep) {
        LinearLayout card = makeDialogCard("Game Report (Lichess Win% Model)");
        EvalGraphView g = new EvalGraphView(this);
        g.setEvals(rep.evalGraphCp);
        card.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)));

        TextView body = new TextView(this);
        body.setText(rep.summaryText());
        body.setTextColor(M3Expressive.onSurface());
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        body.setPadding(0, dp(10), 0, dp(10));
        card.addView(body);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (!rep.getMistakeRetryPositions().isEmpty()) {
            addActionChip(row, "↺ Learn from Mistakes", M3Expressive.primary(), Color.WHITE, v -> {
                dismissCurrentDialog();
                startMistakeRetry(rep);
            });
        }
        addActionChip(row, "↗ Share PGN", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> shareText(rep.annotatedPgn));
        card.addView(row);
        showCardDialog(card);
    }

    private void startMistakeRetry(GameAnalyzer.GameReport rep) {
        retryList = rep.getMistakeRetryPositions();
        if (retryList.isEmpty()) { toast("No mistakes to retry!"); return; }
        retryIndex = 0;
        boardMode = MODE_RETRY;
        switchTab(TAB_ANALYSIS);
        boardMode = MODE_RETRY;
        loadRetryPosition();
    }

    private void loadRetryPosition() {
        GameAnalyzer.MoveReport mr = retryList.get(retryIndex);
        game.loadFen(mr.fenBefore);
        playedUci.clear();
        forwardUci.clear();
        if (modeBanner != null && modeBannerTv != null) {
            modeBanner.setVisibility(View.VISIBLE);
            modeBannerTv.setText("Mistake " + (retryIndex + 1) + "/" + retryList.size() + ": Find a better move than " + mr.playedSan);
        }
        refreshBoardUi();
    }

    // ==================== TAB 2: PLAY HUB & CHESS CLOCK ====================

    private View buildPlayHubScreen() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(16), dp(16), dp(20));
        sv.addView(col);

        col.addView(makeSectionTitle("Play Offline"));
        col.addView(makeMenuCard("🤖", "Play vs Stockfish (Levels 1–8)", "Choose color, difficulty & time control", v -> showPlayBotDialog()), lpBottom(10));
        col.addView(makeMenuCard("♟", "Over the Board (Pass & Play)", "Two players on one phone with dual clock", v -> showOtbSetupDialog()), lpBottom(10));
        col.addView(makeMenuCard("⏱", "Standalone Chess Clock", "Bullet, Blitz, Rapid, Classical & custom", v -> openStandaloneClockDialog()), lpBottom(10));
        col.addView(makeMenuCard("🎲", "Chess960 (Fischer Random)", "Randomize starting back rank (0–959)", v -> showChess960Dialog()), lpBottom(10));
        col.addView(makeMenuCard("⚔", "Engine vs Engine", "Watch Stockfish battle itself offline", v -> showSimpleDialog("Engine vs Engine", "Load any position in Analysis Board and step through Stockfish's best lines!", "Open Analysis", () -> switchTab(TAB_ANALYSIS))), lpBottom(10));
        return sv;
    }

    private void showPlayBotDialog() {
        String[] labels = new String[BotManager.BOTS.size()];
        for (int i = 0; i < BotManager.BOTS.size(); i++) {
            BotManager.BotProfile b = BotManager.BOTS.get(i);
            labels[i] = b.name + " (" + b.elo + ") · " + b.style;
        }
        showMenuDialog("Choose Opponent", labels, idx -> {
            activeBot = BotManager.BOTS.get(idx);
            String[] tcs = {"Unlimited", "Bullet 1+0", "Blitz 3+2", "Blitz 5+0", "Rapid 10+0", "Rapid 15+10"};
            long[][] ms = {{0, 0}, {60000, 0}, {180000, 2000}, {300000, 0}, {600000, 0}, {900000, 10000}};
            showMenuDialog("Time Control", tcs, tcIdx -> {
                String[] sides = {"Play as White", "Play as Black", "Random Color"};
                showMenuDialog("Your Color", sides, sideIdx -> {
                    userPlaysWhite = (sideIdx == 0) || (sideIdx == 2 && new Random().nextBoolean());
                    game.reset();
                    game.setHeaders(activeBot.name, userPlaysWhite ? "You" : activeBot.name, userPlaysWhite ? activeBot.name : "You");
                    playedUci.clear();
                    forwardUci.clear();
                    setupGameClock(ms[tcIdx][0], ms[tcIdx][1]);
                    activeTab = TAB_ANALYSIS;
                    boardMode = MODE_PLAY_AI;
                    contentFrame.removeAllViews();
                    contentFrame.addView(buildBoardScreen());
                    boardView.setFlipped(!userPlaysWhite);
                    refreshBoardUi();
                    if (!userPlaysWhite) triggerAiReply();
                });
            });
        });
    }

    private void showOtbSetupDialog() {
        String[] tcs = {"Unlimited", "Bullet 1+0", "Blitz 3+2", "Blitz 5+0", "Rapid 10+0", "Rapid 15+10", "Classical 30+0"};
        long[][] ms = {{0, 0}, {60000, 0}, {180000, 2000}, {300000, 0}, {600000, 0}, {900000, 10000}, {1800000, 0}};
        showMenuDialog("Over the Board Time Control", tcs, idx -> {
            game.reset();
            game.setHeaders("Over the Board", "White", "Black");
            playedUci.clear();
            forwardUci.clear();
            setupGameClock(ms[idx][0], ms[idx][1]);
            activeTab = TAB_ANALYSIS;
            boardMode = MODE_PLAY_OTB;
            contentFrame.removeAllViews();
            contentFrame.addView(buildBoardScreen());
            refreshBoardUi();
        });
    }

    private void setupGameClock(long baseMs, long incMs) {
        stopGameClockTimer();
        if (baseMs <= 0) { clockEnabled = false; return; }
        clockEnabled = true;
        whiteTimeMs = baseMs;
        blackTimeMs = baseMs;
        clockIncMs = incMs;
        lastClockTickMs = System.currentTimeMillis();
        gameClockRunnable = new Runnable() {
            @Override
            public void run() {
                if (!clockEnabled || game.isGameOver()) return;
                long now = System.currentTimeMillis();
                long dt = now - lastClockTickMs;
                lastClockTickMs = now;
                if (game.isWhiteTurn()) whiteTimeMs = Math.max(0, whiteTimeMs - dt);
                else blackTimeMs = Math.max(0, blackTimeMs - dt);
                updatePlayerViews();
                if (whiteTimeMs == 0 || blackTimeMs == 0) {
                    toast(whiteTimeMs == 0 ? "White flagged! Black wins." : "Black flagged! White wins.");
                    stopGameClockTimer();
                    return;
                }
                uiHandler.postDelayed(this, 200);
            }
        };
        uiHandler.postDelayed(gameClockRunnable, 200);
    }

    private void stopGameClockTimer() {
        if (gameClockRunnable != null) {
            uiHandler.removeCallbacks(gameClockRunnable);
            gameClockRunnable = null;
        }
    }

    private void openStandaloneClockDialog() {
        final Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        final long[] times = {300000, 300000};
        final long[] inc = {2000};
        final int[] active = {-1}; // -1 paused, 0 white, 1 black
        final int[] moves = {0, 0};
        final long[] lastTick = {0};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(M3Expressive.surfaceBase());
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });

        TextView p2 = new TextView(this);
        p2.setTextColor(Color.WHITE);
        p2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        p2.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        p2.setGravity(Gravity.CENTER);
        p2.setRotation(180f);
        p2.setBackgroundColor(M3Expressive.surfaceLow());
        root.addView(p2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.CENTER);
        mid.setBackgroundColor(M3Expressive.surfaceContainer());
        mid.setPadding(dp(8), dp(8), dp(8), dp(8));

        TextView p1 = new TextView(this);
        p1.setTextColor(Color.WHITE);
        p1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        p1.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        p1.setGravity(Gravity.CENTER);
        p1.setBackgroundColor(M3Expressive.surfaceLow());

        Runnable paint = () -> {
            p1.setText(formatClock(times[0]) + "\n" + moves[0] + " moves");
            p2.setText(formatClock(times[1]) + "\n" + moves[1] + " moves");
            p1.setBackgroundColor(active[0] == 0 ? M3Expressive.secondary() : M3Expressive.surfaceLow());
            p2.setBackgroundColor(active[0] == 1 ? M3Expressive.secondary() : M3Expressive.surfaceLow());
        };
        paint.run();

        Handler h = new Handler(Looper.getMainLooper());
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (active[0] >= 0) {
                    long now = System.currentTimeMillis();
                    long dt = now - lastTick[0];
                    lastTick[0] = now;
                    times[active[0]] = Math.max(0, times[active[0]] - dt);
                    paint.run();
                }
                if (dlg.isShowing()) h.postDelayed(this, 100);
            }
        };
        h.postDelayed(tick, 100);

        addActionChip(mid, "⏸ Pause", M3Expressive.surfaceHigh(), Color.WHITE, v -> { active[0] = -1; paint.run(); });
        addActionChip(mid, "↺ Reset", M3Expressive.surfaceHigh(), Color.WHITE, v -> {
            active[0] = -1; times[0] = 300000; times[1] = 300000; moves[0] = 0; moves[1] = 0; paint.run();
        });
        addActionChip(mid, "⏱ Preset", M3Expressive.primary(), Color.WHITE, v -> {
            String[] ps = {"1+0 Bullet", "3+2 Blitz", "5+0 Blitz", "10+0 Rapid", "15+10 Rapid"};
            long[][] vs = {{60000, 0}, {180000, 2000}, {300000, 0}, {600000, 0}, {900000, 10000}};
            showMenuDialog("Clock Preset", ps, i -> {
                active[0] = -1; times[0] = vs[i][0]; times[1] = vs[i][0]; inc[0] = vs[i][1]; moves[0] = 0; moves[1] = 0; paint.run();
            });
        });
        addActionChip(mid, "✕ Close", M3Expressive.errorContainer(), M3Expressive.error(), v -> dlg.dismiss());

        p1.setOnClickListener(v -> {
            if (active[0] == 0) { times[0] += inc[0]; moves[0]++; }
            active[0] = 1; lastTick[0] = System.currentTimeMillis();
            soundManager.play(SoundFeedbackManager.SoundType.MOVE, p1);
            paint.run();
        });
        p2.setOnClickListener(v -> {
            if (active[0] == 1) { times[1] += inc[0]; moves[1]++; }
            active[0] = 0; lastTick[0] = System.currentTimeMillis();
            soundManager.play(SoundFeedbackManager.SoundType.MOVE, p2);
            paint.run();
        });

        root.addView(mid);
        root.addView(p1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        dlg.setContentView(root);
        dlg.show();
    }

    // ==================== TAB 3: LEARN HUB ====================

    private View buildLearnHubScreen() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(16), dp(16), dp(20));
        sv.addView(col);

        col.addView(makeSectionTitle("Learn & Train Offline"));
        col.addView(makeMenuCard("⚑", "Chess Basics Lessons", "All pieces, check, mate, castling, en passant, promotion, stalemate", v -> openLessonsDialog()), lpBottom(10));
        col.addView(makeMenuCard("◎", "Practice vs Stockfish", "Checkmates (Q+K, R+K, 2B), tactics & essential endgames", v -> openPracticeDialog()), lpBottom(10));
        col.addView(makeMenuCard("⚡", "Offline Puzzles (" + Math.max(allPuzzles.size(), PuzzleTrainer.PUZZLES.size()) + ")", PuzzleTrainer.getStatsSummary(prefs), v -> startPuzzleTrainer("All")), lpBottom(10));
        col.addView(makeMenuCard("⌗", "Coordinates Trainer", "Best W: " + CoordinatesTrainer.getBestScore(prefs, true) + " · B: " + CoordinatesTrainer.getBestScore(prefs, false), v -> startCoordinatesTrainer()), lpBottom(10));
        col.addView(makeMenuCard("📖", "Opening Traps Trainer", "Recognize & punish common opening traps", v -> openOpeningExplorerScreen()), lpBottom(10));
        return sv;
    }

    private void openLessonsDialog() {
        List<ChessLessons.Lesson> list = ChessLessons.getLessons();
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            ChessLessons.Lesson l = list.get(i);
            int d = ChessLessons.countCompleted(prefs, l);
            labels[i] = l.icon + "  " + l.title + " (" + d + "/" + l.stages.size() + ") · " + l.subtitle;
        }
        showMenuDialog("Chess Basics Lessons", labels, idx -> {
            activeLesson = list.get(idx);
            activeStageIdx = 0;
            activeTab = TAB_ANALYSIS;
            boardMode = MODE_LESSON;
            contentFrame.removeAllViews();
            contentFrame.addView(buildBoardScreen());
            loadCurrentLessonStage();
        });
    }

    private void loadCurrentLessonStage() {
        if (activeLesson == null) return;
        ChessLessons.Stage st = activeLesson.stages.get(activeStageIdx);
        game.loadFen(st.fen);
        playedUci.clear();
        forwardUci.clear();
        if (modeBanner != null && modeBannerTv != null) {
            modeBanner.setVisibility(View.VISIBLE);
            modeBannerTv.setText("Stage " + (activeStageIdx + 1) + "/" + activeLesson.stages.size() + ": " + st.instruction);
        }
        refreshBoardUi();
    }

    private void openPracticeDialog() {
        Set<String> done = PracticeDrills.getCompleted(prefs);
        String[] labels = new String[PracticeDrills.DRILLS.size()];
        for (int i = 0; i < PracticeDrills.DRILLS.size(); i++) {
            PracticeDrills.Drill d = PracticeDrills.DRILLS.get(i);
            labels[i] = (done.contains(d.id) ? "✓ " : "◎ ") + d.category + ": " + d.title + " — " + d.goalText;
        }
        showMenuDialog("Practice vs Stockfish", labels, idx -> {
            activeDrill = PracticeDrills.DRILLS.get(idx);
            userPlaysWhite = activeDrill.playAsWhite;
            game.loadFen(activeDrill.fen);
            game.setHeaders(activeDrill.title, userPlaysWhite ? "You" : "Stockfish", userPlaysWhite ? "Stockfish" : "You");
            playedUci.clear();
            forwardUci.clear();
            clockEnabled = false;
            activeTab = TAB_ANALYSIS;
            boardMode = MODE_PRACTICE;
            contentFrame.removeAllViews();
            contentFrame.addView(buildBoardScreen());
            boardView.setFlipped(!userPlaysWhite);
            if (modeBanner != null && modeBannerTv != null) {
                modeBanner.setVisibility(View.VISIBLE);
                modeBannerTv.setText(activeDrill.description);
            }
            refreshBoardUi();
            if (game.isWhiteTurn() != userPlaysWhite) triggerAiReply();
        });
    }

    private void startPuzzleTrainer(String diff) {
        if (allPuzzles.isEmpty()) allPuzzles = LichessPuzzlesLoader.load(this);
        List<PuzzleTrainer.Puzzle> pool = new ArrayList<>();
        for (PuzzleTrainer.Puzzle p : allPuzzles) {
            if ("All".equals(diff) || p.difficulty.equalsIgnoreCase(diff)) pool.add(p);
        }
        if (pool.isEmpty()) pool = allPuzzles;
        activePuzzle = pool.get(new Random().nextInt(pool.size()));
        puzzleMoveIdx = 0;
        game.loadFen(activePuzzle.fen);
        playedUci.clear();
        forwardUci.clear();
        clockEnabled = false;
        activeTab = TAB_ANALYSIS;
        boardMode = MODE_PUZZLE;
        contentFrame.removeAllViews();
        contentFrame.addView(buildBoardScreen());
        boardView.setFlipped(!game.isWhiteTurn());
        if (modeBanner != null && modeBannerTv != null) {
            modeBanner.setVisibility(View.VISIBLE);
            modeBannerTv.setText(activePuzzle.title + " · " + activePuzzle.hint);
        }
        refreshBoardUi();
    }

    private void startCoordinatesTrainer() {
        stopCoordsTimer();
        coordsScore = 0;
        coordsMisses = 0;
        coordsSecondsLeft = 30;
        coordsRunning = true;
        coordsTarget = CoordinatesTrainer.nextRandomSquare(null);
        activeTab = TAB_ANALYSIS;
        boardMode = MODE_COORDS;
        clockEnabled = false;
        game.reset();
        contentFrame.removeAllViews();
        contentFrame.addView(buildBoardScreen());
        boardView.setEditorMode(true);
        boardView.setFlipped(!coordsWhite);
        boardView.setShowCoords(false);
        updateCoordsBanner();
        refreshBoardUi();

        coordsTickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!coordsRunning || boardMode != MODE_COORDS) return;
                coordsSecondsLeft--;
                if (coordsSecondsLeft <= 0) {
                    coordsRunning = false;
                    boolean newBest = CoordinatesTrainer.recordScore(prefs, coordsWhite, coordsScore);
                    boardView.setEditorMode(false);
                    boardView.setShowCoords(showCoords);
                    showSimpleDialog("Time's Up!",
                            "Score: " + coordsScore + "  ·  Misses: " + coordsMisses
                                    + (newBest ? "\n★ New Personal Best!" : "\nBest: " + CoordinatesTrainer.getBestScore(prefs, coordsWhite)),
                            "Play Again", () -> startCoordinatesTrainer());
                    return;
                }
                updateCoordsBanner();
                uiHandler.postDelayed(this, 1000);
            }
        };
        uiHandler.postDelayed(coordsTickRunnable, 1000);
    }

    private void handleCoordsTap(int row, int col) {
        if (!coordsRunning) return;
        String sq = CoordinatesTrainer.squareName(row, col);
        if (sq.equals(coordsTarget)) {
            coordsScore++;
            soundManager.play(SoundFeedbackManager.SoundType.MOVE, boardView);
            coordsTarget = CoordinatesTrainer.nextRandomSquare(coordsTarget);
        } else {
            coordsMisses++;
            soundManager.play(SoundFeedbackManager.SoundType.ILLEGAL, boardView);
        }
        updateCoordsBanner();
    }

    private void updateCoordsBanner() {
        if (modeBanner != null && modeBannerTv != null) {
            modeBanner.setVisibility(View.VISIBLE);
            modeBannerTv.setText("TAP: " + coordsTarget.toUpperCase(Locale.US)
                    + "   ·   " + coordsSecondsLeft + "s   ·   Score: " + coordsScore + "  Miss: " + coordsMisses);
        }
    }

    private void stopCoordsTimer() {
        coordsRunning = false;
        if (coordsTickRunnable != null) {
            uiHandler.removeCallbacks(coordsTickRunnable);
            coordsTickRunnable = null;
        }
    }

    // ==================== TAB 4: MORE HUB ====================

    private View buildMoreHubScreen() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(16), dp(16), dp(20));
        sv.addView(col);

        col.addView(makeSectionTitle("Tools & Settings"));
        col.addView(makeMenuCard("📖", "Opening Explorer & Traps", "Searchable ECO, variations & traps", v -> openOpeningExplorerScreen()), lpBottom(10));
        col.addView(makeMenuCard("✎", "Board Editor", "Set up positions & copy/paste FEN", v -> openBoardEditorScreen()), lpBottom(10));
        col.addView(makeMenuCard("▤", "Studies (Offline Notebooks)", "Multi-chapter PGN/FEN studies", v -> openStudiesDialog()), lpBottom(10));
        col.addView(makeMenuCard("⤓", "Import PGN / FEN", "Paste text or pick a .pgn file", v -> showImportPgnDialog()), lpBottom(10));
        col.addView(makeMenuCard("♪", "Background Music", "Default track & import your own", v -> showMusicLibraryDialog()), lpBottom(10));
        col.addView(makeMenuCard("⚙", "Engine Settings", "Threads, Hash, MultiPV, Depth/Time", v -> showEngineSettingsDialog()), lpBottom(10));
        col.addView(makeMenuCard("⛨", "Game Analysis Settings", "Quick/Deep Report & Smart Analysis", v -> showGameAnalysisSettingsDialog()), lpBottom(10));
        col.addView(makeMenuCard("🎨", "Board & App Settings", "Themes, pieces, sounds, haptics", v -> showBoardSettingsDialog()), lpBottom(10));
        col.addView(makeMenuCard("💾", "Backup & Restore", "Local JSON backup of your data", v -> showBackupDialog()), lpBottom(10));
        col.addView(makeMenuCard("ℹ", "About Chess Vision Revamp", "Version " + versionName + " · Offline SF19", v ->
                showSimpleDialog("Chess Vision Revamp v" + versionName,
                        "100% offline Lichess-style chess suite powered by Stockfish 19.\n\nNo accounts, no ads, no internet permission required.",
                        "OK", null)), lpBottom(10));
        return sv;
    }

    // ==================== OPENING EXPLORER (FULL SCREEN) ====================

    private void openOpeningExplorerScreen() {
        final Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(M3Expressive.surfaceBase());
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(12), dp(8));
        top.setBackgroundColor(M3Expressive.surfaceContainer());
        TextView t = new TextView(this);
        t.setText("Opening Explorer & Traps");
        t.setTextColor(M3Expressive.onSurface());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(M3Expressive.onSurfaceVariant());
        close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        close.setPadding(dp(10), dp(4), dp(8), dp(4));
        close.setOnClickListener(v -> dlg.dismiss());
        top.addView(close);
        root.addView(top);

        EditText search = new EditText(this);
        search.setHint("Search opening, ECO, or trap…");
        search.setHintTextColor(M3Expressive.onSurfaceVariant());
        search.setTextColor(M3Expressive.onSurface());
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceLow(), 12f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(dp(12), dp(8), dp(12), dp(8));
        root.addView(search, slp);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(12), 0, dp(12), dp(8));
        final int[] filter = {0}; // 0 all, 1 traps
        ScrollView sv = new ScrollView(this);
        LinearLayout listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        listCol.setPadding(dp(12), 0, dp(12), dp(16));
        sv.addView(listCol);

        Runnable render = () -> {
            listCol.removeAllViews();
            String q = search.getText().toString().trim();
            List<OpeningsBook.Entry> entries = OpeningsBook.search(q, prefs);
            for (OpeningsBook.Entry e : entries) {
                if (filter[0] == 1 && !e.isTrap) continue;
                LinearLayout row = makeMenuCard(e.isTrap ? "⚠" : "📖", e.eco + " · " + e.name, e.statsSummary(), v -> {
                    dlg.dismiss();
                    game.reset();
                    playedUci.clear();
                    forwardUci.clear();
                    for (String m : e.movesUci.trim().split("\\s+")) {
                        if (game.makeUciMove(m)) playedUci.add(m);
                    }
                    switchTab(TAB_ANALYSIS);
                });
                listCol.addView(row, lpBottom(8));
            }
        };

        addActionChip(tabs, "All Openings", M3Expressive.primary(), Color.WHITE, v -> { filter[0] = 0; render.run(); });
        addActionChip(tabs, "Traps Only", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v -> { filter[0] = 1; render.run(); });
        root.addView(tabs);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        render.run();
        dlg.setContentView(root);
        dlg.show();
    }

    // ==================== BOARD EDITOR (FULL SCREEN) ====================

    private void openBoardEditorScreen() {
        final Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        final ChessGame edGame = new ChessGame();
        edGame.loadFen(game.getFen());
        final char[] selectedPiece = {'P'};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(M3Expressive.surfaceBase());
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });

        // Top controls
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(dp(12), dp(8), dp(12), dp(6));
        top.setBackgroundColor(M3Expressive.surfaceContainer());

        EditText fenBox = new EditText(this);
        fenBox.setText(edGame.getFen());
        fenBox.setTextColor(M3Expressive.onSurface());
        fenBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        fenBox.setSingleLine(true);
        fenBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        fenBox.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceLow(), 10f));

        ChessBoardView edBoard = new ChessBoardView(this);
        edBoard.setGame(edGame);
        edBoard.setEditorMode(true);
        edBoard.setTheme(boardTheme);
        edBoard.setPieceStyle(pieceStyle);
        edBoard.setOnBoardActionListener(new ChessBoardView.OnBoardActionListener() {
            @Override public void onMovePlayed(ChessGame.Move move) {}
            @Override public void onPromotionNeeded(int fromRow, int fromCol, int toRow, int toCol) {}
            @Override public void onEditorSquareTapped(int row, int col) {
                edGame.setSquare(row, col, selectedPiece[0]);
                fenBox.setText(edGame.getFen());
                edBoard.invalidate();
            }
        });

        addActionChip(top, "↺ Reset", M3Expressive.primary(), Color.WHITE, v -> { edGame.reset(); fenBox.setText(edGame.getFen()); edBoard.invalidate(); });
        addActionChip(top, "🗑 Clear", M3Expressive.errorContainer(), M3Expressive.error(), v -> { edGame.clearBoard(); fenBox.setText(edGame.getFen()); edBoard.invalidate(); });
        addActionChip(top, "Turn: W/B", M3Expressive.surfaceHigh(), Color.WHITE, v -> { edGame.setWhiteTurn(!edGame.isWhiteTurn()); fenBox.setText(edGame.getFen()); });
        root.addView(top);
        root.addView(edBoard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2-row piece palette using exact board piece graphics (PieceIconView)
        char[][] rows = {{'K', 'Q', 'R', 'B', 'N', 'P'}, {'k', 'q', 'r', 'b', 'n', 'p', '.'}};
        for (char[] rChars : rows) {
            LinearLayout pr = new LinearLayout(this);
            pr.setOrientation(LinearLayout.HORIZONTAL);
            pr.setGravity(Gravity.CENTER);
            pr.setPadding(dp(8), dp(4), dp(8), dp(4));
            for (char p : rChars) {
                PieceIconView piv = new PieceIconView(this, p);
                piv.setPieceStyle(pieceStyle);
                piv.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceLow(), 10f));
                piv.setOnClickListener(v -> {
                    selectedPiece[0] = p;
                    toast(p == '.' ? "Eraser selected" : "Selected: " + p);
                });
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(44), dp(44));
                plp.setMargins(dp(3), 0, dp(3), 0);
                pr.addView(piv, plp);
            }
            root.addView(pr);
        }

        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.setMargins(dp(12), dp(6), dp(12), dp(6));
        root.addView(fenBox, fLp);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(12), dp(8), dp(12), dp(12));
        addActionChip(bottom, "Copy FEN", M3Expressive.surfaceHigh(), Color.WHITE, v -> copyText("FEN", edGame.getFen()));
        addActionChip(bottom, "Cancel", M3Expressive.surfaceHigh(), M3Expressive.onSurfaceVariant(), v -> dlg.dismiss());
        addActionChip(bottom, "✓ Done & Analyze", M3Expressive.secondary(), Color.WHITE, v -> {
            String f = fenBox.getText().toString().trim();
            if (game.loadFen(f)) {
                playedUci.clear();
                forwardUci.clear();
                dlg.dismiss();
                switchTab(TAB_ANALYSIS);
            } else {
                toast("Invalid FEN (need both kings)");
            }
        });
        root.addView(bottom);

        dlg.setContentView(root);
        dlg.show();
    }

    // ==================== STUDIES (OFFLINE) ====================

    private void openStudiesDialog() {
        List<StudyManager.Study> list = StudyManager.loadAll(prefs);
        String[] labels = new String[list.size() + 1];
        labels[0] = "＋ Create New Study from Current Board";
        for (int i = 0; i < list.size(); i++) {
            labels[i + 1] = "▤ " + list.get(i).name + " (" + list.get(i).chapters.size() + " chapters)";
        }
        showMenuDialog("Offline Studies", labels, idx -> {
            if (idx == 0) promptSaveToStudy();
            else {
                StudyManager.Study st = list.get(idx - 1);
                String[] chs = new String[st.chapters.size() + 1];
                for (int j = 0; j < st.chapters.size(); j++) chs[j] = st.chapters.get(j).title;
                chs[st.chapters.size()] = "🗑 Delete Study";
                showMenuDialog(st.name, chs, cIdx -> {
                    if (cIdx == st.chapters.size()) {
                        StudyManager.deleteStudy(prefs, st.id);
                        toast("Study deleted");
                    } else {
                        StudyManager.Chapter ch = st.chapters.get(cIdx);
                        if (!ch.pgn.isEmpty()) game.loadPgn(ch.pgn);
                        else game.loadFen(ch.fen);
                        playedUci.clear();
                        playedUci.addAll(game.getUciHistory());
                        forwardUci.clear();
                        switchTab(TAB_ANALYSIS);
                        if (!ch.notes.isEmpty()) toast(ch.notes);
                    }
                });
            }
        });
    }

    private void promptSaveToStudy() {
        EditText nameInp = new EditText(this);
        nameInp.setHint("Study name (e.g. Sicilian Prep)");
        nameInp.setTextColor(M3Expressive.onSurface());
        LinearLayout card = makeDialogCard("Save to Study");
        card.addView(nameInp);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);
        addActionChip(row, "Save", M3Expressive.primary(), Color.WHITE, v -> {
            String n = nameInp.getText().toString().trim();
            if (n.isEmpty()) n = "My Study";
            StudyManager.createStudy(prefs, n, "Chapter 1", game.getFen(),
                    game.toPgn(n, game.getHeaderWhite(), game.getHeaderBlack()), "");
            dismissCurrentDialog();
            toast("Saved to Study: " + n);
        });
        card.addView(row);
        showCardDialog(card);
    }

    // ==================== IMPORT PGN / FEN ====================

    private void showImportPgnDialog() {
        LinearLayout card = makeDialogCard("Import PGN or FEN (Offline)");
        EditText inp = new EditText(this);
        inp.setHint("Paste PGN or FEN here…");
        inp.setHintTextColor(M3Expressive.onSurfaceVariant());
        inp.setTextColor(M3Expressive.onSurface());
        inp.setMinLines(4);
        inp.setMaxLines(7);
        inp.setPadding(dp(12), dp(10), dp(12), dp(10));
        inp.setBackground(M3Expressive.roundedSurface(this, M3Expressive.surfaceLow(), 12f));
        card.addView(inp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);
        addActionChip(row, "📋 Paste", M3Expressive.surfaceHigh(), Color.WHITE, v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                inp.setText(cm.getPrimaryClip().getItemAt(0).coerceToText(this));
            }
        });
        addActionChip(row, "📄 File", M3Expressive.surfaceHigh(), Color.WHITE, v -> {
            dismissCurrentDialog();
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("*/*");
            startActivityForResult(Intent.createChooser(pick, "Select PGN File"), REQ_IMPORT_PGN_FILE);
        });
        addActionChip(row, "Load & Review", M3Expressive.primary(), Color.WHITE, v -> {
            String raw = inp.getText().toString().trim();
            if (!raw.isEmpty()) {
                dismissCurrentDialog();
                importPgnAndAnalyze(raw, true);
            }
        });
        card.addView(row);
        showCardDialog(card);
    }

    private void importPgnAndAnalyze(String raw, boolean autoQuickReport) {
        List<String> multi = ChessGame.splitPgnGames(raw);
        if (multi.size() > 1) {
            String[] titles = new String[multi.size()];
            for (int i = 0; i < multi.size(); i++) {
                ChessGame tmp = new ChessGame();
                tmp.loadPgn(multi.get(i));
                titles[i] = "Game " + (i + 1) + ": " + tmp.getHeaderWhite() + " vs " + tmp.getHeaderBlack() + " (" + tmp.getUciHistory().size() + " plies)";
            }
            showMenuDialog("Select Game (" + multi.size() + ")", titles, idx -> loadSingleAndReview(multi.get(idx), autoQuickReport));
            return;
        }
        loadSingleAndReview(multi.isEmpty() ? raw : multi.get(0), autoQuickReport);
    }

    private void loadSingleAndReview(String raw, boolean autoQuickReport) {
        boolean ok;
        if (raw.contains("/") && !raw.contains("[") && game.loadFen(raw)) {
            playedUci.clear();
            forwardUci.clear();
            ok = true;
        } else {
            ok = game.loadPgn(raw);
            if (ok) {
                playedUci.clear();
                playedUci.addAll(game.getUciHistory());
                forwardUci.clear();
            }
        }
        if (!ok) { toast("Could not parse PGN/FEN"); return; }
        reviewState = REVIEW_NONE;
        switchTab(TAB_ANALYSIS);
        if (autoQuickReport && !playedUci.isEmpty()) startGameReview(false);
    }

    // ==================== SETTINGS, MUSIC & BACKUP ====================

    private void showEngineSettingsDialog() {
        String[] items = {
                "Depth: " + maxDepth + " (1–30)",
                "Move Time: " + (moveTimeMs == 0 ? "Depth mode" : formatSec(moveTimeMs)),
                "Threads: " + threads + " (1–6)",
                "Hash: " + hashMb + " MB (16–512)",
                "MultiPV Lines: " + multiPv + " (1–5)",
                "Status: " + engineStatus
        };
        showMenuDialog("Stockfish 19 Engine Settings", items, idx -> {
            if (idx == 0) {
                promptNumber("Analysis Depth (1–30)", String.valueOf(maxDepth), false, raw -> {
                    int v = Integer.parseInt(raw);
                    if (v < 1 || v > 30) throw new IllegalArgumentException("1–30");
                    maxDepth = v; moveTimeMs = 0;
                    prefs.edit().putInt(KEY_DEPTH, maxDepth).putInt(KEY_MOVETIME_MS, 0).apply();
                    engine.setDepth(maxDepth); engine.setMoveTimeMs(0); triggerLiveAnalysis();
                });
            } else if (idx == 1) {
                promptNumber("Move Time in seconds (e.g. 1.5)", String.valueOf(moveTimeMs / 1000.0), true, raw -> {
                    double s = Double.parseDouble(raw);
                    if (s <= 0) throw new IllegalArgumentException(">0");
                    moveTimeMs = (int) Math.round(s * 1000.0);
                    prefs.edit().putInt(KEY_MOVETIME_MS, moveTimeMs).apply();
                    engine.setMoveTimeMs(moveTimeMs); triggerLiveAnalysis();
                });
            } else if (idx == 2) {
                threads = nextIn(new int[]{1, 2, 3, 4, 5, 6}, threads);
                prefs.edit().putInt(KEY_THREADS, threads).apply();
                engine.setThreads(threads);
                toast("Threads: " + threads);
            } else if (idx == 3) {
                hashMb = nextIn(new int[]{16, 32, 64, 128, 256, 512}, hashMb);
                prefs.edit().putInt(KEY_HASH, hashMb).apply();
                engine.setHash(hashMb);
                toast("Hash: " + hashMb + " MB");
            } else if (idx == 4) {
                multiPv = nextIn(new int[]{1, 2, 3, 4, 5}, multiPv);
                prefs.edit().putInt(KEY_MULTIPV, multiPv).apply();
                engine.setMultiPv(multiPv);
                triggerLiveAnalysis();
            }
        });
    }

    private void showGameAnalysisSettingsDialog() {
        String[] items = {
                "Quick Report: " + (quickUseTime ? ("Time " + formatSec(quickTimeMs)) : ("Depth " + quickDepth)),
                "Quick Mode: Switch Time / Depth",
                "Deep Report: " + (deepUseTime ? ("Time " + formatSec(deepTimeMs)) : ("Depth " + deepDepth)),
                "Deep Mode: Switch Time / Depth",
                "Deep Engine Lines: " + deepEngineLines,
                "Smart Analysis: " + (smartAnalysis ? "ON" : "OFF")
        };
        showMenuDialog("Game Analysis Settings", items, idx -> {
            if (idx == 0) {
                if (quickUseTime) promptNumber("Quick Time (seconds)", String.valueOf(quickTimeMs / 1000.0), true, r -> {
                    quickTimeMs = Math.max(50, (int) Math.round(Double.parseDouble(r) * 1000.0));
                    saveReviewPrefs();
                });
                else promptNumber("Quick Depth (1–30)", String.valueOf(quickDepth), false, r -> {
                    quickDepth = Math.max(1, Math.min(30, Integer.parseInt(r)));
                    saveReviewPrefs();
                });
            } else if (idx == 1) { quickUseTime = !quickUseTime; saveReviewPrefs(); showGameAnalysisSettingsDialog(); }
            else if (idx == 2) {
                if (deepUseTime) promptNumber("Deep Time (seconds)", String.valueOf(deepTimeMs / 1000.0), true, r -> {
                    deepTimeMs = Math.max(50, (int) Math.round(Double.parseDouble(r) * 1000.0));
                    saveReviewPrefs();
                });
                else promptNumber("Deep Depth (1–30)", String.valueOf(deepDepth), false, r -> {
                    deepDepth = Math.max(1, Math.min(30, Integer.parseInt(r)));
                    saveReviewPrefs();
                });
            } else if (idx == 3) { deepUseTime = !deepUseTime; saveReviewPrefs(); showGameAnalysisSettingsDialog(); }
            else if (idx == 4) { deepEngineLines = nextIn(new int[]{1, 2, 3, 4, 5}, deepEngineLines); saveReviewPrefs(); showGameAnalysisSettingsDialog(); }
            else if (idx == 5) { smartAnalysis = !smartAnalysis; saveReviewPrefs(); showGameAnalysisSettingsDialog(); }
        });
    }

    private void saveReviewPrefs() {
        prefs.edit()
                .putBoolean(KEY_QUICK_USE_TIME, quickUseTime)
                .putInt(KEY_QUICK_DEPTH, quickDepth)
                .putInt(KEY_QUICK_TIME_MS, quickTimeMs)
                .putBoolean(KEY_DEEP_USE_TIME, deepUseTime)
                .putInt(KEY_DEEP_DEPTH, deepDepth)
                .putInt(KEY_DEEP_TIME_MS, deepTimeMs)
                .putInt(KEY_DEEP_LINES, deepEngineLines)
                .putBoolean(KEY_SMART_ANALYSIS, smartAnalysis)
                .apply();
    }

    private void showBoardSettingsDialog() {
        String[] items = {
                "Board Theme (cycle)",
                "Piece Style (cycle)",
                "Coordinates: " + (showCoords ? "ON" : "OFF"),
                "Best-Move Arrows: " + (showArrow ? "ON" : "OFF"),
                "Sound Effects: " + (soundEnabled ? "ON" : "OFF"),
                "Haptic Feedback: " + (hapticEnabled ? "ON" : "OFF")
        };
        showMenuDialog("Board & App Settings", items, idx -> {
            if (idx == 0) { boardTheme = (boardTheme + 1) % 4; prefs.edit().putInt(KEY_THEME, boardTheme).apply(); }
            else if (idx == 1) { pieceStyle = (pieceStyle + 1) % 3; prefs.edit().putInt(KEY_PIECE_STYLE, pieceStyle).apply(); }
            else if (idx == 2) { showCoords = !showCoords; prefs.edit().putBoolean(KEY_COORDS, showCoords).apply(); }
            else if (idx == 3) { showArrow = !showArrow; prefs.edit().putBoolean(KEY_ARROW, showArrow).apply(); }
            else if (idx == 4) { soundEnabled = !soundEnabled; prefs.edit().putBoolean(KEY_SOUND, soundEnabled).apply(); soundManager.setSoundEnabled(soundEnabled); }
            else if (idx == 5) { hapticEnabled = !hapticEnabled; prefs.edit().putBoolean(KEY_HAPTIC, hapticEnabled).apply(); soundManager.setHapticEnabled(hapticEnabled); }
            if (boardView != null) {
                boardView.setTheme(boardTheme);
                boardView.setPieceStyle(pieceStyle);
                boardView.setShowCoords(showCoords);
                boardView.setShowArrow(showArrow);
            }
            toast("Updated");
        });
    }

    private void showMusicLibraryDialog() {
        List<BackgroundMusicManager.MusicTrack> tracks = bgmManager.getTracks();
        String activeId = bgmManager.getActiveTrackId();
        String[] labels = new String[tracks.size() + 1];
        labels[0] = "＋ Import Music File";
        for (int i = 0; i < tracks.size(); i++) {
            BackgroundMusicManager.MusicTrack t = tracks.get(i);
            labels[i + 1] = (t.id.equals(activeId) ? "✓ " : "○ ") + t.name;
        }
        showMenuDialog("Background Music", labels, idx -> {
            if (idx == 0) {
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.setType("audio/*");
                startActivityForResult(Intent.createChooser(pick, "Import Music"), REQ_IMPORT_MUSIC);
            } else {
                bgmManager.selectTrack(tracks.get(idx - 1).id);
                toast("Selected: " + tracks.get(idx - 1).name);
            }
        });
    }

    private void showBackupDialog() {
        showMenuDialog("Local Backup & Restore", new String[]{"Export Backup JSON (Share)", "Restore Backup JSON"}, idx -> {
            if (idx == 0) {
                try {
                    shareText(BackupManager.createBackupJson(this));
                } catch (Exception e) { toast("Backup failed: " + e.getMessage()); }
            } else {
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.setType("*/*");
                startActivityForResult(Intent.createChooser(pick, "Select Backup JSON"), REQ_RESTORE_BACKUP);
            }
        });
    }

    private void showChess960Dialog() {
        promptNumber("Chess960 Position ID (0–959)", String.valueOf(new Random().nextInt(960)), false, raw -> {
            int id = Math.max(0, Math.min(959, Integer.parseInt(raw)));
            game.startChess960(id);
            engine.setChess960(true);
            playedUci.clear();
            forwardUci.clear();
            switchTab(TAB_ANALYSIS);
            toast("Chess960 #" + id);
        });
    }

    private void showPromotionDialog(int fromRow, int fromCol, int toRow, int toCol) {
        String[] names = {"Queen", "Rook", "Bishop", "Knight"};
        char[] chars = {'q', 'r', 'b', 'n'};
        String baseUci = ChessGame.sqName(fromRow, fromCol) + ChessGame.sqName(toRow, toCol);
        showMenuDialog("Promote Pawn", names, i -> {
            String uci = baseUci + chars[i];
            if (game.makeUciMove(uci)) {
                playedUci.add(uci);
                forwardUci.clear();
                refreshBoardUi();
                triggerLiveAnalysis();
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_IMPORT_PGN_FILE) {
            String txt = readUriText(uri);
            if (txt != null && !txt.trim().isEmpty()) importPgnAndAnalyze(txt, true);
        } else if (requestCode == REQ_IMPORT_MUSIC) {
            String name = "Imported Music";
            try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) name = c.getString(idx);
                }
            } catch (Exception ignored) {}
            final String fName = name;
            bgExecutor.execute(() -> {
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    BackgroundMusicManager.MusicTrack added = bgmManager.importTrack(fName, is);
                    uiHandler.post(() -> {
                        bgmManager.selectTrack(added.id);
                        toast("Playing: " + added.name);
                    });
                } catch (Exception e) {
                    uiHandler.post(() -> toast("Music import failed: " + e.getMessage()));
                }
            });
        } else if (requestCode == REQ_RESTORE_BACKUP) {
            try {
                String json = readUriText(uri);
                BackupManager.restoreBackupJson(this, json);
                toast("Backup restored!");
            } catch (Exception e) {
                toast("Restore failed: " + e.getMessage());
            }
        }
    }

    // ==================== UI HELPERS ====================

    private TextView makeSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(M3Expressive.onSurface());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setPadding(0, 0, 0, dp(12));
        return tv;
    }

    private LinearLayout makeMenuCard(String icon, String title, String subtitle, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        row.setBackground(M3Expressive.rippleSurface(this, M3Expressive.surfaceLow(), Color.argb(40, 255, 255, 255), 16f));

        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        ic.setTextColor(M3Expressive.primary());
        ic.setPadding(0, 0, dp(12), 0);
        row.addView(ic);

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(M3Expressive.onSurface());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        txt.addView(t);
        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(M3Expressive.onSurfaceVariant());
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        txt.addView(s);
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(click);
        return row;
    }

    private LinearLayout makeDialogCard(String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(M3Expressive.roundedSurfaceWithStroke(this, M3Expressive.surfaceContainer(), M3Expressive.outlineVariant(), 1f, 22f));
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(M3Expressive.onSurface());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(10));
        card.addView(tv);
        return card;
    }

    private void showCardDialog(View card) {
        dismissCurrentDialog();
        AlertDialog dlg = new AlertDialog.Builder(this).setView(card).create();
        currentDialog = dlg;
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dlg.show();
    }

    private void dismissCurrentDialog() {
        if (currentDialog != null && currentDialog.isShowing()) currentDialog.dismiss();
        currentDialog = null;
    }

    private interface OnPick { void pick(int idx); }
    private interface OnValid { void accept(String raw); }

    private void showMenuDialog(String title, String[] items, OnPick onPick) {
        LinearLayout card = makeDialogCard(title);
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView r = new TextView(this);
            r.setText(items[i]);
            r.setTextColor(M3Expressive.onSurface());
            r.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            r.setPadding(dp(12), dp(11), dp(12), dp(11));
            r.setBackground(M3Expressive.rippleSurface(this, M3Expressive.surfaceLow(), Color.argb(40, 255, 255, 255), 12f));
            r.setOnClickListener(v -> { dismissCurrentDialog(); onPick.pick(idx); });
            col.addView(r, lpBottom(6));
        }
        showCardDialog(card);
    }

    private void showSimpleDialog(String title, String msg, String btnText, Runnable onBtn) {
        LinearLayout card = makeDialogCard(title);
        TextView m = new TextView(this);
        m.setText(msg);
        m.setTextColor(M3Expressive.onSurfaceVariant());
        m.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        m.setPadding(0, 0, 0, dp(12));
        card.addView(m);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        addActionChip(row, btnText, M3Expressive.primary(), Color.WHITE, v -> {
            dismissCurrentDialog();
            if (onBtn != null) onBtn.run();
        });
        card.addView(row);
        showCardDialog(card);
    }

    private void promptNumber(String title, String initial, boolean decimal, OnValid onValid) {
        LinearLayout card = makeDialogCard(title);
        EditText inp = new EditText(this);
        inp.setText(initial);
        inp.setSelection(initial.length());
        inp.setTextColor(M3Expressive.onSurface());
        inp.setSingleLine(true);
        inp.setInputType(decimal ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL) : InputType.TYPE_CLASS_NUMBER);
        inp.setPadding(dp(12), dp(10), dp(12), dp(10));
        inp.setBackground(M3Expressive.roundedSurfaceWithStroke(this, M3Expressive.surfaceLow(), M3Expressive.primary(), 1.5f, 12f));
        card.addView(inp);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, dp(12), 0, 0);
        addActionChip(row, "Cancel", M3Expressive.surfaceHigh(), M3Expressive.onSurfaceVariant(), v -> dismissCurrentDialog());
        addActionChip(row, "OK", M3Expressive.primary(), Color.WHITE, v -> {
            String raw = inp.getText().toString().trim();
            try {
                onValid.accept(raw);
                dismissCurrentDialog();
            } catch (Exception e) {
                toast("Invalid value");
            }
        });
        card.addView(row);
        showCardDialog(card);
        if (currentDialog != null && currentDialog.getWindow() != null) {
            currentDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
    }

    private void copyText(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast("Copied " + label);
        }
    }

    private void shareText(String text) {
        Intent s = new Intent(Intent.ACTION_SEND);
        s.setType("text/plain");
        s.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(s, "Share"));
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private int dp(float v) { return M3Expressive.dp(this, v); }

    private LinearLayout.LayoutParams lpBottom(float bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    private static int nextIn(int[] arr, int cur) {
        for (int i = 0; i < arr.length; i++) if (arr[i] == cur) return arr[(i + 1) % arr.length];
        return arr[0];
    }

    private static String formatSec(int ms) {
        double s = ms / 1000.0;
        if (Math.abs(s - Math.rint(s)) < 0.001) return String.format(Locale.US, "%.0fs", s);
        return String.format(Locale.US, "%.2f", s).replaceAll("0+$", "").replaceAll("\\.$", "") + "s";
    }

    private static String formatClock(long ms) {
        long sec = Math.max(0, ms / 1000);
        return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
    }
}
