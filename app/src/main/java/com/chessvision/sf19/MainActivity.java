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
    private char editorSelectedPiece = 'P';
    private String engineStatusText = "Starting Stockfish 19…";
    private String versionName = "2.3.3";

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
        } else if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(intent.getData())) {
                String txt = readAllStream(is);
                if (txt != null && !txt.trim().isEmpty() && loadPgnOrFen(txt)) {
                    Toast.makeText(this, "Opened PGN file", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Could not open file: " + e.getMessage(), Toast.LENGTH_SHORT).show();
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
        this.moveTimeMs = prefs.getInt(KEY_MOVETIME, 0);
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
        this.soundEnabled = prefs.getBoolean(KEY_SOUND, true);
        this.hapticEnabled = prefs.getBoolean(KEY_HAPTIC, true);
        this.animSpeedMs = prefs.getInt(KEY_ANIM_SPEED, 140);
        this.assistHints = prefs.getBoolean(KEY_ASSIST_HINTS, true);
        this.assistFeedback = prefs.getBoolean(KEY_ASSIST_FEEDBACK, true);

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
        actions.addView(makeSmallPill("Rights/EP", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v ->
                showEditorMetadataDialog()));
        actions.addView(makeSmallPill("Save Pos", M3Expressive.surfaceHigh(), M3Expressive.onSurface(), v ->
                showSavePositionDialog()));
        actions.addView(makeSmallPill("Analyze", M3Expressive.secondary(), M3Expressive.onSecondary(), v -> {
            String f = game.getFen();
            if (!f.contains("K") || !f.contains("k")) {
                Toast.makeText(this, "Invalid position (need both kings)", Toast.LENGTH_SHORT).show();
                return;
            }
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
        list.addView(makeDrawerItem(16, "📈", "Analyze Game", v -> {
            setDrawerOpen(false);
            analysisGame();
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
        list.addView(makeDrawerItem(7, "🖼", "Photo / Camera Board Scan", v -> {
            setDrawerOpen(false);
            showPhotoRecognitionDialog();
        }));
        list.addView(makeDrawerItem(8, "🌐", "Lichess, Chess.com & PGN", v -> {
            setDrawerOpen(false);
            showLichessAndImportDialog();
        }));
        list.addView(makeDrawerItem(9, "🗂", "Games Archive", v -> {
            setDrawerOpen(false);
            showArchiveDialog();
        }));
        list.addView(makeDrawerItem(10, "📌", "Position Library (FEN)", v -> {
            setDrawerOpen(false);
            showPositionLibraryDialog();
        }));
        list.addView(makeDrawerItem(11, "🎲", "Chess960 (Fischer Random)", v -> {
            setDrawerOpen(false);
            showChess960Dialog();
        }));
        list.addView(makeDrawerItem(12, "⚔", "Engine vs Engine Match", v -> {
            setDrawerOpen(false);
            showEngineVsEngineDialog();
        }));
        list.addView(makeDrawerItem(13, "🔌", "Hardware Board (Bluetooth)", v -> {
            setDrawerOpen(false);
            showHardwareBoardDialog();
        }));

        View div = new View(this);
        div.setBackgroundColor(M3Expressive.outlineVariant());
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.topMargin = dp(8);
        divLp.bottomMargin = dp(8);
        list.addView(div, divLp);

        list.addView(makeDrawerItem(14, "⚙", "Settings & Backup", v -> {
            setDrawerOpen(false);
            showSettingsDialog();
        }));
        list.addView(makeDrawerItem(15, "ℹ", "About", v -> {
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
        new AlertDialog.Builder(this)
                .setTitle("Board & Analysis Options")
                .setItems(opts, (d, which) -> {
                    String sel = opts[which];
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
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(8), dp(16), 0);

        EditText search = new EditText(this);
        search.setHint("Search ECO, name, moves, or FEN (offline)");
        wrap.addView(search);

        ScrollView sc = new ScrollView(this);
        LinearLayout listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        sc.addView(listCol);
        wrap.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(340)));

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Opening Explorer (Offline DB)")
                .setView(wrap)
                .setPositiveButton("Trap Trainer", (d, w) -> showTrapTrainerDialog())
                .setNeutralButton("Match Current FEN", (d, w) -> {
                    ChessDataRepository.OpeningRecord match = dataRepo.lookupOpeningByFen(game.getFen());
                    if (match != null) {
                        Toast.makeText(this, match.eco + " · " + match.name, Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, OpeningsBook.identify(playedUci), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null)
                .create();

        Runnable populate = () -> {
            listCol.removeAllViews();
            List<ChessDataRepository.OpeningRecord> recs = dataRepo.searchOpenings(search.getText().toString(), 80);
            if (recs.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText("No matching openings in offline database.");
                empty.setPadding(dp(8), dp(12), dp(8), dp(12));
                listCol.addView(empty);
                return;
            }
            for (ChessDataRepository.OpeningRecord e : recs) {
                TextView row = new TextView(this);
                row.setText(e.eco + " · " + e.name + "\n" + e.pgn + "\nFEN: " + e.fen);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                row.setPadding(dp(8), dp(10), dp(8), dp(10));
                row.setOnClickListener(v -> {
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
                    runGameReport();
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
            if (loadPgnOrFen(raw)) {
                dlg.dismiss();
                runGameReport();
            }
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
        String txt = raw == null ? "" : raw.trim();
        if (txt.isEmpty()) return false;
        if (txt.contains("/") && !txt.contains("[") && game.loadFen(txt)) {
            engine.setChess960(game.isChess960());
            playedUci.clear();
            forwardUci.clear();
            setAppMode(MODE_ANALYSIS, 0);
            triggerAnalysisIfActive();
            return true;
        }
        List<String> multi = ChessGame.splitPgnGames(txt);
        if (multi.size() > 1) {
            String[] titles = new String[multi.size()];
            for (int i = 0; i < multi.size(); i++) {
                ChessGame tmp = new ChessGame();
                tmp.loadPgn(multi.get(i));
                titles[i] = "Game " + (i + 1) + ": " + tmp.getHeaderWhite() + " vs " + tmp.getHeaderBlack();
            }
            new AlertDialog.Builder(this)
                    .setTitle("Select PGN Game (" + multi.size() + ")")
                    .setItems(titles, (d, idx) -> loadSinglePgn(multi.get(idx)))
                    .show();
            return true;
        }
        return loadSinglePgn(txt);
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
                "App Theme: " + (darkMode ? "Dark" : "Light"),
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
                "Backup & Restore Data…"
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
                            showCustomBoardColorsDialog();
                            return;
                        case 3:
                            pieceStyle = (pieceStyle + 1) % 3;
                            prefs.edit().putInt(KEY_PIECE_STYLE, pieceStyle).apply();
                            boardView.setPieceStyle(pieceStyle);
                            break;
                        case 4:
                            animSpeedMs = nextInArray(new int[]{0, 80, 140, 240}, animSpeedMs);
                            prefs.edit().putInt(KEY_ANIM_SPEED, animSpeedMs).apply();
                            boardView.setAnimationSpeedMs(animSpeedMs);
                            break;
                        case 5:
                            verticalEval = !verticalEval;
                            prefs.edit().putBoolean(KEY_VERTICAL_EVAL, verticalEval).apply();
                            buildUi();
                            refreshAllUi();
                            break;
                        case 6:
                            maxDepth = nextInArray(new int[]{8, 12, 16, 18, 20, 22, 25}, maxDepth);
                            prefs.edit().putInt(KEY_DEPTH, maxDepth).apply();
                            engine.setDepth(maxDepth);
                            triggerAnalysisIfActive();
                            break;
                        case 7:
                            moveTimeMs = nextInArray(new int[]{0, 500, 1500, 3000, 5000}, moveTimeMs);
                            prefs.edit().putInt(KEY_MOVETIME, moveTimeMs).apply();
                            engine.setMoveTimeMs(moveTimeMs);
                            break;
                        case 8:
                            threads = nextInArray(new int[]{1, 2, 4, 6}, threads);
                            prefs.edit().putInt(KEY_THREADS, threads).apply();
                            engine.setThreads(threads);
                            break;
                        case 9:
                            hashMb = nextInArray(new int[]{16, 32, 64, 128, 256}, hashMb);
                            prefs.edit().putInt(KEY_HASH, hashMb).apply();
                            engine.setHash(hashMb);
                            break;
                        case 10:
                            showEngineSelectorDialog();
                            return;
                        case 11:
                            showMusicLibraryDialog();
                            return;
                        case 12:
                            soundEnabled = !soundEnabled;
                            prefs.edit().putBoolean(KEY_SOUND, soundEnabled).apply();
                            if (soundManager != null) soundManager.setSoundEnabled(soundEnabled);
                            break;
                        case 13:
                            hapticEnabled = !hapticEnabled;
                            prefs.edit().putBoolean(KEY_HAPTIC, hapticEnabled).apply();
                            if (soundManager != null) soundManager.setHapticEnabled(hapticEnabled);
                            break;
                        case 14:
                            assistHints = !assistHints;
                            prefs.edit().putBoolean(KEY_ASSIST_HINTS, assistHints).apply();
                            break;
                        case 15:
                            showCoords = !showCoords;
                            prefs.edit().putBoolean(KEY_COORDS, showCoords).apply();
                            boardView.setShowCoords(showCoords);
                            break;
                        case 16:
                            showArrow = !showArrow;
                            prefs.edit().putBoolean(KEY_ARROW, showArrow).apply();
                            boardView.setShowArrow(showArrow && showEngineLines);
                            updateCandidateArrows();
                            break;
                        case 17:
                            showThreats = !showThreats;
                            prefs.edit().putBoolean(KEY_THREATS, showThreats).apply();
                            boardView.setShowThreats(showThreats);
                            break;
                        case 18:
                            showBackupRestoreDialog();
                            return;
                    }
                    showSettingsDialog();
                })
                .setPositiveButton("Done", null)
                .show();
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
                    setAppMode(MODE_EDITOR, 5);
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
        new AlertDialog.Builder(this)
                .setTitle("Chess Vision SF19 v" + versionName)
                .setMessage("Complete Android Chess Analysis, Bots, Offline Opening Explorer, Trap Trainer, Tactical Training, Game Reports, Chess960, EvE, Lichess/Chess.com Import & Screen/Photo Vision.\n\nEngine: " + engineStatusText)
                .setNeutralButton("Data Sources & Licenses", (d, w) ->
                        new AlertDialog.Builder(this)
                                .setTitle("Data Sources & Licenses")
                                .setMessage(dataRepo.getSourcesAndLicensesText())
                                .setPositiveButton("OK", null)
                                .show())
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
