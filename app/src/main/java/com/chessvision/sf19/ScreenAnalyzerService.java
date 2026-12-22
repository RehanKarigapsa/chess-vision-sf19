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

import java.nio.ByteBuffer;

/**
 * Foreground Service holding MediaProjection + VirtualDisplay + ImageReader
 * to watch the screen, auto-detect the chessboard, and emit legal moves.
 */
public class ScreenAnalyzerService extends Service {

    public static final String ACTION_START = "com.chessvision.sf19.ACTION_START";
    public static final String ACTION_STOP = "com.chessvision.sf19.ACTION_STOP";
    public static final String ACTION_RESET_BOARD = "com.chessvision.sf19.ACTION_RESET_BOARD";
    public static final String ACTION_SET_FLIPPED = "com.chessvision.sf19.ACTION_SET_FLIPPED";
    public static final String ACTION_SYNC_FEN = "com.chessvision.sf19.ACTION_SYNC_FEN";
    public static final String ACTION_OVERLAY_UPDATE = "com.chessvision.sf19.ACTION_OVERLAY_UPDATE";

    public static final String BROADCAST_MOVE = "com.chessvision.sf19.BROADCAST_MOVE";
    public static final String BROADCAST_STATUS = "com.chessvision.sf19.BROADCAST_STATUS";

    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_RESULT_DATA = "resultData";
    public static final String EXTRA_FLIPPED = "flipped";
    public static final String EXTRA_FEN = "fen";
    public static final String EXTRA_UCI = "uci";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_RUNNING = "running";
    public static final String EXTRA_EVAL_TEXT = "evalText";
    public static final String EXTRA_WHITE_ADV = "whiteAdv";
    public static final String EXTRA_BEST_MOVE = "bestMove";
    public static final String EXTRA_DEPTH = "depth";

    private static final String CHANNEL_ID = "sf19_screen_capture";
    private static final int NOTIF_ID = 1901;

    private MediaProjection mediaProjection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread bgThread;
    private Handler bgHandler;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private OverlayManager overlayManager;
    private final ChessGame game = new ChessGame();
    private Rect boardRect = null;
    private boolean flipped = false;
    private boolean running = false;

    private BoardDetector.SquareSig[][] lastStableSigs = null;
    private BoardDetector.SquareSig[][] pendingSigs = null;
    private int captureWidth = 720;
    private int captureHeight = 1280;
    private int captureDpi = 320;

    @Override
    public void onCreate() {
        super.onCreate();
        overlayManager = new OverlayManager(this);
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

        if (ACTION_SET_FLIPPED.equals(action)) {
            flipped = intent.getBooleanExtra(EXTRA_FLIPPED, false);
            lastStableSigs = null;
            pendingSigs = null;
            return START_STICKY;
        }

        if (ACTION_RESET_BOARD.equals(action)) {
            game.reset();
            boardRect = null;
            lastStableSigs = null;
            pendingSigs = null;
            return START_STICKY;
        }

        if (ACTION_SYNC_FEN.equals(action)) {
            String fen = intent.getStringExtra(EXTRA_FEN);
            if (fen != null) game.loadFen(fen);
            lastStableSigs = null;
            pendingSigs = null;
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
            flipped = intent.getBooleanExtra(EXTRA_FLIPPED, false);
            String fen = intent.getStringExtra(EXTRA_FEN);
            if (fen != null) game.loadFen(fen);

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
                .setContentText("Watching screen for chess moves…")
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

    private MediaProjection.Callback projectionCallback;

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

        // Half resolution for fast 64-square sampling & low battery use
        captureWidth = Math.max(360, metrics.widthPixels / 2);
        captureHeight = Math.max(640, metrics.heightPixels / 2);
        captureDpi = metrics.densityDpi;

        bgThread = new HandlerThread("SF19ScreenPoller");
        bgThread.start();
        bgHandler = new Handler(bgThread.getLooper());

        // Android 14+ (API 34+) requires registerCallback() BEFORE createVirtualDisplay()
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
        emitStatus("Scanning screen for chessboard…", true);
        bgHandler.postDelayed(pollRunnable, 350);
    }

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running || imageReader == null) return;
            Image image = null;
            Bitmap bmp = null;
            try {
                image = imageReader.acquireLatestImage();
                if (image != null) {
                    bmp = imageToBitmap(image);
                }
                if (bmp != null) {
                    processFrame(bmp);
                }
            } catch (Exception ignored) {
            } finally {
                if (bmp != null && !bmp.isRecycled()) bmp.recycle();
                if (image != null) image.close();
            }
            if (running && bgHandler != null) {
                bgHandler.postDelayed(this, 260);
            }
        }
    };

    private void processFrame(Bitmap bmp) {
        if (boardRect == null) {
            Rect detected = BoardDetector.autoDetectBoard(bmp);
            if (detected != null) {
                boardRect = detected;
                lastStableSigs = BoardDetector.extractSignatures(bmp, boardRect, flipped);
                pendingSigs = null;
                emitStatus("Board locked — watching moves", true);
                mainHandler.post(() -> overlayManager.setStatusText("Board locked"));
            }
            return;
        }

        BoardDetector.SquareSig[][] curr = BoardDetector.extractSignatures(bmp, boardRect, flipped);
        if (curr == null) return;

        if (lastStableSigs == null) {
            lastStableSigs = curr;
            return;
        }

        if (BoardDetector.isStable(lastStableSigs, curr)) {
            pendingSigs = null;
            return;
        }

        // Require 2 consecutive matching frames to avoid animation false triggers
        if (pendingSigs == null || !BoardDetector.isStable(pendingSigs, curr)) {
            pendingSigs = curr;
            return;
        }

        ChessGame.Move move = BoardDetector.detectLegalMove(game, lastStableSigs, curr);
        if (move != null) {
            game.makeMove(move);
            lastStableSigs = curr;
            pendingSigs = null;
            String uci = move.toUci();
            String fen = game.getFen();
            Intent b = new Intent(BROADCAST_MOVE);
            b.setPackage(getPackageName());
            b.putExtra(EXTRA_UCI, uci);
            b.putExtra(EXTRA_FEN, fen);
            sendBroadcast(b);
            emitStatus("Move: " + uci, true);
        } else {
            // Re-baseline if board drifted or user scrolled
            lastStableSigs = curr;
            pendingSigs = null;
        }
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
