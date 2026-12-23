package com.chessvision.sf19;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Stockfish 19 Analyzer Manager for Android.
 * Supports Light (stockfish-19-lite-single) and Normal (stockfish-19-single) modes
 * via native binary (if bundled), WebView WASM Worker, or built-in Java fallback.
 */
public class StockfishEngine {

    public static class AnalysisLine {
        public int depth;
        public int multipv;
        public Integer scoreCp;   // White perspective, centipawns
        public Integer scoreMate; // White perspective, moves to mate
        public long nodes;
        public long nps;
        public String pv;
        public String bestMoveUci;
    }

    public interface Listener {
        void onEngineStatus(String status, boolean isStockfish19);
        void onAnalysisUpdate(AnalysisLine line);
        void onBestMove(String bestMoveUci);
    }

    private final Context context;
    private final Handler mainHandler = createMainHandler();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService uciCmdExecutor = Executors.newSingleThreadExecutor();
    private Listener listener;

    private WebView webView;
    private boolean wasmReady = false;
    private boolean nativeReady = false;
    private Process nativeProcess;
    private BufferedWriter nativeWriter;

    private String mode = "light"; // "light" or "normal"
    private int depth = 16;
    private int moveTimeMs = 0; // 0 = depth-based
    private int multiPv = 3;
    private int threads = 4;
    private int hashMb = 32;
    private boolean chess960 = false;
    private String customBinaryPath = null;
    private String engineName = "Stockfish 19";
    private String currentTurn = "w";
    private volatile int searchGeneration = 0;

    private final Object searchStateLock = new Object();
    private final Object readyLock = new Object();
    private volatile boolean searchRunning = false;
    private volatile boolean reportActive = false;
    private volatile boolean uciOk = false;
    private volatile boolean readyOk = false;
    private volatile long activeSearchId = 0;
    private volatile int lastNativeMultiPv = -1;
    private volatile long lastUiUpdateMs = 0;
    private volatile int lastUiUpdateDepth = -1;
    private volatile String lastEvalLog = "";
    private volatile EvalLogListener evalLogListener = null;

    public void setReportActive(boolean active) {
        this.reportActive = active;
        if (active) {
            stopAnalysis();
        }
    }

    public interface EvalLogListener {
        void onEvalLog(String logLine);
    }

    public void setEvalLogListener(EvalLogListener l) {
        this.evalLogListener = l;
    }

    public String getLastEvalLog() {
        return lastEvalLog;
    }

