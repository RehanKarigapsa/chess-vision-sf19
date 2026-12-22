package com.chessvision.sf19;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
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
 * Floating WindowManager overlay with:
 * - Expanded bar: Eval badge, readable best move, depth, Re-scan button, Analyze button, and tap-to-circle collapse
 * - Collapsed circle: Compact draggable 46dp circle (tap to expand back)
 */
public class OverlayManager {

    private final Context context;
    private final WindowManager windowManager;

    private LinearLayout expandedView;
    private TextView circleView;
    private View activeView;

    private TextView evalView;
    private TextView moveView;
    private TextView statusView;
    private WindowManager.LayoutParams params;

    private boolean showing = false;
    private boolean collapsed = false;

    private String lastEvalText = "--";
    private boolean lastWhiteAdv = true;
    private String lastMoveText = "SF19 Watching…";
    private int lastDepth = 0;

    public OverlayManager(Context context) {
        this.context = context.getApplicationContext();
        this.windowManager = (WindowManager) this.context.getSystemService(Context.WINDOW_SERVICE);
    }

    public boolean canDraw() {
        return Settings.canDrawOverlays(context);
    }

    public void show() {
        if (showing || !canDraw()) return;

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
        params.x = dp(12);
        params.y = dp(48);

        buildExpandedView();
        buildCircleView();

        activeView = collapsed ? circleView : expandedView;
        try {
            windowManager.addView(activeView, params);
            showing = true;
        } catch (Throwable t) {
            ChessVisionApp.saveCrash(context, Thread.currentThread(), t);
            activeView = null;
            showing = false;
        }
    }

