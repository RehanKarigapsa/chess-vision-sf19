package com.chessvision.sf19;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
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
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.nio.ByteBuffer;

/**
 * Foreground MediaProjection service for screen-based chessboard capture.
 * Uses ScreenBoardDetector (board-relative crop) + PieceClassifier (confidence-gated FEN),
 * ignoring its own floating overlay rect.
 */
public class ScreenCaptureService extends Service {

    public static final String ACTION_FEN_DETECTED = "com.chessvision.sf19.FEN_DETECTED";
    public static final String EXTRA_FEN = "fen";
    public static final String EXTRA_CONFIDENCE = "confidence";

    private static final String CHANNEL_ID = "chess_vision_capture";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private LinearLayout panel;
    private TextView statusTv;

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private int sw, sh;
    private PieceClassifier.Templates templates;
    private boolean whiteToMove = true;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        int code = intent.getIntExtra("code", 0);
        Intent data = intent.getParcelableExtra("data");
        if (data == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        createNotificationChannel();
        Notification notif = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Chess Vision Screen Capture")
                .setContentText("Tap Learn on start position, then Scan Board")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(101, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(101, notif);
        }

        try {
            this.wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            DisplayMetrics dm = new DisplayMetrics();
            this.wm.getDefaultDisplay().getRealMetrics(dm);
            this.sw = dm.widthPixels;
            this.sh = dm.heightPixels;

            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            this.projection = mpm.getMediaProjection(code, data);
            if (this.projection == null) {
                stopSelf();
                return START_NOT_STICKY;
            }
            this.projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    stopSelf();
                }
            }, this.ui);

            this.reader = ImageReader.newInstance(this.sw, this.sh, PixelFormat.RGBA_8888, 2);
            this.display = this.projection.createVirtualDisplay(
                    "cv_cap", this.sw, this.sh, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    this.reader.getSurface(), null, this.ui);

            buildOverlay();
        } catch (Throwable t) {
            ChessVisionApp.saveCrash(this, Thread.currentThread(), t);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void buildOverlay() {
        this.panel = new LinearLayout(this);
        this.panel.setOrientation(LinearLayout.VERTICAL);
        this.panel.setPadding(dp(12), dp(8), dp(12), dp(8));
        this.panel.setBackground(M3Expressive.roundedSurfaceWithStroke(
                this, M3Expressive.SURFACE_CONTAINER, M3Expressive.PRIMARY, 1f, 16f));

        this.statusTv = new TextView(this);
        this.statusTv.setText("Screen Vision Ready");
        this.statusTv.setTextColor(M3Expressive.ON_SURFACE);
        this.statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        this.panel.addView(this.statusTv);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(6), 0, 0);
        row.addView(makeBtn("Learn", M3Expressive.PRIMARY_CONTAINER, M3Expressive.PRIMARY, v -> captureAndRun(true)));
        row.addView(makeBtn("Scan", M3Expressive.SECONDARY_CONTAINER, M3Expressive.SECONDARY, v -> captureAndRun(false)));
        row.addView(makeBtn("Turn", M3Expressive.SURFACE_CONTAINER_HIGH, M3Expressive.ON_SURFACE, v -> {
            whiteToMove = !whiteToMove;
            statusTv.setText("Turn: " + (whiteToMove ? "White" : "Black"));
        }));
        row.addView(makeBtn("✕", M3Expressive.ERROR_CONTAINER, M3Expressive.ERROR, v -> stopSelf()));
        this.panel.addView(row);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        this.lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        this.lp.gravity = Gravity.TOP | Gravity.START;
        this.lp.x = dp(16);
        this.lp.y = dp(72);

        this.panel.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy; float tx, ty;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sx = lp.x; sy = lp.y; tx = e.getRawX(); ty = e.getRawY();
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    lp.x = sx + Math.round(e.getRawX() - tx);
                    lp.y = sy + Math.round(e.getRawY() - ty);
                    wm.updateViewLayout(panel, lp);
                }
                return true;
            }
        });

        this.wm.addView(this.panel, this.lp);
    }

    private TextView makeBtn(String label, int bg, int fg, View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(fg);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        b.setPadding(dp(9), dp(5), dp(9), dp(5));
        b.setBackground(M3Expressive.ripplePill(this, bg, Color.argb(60, 255, 255, 255)));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.rightMargin = dp(6);
        b.setLayoutParams(blp);
        return b;
    }

    private void captureAndRun(boolean isLearn) {
        Rect ignore = new Rect(lp.x, lp.y, lp.x + panel.getWidth(), lp.y + panel.getHeight());
        panel.setVisibility(View.INVISIBLE);
        ui.postDelayed(() -> new Thread(() -> {
            Bitmap full = grabScreen();
            ui.post(() -> panel.setVisibility(View.VISIBLE));
            if (full == null) {
                ui.post(() -> statusTv.setText("No frame yet"));
                return;
            }
            try {
                ScreenBoardDetector.DetectionResult det = ScreenBoardDetector.detectBoard(full, ignore);
                if (det == null) {
                    ui.post(() -> statusTv.setText("Board not found"));
                    return;
                }
                Bitmap cropped = ScreenBoardDetector.cropBoard(full, det);
                if (cropped == null) return;
                try {
                    if (isLearn) {
                        PieceClassifier.Templates t = PieceClassifier.learnFromCroppedBoard(cropped);
                        if (t != null) {
                            this.templates = t;
                            ui.post(() -> statusTv.setText("Learned! Conf: " + Math.round(det.confidence * 100) + "%"));
                        } else {
                            ui.post(() -> statusTv.setText("Learn failed (use start pos)"));
                        }
                    } else {
                        if (this.templates == null) {
                            ui.post(() -> statusTv.setText("Tap Learn first"));
                            return;
                        }
                        PieceClassifier.RecognitionResult res = PieceClassifier.recognize(cropped, this.templates, this.whiteToMove);
                        if (!res.reliable) {
                            ui.post(() -> statusTv.setText("Board unclear (" + res.unsureSquares + " unsure)"));
                        } else {
                            ui.post(() -> statusTv.setText("Scanned! Conf: " + Math.round(res.avgConfidence * 100) + "%"));
                            Intent out = new Intent(ACTION_FEN_DETECTED);
                            out.setPackage(getPackageName());
                            out.putExtra(EXTRA_FEN, res.fen);
                            out.putExtra(EXTRA_CONFIDENCE, res.avgConfidence);
                            sendBroadcast(out);
                        }
                    }
                } finally {
                    cropped.recycle();
                }
            } finally {
                full.recycle();
            }
        }).start(), 120L);
    }

    private Bitmap grabScreen() {
        if (this.reader == null) return null;
        Image img = null;
        for (int i = 0; i < 10 && img == null; i++) {
            try { img = this.reader.acquireLatestImage(); } catch (Exception ignored) { return null; }
            if (img == null) {
                try { Thread.sleep(40L); } catch (InterruptedException ignored) {}
            }
        }
        if (img == null) return null;
        Bitmap full = null;
        try {
            Image.Plane p = img.getPlanes()[0];
            ByteBuffer buf = p.getBuffer();
            int bufW = p.getRowStride() / p.getPixelStride();
            full = Bitmap.createBitmap(bufW, img.getHeight(), Bitmap.Config.ARGB_8888);
            full.copyPixelsFromBuffer(buf);
            if (bufW == img.getWidth()) {
                Bitmap ret = full;
                full = null;
                return ret;
            }
            return Bitmap.createBitmap(full, 0, 0, img.getWidth(), img.getHeight());
        } catch (Throwable t) {
            return null;
        } finally {
            if (full != null) full.recycle();
            img.close();
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Screen Capture", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private int dp(float v) {
        return M3Expressive.dp(this, v);
    }

    @Override
    public void onDestroy() {
        try { if (wm != null && panel != null) wm.removeView(panel); } catch (Exception ignored) {}
        try { if (display != null) display.release(); } catch (Exception ignored) {}
        try { if (reader != null) reader.close(); } catch (Exception ignored) {}
        try { if (projection != null) projection.stop(); } catch (Exception ignored) {}
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
