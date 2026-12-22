package com.chessvision.sf19;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.Locale;

/**
 * Foreground Service holding MediaProjection + VirtualDisplay + ImageReader
 * to watch the screen, auto-detect the chessboard (ignoring our own app & overlay),
 * recognize all 64 squares, and emit updated FEN positions.
 */
public class ScreenAnalyzerService extends Service {

    public static final String ACTION_START = "com.chessvision.sf19.ACTION_START";
    public static final String ACTION_STOP = "com.chessvision.sf19.ACTION_STOP";
    public static final String ACTION_RESET_BOARD = "com.chessvision.sf19.ACTION_RESET_BOARD";
    public static final String ACTION_SET_FLIPPED = "com.chessvision.sf19.ACTION_SET_FLIPPED";
    public static final String ACTION_SYNC_FEN = "com.chessvision.sf19.ACTION_SYNC_FEN";
    public static final String ACTION_OVERLAY_UPDATE = "com.chessvision.sf19.ACTION_OVERLAY_UPDATE";
    public static final String ACTION_SET_APP_FOREGROUND = "com.chessvision.sf19.ACTION_SET_APP_FOREGROUND";
    public static final String ACTION_SET_MANUAL_RECT = "com.chessvision.sf19.ACTION_SET_MANUAL_RECT";
    public static final String ACTION_CLEAR_MANUAL_RECT = "com.chessvision.sf19.ACTION_CLEAR_MANUAL_RECT";
    public static final String ACTION_TOGGLE_TURN = "com.chessvision.sf19.ACTION_TOGGLE_TURN";
    public static final String ACTION_FORCE_ANALYZE = "com.chessvision.sf19.ACTION_FORCE_ANALYZE";
    public static final String ACTION_LEARN_BOARD = "com.chessvision.sf19.ACTION_LEARN_BOARD";

    public static final String BROADCAST_POSITION = "com.chessvision.sf19.BROADCAST_POSITION";
    public static final String BROADCAST_STATUS = "com.chessvision.sf19.BROADCAST_STATUS";
    public static final String BROADCAST_CLEAR = "com.chessvision.sf19.BROADCAST_CLEAR";

    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_RESULT_DATA = "resultData";
    public static final String EXTRA_FLIPPED = "flipped";
    public static final String EXTRA_FEN = "fen";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_RUNNING = "running";
    public static final String EXTRA_FOREGROUND = "foreground";
    public static final String EXTRA_DEBUG_INFO = "debugInfo";
    public static final String EXTRA_READABLE_HISTORY = "readableHistory";
    public static final String EXTRA_REASON = "reason";
    public static final String EXTRA_EVAL_TEXT = "evalText";
    public static final String EXTRA_WHITE_ADV = "whiteAdv";
    public static final String EXTRA_BEST_MOVE = "bestMove";
    public static final String EXTRA_DEPTH = "depth";
    public static final String EXTRA_NORM_LEFT = "normLeft";
    public static final String EXTRA_NORM_TOP = "normTop";
    public static final String EXTRA_NORM_RIGHT = "normRight";
    public static final String EXTRA_NORM_BOTTOM = "normBottom";
    public static final String EXTRA_NORM_TILES = "normTiles";

    private static final String CHANNEL_ID = "sf19_screen_capture";
    private static final int NOTIF_ID = 1901;

    private MediaProjection mediaProjection;
    private MediaProjection.Callback projectionCallback;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread bgThread;
    private Handler bgHandler;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private OverlayManager overlayManager;
    private final ChessGame game = new ChessGame();
    private Rect boardRect = null;
    private float[] manualNormRect = null;
    private float[] manualTileRects = null;
    private Boolean flippedOverride = null; // null = auto-detect orientation
    private volatile boolean running = false;
    private volatile boolean appInForeground = false;
    private volatile boolean learnRequested = false;

    private String lastCommittedPlacement = "";
    private String pendingPlacement = "";
    private int captureWidth = 720;
    private int captureHeight = 1280;
    private float captureScale = 1f;
    private int captureDpi = 320;
    private long lastDebugSaveMs = 0;
    private long lastScreenSaveMs = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        overlayManager = new OverlayManager(this);
        BoardDetector.loadLearnedTemplates(new File(getFilesDir(), "pieces.bin"));
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();

