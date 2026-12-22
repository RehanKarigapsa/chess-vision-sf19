package com.chessvision.sf19;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Floating WindowManager overlay pill displaying live Stockfish 19 evaluation
 * and best move on top of Chess.com, Lichess, or any chess app.
 */
public class OverlayManager {

    private final Context context;
    private final WindowManager windowManager;
    private LinearLayout rootView;
    private TextView evalView;
    private TextView moveView;
    private TextView statusView;
    private WindowManager.LayoutParams params;
    private boolean showing = false;

    public OverlayManager(Context context) {
        this.context = context.getApplicationContext();
        this.windowManager = (WindowManager) this.context.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean canDraw() {
        return Settings.canDrawOverlays(context);
    }

    public void show() {
        if (showing || !canDraw()) return;

        rootView = new LinearLayout(context);
        rootView.setOrientation(LinearLayout.HORIZONTAL);
        rootView.setGravity(Gravity.CENTER_VERTICAL);
        int padH = dp(12), padV = dp(8);
        rootView.setPadding(padH, padV, padH, padV);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E6141619"));
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), Color.parseColor("#4D68D391"));
        rootView.setBackground(bg);

        evalView = new TextView(context);
        evalView.setText("0.0");
        evalView.setTextColor(Color.parseColor("#141619"));
        evalView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        evalView.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        evalView.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable evalBg = new GradientDrawable();
        evalBg.setColor(Color.parseColor("#EDF2F7"));
        evalBg.setCornerRadius(dp(8));
        evalView.setBackground(evalBg);

        moveView = new TextView(context);
        moveView.setText("SF19 Watching…");
        moveView.setTextColor(Color.WHITE);
        moveView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        moveView.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mp.leftMargin = dp(8);
        moveView.setLayoutParams(mp);

        statusView = new TextView(context);
        statusView.setText("d0");
        statusView.setTextColor(Color.parseColor("#9AA3B2"));
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.leftMargin = dp(8);
        statusView.setLayoutParams(sp);

        rootView.addView(evalView);
        rootView.addView(moveView);
        rootView.addView(statusView);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = dp(16);
        params.y = dp(72);

        rootView.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = params.x;
                        initY = params.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        params.x = initX + (int) (event.getRawX() - touchX);
                        params.y = initY + (int) (event.getRawY() - touchY);
                        windowManager.updateViewLayout(rootView, params);
                        return true;
                }
                return false;
            }
        });

        try {
            windowManager.addView(rootView, params);
            showing = true;
        } catch (Throwable t) {
            ChessVisionApp.saveCrash(context, Thread.currentThread(), t);
            rootView = null;
            showing = false;
        }
    }

    public void update(String evalText, boolean whiteAdvantage, String bestMove, int depth) {
        if (!showing || rootView == null) return;
        evalView.setText(evalText);
        GradientDrawable bg = (GradientDrawable) evalView.getBackground();
        if (whiteAdvantage) {
            bg.setColor(Color.parseColor("#EDF2F7"));
            evalView.setTextColor(Color.parseColor("#141619"));
        } else {
            bg.setColor(Color.parseColor("#2D3748"));
            evalView.setTextColor(Color.parseColor("#F7FAFC"));
        }
        if (bestMove != null && !bestMove.isEmpty()) {
            moveView.setText(bestMove);
        }
        statusView.setText("d" + depth);
    }

    public void clearAndShowStatus(String text) {
        if (!showing || rootView == null) return;
        evalView.setText("--");
        GradientDrawable bg = (GradientDrawable) evalView.getBackground();
        bg.setColor(Color.parseColor("#2D3748"));
        evalView.setTextColor(Color.parseColor("#CBD5E0"));
        moveView.setText(text);
        statusView.setText("");
    }

    public void setStatusText(String text) {
        if (!showing || moveView == null) return;
        moveView.setText(text);
    }

    public void hide() {
        if (!showing || rootView == null) return;
        try {
            windowManager.removeView(rootView);
        } catch (Exception ignored) {}
        rootView = null;
        showing = false;
    }

    public android.graphics.Rect getOverlayRect(float captureScale) {
        if (!showing || rootView == null || params == null) return null;
        int w = rootView.getWidth();
        int h = rootView.getHeight();
        if (w <= 0 || h <= 0) return null;
        return new android.graphics.Rect(
                Math.round(params.x * captureScale),
                Math.round(params.y * captureScale),
                Math.round((params.x + w) * captureScale),
                Math.round((params.y + h) * captureScale)
        );
    }

    private int dp(int val) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, val, context.getResources().getDisplayMetrics()));
    }
}