    private void buildExpandedView() {
        expandedView = new LinearLayout(context);
        expandedView.setOrientation(LinearLayout.VERTICAL);
        expandedView.setPadding(dp(10), dp(7), dp(10), dp(7));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#EA141619"));
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), Color.parseColor("#6668D391"));
        expandedView.setBackground(bg);

        // Top row: Eval + Best Move + Depth
        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        evalView = new TextView(context);
        evalView.setText(lastEvalText);
        evalView.setTextColor(Color.parseColor("#141619"));
        evalView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        evalView.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        evalView.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable evalBg = new GradientDrawable();
        evalBg.setColor(Color.parseColor("#EDF2F7"));
        evalBg.setCornerRadius(dp(7));
        evalView.setBackground(evalBg);

        moveView = new TextView(context);
        moveView.setText(lastMoveText);
        moveView.setTextColor(Color.WHITE);
        moveView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        moveView.setTypeface(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mp.leftMargin = dp(8);
        moveView.setLayoutParams(mp);

        statusView = new TextView(context);
        statusView.setText(lastDepth > 0 ? "d" + lastDepth : "");
        statusView.setTextColor(Color.parseColor("#9AA3B2"));
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.leftMargin = dp(8);
        statusView.setLayoutParams(sp);

        topRow.addView(evalView);
        topRow.addView(moveView);
        topRow.addView(statusView);

        // Bottom row: Re-scan | Analyze | Circle (hide)
        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brp.topMargin = dp(6);
        btnRow.setLayoutParams(brp);

        TextView btnLearn = makePillButton("Learn", "#242830", "#F6E05E");
        btnLearn.setOnClickListener(v -> sendServiceAction(ScreenAnalyzerService.ACTION_LEARN_BOARD));

        TextView btnRescan = makePillButton("Re-scan", "#242830", "#F1F3F5");
        LinearLayout.LayoutParams rp = (LinearLayout.LayoutParams) btnRescan.getLayoutParams();
        rp.leftMargin = dp(5);
        btnRescan.setOnClickListener(v -> sendServiceAction(ScreenAnalyzerService.ACTION_RESET_BOARD));

        TextView btnAnalyze = makePillButton("Analyze", "#2F855A", "#FFFFFF");
        LinearLayout.LayoutParams ap = (LinearLayout.LayoutParams) btnAnalyze.getLayoutParams();
        ap.leftMargin = dp(5);
        btnAnalyze.setOnClickListener(v -> sendServiceAction(ScreenAnalyzerService.ACTION_FORCE_ANALYZE));

        TextView btnTurn = makePillButton("Turn", "#242830", "#90CDF4");
        LinearLayout.LayoutParams tp = (LinearLayout.LayoutParams) btnTurn.getLayoutParams();
        tp.leftMargin = dp(5);
        btnTurn.setOnClickListener(v -> sendServiceAction(ScreenAnalyzerService.ACTION_TOGGLE_TURN));

        TextView btnCircle = makePillButton("Hide ●", "#242830", "#9AA3B2");
        LinearLayout.LayoutParams cp = (LinearLayout.LayoutParams) btnCircle.getLayoutParams();
        cp.leftMargin = dp(5);
        btnCircle.setOnClickListener(v -> setCollapsed(true));

        btnRow.addView(btnLearn);
        btnRow.addView(btnRescan);
        btnRow.addView(btnAnalyze);
        btnRow.addView(btnTurn);
        btnRow.addView(btnCircle);

        expandedView.addView(topRow);
        expandedView.addView(btnRow);

        attachDragAndTap(expandedView, () -> setCollapsed(true));
    }

    private void buildCircleView() {
        circleView = new TextView(context);
        circleView.setText("♞");
        circleView.setGravity(Gravity.CENTER);
        circleView.setTextColor(Color.parseColor("#68D391"));
        circleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        int size = dp(46);
        circleView.setWidth(size);
        circleView.setHeight(size);

        GradientDrawable circleBg = new GradientDrawable();
        circleBg.setShape(GradientDrawable.OVAL);
        circleBg.setColor(Color.parseColor("#EA141619"));
        circleBg.setStroke(dp(2), Color.parseColor("#68D391"));
        circleView.setBackground(circleBg);

        attachDragAndTap(circleView, () -> setCollapsed(false));
    }

    private TextView makePillButton(String label, String bgHex, String fgHex) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(Color.parseColor(fgHex));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD);
        tv.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(10));
        tv.setBackground(gd);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    private void attachDragAndTap(View view, Runnable onTap) {
        view.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;
            private boolean moved = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = params.x;
                        initY = params.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - touchX;
                        float dy = event.getRawY() - touchY;
                        if (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4)) moved = true;
                        params.x = initX + (int) dx;
                        params.y = initY + (int) dy;
                        if (showing && activeView != null) {
                            windowManager.updateViewLayout(activeView, params);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved && onTap != null) {
                            onTap.run();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    public void setCollapsed(boolean collapse) {
        if (this.collapsed == collapse) return;
        this.collapsed = collapse;
        if (!showing) return;
        try {
            if (activeView != null) windowManager.removeView(activeView);
            activeView = collapsed ? circleView : expandedView;
            windowManager.addView(activeView, params);
        } catch (Throwable t) {
            ChessVisionApp.saveCrash(context, Thread.currentThread(), t);
        }
    }

    private void sendServiceAction(String action) {
        Intent i = new Intent(context, ScreenAnalyzerService.class);
        i.setAction(action);
        context.startService(i);
    }

    public void update(String evalText, boolean whiteAdvantage, String bestMove, int depth) {
        lastEvalText = evalText != null ? evalText : "--";
        lastWhiteAdv = whiteAdvantage;
        if (bestMove != null && !bestMove.isEmpty()) lastMoveText = bestMove;
        lastDepth = depth;

        if (!showing || evalView == null) return;
        evalView.setText(lastEvalText);
        GradientDrawable bg = (GradientDrawable) evalView.getBackground();
        if (whiteAdvantage) {
            bg.setColor(Color.parseColor("#EDF2F7"));
            evalView.setTextColor(Color.parseColor("#141619"));
        } else {
            bg.setColor(Color.parseColor("#2D3748"));
            evalView.setTextColor(Color.parseColor("#F7FAFC"));
        }
        moveView.setText(lastMoveText);
        statusView.setText(depth > 0 ? "d" + depth : "");
    }

    public void clearAndShowStatus(String text) {
        lastEvalText = "--";
        lastMoveText = text != null ? text : "Analyzing…";
        lastDepth = 0;

        if (!showing || evalView == null) return;
        evalView.setText("--");
        GradientDrawable bg = (GradientDrawable) evalView.getBackground();
        bg.setColor(Color.parseColor("#2D3748"));
        evalView.setTextColor(Color.parseColor("#CBD5E0"));
        moveView.setText(lastMoveText);
        statusView.setText("");
    }

    public void setStatusText(String text) {
        lastMoveText = text != null ? text : "";
        if (!showing || moveView == null) return;
        moveView.setText(lastMoveText);
    }

    public void hide() {
        if (!showing || activeView == null) return;
        try {
            windowManager.removeView(activeView);
        } catch (Exception ignored) {}
        activeView = null;
        showing = false;
    }

    public Rect getOverlayRect(float captureScale) {
        if (!showing || activeView == null || params == null) return null;
        int w = activeView.getWidth();
        int h = activeView.getHeight();
        if (w <= 0 || h <= 0) return null;
        return new Rect(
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