        if (ACTION_STOP.equals(action)) {
            stopCapture();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_SET_APP_FOREGROUND.equals(action)) {
            appInForeground = intent.getBooleanExtra(EXTRA_FOREGROUND, false);
            return START_STICKY;
        }

        if (ACTION_SET_MANUAL_RECT.equals(action)) {
            float[] tiles = intent.getFloatArrayExtra(EXTRA_NORM_TILES);
            if (tiles != null && tiles.length == 256) {
                manualTileRects = tiles;
                manualNormRect = null;
                float minL = 1f, minT = 1f, maxR = 0f, maxB = 0f;
                for (int i = 0; i < 256; i += 4) {
                    if (tiles[i] < minL) minL = tiles[i];
                    if (tiles[i + 1] < minT) minT = tiles[i + 1];
                    if (tiles[i + 2] > maxR) maxR = tiles[i + 2];
                    if (tiles[i + 3] > maxB) maxB = tiles[i + 3];
                }
                boardRect = new Rect(
                        Math.round(minL * captureWidth),
                        Math.round(minT * captureHeight),
                        Math.round(maxR * captureWidth),
                        Math.round(maxB * captureHeight)
                );
                lastCommittedPlacement = "";
                pendingPlacement = "";
                emitStatus("64 independent tiles calibrated", running);
            } else {
                float l = intent.getFloatExtra(EXTRA_NORM_LEFT, -1f);
                float t = intent.getFloatExtra(EXTRA_NORM_TOP, -1f);
                float r = intent.getFloatExtra(EXTRA_NORM_RIGHT, -1f);
                float b = intent.getFloatExtra(EXTRA_NORM_BOTTOM, -1f);
                if (l >= 0 && t >= 0 && r > l && b > t) {
                    manualNormRect = new float[]{l, t, r, b};
                    manualTileRects = null;
                    boardRect = new Rect(
                            Math.round(l * captureWidth),
                            Math.round(t * captureHeight),
                            Math.round(r * captureWidth),
                            Math.round(b * captureHeight)
                    );
                    lastCommittedPlacement = "";
                    pendingPlacement = "";
                    emitStatus("Manual board region calibrated", running);
                }
            }
            return START_STICKY;
        }

        if (ACTION_CLEAR_MANUAL_RECT.equals(action)) {
            manualNormRect = null;
            manualTileRects = null;
            boardRect = null;
            pendingPlacement = "";
            return START_STICKY;
        }

        if (ACTION_FORCE_ANALYZE.equals(action)) {
            lastCommittedPlacement = "";
            pendingPlacement = "";
            mainHandler.post(() -> overlayManager.clearAndShowStatus("Analyzing…"));
            emitClear("Analyzing…");
            return START_STICKY;
        }

        if (ACTION_LEARN_BOARD.equals(action)) {
            learnRequested = true;
            mainHandler.post(() -> overlayManager.clearAndShowStatus("Learning pieces…"));
            return START_STICKY;
        }

        if (ACTION_SET_FLIPPED.equals(action)) {
            flippedOverride = intent.getBooleanExtra(EXTRA_FLIPPED, false);
            pendingPlacement = "";
            return START_STICKY;
        }

        if (ACTION_RESET_BOARD.equals(action)) {
            game.reset();
            if (manualNormRect == null) boardRect = null;
            flippedOverride = null;
            lastCommittedPlacement = "";
            pendingPlacement = "";
            return START_STICKY;
        }

        if (ACTION_TOGGLE_TURN.equals(action)) {
            game.toggleTurn();
            String fullFen = game.getFen();
            saveTextFile("last_debug_fen.txt", fullFen);
            mainHandler.post(() -> overlayManager.clearAndShowStatus("Analyzing…"));
            Intent b = new Intent(BROADCAST_POSITION);
            b.setPackage(getPackageName());
            b.putExtra(EXTRA_FEN, fullFen);
            b.putExtra(EXTRA_FLIPPED, flippedOverride != null ? flippedOverride : false);
            b.putStringArrayListExtra(EXTRA_READABLE_HISTORY, new java.util.ArrayList<>(game.getReadableHistory()));
            sendBroadcast(b);
            return START_STICKY;
        }