    private static Handler createMainHandler() {
        try {
            return new Handler(Looper.getMainLooper());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void postMain(Runnable r) {
        if (mainHandler != null) {
            mainHandler.post(r);
        } else {
            r.run();
        }
    }

    public StockfishEngine(Context context) {
        this.context = context != null ? context.getApplicationContext() : null;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setMode(String mode) {
        this.mode = "normal".equals(mode) ? "normal" : "light";
        this.hashMb = "normal".equals(this.mode) ? 64 : 16;
        if (nativeReady) {
            sendNativeUci("setoption name Hash value " + this.hashMb);
        } else if (webView != null) {
            wasmReady = false;
            postMain(() -> webView.evaluateJavascript("window.sfSetMode('" + this.mode + "')", null));
            notifyStatus("Switching to Stockfish 19 " + capitalize(this.mode) + "…", false);
        }
    }

    public void setDepth(int depth) {
        this.depth = Math.max(1, Math.min(30, depth));
    }

    public void setMoveTimeMs(int moveTimeMs) {
        this.moveTimeMs = Math.max(0, moveTimeMs);
    }

    public void setChess960(boolean enabled) {
        this.chess960 = enabled;
        if (nativeReady) {
            sendNativeUci("setoption name UCI_Chess960 value " + (enabled ? "true" : "false"));
        }
    }

    public void setCustomBinaryPath(String path) {
        this.customBinaryPath = (path != null && !path.trim().isEmpty()) ? path.trim() : null;
    }

    public String getEngineName() {
        return engineName;
    }

    public static boolean isBinaryAvailable(Context ctx, String customPath) {
        if (customPath != null && !customPath.trim().isEmpty()) {
            File f = new File(customPath.trim());
            return f.exists() && f.isFile() && f.canExecute();
        }
        if (ctx == null) return false;
        String libDir = ctx.getApplicationInfo().nativeLibraryDir;
        File bin = new File(libDir, "libstockfish.so");
        if (!bin.exists()) bin = new File(libDir, "libstockfish19.so");
        return bin.exists() && bin.canExecute();
    }

    public void setThreads(int threads) {
        this.threads = Math.max(1, Math.min(6, threads));
        if (nativeReady) {
            sendNativeUci("setoption name Threads value " + this.threads);
        }
    }

    public void setHash(int hashMb) {
        this.hashMb = Math.max(16, Math.min(512, hashMb));
        if (nativeReady) {
            sendNativeUci("setoption name Hash value " + this.hashMb);
        }
    }

    public void setSkillLevel(int skillLevel) {
        int s = Math.max(0, Math.min(20, skillLevel));
        if (nativeReady) {
            sendNativeUci("setoption name UCI_LimitStrength value " + (s < 20 ? "true" : "false"));
            sendNativeUci("setoption name Skill Level value " + s);
        }
    }

    public void setElo(int elo) {
        int e = Math.max(1320, Math.min(3190, elo));
        if (nativeReady) {
            sendNativeUci("setoption name UCI_LimitStrength value " + (e < 3190 ? "true" : "false"));
            sendNativeUci("setoption name UCI_Elo value " + e);
        }
    }

    public void setMultiPv(int multiPv) {
        this.multiPv = Math.max(1, Math.min(3, multiPv));
        if (nativeReady) {
            sendNativeUci("setoption name MultiPV value " + this.multiPv);
        } else if (wasmReady && webView != null) {
            mainHandler.post(() -> webView.evaluateJavascript("window.sfCommand('setoption name MultiPV value " + this.multiPv + "')", null));
        }
    }

    public boolean isNativeReady() {
        return nativeReady;
    }

    public void restart() {
        if (nativeProcess != null) {
            nativeProcess.destroy();
            nativeProcess = null;
        }
        nativeWriter = null;
        nativeReady = false;
        start();
    }

    private final Object syncLock = new Object();
    private volatile boolean syncMode = false;
    private volatile boolean syncDone = false;
    private volatile AnalysisLine syncBestLine = null;
    private volatile String syncLatestRawInfo = null;
    private volatile String syncBestMove = "";

    private void logEval(String msg) {
        this.lastEvalLog = msg;
        try {
            android.util.Log.i("StockfishEngine", msg);
        } catch (Throwable ignored) {}
        EvalLogListener l = this.evalLogListener;
        if (l != null) l.onEvalLog(msg);
    }

    private boolean waitReadyOkLocked(long timeoutMs) {
        readyOk = false;
        sendNativeUci("isready");
        long deadline = System.currentTimeMillis() + timeoutMs;
        synchronized (readyLock) {
            while (!readyOk) {
                long rem = deadline - System.currentTimeMillis();
                if (rem <= 0) return false;
                try { readyLock.wait(rem); } catch (InterruptedException e) { return false; }
            }
        }
        return true;
    }

    private void stopAndWaitReadyLocked() {
        if (!searchRunning) return;
        sendNativeUci("stop");
        long deadline = System.currentTimeMillis() + 1500L;
        synchronized (searchStateLock) {
            while (searchRunning) {
                long rem = deadline - System.currentTimeMillis();
                if (rem <= 0) {
                    searchRunning = false;
                    break;
                }
                try { searchStateLock.wait(rem); } catch (InterruptedException e) { break; }
            }
        }
        if (!waitReadyOkLocked(2000L)) {
            logEval("SF_WARN readyok timeout before search; recovering engine");
            recoverNativeEngineLocked();
        }
    }

    private void recoverNativeEngineLocked() {
        try {
            if (nativeProcess != null) {
                nativeProcess.destroyForcibly();
                nativeProcess = null;
            }
            nativeWriter = null;
            nativeReady = false;
            searchRunning = false;
            lastNativeMultiPv = -1;
            tryStartNativeBinary();
        } catch (Exception e) {
            logEval("SF_ERR recovery failed: " + e.getMessage());
        }
    }

    public AnalysisLine evaluatePositionSync(String fen, int evalDepth, int movetimeMs) {
        return evaluatePositionSync(fen, evalDepth, movetimeMs, movetimeMs > 0 && evalDepth <= 0, 1);
    }

    public AnalysisLine evaluatePositionSync(String fen, int evalDepth, int movetimeMs, boolean useTime, int reqMultiPv) {
        if (!isValidFen(fen)) return null;
        String[] parts = fen.trim().split("\\s+");
        String turn = parts.length > 1 ? parts[1] : "w";
        int clampedDepth = Math.max(1, Math.min(30, evalDepth));
        int clampedTimeMs = Math.max(50, movetimeMs);
        int clampedPv = Math.max(1, Math.min(5, reqMultiPv));

        if (nativeReady) {
            synchronized (syncLock) {
                for (int attempt = 0; attempt < 2; attempt++) {
                    stopAndWaitReadyLocked();
                    long mySearchId = ++activeSearchId;
                    syncBestLine = null;
                    syncLatestRawInfo = null;
                    syncBestMove = "";
                    syncDone = false;
                    syncMode = true;
                    currentTurn = turn;
                    String goCmd = useTime
                            ? ("go movetime " + clampedTimeMs)
                            : ("go depth " + clampedDepth);
                    long startNs = System.nanoTime();
                    if (lastNativeMultiPv != clampedPv) {
                        sendNativeUci("setoption name MultiPV value " + clampedPv);
                        lastNativeMultiPv = clampedPv;
                    }
                    sendNativeUci("position fen " + fen);
                    synchronized (searchStateLock) {
                        searchRunning = true;
                    }
                    sendNativeUci(goCmd);
                    long waitMs = useTime
                            ? (clampedTimeMs + 3000L)
                            : Math.max(15000L, clampedDepth * 2000L);
                    long deadline = System.currentTimeMillis() + waitMs;
                    while (!syncDone) {
                        long rem = deadline - System.currentTimeMillis();
                        if (rem <= 0) break;
                        try { syncLock.wait(rem); } catch (InterruptedException e) { break; }
                    }
                    boolean timedOut = !syncDone;
                    syncMode = false;
                    String rawInfo = syncLatestRawInfo;
                    if (rawInfo != null && syncBestLine == null) {
                        syncBestLine = parseUciInfoLine(rawInfo, turn);
                    }
                    if (timedOut) {
                        logEval("SF_TIMEOUT attempt=" + (attempt + 1) + " cmd=\"" + goCmd + "\" after " + waitMs + "ms; stopping & recovering");
                        sendNativeUci("stop");
                        synchronized (searchStateLock) {
                            long stopEnd = System.currentTimeMillis() + 1200L;
                            while (searchRunning) {
                                long r = stopEnd - System.currentTimeMillis();
                                if (r <= 0) { searchRunning = false; break; }
                                try { searchStateLock.wait(r); } catch (InterruptedException e) { break; }
                            }
                        }
                        if (!waitReadyOkLocked(1500L)) {
                            recoverNativeEngineLocked();
                        }
                        if (syncBestLine == null && (syncBestMove == null || syncBestMove.isEmpty())) {
                            continue;
                        }
                    }
                    long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
                    int reachedDepth = syncBestLine != null ? syncBestLine.depth : 0;
                    long nps = syncBestLine != null ? syncBestLine.nps : 0L;
                    logEval("SF_EVAL id=" + mySearchId + " cmd=\"" + goCmd + "\" elapsedMs=" + elapsedMs
                            + " depth=" + reachedDepth + " nps=" + nps + " bestmove=" + syncBestMove);
                    if (syncBestLine != null) return syncBestLine;
                    if (syncBestMove != null && !syncBestMove.isEmpty()) {
                        AnalysisLine fallback = new AnalysisLine();
                        fallback.depth = reachedDepth;
                        fallback.multipv = 1;
                        fallback.bestMoveUci = syncBestMove;
                        fallback.scoreCp = 0;
                        return fallback;
                    }
                }
                return null;
            }
        }
        // Fallback: Java alpha-beta evaluation
        ChessGame g = new ChessGame();
        if (!g.loadFen(fen)) return null;
        List<ChessGame.Move> moves = g.getLegalMoves();
        if (moves.isEmpty()) return null;
        boolean wTurn = g.isWhiteTurn();
        ChessGame.Move bestM = moves.get(0);
        int bestS = wTurn ? -999999 : 999999;
        for (ChessGame.Move m : moves) {
            g.makeMove(m);
            int s = alphaBeta(g, 2, -999999, 999999, g.isWhiteTurn());
            g.undo();
            if ((wTurn && s > bestS) || (!wTurn && s < bestS)) {
                bestS = s;
                bestM = m;
            }
        }
        AnalysisLine line = new AnalysisLine();
        line.depth = 3;
        line.multipv = 1;
        line.scoreCp = bestS;
        line.bestMoveUci = bestM.toUci();
        line.pv = bestM.toUci();
        return line;
    }

    public void start() {
        if (tryStartNativeBinary()) return;
        postMain(this::initWebView);
    }

    private static boolean cpuSupportsDotprod() {
        try (BufferedReader br = new BufferedReader(new java.io.FileReader("/proc/cpuinfo"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.toLowerCase(java.util.Locale.US).contains("asimddp")
                        || line.toLowerCase(java.util.Locale.US).contains("dotprod")) {
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private boolean tryStartNativeBinary() {
        try {
            File bin;
            if (customBinaryPath != null && !customBinaryPath.isEmpty()) {
                bin = new File(customBinaryPath);
            } else {
                String libDir = context.getApplicationInfo().nativeLibraryDir;
                File dotprod = new File(libDir, "libstockfish_dotprod.so");
                if (cpuSupportsDotprod() && dotprod.exists() && dotprod.canExecute()) {
                    bin = dotprod;
                } else {
                    bin = new File(libDir, "libstockfish.so");
                    if (!bin.exists()) bin = new File(libDir, "libstockfish19.so");
                }
            }
            if (!bin.exists() || !bin.canExecute()) return false;

            uciOk = false;
            readyOk = false;
            lastNativeMultiPv = -1;
            nativeProcess = new ProcessBuilder(bin.getAbsolutePath()).redirectErrorStream(true).start();
            nativeWriter = new BufferedWriter(new OutputStreamWriter(nativeProcess.getOutputStream()));
            BufferedReader reader = new BufferedReader(new InputStreamReader(nativeProcess.getInputStream()));

            executor.execute(() -> {
                try {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        handleUciLine(line);
                    }
                } catch (Exception ignored) {}
            });

            sendNativeUci("uci");
            long uciEnd = System.currentTimeMillis() + 3000L;
            synchronized (readyLock) {
                while (!uciOk) {
                    long rem = uciEnd - System.currentTimeMillis();
                    if (rem <= 0) break;
                    try { readyLock.wait(rem); } catch (InterruptedException e) { break; }
                }
            }
            sendNativeUci("setoption name Threads value " + this.threads);
            sendNativeUci("setoption name Hash value " + this.hashMb);
            sendNativeUci("setoption name MultiPV value " + this.multiPv);
            lastNativeMultiPv = this.multiPv;
            if (chess960) sendNativeUci("setoption name UCI_Chess960 value true");
            waitReadyOkLocked(5000L);
            nativeReady = true;
            notifyStatus(engineName + " Native Ready", true);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isValidFen(String fen) {
        if (fen == null || fen.trim().isEmpty()) return false;
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 2) return false;
        String board = parts[0];
        return board.contains("K") && board.contains("k") && board.split("/").length == 8;
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void initWebView() {
        webView = new WebView(context);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setDomStorageEnabled(true);

        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onMessage(String jsonStr) {
                try {
                    JSONObject obj = new JSONObject(jsonStr);
                    String type = obj.optString("type");
                    if ("ready".equals(type)) {
                        wasmReady = true;
                        JSONObject p = obj.optJSONObject("payload");
                        String m = p != null ? p.optString("mode", mode) : mode;
                        notifyStatus("Stockfish 19 " + capitalize(m) + " Ready", true);
                        mainHandler.post(() -> webView.evaluateJavascript(
                                "window.sfCommand('setoption name MultiPV value " + multiPv + "')", null));
                    } else if ("uci".equals(type)) {
                        handleUciLine(obj.optString("payload"));
                    } else if ("error".equals(type)) {
                        wasmReady = false;
                        notifyStatus("Offline Fallback Engine (connect internet for SF19 WASM)", false);
                    }
                } catch (Exception ignored) {}
            }
        }, "SFBridge");

        webView.setWebViewClient(new WebViewClient());
        webView.loadUrl("file:///android_asset/stockfish_host.html");
        notifyStatus("Loading Stockfish 19 " + capitalize(mode) + "…", false);
    }

    public void analyzeFen(String fen) {
        if (reportActive || !isValidFen(fen)) return;
        String[] parts = fen.split("\\s+");
        final String turn = parts.length > 1 ? parts[1] : "w";
        final int gen = ++searchGeneration;
        final int snapTimeMs = this.moveTimeMs;
        final int snapDepth = this.depth;
        final int snapMultiPv = this.multiPv;
        final boolean snapChess960 = this.chess960;
        final String goCmd = snapTimeMs > 0
                ? ("go movetime " + snapTimeMs)
                : ("go depth " + snapDepth);

        if (nativeReady) {
            uciCmdExecutor.execute(() -> {
                if (reportActive || gen != searchGeneration) return;
                synchronized (syncLock) {
                    if (reportActive || gen != searchGeneration) return;
                    stopAndWaitReadyLocked();
                    if (reportActive || gen != searchGeneration) return;
                    currentTurn = turn;
                    lastUiUpdateDepth = -1;
                    lastUiUpdateMs = 0;
                    if (lastNativeMultiPv != snapMultiPv) {
                        sendNativeUci("setoption name MultiPV value " + snapMultiPv);
                        lastNativeMultiPv = snapMultiPv;
                    }
                    if (snapChess960) sendNativeUci("setoption name UCI_Chess960 value true");
                    sendNativeUci("position fen " + fen);
                    synchronized (searchStateLock) {
                        searchRunning = true;
                    }
                    sendNativeUci(goCmd);
                    logEval("SF_LIVE cmd=\"" + goCmd + "\"");
                }
            });
            return;
        }

        currentTurn = turn;
        if (wasmReady && webView != null) {
            String safeFen = fen.replace("'", "");
            postMain(() -> {
                webView.evaluateJavascript("window.sfCommand('stop')", null);
                webView.evaluateJavascript("window.sfCommand('setoption name MultiPV value " + snapMultiPv + "')", null);
                webView.evaluateJavascript("window.sfCommand('position fen " + safeFen + "')", null);
                webView.evaluateJavascript("window.sfCommand('" + goCmd + "')", null);
            });
            return;
        }

        // Fast Java fallback so UI is always responsive even offline
        executor.execute(() -> runJavaFallback(fen, gen));
    }

    public void stopAnalysis() {
        searchGeneration++;
        if (nativeReady) {
            sendNativeUci("stop");
        } else if (wasmReady && webView != null) {
            postMain(() -> webView.evaluateJavascript("window.sfCommand('stop')", null));
        }
    }

    public void destroy() {
        stopAnalysis();
        if (nativeProcess != null) {
            nativeProcess.destroy();
            nativeProcess = null;
        }
        if (webView != null) {
            postMain(() -> {
                webView.destroy();
                webView = null;
            });
        }
        executor.shutdownNow();
        uciCmdExecutor.shutdownNow();
    }

    private void sendNativeUci(String cmd) {
        try {
            if (nativeWriter != null) {
                nativeWriter.write(cmd);
                nativeWriter.newLine();
                nativeWriter.flush();
            }
        } catch (Exception ignored) {}
    }

    private void handleUciLine(String line) {
        if (line == null) return;
        String trimmed = line.trim();
        if ("uciok".equals(trimmed)) {
            synchronized (readyLock) {
                uciOk = true;
                readyLock.notifyAll();
            }
            return;
        }
        if ("readyok".equals(trimmed)) {
            synchronized (readyLock) {
                readyOk = true;
                readyLock.notifyAll();
            }
            return;
        }
        if (line.startsWith("id name ")) {
            String name = line.substring(8).trim();
            if (!name.isEmpty()) {
                this.engineName = name;
                notifyStatus(name + " Native Ready", true);
            }
            return;
        }
        if (line.startsWith("bestmove ")) {
            String[] p = line.split("\\s+");
            String bm = p.length > 1 ? p[1] : "";
            synchronized (searchStateLock) {
                searchRunning = false;
                searchStateLock.notifyAll();
            }
            if (syncMode) {
                synchronized (syncLock) {
                    syncBestMove = bm;
                    syncDone = true;
                    syncLock.notifyAll();
                }
                return;
            }
            if (reportActive) return;
            postMain(() -> {
                if (listener != null) listener.onBestMove(bm);
            });
            return;
        }
        if (syncMode) {
            if (line.startsWith("info ") && line.contains(" pv ") && line.contains(" score ")
                    && (!line.contains(" multipv ") || line.contains(" multipv 1 "))) {
                syncLatestRawInfo = line;
            }
            return;
        }
        AnalysisLine info = parseUciInfoLine(line, currentTurn);
        if (info == null) return;
        if (reportActive) return;
        long now = System.currentTimeMillis();
        if (now - lastUiUpdateMs < 180 && !(info.depth > lastUiUpdateDepth && now - lastUiUpdateMs >= 80)) {
            return;
        }
        lastUiUpdateMs = now;
        lastUiUpdateDepth = info.depth;
        postMain(() -> {
            if (listener != null) listener.onAnalysisUpdate(info);
        });
    }

    public static AnalysisLine parseUciInfoLine(String line, String turn) {
        if (line == null || !line.startsWith("info ") || !line.contains(" pv ") || !line.contains(" score ")) {
            return null;
        }
        String[] tokens = line.trim().split("\\s+");
        AnalysisLine info = new AnalysisLine();
        info.multipv = 1;
        int sign = "b".equals(turn) ? -1 : 1;

        for (int i = 1; i < tokens.length; i++) {
            String t = tokens[i];
            if ("depth".equals(t) && i + 1 < tokens.length) {
                info.depth = safeInt(tokens[++i], 0);
            } else if ("multipv".equals(t) && i + 1 < tokens.length) {
                info.multipv = safeInt(tokens[++i], 1);
            } else if ("nodes".equals(t) && i + 1 < tokens.length) {
                info.nodes = safeLong(tokens[++i], 0L);
            } else if ("nps".equals(t) && i + 1 < tokens.length) {
                info.nps = safeLong(tokens[++i], 0L);
            } else if ("score".equals(t) && i + 2 < tokens.length) {
                String kind = tokens[++i];
                int val = safeInt(tokens[++i], 0) * sign;
                if ("cp".equals(kind)) info.scoreCp = val;
                else if ("mate".equals(kind)) info.scoreMate = val;
            } else if ("pv".equals(t)) {
                StringBuilder pv = new StringBuilder();
                for (int j = i + 1; j < tokens.length && j < i + 9; j++) {
                    if (pv.length() > 0) pv.append(' ');
                    pv.append(tokens[j]);
                }
                info.pv = pv.toString();
                if (i + 1 < tokens.length) info.bestMoveUci = tokens[i + 1];
                break;
            }
        }
        return (info.pv != null && !info.pv.isEmpty()) ? info : null;
    }

    private void runJavaFallback(String fen, int gen) {
        ChessGame game = new ChessGame();
        if (!game.loadFen(fen)) return;
        List<ChessGame.Move> moves = game.getLegalMoves();
        if (moves.isEmpty() || gen != searchGeneration) return;

        boolean whiteTurn = game.isWhiteTurn();
        List<AnalysisLine> results = new ArrayList<>();

        for (ChessGame.Move m : moves) {
            if (gen != searchGeneration) return;
            game.makeMove(m);
            int score = alphaBeta(game, 2, -999999, 999999, game.isWhiteTurn());
            game.undo();

            AnalysisLine line = new AnalysisLine();
            line.depth = 3;
            line.scoreCp = score;
            line.bestMoveUci = m.toUci();
            line.pv = m.toUci();
            results.add(line);
        }

        Collections.sort(results, (a, b) -> whiteTurn
                ? Integer.compare(b.scoreCp, a.scoreCp)
                : Integer.compare(a.scoreCp, b.scoreCp));

        int count = Math.min(multiPv, results.size());
        for (int i = 0; i < count; i++) {
            if (gen != searchGeneration) return;
            final AnalysisLine line = results.get(i);
            line.multipv = i + 1;
            mainHandler.post(() -> {
                if (listener != null) listener.onAnalysisUpdate(line);
            });
        }
        if (gen == searchGeneration && !results.isEmpty()) {
            final String best = results.get(0).bestMoveUci;
            mainHandler.post(() -> {
                if (listener != null) listener.onBestMove(best);
            });
        }
    }

    private int alphaBeta(ChessGame game, int d, int alpha, int beta, boolean maximizing) {
        if (d == 0) return evalStatic(game);
        List<ChessGame.Move> moves = game.getLegalMoves();
        if (moves.isEmpty()) {
            if (game.isKingInCheck(game.isWhiteTurn())) {
                return game.isWhiteTurn() ? -90000 - d : 90000 + d;
            }
            return 0;
        }
        if (maximizing) {
            int maxE = -999999;
            for (ChessGame.Move m : moves) {
                game.makeMove(m);
                int e = alphaBeta(game, d - 1, alpha, beta, false);
                game.undo();
                if (e > maxE) maxE = e;
                if (e > alpha) alpha = e;
                if (beta <= alpha) break;
            }
            return maxE;
        } else {
            int minE = 999999;
            for (ChessGame.Move m : moves) {
                game.makeMove(m);
                int e = alphaBeta(game, d - 1, alpha, beta, true);
                game.undo();
                if (e < minE) minE = e;
                if (e < beta) beta = e;
                if (beta <= alpha) break;
            }
            return minE;
        }
    }

    private int evalStatic(ChessGame game) {
        int score = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                char p = game.getPiece(r, c);
                if (p == '.') continue;
                int v = 0;
                switch (Character.toLowerCase(p)) {
                    case 'p': v = 100; break;
                    case 'n': v = 320; break;
                    case 'b': v = 330; break;
                    case 'r': v = 500; break;
                    case 'q': v = 900; break;
                    case 'k': v = 20000; break;
                }
                int center = (int) ((3.5 - Math.abs(3.5 - r)) + (3.5 - Math.abs(3.5 - c))) * 5;
                score += ChessGame.isWhitePiece(p) ? (v + center) : -(v + center);
            }
        }
        return score;
    }

    private void notifyStatus(String msg, boolean isSf19) {
        postMain(() -> {
            if (listener != null) listener.onEngineStatus(msg, isSf19);
        });
    }

    private static int safeInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }

    private static long safeLong(String s, long def) {
        try { return Long.parseLong(s); } catch (Exception e) { return def; }
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
