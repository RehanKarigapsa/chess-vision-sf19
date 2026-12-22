package com.chessvision.sf19;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements StockfishEngine.Listener {

    private static final int REQ_MEDIA_PROJECTION = 1001;
    private static final int REQ_OVERLAY_PERM = 1002;
    private static final int REQ_NOTIF_PERM = 1003;

    private final ChessGame game = new ChessGame();
    private StockfishEngine engine;

    private Button btnScreenShare, btnToggleDebug, btnTurn;
    private Spinner spinnerMode, spinnerDepth;
    private TextView txtAppTitle, txtEngineStatus, txtCaptureStatus, txtEval, txtDepth, txtPvLines, txtHistory;
    private TextView txtDebugInfo, txtDebugFen;
    private ImageView imgDebugBoard;
    private View debugContainer;
    private ProgressBar evalProgress;

    private boolean isSharing = false;
    private boolean currentFlipped = false;
    private String detectedFen = null;
    private final java.util.List<String> readableMoves = new java.util.ArrayList<>();
    private final Map<Integer, StockfishEngine.AnalysisLine> pvMap = new HashMap<>();

    private final BroadcastReceiver serviceReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (ScreenAnalyzerService.BROADCAST_POSITION.equals(action)) {
                String fen = intent.getStringExtra(ScreenAnalyzerService.EXTRA_FEN);
                boolean flipped = intent.getBooleanExtra(ScreenAnalyzerService.EXTRA_FLIPPED, currentFlipped);
                String debugInfo = intent.getStringExtra(ScreenAnalyzerService.EXTRA_DEBUG_INFO);
                java.util.ArrayList<String> hist = intent.getStringArrayListExtra(ScreenAnalyzerService.EXTRA_READABLE_HISTORY);
                if (fen != null && game.loadFen(fen)) {
                    currentFlipped = flipped;
                    detectedFen = fen;
                    readableMoves.clear();
                    if (hist != null) readableMoves.addAll(hist);
                    onScreenBoardUpdated();
                    txtDebugFen.setText("FEN: " + fen);
                    if (debugInfo != null) txtDebugInfo.setText(debugInfo);
                    refreshDebugState();
                }
            } else if (ScreenAnalyzerService.BROADCAST_CLEAR.equals(action)) {
                String reason = intent.getStringExtra(ScreenAnalyzerService.EXTRA_REASON);
                if (engine != null) engine.stopAnalysis();
                pvMap.clear();
                txtEval.setText("--");
                txtDepth.setText("d0");
                txtPvLines.setText(reason != null ? reason : "Analyzing…");
            } else if (ScreenAnalyzerService.BROADCAST_STATUS.equals(action)) {
                String status = intent.getStringExtra(ScreenAnalyzerService.EXTRA_STATUS);
                boolean running = intent.getBooleanExtra(ScreenAnalyzerService.EXTRA_RUNNING, false);
                isSharing = running;
                if (status != null) txtCaptureStatus.setText(status);
                updateShareButton();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        View rootScroll = findViewById(R.id.root_scroll);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            rootScroll.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets sys = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                return insets;
            });
        }

        btnScreenShare = findViewById(R.id.btn_screen_share);
        btnToggleDebug = findViewById(R.id.btn_toggle_debug);
        btnTurn = findViewById(R.id.btn_turn);
        spinnerMode = findViewById(R.id.spinner_mode);
        spinnerDepth = findViewById(R.id.spinner_depth);
        txtAppTitle = findViewById(R.id.txt_app_title);
        txtEngineStatus = findViewById(R.id.txt_engine_status);
        txtCaptureStatus = findViewById(R.id.txt_capture_status);
        txtEval = findViewById(R.id.txt_eval);
        txtDepth = findViewById(R.id.txt_depth);
        txtPvLines = findViewById(R.id.txt_pv_lines);
        txtHistory = findViewById(R.id.txt_history);
        txtDebugInfo = findViewById(R.id.txt_debug_info);
        txtDebugFen = findViewById(R.id.txt_debug_fen);
        imgDebugBoard = findViewById(R.id.img_debug_board);
        debugContainer = findViewById(R.id.debug_container);
        evalProgress = findViewById(R.id.eval_progress);

        try {
            String ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            txtAppTitle.setText("Chess Vision · SF19 v" + ver);
        } catch (Exception ignored) {}

        btnToggleDebug.setOnClickListener(v -> {
            boolean show = debugContainer.getVisibility() != View.VISIBLE;
            debugContainer.setVisibility(show ? View.VISIBLE : View.GONE);
            btnToggleDebug.setText(show ? "Hide Debug" : "Show Debug");
        });

        setupSpinners();
        setupButtons();

        engine = new StockfishEngine(this);
        engine.setListener(this);
        engine.start();

        checkAndShowCrashDialog();
    }

    private void refreshDebugState() {
        File imgFile = new File(getCacheDir(), "debug_board.jpg");
        if (imgFile.exists()) {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(imgFile.getAbsolutePath());
            if (bmp != null) imgDebugBoard.setImageBitmap(bmp);
        }
        try {
            File fenFile = new File(getCacheDir(), "last_debug_fen.txt");
            if (fenFile.exists()) {
                String fen = new String(Files.readAllBytes(fenFile.toPath()), StandardCharsets.UTF_8).trim();
                if (!fen.isEmpty()) {
                    txtDebugFen.setText("FEN: " + fen);
                    if (!fen.equals(detectedFen) && game.loadFen(fen)) {
                        detectedFen = fen;
                        onScreenBoardUpdated();
                    }
                }
            }
            File infoFile = new File(getCacheDir(), "last_debug_info.txt");
            if (infoFile.exists()) {
                String info = new String(Files.readAllBytes(infoFile.toPath()), StandardCharsets.UTF_8).trim();
                if (!info.isEmpty()) txtDebugInfo.setText(info);
            }
        } catch (Exception ignored) {}
    }

    private void checkAndShowCrashDialog() {
        final String crash = ChessVisionApp.readAndClearCrash(this);
        if (crash == null || crash.isEmpty()) return;

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(crash);
        tv.setTextColor(Color.parseColor("#F1F3F5"));
        tv.setTextSize(11.5f);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setPadding(36, 24, 36, 24);
        tv.setTextIsSelectable(true);
        scroll.addView(tv);

        new AlertDialog.Builder(this)
                .setTitle("Previous Crash Log")
                .setView(scroll)
                .setPositiveButton("Copy", (d, w) -> {
                    android.content.ClipboardManager cm =
                            (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Crash Log", crash));
                        Toast.makeText(this, "Crash log copied", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Dismiss", null)
                .show();
    }

    private void setupSpinners() {
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{"SF19 Light", "SF19 Normal"});
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerMode.setAdapter(modeAdapter);
        spinnerMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (view instanceof TextView) ((TextView) view).setTextColor(Color.WHITE);
                if (engine != null) {
                    engine.setMode(pos == 1 ? "normal" : "light");
                    triggerAnalysis();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        ArrayAdapter<String> depthAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{"Depth 12", "Depth 16", "Depth 20"});
        depthAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDepth.setAdapter(depthAdapter);
        spinnerDepth.setSelection(1);
        spinnerDepth.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (view instanceof TextView) ((TextView) view).setTextColor(Color.WHITE);
                if (engine != null) {
                    int[] depths = {12, 16, 20};
                    engine.setDepth(depths[pos]);
                    triggerAnalysis();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupButtons() {
        btnScreenShare.setOnClickListener(v -> {
            if (isSharing) {
                Intent stop = new Intent(this, ScreenAnalyzerService.class);
                stop.setAction(ScreenAnalyzerService.ACTION_STOP);
                startService(stop);
            } else {
                requestPermissionsAndStartShare();
            }
        });

        findViewById(R.id.btn_flip).setOnClickListener(v -> {
            currentFlipped = !currentFlipped;
            if (isSharing) {
                Intent i = new Intent(this, ScreenAnalyzerService.class);
                i.setAction(ScreenAnalyzerService.ACTION_SET_FLIPPED);
                i.putExtra(ScreenAnalyzerService.EXTRA_FLIPPED, currentFlipped);
                startService(i);
            }
            Toast.makeText(this, currentFlipped ? "Orientation: Black bottom" : "Orientation: White bottom", Toast.LENGTH_SHORT).show();
        });

        btnTurn.setOnClickListener(v -> {
            if (isSharing) {
                Intent i = new Intent(this, ScreenAnalyzerService.class);
                i.setAction(ScreenAnalyzerService.ACTION_TOGGLE_TURN);
                startService(i);
            } else if (detectedFen != null) {
                game.toggleTurn();
                detectedFen = game.getFen();
                onScreenBoardUpdated();
                txtDebugFen.setText("FEN: " + detectedFen);
            }
        });

        findViewById(R.id.btn_reset).setOnClickListener(v -> {
            detectedFen = null;
            pvMap.clear();
            txtEval.setText("--");
            txtDepth.setText("d0");
            txtPvLines.setText("Re-scanning screen for chessboard…");
            if (isSharing) {
                Intent i = new Intent(this, ScreenAnalyzerService.class);
                i.setAction(ScreenAnalyzerService.ACTION_RESET_BOARD);
                startService(i);
            }
        });

        findViewById(R.id.btn_calibrate).setOnClickListener(v -> showCalibrationDialog());
    }

    private float[] savedTileRects = null;

    private void showCalibrationDialog() {
        File f = new File(getCacheDir(), "last_screen.jpg");
        if (!f.exists()) {
            Toast.makeText(this, "Start Screen Share and switch to your chess app first", Toast.LENGTH_LONG).show();
            return;
        }
        android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath());
        if (bmp == null) {
            Toast.makeText(this, "No screen capture available yet", Toast.LENGTH_SHORT).show();
            return;
        }

        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        container.setPadding(16, 12, 16, 8);
        container.setBackgroundColor(Color.parseColor("#141619"));

        TextView tileInfo = new TextView(this);
        tileInfo.setText("Tap any tile to move/resize independently");
        tileInfo.setTextColor(Color.parseColor("#F6E05E"));
        tileInfo.setTextSize(12f);
        tileInfo.setTypeface(android.graphics.Typeface.MONOSPACE);
        tileInfo.setPadding(0, 0, 0, 8);

        android.widget.LinearLayout bar = new android.widget.LinearLayout(this);
        bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        bar.setPadding(0, 0, 0, 8);

        final CalibrationView calView = new CalibrationView(this, bmp, savedTileRects, currentFlipped);
        int heightPx = Math.round(getResources().getDisplayMetrics().heightPixels * 0.56f);
        calView.setMinimumHeight(heightPx);

        calView.setOnTileSelectedListener((r, c, coord, norm) ->
                tileInfo.setText(String.format(Locale.US, "Tile %s · pos=(%.2f,%.2f) size=%.2fx%.2f",
                        coord, norm.left, norm.top, norm.width(), norm.height())));

        final boolean[] wholeMode = {false};
        Button btnMode = new Button(this);
        btnMode.setText("Mode: Single Tile");
        btnMode.setAllCaps(false);
        btnMode.setTextSize(11f);
        btnMode.setOnClickListener(v -> {
            wholeMode[0] = !wholeMode[0];
            calView.setWholeGridMode(wholeMode[0]);
            btnMode.setText(wholeMode[0] ? "Mode: Whole Grid" : "Mode: Single Tile");
        });

        Button btnFill = new Button(this);
        btnFill.setText("Fill Screen");
        btnFill.setAllCaps(false);
        btnFill.setTextSize(11f);
        btnFill.setOnClickListener(v -> calView.fillWholeScreen());

        Button btnMinus = new Button(this);
        btnMinus.setText("−");
        btnMinus.setTextSize(12f);
        btnMinus.setOnClickListener(v -> calView.nudgeSelectedSize(-6f));

        Button btnPlus = new Button(this);
        btnPlus.setText("+");
        btnPlus.setTextSize(12f);
        btnPlus.setOnClickListener(v -> calView.nudgeSelectedSize(6f));

        bar.addView(btnMode);
        bar.addView(btnFill);
        bar.addView(btnMinus);
        bar.addView(btnPlus);

        container.addView(tileInfo);
        container.addView(bar);
        container.addView(calView);

        new AlertDialog.Builder(this)
                .setTitle("Calibrate Screen Grid (64 Tiles)")
                .setView(container)
                .setPositiveButton("Apply 64 Tiles", (d, w) -> {
                    float[] tiles = calView.getNormalizedTileRects();
                    if (tiles != null) {
                        savedTileRects = tiles;
                        Intent i = new Intent(this, ScreenAnalyzerService.class);
                        i.setAction(ScreenAnalyzerService.ACTION_SET_MANUAL_RECT);
                        i.putExtra(ScreenAnalyzerService.EXTRA_NORM_TILES, tiles);
                        startService(i);
                        Toast.makeText(this, "64 independent tiles applied", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Auto-Detect", (d, w) -> {
                    savedTileRects = null;
                    Intent i = new Intent(this, ScreenAnalyzerService.class);
                    i.setAction(ScreenAnalyzerService.ACTION_CLEAR_MANUAL_RECT);
                    startService(i);
                    Toast.makeText(this, "Switched to Auto-Detect", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void requestPermissionsAndStartShare() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
                return;
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Enable 'Display over other apps' for floating SF19 overlay", Toast.LENGTH_LONG).show();
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(i, REQ_OVERLAY_PERM);
            return;
        }
        launchScreenCapturePrompt();
    }

    private void launchScreenCapturePrompt() {
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_MEDIA_PROJECTION);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF_PERM) {
            requestPermissionsAndStartShare();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY_PERM) {
            launchScreenCapturePrompt();
        } else if (requestCode == REQ_MEDIA_PROJECTION) {
            if (resultCode == RESULT_OK && data != null) {
                Intent svc = new Intent(this, ScreenAnalyzerService.class);
                svc.setAction(ScreenAnalyzerService.ACTION_START);
                svc.putExtra(ScreenAnalyzerService.EXTRA_RESULT_CODE, resultCode);
                svc.putExtra(ScreenAnalyzerService.EXTRA_RESULT_DATA, data);
                startForegroundService(svc);
            } else {
                Toast.makeText(this, "Screen share permission denied", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void onScreenBoardUpdated() {
        btnTurn.setText(game.isWhiteTurn() ? "Turn: W" : "Turn: B");
        updateMoveHistory();
        pvMap.clear();
        txtPvLines.setText("Analyzing screen board…");
        triggerAnalysis();
    }

    private void triggerAnalysis() {
        if (engine != null && detectedFen != null) {
            engine.analyzeFen(detectedFen);
        }
    }

    private void updateMoveHistory() {
        if (readableMoves.isEmpty()) {
            txtHistory.setText(detectedFen != null ? "Synced position (no moves recorded yet)." : "No screen moves detected yet.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < readableMoves.size(); i++) {
            int moveNum = (i / 2) + 1;
            String side = (i % 2 == 0) ? "W" : "B";
            sb.append(moveNum).append(side).append(". ").append(readableMoves.get(i)).append("\n");
        }
        txtHistory.setText(sb.toString().trim());
    }

    private void updateShareButton() {
        btnScreenShare.setText(isSharing ? "Stop Screen Share" : "Start Screen Share");
        btnScreenShare.setBackgroundColor(Color.parseColor(isSharing ? "#E53E3E" : "#38A169"));
    }

    @Override
    public void onEngineStatus(String status, boolean isStockfish19) {
        txtEngineStatus.setText(status);
        txtEngineStatus.setTextColor(Color.parseColor(isStockfish19 ? "#68D391" : "#FBD38D"));
    }

    @Override
    public void onAnalysisUpdate(StockfishEngine.AnalysisLine line) {
        if (detectedFen == null) return;
        pvMap.put(line.multipv, line);
        txtDepth.setText("d" + line.depth);

        if (line.multipv == 1) {
            String evalText;
            boolean whiteAdv = true;
            int progress = 50;
            if (line.scoreMate != null) {
                whiteAdv = line.scoreMate > 0;
                evalText = (whiteAdv ? "+M" : "-M") + Math.abs(line.scoreMate);
                progress = whiteAdv ? 98 : 2;
            } else if (line.scoreCp != null) {
                whiteAdv = line.scoreCp >= 0;
                evalText = String.format(Locale.US, "%+.2f", line.scoreCp / 100.0);
                double clamped = Math.max(-800, Math.min(800, line.scoreCp));
                progress = (int) Math.round(50.0 + (clamped / 800.0) * 45.0);
            } else {
                evalText = "0.00";
            }

            txtEval.setText(evalText);
            txtEval.setBackgroundColor(Color.parseColor(whiteAdv ? "#EDF2F7" : "#2D3748"));
            txtEval.setTextColor(Color.parseColor(whiteAdv ? "#141619" : "#F7FAFC"));
            evalProgress.setProgress(progress);

            String readableBest = game.formatReadableUci(line.bestMoveUci);
            if (isSharing) {
                Intent ov = new Intent(this, ScreenAnalyzerService.class);
                ov.setAction(ScreenAnalyzerService.ACTION_OVERLAY_UPDATE);
                ov.putExtra(ScreenAnalyzerService.EXTRA_EVAL_TEXT, evalText);
                ov.putExtra(ScreenAnalyzerService.EXTRA_WHITE_ADV, whiteAdv);
                ov.putExtra(ScreenAnalyzerService.EXTRA_BEST_MOVE, readableBest);
                ov.putExtra(ScreenAnalyzerService.EXTRA_DEPTH, line.depth);
                startService(ov);
            }
        }

        StringBuilder sb = new StringBuilder();
        for (int k = 1; k <= 3; k++) {
            StockfishEngine.AnalysisLine l = pvMap.get(k);
            if (l == null) continue;
            String sc = l.scoreMate != null
                    ? ((l.scoreMate > 0 ? "+M" : "-M") + Math.abs(l.scoreMate))
                    : String.format(Locale.US, "%+.2f", (l.scoreCp != null ? l.scoreCp : 0) / 100.0);
            String readablePv = game.formatReadablePv(l.pv);
            sb.append(k).append(") [").append(sc).append("] ").append(readablePv).append("\n");
        }
        if (sb.length() > 0) txtPvLines.setText(sb.toString().trim());
    }

    @Override
    public void onBestMove(String bestMoveUci) {
        // Best move is already shown in readable form on the floating bar and PV lines
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(ScreenAnalyzerService.BROADCAST_POSITION);
        filter.addAction(ScreenAnalyzerService.BROADCAST_STATUS);
        filter.addAction(ScreenAnalyzerService.BROADCAST_CLEAR);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(serviceReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(serviceReceiver, filter);
        }
        notifyForeground(true);
        refreshDebugState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        notifyForeground(false);
        try { unregisterReceiver(serviceReceiver); } catch (Exception ignored) {}
    }

    private void notifyForeground(boolean fg) {
        if (!isSharing) return;
        Intent i = new Intent(this, ScreenAnalyzerService.class);
        i.setAction(ScreenAnalyzerService.ACTION_SET_APP_FOREGROUND);
        i.putExtra(ScreenAnalyzerService.EXTRA_FOREGROUND, fg);
        startService(i);
    }

    @Override
    protected void onDestroy() {
        if (engine != null) engine.destroy();
        super.onDestroy();
    }
}