        if (ACTION_SYNC_FEN.equals(action)) {
            String fen = intent.getStringExtra(EXTRA_FEN);
            if (fen != null) {
                game.loadFen(fen);
                lastCommittedPlacement = fen.split("\\s+")[0];
            }
            pendingPlacement = "";
            return START_STICKY;
        }

        if (ACTION_OVERLAY_UPDATE.equals(action)) {
            final String evalText = intent.getStringExtra(EXTRA_EVAL_TEXT);
            final boolean whiteAdv = intent.getBooleanExtra(EXTRA_WHITE_ADV, true);
            final String bestMove = intent.getStringExtra(EXTRA_BEST_MOVE);
            final int depth = intent.getIntExtra(EXTRA_DEPTH, 0);
            mainHandler.post(() -> overlayManager.update(evalText, whiteAdv, bestMove, depth));
            return START_STICKY;
        }

        if (ACTION_START.equals(action)) {
            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
            String fen = intent.getStringExtra(EXTRA_FEN);
            if (fen != null) {
                game.loadFen(fen);
                lastCommittedPlacement = fen.split("\\s+")[0];
            }
            boardRect = null;
            flippedOverride = null;
            pendingPlacement = "";

            startForegroundCompat();
            startCapture(resultCode, resultData);
        }

        return START_STICKY;
    }

    private void startForegroundCompat() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notif = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Chess Vision SF19 Active")
                .setContentText("Watching screen for Chess.com / chess boards…")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    private void startCapture(int resultCode, Intent resultData) {
        stopCaptureInternal(false);
        if (resultData == null) {
            emitStatus("Screen share permission missing", false);
            return;
        }

        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        mediaProjection = mpm.getMediaProjection(resultCode, resultData);
        if (mediaProjection == null) {
            emitStatus("Unable to start MediaProjection", false);
            return;
        }

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(metrics);

        // Capture at full width up to 1080px for exact 1px board edge alignment
        captureScale = metrics.widthPixels > 1080 ? (1080f / metrics.widthPixels) : 1f;
        captureWidth = Math.max(480, Math.round(metrics.widthPixels * captureScale));
        captureHeight = Math.max(800, Math.round(metrics.heightPixels * captureScale));
        captureDpi = metrics.densityDpi;

        bgThread = new HandlerThread("SF19ScreenPoller");
        bgThread.start();
        bgHandler = new Handler(bgThread.getLooper());

        // Android 14+ requires registerCallback() BEFORE createVirtualDisplay()
        projectionCallback = new MediaProjection.Callback() {
            @Override
            public void onStop() {
                mainHandler.post(() -> {
                    stopCapture();
                    stopSelf();
                });
            }
        };
        mediaProjection.registerCallback(projectionCallback, bgHandler);

        imageReader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2);
        virtualDisplay = mediaProjection.createVirtualDisplay(
                "ChessVisionDisplay",
                captureWidth,
                captureHeight,
                captureDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(),
                null,
                bgHandler
        );

        running = true;
        mainHandler.post(() -> overlayManager.show());
        emitStatus("Switch to Chess.com — scanning for board…", true);
        bgHandler.postDelayed(pollRunnable, 400);
    }

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running || imageReader == null) return;
            Image image = null;
            Bitmap bmp = null;
            try {
                image = imageReader.acquireLatestImage();
                if (image != null && !appInForeground) {
                    bmp = imageToBitmap(image);
                    if (bmp != null) {
                        processFrame(bmp);
                    }
                }
            } catch (Throwable t) {
                ChessVisionApp.saveCrash(ScreenAnalyzerService.this, Thread.currentThread(), t);
            } finally {
                if (bmp != null && !bmp.isRecycled()) bmp.recycle();
                if (image != null) image.close();
            }
            if (running && bgHandler != null) {
                bgHandler.postDelayed(this, 280);
            }
        }
    };

    private void processFrame(Bitmap bmp) {
        long now = System.currentTimeMillis();
        if (now - lastScreenSaveMs > 2000) {
            saveLastScreen(bmp);
            lastScreenSaveMs = now;
        }

        Rect ignoreOverlay = overlayManager.getOverlayRect(captureScale);

        BoardDetector.RecognizedBoard rec;
        if (manualTileRects != null) {
            rec = BoardDetector.recognizeBoardWithTileRects(bmp, manualTileRects, flippedOverride);
        } else {
            if (manualNormRect != null) {
                boardRect = new Rect(
                        Math.round(manualNormRect[0] * bmp.getWidth()),
                        Math.round(manualNormRect[1] * bmp.getHeight()),
                        Math.round(manualNormRect[2] * bmp.getWidth()),
                        Math.round(manualNormRect[3] * bmp.getHeight())
                );
            } else if (boardRect == null) {
                Rect detected = BoardDetector.autoDetectBoard(bmp, ignoreOverlay);
                if (detected == null) return;
                boardRect = detected;
            }
            if (learnRequested) {
                learnRequested = false;
                boolean learned = BoardDetector.learnFromStartingBoard(bmp, boardRect, new File(getFilesDir(), "pieces.bin"));
                lastCommittedPlacement = "";
                pendingPlacement = "";
                final String msg = learned ? "Pieces learned!" : "Open starting board to Learn";
                mainHandler.post(() -> overlayManager.setStatusText(msg));
                emitStatus(msg, true);
            }
            rec = BoardDetector.recognizeBoard(bmp, boardRect, flippedOverride);
        }
        if (rec == null || rec.unclear || !BoardDetector.isLegalPosition(rec.board)) {
            if (rec == null && manualNormRect == null) boardRect = null;
            pendingPlacement = "";
            mainHandler.post(() -> overlayManager.clearAndShowStatus("Board not clear"));
            emitClear("Board not clear");
            emitStatus("Board not clear", true);
            if (rec != null && now - lastDebugSaveMs > 1200) {
                saveDebugCapture(bmp, boardRect, rec);
                lastDebugSaveMs = now;
            }
            return;
        }

        boolean changed = !rec.placementFen.equals(lastCommittedPlacement);
        if (changed) {
            // Clear old answer immediately when the board changes
            mainHandler.post(() -> overlayManager.clearAndShowStatus("Analyzing…"));
            emitClear("Analyzing…");

            if (!rec.placementFen.equals(pendingPlacement)) {
                pendingPlacement = rec.placementFen;
                return; // Wait for 2nd consecutive stable frame
            }

            int syncResult = game.applyDetectedBoard(rec.board);
            lastCommittedPlacement = rec.placementFen;
            pendingPlacement = "";

            if (syncResult > 0) {
                saveDebugCapture(bmp, boardRect, rec);
                String fullFen = game.getFen();
                String debugInfo = String.format(Locale.US, "Board %dx%d @(%d,%d) · %s · conf=%.2f",
                        boardRect.width(), boardRect.height(), boardRect.left, boardRect.top,
                        rec.flipped ? "Black bottom" : "White bottom", rec.avgConfidence);
                saveTextFile("last_debug_fen.txt", fullFen);
                saveTextFile("last_debug_info.txt", debugInfo);

                Intent b = new Intent(BROADCAST_POSITION);
                b.setPackage(getPackageName());
                b.putExtra(EXTRA_FEN, fullFen);
                b.putExtra(EXTRA_FLIPPED, rec.flipped);
                b.putExtra(EXTRA_DEBUG_INFO, debugInfo);
                b.putStringArrayListExtra(EXTRA_READABLE_HISTORY, new java.util.ArrayList<>(game.getReadableHistory()));
                sendBroadcast(b);

                emitStatus(syncResult == 1 ? "Move detected & analyzed" : "Full board synced", true);
                lastDebugSaveMs = now;
            }
        } else if (now - lastDebugSaveMs > 1500) {
            saveDebugCapture(bmp, boardRect, rec);
            lastDebugSaveMs = now;
        }
    }

    private void emitClear(String reason) {
        Intent i = new Intent(BROADCAST_CLEAR);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_REASON, reason);
        sendBroadcast(i);
    }

    private void saveLastScreen(Bitmap bmp) {
        try {
            File out = new File(getCacheDir(), "last_screen.jpg");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 78, fos);
            }
        } catch (Throwable ignored) {}
    }

    private void saveTextFile(String name, String text) {
        try {
            File out = new File(getCacheDir(), name);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {}
    }

    private void saveDebugCapture(Bitmap bmp, Rect rect, BoardDetector.RecognizedBoard rec) {
        try {
            int l = Math.max(0, rect.left);
            int t = Math.max(0, rect.top);
            int w = Math.min(rect.width(), bmp.getWidth() - l);
            int h = Math.min(rect.height(), bmp.getHeight() - t);
            if (w < 64 || h < 64) return;
            Bitmap crop = Bitmap.createBitmap(bmp, l, t, w, h);
            Bitmap scaled = Bitmap.createScaledBitmap(crop, 320, 320, true);
            crop.recycle();

            Canvas c = new Canvas(scaled);
            Paint gridPaint = new Paint();
            gridPaint.setColor(Color.argb(180, 104, 211, 145));
            gridPaint.setStrokeWidth(1.5f);
            float sq = 320f / 8f;
            for (int k = 1; k < 8; k++) {
                c.drawLine(k * sq, 0, k * sq, 320, gridPaint);
                c.drawLine(0, k * sq, 320, k * sq, gridPaint);
            }

            Paint txtPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            txtPaint.setColor(Color.YELLOW);
            txtPaint.setTextSize(14f);
            txtPaint.setShadowLayer(2f, 1f, 1f, Color.BLACK);
            for (int gr = 0; gr < 8; gr++) {
                for (int gc = 0; gc < 8; gc++) {
                    int r = rec.flipped ? 7 - gr : gr;
                    int col = rec.flipped ? 7 - gc : gc;
                    char p = rec.board[r][col];
                    if (p != '.') {
                        c.drawText(String.valueOf(p), gc * sq + 4, gr * sq + 14, txtPaint);
                    }
                }
            }

            File out = new File(getCacheDir(), "debug_board.jpg");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos);
            }
            scaled.recycle();
        } catch (Throwable ignored) {}
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        if (planes.length == 0) return null;
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * captureWidth;

        Bitmap raw = Bitmap.createBitmap(
                captureWidth + rowPadding / pixelStride,
                captureHeight,
                Bitmap.Config.ARGB_8888
        );
        raw.copyPixelsFromBuffer(buffer);
        if (rowPadding == 0) return raw;
        Bitmap cropped = Bitmap.createBitmap(raw, 0, 0, captureWidth, captureHeight);
        raw.recycle();
        return cropped;
    }

    private void emitStatus(String status, boolean isRunning) {
        Intent i = new Intent(BROADCAST_STATUS);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_STATUS, status);
        i.putExtra(EXTRA_RUNNING, isRunning);
        sendBroadcast(i);
    }

    private void stopCapture() {
        stopCaptureInternal(true);
    }

    private void stopCaptureInternal(boolean emitStopped) {
        running = false;
        if (bgHandler != null) {
            bgHandler.removeCallbacksAndMessages(null);
            bgHandler = null;
        }
        if (bgThread != null) {
            bgThread.quitSafely();
            bgThread = null;
        }
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }
        if (imageReader != null) {
            imageReader.close();
            imageReader = null;
        }
        if (mediaProjection != null) {
            if (projectionCallback != null) {
                try {
                    mediaProjection.unregisterCallback(projectionCallback);
                } catch (Exception ignored) {}
                projectionCallback = null;
            }
            try {
                mediaProjection.stop();
            } catch (Exception ignored) {}
            mediaProjection = null;
        }
        mainHandler.post(() -> overlayManager.hide());
        if (emitStopped) {
            emitStatus("Screen share stopped", false);
        }
    }

    private void createNotificationChannel() {
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                "Chess Vision Screen Analyzer",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(ch);
    }

    @Override
    public void onDestroy() {
        stopCapture();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
