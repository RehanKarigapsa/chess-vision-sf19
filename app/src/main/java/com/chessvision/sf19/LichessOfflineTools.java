package com.chessvision.sf19;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Offline Lichess-style tools styled in Chess Vision SF19's Material 3 Expressive UI:
 * - Over-the-board dual Chess Clock with Fischer increment
 * - 30-second Coordinates Trainer (White / Black / Random)
 * - Local Offline Studies / Chapters Notebook (FEN + PGN + notes)
 */
public final class LichessOfflineTools {

    private static final String KEY_COORD_BEST = "offline_coord_best_v1";
    private static final String KEY_STUDIES = "offline_studies_v1";

    public interface StudyCallback {
        void onLoadChapter(String title, String fen, String pgn);
        void onSharePgn(String pgn);
    }

    public static class StudyChapter {
        public String id;
        public String title;
        public String fen;
        public String pgn;
        public String notes;
        public long savedAt;
    }

    private LichessOfflineTools() {}

    private static int dp(Activity act, float v) {
        return M3Expressive.dp(act, v);
    }

    // ==================== 1. OFFLINE CHESS CLOCK ====================

    public static void showClockDialog(Activity act) {
        final String[] presets = {"1+0", "2+1", "3+0", "3+2", "5+0", "5+3", "10+0", "10+5", "15+10", "30+0"};
        final int[] presetMins = {1, 2, 3, 3, 5, 5, 10, 10, 15, 30};
        final int[] presetIncs = {0, 1, 0, 2, 0, 3, 0, 5, 10, 0};

        final int[] presetIdx = {4}; // 5+0 default
        final long[] whiteMs = {presetMins[presetIdx[0]] * 60_000L};
        final long[] blackMs = {presetMins[presetIdx[0]] * 60_000L};
        final int[] incSec = {presetIncs[presetIdx[0]]};
        final int[] activeSide = {0}; // 0=stopped, 1=white, 2=black
        final int[] whiteMoves = {0};
        final int[] blackMoves = {0};
        final boolean[] flagged = {false};
        final long[] lastTickMs = {0L};
        final Handler handler = new Handler(Looper.getMainLooper());

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(M3Expressive.surfaceBase());
        root.setPadding(dp(act, 14), dp(act, 16), dp(act, 14), dp(act, 16));

        // Top side (Black, rotated 180° for OTB)
        LinearLayout blackPanel = new LinearLayout(act);
        blackPanel.setOrientation(LinearLayout.VERTICAL);
        blackPanel.setGravity(Gravity.CENTER);
        blackPanel.setRotation(180f);
        TextView blackTime = new TextView(act);
        blackTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        blackTime.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        blackTime.setGravity(Gravity.CENTER);
        TextView blackMeta = new TextView(act);
        blackMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        blackMeta.setGravity(Gravity.CENTER);
        blackPanel.addView(blackTime);
        blackPanel.addView(blackMeta);
        root.addView(blackPanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Center toolbar
        LinearLayout midBar = new LinearLayout(act);
        midBar.setOrientation(LinearLayout.HORIZONTAL);
        midBar.setGravity(Gravity.CENTER);
        midBar.setPadding(0, dp(act, 10), 0, dp(act, 10));

        TextView presetBtn = makePill(act, presets[presetIdx[0]], M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        TextView pauseBtn = makePill(act, "Pause", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        TextView resetBtn = makePill(act, "Reset", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        TextView closeBtn = makePill(act, "Close", M3Expressive.primary(), M3Expressive.onPrimary());

        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mp.setMargins(dp(act, 4), 0, dp(act, 4), 0);
        midBar.addView(presetBtn, mp);
        midBar.addView(pauseBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        midBar.addView(resetBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        midBar.addView(closeBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        for (int i = 1; i < midBar.getChildCount(); i++) {
            ((LinearLayout.LayoutParams) midBar.getChildAt(i).getLayoutParams()).leftMargin = dp(act, 6);
        }
        root.addView(midBar);

        // Bottom side (White)
        LinearLayout whitePanel = new LinearLayout(act);
        whitePanel.setOrientation(LinearLayout.VERTICAL);
        whitePanel.setGravity(Gravity.CENTER);
        TextView whiteTime = new TextView(act);
        whiteTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        whiteTime.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        whiteTime.setGravity(Gravity.CENTER);
        TextView whiteMeta = new TextView(act);
        whiteMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        whiteMeta.setGravity(Gravity.CENTER);
        whitePanel.addView(whiteTime);
        whitePanel.addView(whiteMeta);
        root.addView(whitePanel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Runnable render = () -> {
            whiteTime.setText(formatClock(whiteMs[0]));
            blackTime.setText(formatClock(blackMs[0]));
            whiteMeta.setText("WHITE · Moves: " + whiteMoves[0] + (whiteMs[0] <= 0 ? " · TIME OUT" : ""));
            blackMeta.setText("BLACK · Moves: " + blackMoves[0] + (blackMs[0] <= 0 ? " · TIME OUT" : ""));

            int wBg = whiteMs[0] <= 0 ? Color.parseColor("#6E1B1B")
                    : (activeSide[0] == 1 ? M3Expressive.primary() : M3Expressive.surfaceContainer());
            int wFg = (activeSide[0] == 1 && whiteMs[0] > 0) ? M3Expressive.onPrimary() : M3Expressive.onSurface();
            whitePanel.setBackground(M3Expressive.roundedSurface(act, wBg, 24f));
            whiteTime.setTextColor(wFg);
            whiteMeta.setTextColor(wFg);

            int bBg = blackMs[0] <= 0 ? Color.parseColor("#6E1B1B")
                    : (activeSide[0] == 2 ? M3Expressive.secondary() : M3Expressive.surfaceContainer());
            int bFg = (activeSide[0] == 2 && blackMs[0] > 0) ? M3Expressive.onSecondary() : M3Expressive.onSurface();
            blackPanel.setBackground(M3Expressive.roundedSurface(act, bBg, 24f));
            blackTime.setTextColor(bFg);
            blackMeta.setTextColor(bFg);
        };

        Runnable tickTask = new Runnable() {
            @Override
            public void run() {
                if (activeSide[0] == 0 || flagged[0]) return;
                long now = System.currentTimeMillis();
                long dt = Math.max(0L, now - lastTickMs[0]);
                lastTickMs[0] = now;
                if (activeSide[0] == 1) {
                    whiteMs[0] = Math.max(0L, whiteMs[0] - dt);
                    if (whiteMs[0] == 0L) flagged[0] = true;
                } else {
                    blackMs[0] = Math.max(0L, blackMs[0] - dt);
                    if (blackMs[0] == 0L) flagged[0] = true;
                }
                render.run();
                if (!flagged[0]) handler.postDelayed(this, 80L);
            }
        };

        Runnable resetClock = () -> {
            handler.removeCallbacks(tickTask);
            activeSide[0] = 0;
            flagged[0] = false;
            whiteMs[0] = presetMins[presetIdx[0]] * 60_000L;
            blackMs[0] = presetMins[presetIdx[0]] * 60_000L;
            incSec[0] = presetIncs[presetIdx[0]];
            whiteMoves[0] = 0;
            blackMoves[0] = 0;
            presetBtn.setText(presets[presetIdx[0]]);
            render.run();
        };

        whitePanel.setOnClickListener(v -> {
            if (flagged[0]) return;
            if (activeSide[0] == 0) {
                activeSide[0] = 2; // White tapped to start Black's clock
                lastTickMs[0] = System.currentTimeMillis();
                handler.postDelayed(tickTask, 80L);
            } else if (activeSide[0] == 1) {
                whiteMs[0] += incSec[0] * 1000L;
                whiteMoves[0]++;
                activeSide[0] = 2;
                lastTickMs[0] = System.currentTimeMillis();
            }
            render.run();
        });

        blackPanel.setOnClickListener(v -> {
            if (flagged[0]) return;
            if (activeSide[0] == 0) {
                activeSide[0] = 1;
                lastTickMs[0] = System.currentTimeMillis();
                handler.postDelayed(tickTask, 80L);
            } else if (activeSide[0] == 2) {
                blackMs[0] += incSec[0] * 1000L;
                blackMoves[0]++;
                activeSide[0] = 1;
                lastTickMs[0] = System.currentTimeMillis();
            }
            render.run();
        });

        pauseBtn.setOnClickListener(v -> {
            handler.removeCallbacks(tickTask);
            activeSide[0] = 0;
            render.run();
        });

        resetBtn.setOnClickListener(v -> resetClock.run());

        presetBtn.setOnClickListener(v -> {
            presetIdx[0] = (presetIdx[0] + 1) % presets.length;
            resetClock.run();
        });

        AlertDialog dlg = new AlertDialog.Builder(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
                .setView(root)
                .create();
        dlg.setOnDismissListener(d -> handler.removeCallbacks(tickTask));
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        render.run();
        dlg.show();
    }

    private static String formatClock(long ms) {
        if (ms < 0) ms = 0;
        long totalSec = ms / 1000L;
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        if (ms < 20_000L) {
            long tenths = (ms % 1000L) / 100L;
            return String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths);
        }
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    // ==================== 2. COORDINATES TRAINER ====================

    public static void showCoordinatesTrainer(Activity act, SharedPreferences prefs) {
        final Random rng = new Random();
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] running = {false};
        final boolean[] asWhite = {true};
        final boolean[] showLabels = {false};
        final int[] score = {0};
        final int[] streak = {0};
        final int[] best = {prefs != null ? prefs.getInt(KEY_COORD_BEST, 0) : 0};
        final int[] timeLeftSec = {30};
        final String[] targetSq = {"e4"};
        final TextView[][] squares = new TextView[8][8];

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(act, 16), dp(act, 14), dp(act, 16), dp(act, 14));
        root.setBackground(M3Expressive.roundedSurfaceWithStroke(
                act, M3Expressive.surfaceContainer(), M3Expressive.outlineVariant(), 1f, 24f));

        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(act);
        title.setText("Coordinates Trainer");
        title.setTextColor(M3Expressive.onSurface());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView closeBtn = new TextView(act);
        closeBtn.setText("✕");
        closeBtn.setTextColor(M3Expressive.onSurfaceVariant());
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        closeBtn.setPadding(dp(act, 8), dp(act, 2), dp(act, 4), dp(act, 2));
        header.addView(closeBtn);
        root.addView(header);

        TextView statsTv = new TextView(act);
        statsTv.setTextColor(M3Expressive.onSurfaceVariant());
        statsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statsTv.setPadding(0, dp(act, 4), 0, dp(act, 8));
        root.addView(statsTv);

        TextView targetTv = new TextView(act);
        targetTv.setText("Tap Start");
        targetTv.setTextColor(M3Expressive.primary());
        targetTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        targetTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        targetTv.setGravity(Gravity.CENTER);
        targetTv.setPadding(0, dp(act, 4), 0, dp(act, 10));
        root.addView(targetTv);

        // 8x8 square grid
        int screenW = act.getResources().getDisplayMetrics().widthPixels;
        int boardPx = Math.min(screenW - dp(act, 64), dp(act, 320));
        int sqPx = Math.max(24, boardPx / 8);

        GridLayout grid = new GridLayout(act);
        grid.setRowCount(8);
        grid.setColumnCount(8);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(sqPx * 8, sqPx * 8);
        gLp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(grid, gLp);

        Runnable updateStats = () -> statsTv.setText(
                "Time: " + timeLeftSec[0] + "s  ·  Score: " + score[0]
                        + "  ·  Streak: " + streak[0] + "  ·  Best: " + best[0]);

        Runnable pickNext = () -> {
            char file = (char) ('a' + rng.nextInt(8));
            int rank = 1 + rng.nextInt(8);
            targetSq[0] = "" + file + rank;
            targetTv.setText(targetSq[0].toUpperCase(Locale.US));
            targetTv.setTextColor(M3Expressive.primary());
        };

        Runnable paintBoard = () -> {
            for (int r = 0; r < 8; r++) {
                for (int c = 0; c < 8; c++) {
                    TextView tv = squares[r][c];
                    int boardRank = asWhite[0] ? (8 - r) : (r + 1);
                    int boardFile = asWhite[0] ? c : (7 - c);
                    boolean light = (boardRank + boardFile) % 2 == 1;
                    tv.setBackgroundColor(light ? Color.parseColor("#CBD5E1") : Color.parseColor("#334155"));
                    if (showLabels[0]) {
                        String sq = "" + (char) ('a' + boardFile) + boardRank;
                        tv.setText(sq);
                        tv.setTextColor(light ? Color.parseColor("#1E293B") : Color.parseColor("#E2E8F0"));
                    } else {
                        tv.setText("");
                    }
                }
            }
        };

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                final int fr = r;
                final int fc = c;
                TextView sq = new TextView(act);
                sq.setGravity(Gravity.CENTER);
                sq.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                sq.setTypeface(Typeface.DEFAULT_BOLD);
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                lp.width = sqPx;
                lp.height = sqPx;
                sq.setLayoutParams(lp);
                sq.setOnClickListener(v -> {
                    if (!running[0]) return;
                    int boardRank = asWhite[0] ? (8 - fr) : (fr + 1);
                    int boardFile = asWhite[0] ? fc : (7 - fc);
                    String tapped = "" + (char) ('a' + boardFile) + boardRank;
                    if (tapped.equals(targetSq[0])) {
                        score[0]++;
                        streak[0]++;
                        sq.setBackgroundColor(Color.parseColor("#2E7D32"));
                        handler.postDelayed(paintBoard, 120L);
                        pickNext.run();
                    } else {
                        streak[0] = 0;
                        sq.setBackgroundColor(Color.parseColor("#C62828"));
                        targetTv.setTextColor(Color.parseColor("#F2B8B5"));
                        handler.postDelayed(() -> {
                            paintBoard.run();
                            targetTv.setTextColor(M3Expressive.primary());
                        }, 180L);
                    }
                    updateStats.run();
                });
                squares[r][c] = sq;
                grid.addView(sq);
            }
        }

        LinearLayout btnRow = new LinearLayout(act);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(act, 12), 0, 0);
        TextView startBtn = makePill(act, "Start 30s", M3Expressive.primary(), M3Expressive.onPrimary());
        TextView sideBtn = makePill(act, "White", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        TextView labelBtn = makePill(act, "Labels: OFF", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        btnRow.addView(startBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b2.leftMargin = dp(act, 6);
        btnRow.addView(sideBtn, b2);
        LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b3.leftMargin = dp(act, 6);
        btnRow.addView(labelBtn, b3);
        root.addView(btnRow);

        Runnable timerTask = new Runnable() {
            @Override
            public void run() {
                if (!running[0]) return;
                timeLeftSec[0]--;
                if (timeLeftSec[0] <= 0) {
                    running[0] = false;
                    timeLeftSec[0] = 0;
                    if (score[0] > best[0]) {
                        best[0] = score[0];
                        if (prefs != null) prefs.edit().putInt(KEY_COORD_BEST, best[0]).apply();
                    }
                    targetTv.setText("Done! Score: " + score[0]);
                    targetTv.setTextColor(Color.parseColor("#6DD58C"));
                    startBtn.setText("Restart");
                    updateStats.run();
                    return;
                }
                updateStats.run();
                handler.postDelayed(this, 1000L);
            }
        };

        startBtn.setOnClickListener(v -> {
            handler.removeCallbacks(timerTask);
            score[0] = 0;
            streak[0] = 0;
            timeLeftSec[0] = 30;
            running[0] = true;
            startBtn.setText("Restart");
            paintBoard.run();
            pickNext.run();
            updateStats.run();
            handler.postDelayed(timerTask, 1000L);
        });

        sideBtn.setOnClickListener(v -> {
            asWhite[0] = !asWhite[0];
            sideBtn.setText(asWhite[0] ? "White" : "Black");
            paintBoard.run();
        });

        labelBtn.setOnClickListener(v -> {
            showLabels[0] = !showLabels[0];
            labelBtn.setText(showLabels[0] ? "Labels: ON" : "Labels: OFF");
            paintBoard.run();
        });

        paintBoard.run();
        updateStats.run();

        AlertDialog dlg = new AlertDialog.Builder(act).setView(root).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dlg.setOnDismissListener(d -> {
            running[0] = false;
            handler.removeCallbacks(timerTask);
        });
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        dlg.show();
    }

    // ==================== 3. OFFLINE STUDIES / CHAPTERS ====================

    public static List<StudyChapter> loadStudies(SharedPreferences prefs) {
        List<StudyChapter> out = new ArrayList<>();
        if (prefs == null) return out;
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_STUDIES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                StudyChapter c = new StudyChapter();
                c.id = o.optString("id");
                c.title = o.optString("title", "Untitled Chapter");
                c.fen = o.optString("fen", "");
                c.pgn = o.optString("pgn", "");
                c.notes = o.optString("notes", "");
                c.savedAt = o.optLong("savedAt", 0L);
                out.add(c);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void saveStudies(SharedPreferences prefs, List<StudyChapter> list) {
        if (prefs == null) return;
        JSONArray arr = new JSONArray();
        try {
            for (StudyChapter c : list) {
                JSONObject o = new JSONObject();
                o.put("id", c.id);
                o.put("title", c.title);
                o.put("fen", c.fen);
                o.put("pgn", c.pgn);
                o.put("notes", c.notes);
                o.put("savedAt", c.savedAt);
                arr.put(o);
            }
            prefs.edit().putString(KEY_STUDIES, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static void showStudiesDialog(Activity act, SharedPreferences prefs,
                                         String currentFen, String currentPgn, StudyCallback cb) {
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(act, 16), dp(act, 14), dp(act, 16), dp(act, 14));
        root.setBackground(M3Expressive.roundedSurfaceWithStroke(
                act, M3Expressive.surfaceContainer(), M3Expressive.outlineVariant(), 1f, 24f));

        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(act);
        title.setText("Offline Studies");
        title.setTextColor(M3Expressive.onSurface());
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView addBtn = makePill(act, "+ Save Current", M3Expressive.primary(), M3Expressive.onPrimary());
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        header.addView(addBtn, alp);
        root.addView(header);

        ScrollView scroll = new ScrollView(act);
        LinearLayout listCol = new LinearLayout(act);
        listCol.setOrientation(LinearLayout.VERTICAL);
        listCol.setPadding(0, dp(act, 10), 0, dp(act, 4));
        scroll.addView(listCol);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 280)));

        AlertDialog dlg = new AlertDialog.Builder(act).setView(root).create();
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            listCol.removeAllViews();
            List<StudyChapter> items = loadStudies(prefs);
            if (items.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText("No saved study chapters yet.\nTap \"+ Save Current\" to store the current board position, PGN, and notes offline.");
                empty.setTextColor(M3Expressive.onSurfaceVariant());
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                empty.setPadding(dp(act, 4), dp(act, 18), dp(act, 4), dp(act, 18));
                listCol.addView(empty);
                return;
            }
            for (StudyChapter c : items) {
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(act, 12), dp(act, 10), dp(act, 10), dp(act, 10));
                row.setBackground(M3Expressive.rippleSurface(act, M3Expressive.surfaceLow(),
                        Color.argb(40, 255, 255, 255), 14f));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(act, 8);
                row.setLayoutParams(rlp);

                LinearLayout info = new LinearLayout(act);
                info.setOrientation(LinearLayout.VERTICAL);
                TextView tTv = new TextView(act);
                tTv.setText(c.title);
                tTv.setTextColor(M3Expressive.onSurface());
                tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tTv.setTypeface(Typeface.DEFAULT_BOLD);
                info.addView(tTv);
                TextView nTv = new TextView(act);
                nTv.setText(c.notes != null && !c.notes.isEmpty() ? c.notes : "Tap to load chapter into Analysis Board");
                nTv.setTextColor(M3Expressive.onSurfaceVariant());
                nTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                nTv.setMaxLines(2);
                info.addView(nTv);
                row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView shareBtn = new TextView(act);
                shareBtn.setText("↗");
                shareBtn.setTextColor(M3Expressive.primary());
                shareBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                shareBtn.setPadding(dp(act, 8), dp(act, 4), dp(act, 8), dp(act, 4));
                shareBtn.setOnClickListener(v -> {
                    if (cb != null) cb.onSharePgn(c.pgn != null && !c.pgn.isEmpty() ? c.pgn : c.fen);
                });
                row.addView(shareBtn);

                TextView delBtn = new TextView(act);
                delBtn.setText("✕");
                delBtn.setTextColor(Color.parseColor("#F2B8B5"));
                delBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                delBtn.setPadding(dp(act, 6), dp(act, 4), dp(act, 4), dp(act, 4));
                delBtn.setOnClickListener(v -> {
                    List<StudyChapter> cur = loadStudies(prefs);
                    for (int i = 0; i < cur.size(); i++) {
                        if (cur.get(i).id.equals(c.id)) {
                            cur.remove(i);
                            break;
                        }
                    }
                    saveStudies(prefs, cur);
                    renderRef[0].run();
                });
                row.addView(delBtn);

                row.setOnClickListener(v -> {
                    dlg.dismiss();
                    if (cb != null) cb.onLoadChapter(c.title, c.fen, c.pgn);
                });
                listCol.addView(row);
            }
        };

        addBtn.setOnClickListener(v -> {
            LinearLayout form = new LinearLayout(act);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(act, 16), dp(act, 8), dp(act, 16), 0);
            EditText nameInp = new EditText(act);
            nameInp.setHint("Chapter title (e.g. Sicilian Najdorf Idea)");
            EditText noteInp = new EditText(act);
            noteInp.setHint("Study notes / key plan (optional)");
            form.addView(nameInp);
            form.addView(noteInp);

            new AlertDialog.Builder(act)
                    .setTitle("Save Offline Study Chapter")
                    .setView(form)
                    .setPositiveButton("Save", (d2, w) -> {
                        String t = nameInp.getText().toString().trim();
                        if (t.isEmpty()) t = "Chapter " + (loadStudies(prefs).size() + 1);
                        StudyChapter c = new StudyChapter();
                        c.id = "ch_" + System.currentTimeMillis();
                        c.title = t;
                        c.fen = currentFen != null ? currentFen : "";
                        c.pgn = currentPgn != null ? currentPgn : "";
                        c.notes = noteInp.getText().toString().trim();
                        c.savedAt = System.currentTimeMillis();
                        List<StudyChapter> cur = loadStudies(prefs);
                        cur.add(0, c);
                        saveStudies(prefs, cur);
                        Toast.makeText(act, "Saved offline: " + t, Toast.LENGTH_SHORT).show();
                        renderRef[0].run();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        TextView closeBtn = makePill(act, "Done", M3Expressive.surfaceHigh(), M3Expressive.onSurface());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.END;
        clp.topMargin = dp(act, 8);
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        root.addView(closeBtn, clp);

        renderRef[0].run();
        dlg.show();
    }

    private static TextView makePill(Activity act, String label, int bg, int fg) {
        TextView tv = new TextView(act);
        tv.setText(label);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(act, 12), dp(act, 9), dp(act, 12), dp(act, 9));
        tv.setBackground(M3Expressive.ripplePill(act, bg, Color.argb(60, 255, 255, 255)));
        return tv;
    }
}
