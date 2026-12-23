package com.chessvision.sf19;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Public Chess.com Published-Data API client + saved multi-username manager.
 * Uses https://api.chess.com/pub/player/{username}/games/archives (public, no auth bypass).
 */
public final class ChessComClient {

    public static class ImportedGame {
        public String id;
        public String url;
        public String white;
        public String black;
        public String result;
        public String timeClass;
        public String pgn;

        public String summary() {
            return white + " vs " + black + " (" + result + ", " + timeClass + ")";
        }
    }

    private static final String PREFS = "chess_vision_import_users";
    private static final String KEY_CHESSCOM_USERS = "chesscom_usernames";
    private static final String KEY_LICHESS_USERS = "lichess_usernames";

    private ChessComClient() {}

    public static List<ImportedGame> fetchRecentGames(String username, int maxGames) throws Exception {
        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Username is required");
        }
        String cleanUser = URLEncoder.encode(username.trim().toLowerCase(), "UTF-8");
        String archivesJson = httpGet("https://api.chess.com/pub/player/" + cleanUser + "/games/archives");
        JSONObject root = new JSONObject(archivesJson);
        JSONArray archives = root.optJSONArray("archives");
        List<ImportedGame> out = new ArrayList<>();
        if (archives == null || archives.length() == 0) return out;

        for (int a = archives.length() - 1; a >= 0 && out.size() < maxGames; a--) {
            String archiveUrl = archives.getString(a);
            String monthJson = httpGet(archiveUrl);
            JSONObject monthObj = new JSONObject(monthJson);
            JSONArray games = monthObj.optJSONArray("games");
            if (games == null) continue;
            for (int i = games.length() - 1; i >= 0 && out.size() < maxGames; i--) {
                JSONObject g = games.getJSONObject(i);
                String pgn = g.optString("pgn", "");
                if (pgn.isEmpty()) continue;
                ImportedGame item = new ImportedGame();
                item.url = g.optString("url", "");
                item.id = item.url.isEmpty() ? String.valueOf(g.optLong("end_time", i)) : item.url;
                JSONObject w = g.optJSONObject("white");
                JSONObject b = g.optJSONObject("black");
                item.white = w != null ? w.optString("username", "White") : "White";
                item.black = b != null ? b.optString("username", "Black") : "Black";
                item.result = parseResult(w != null ? w.optString("result", "") : "",
                        b != null ? b.optString("result", "") : "");
                item.timeClass = g.optString("time_class", "chess");
                item.pgn = pgn;
                out.add(item);
            }
        }
        return out;
    }

    private static String parseResult(String wRes, String bRes) {
        if ("win".equals(wRes)) return "1-0";
        if ("win".equals(bRes)) return "0-1";
        if ("agreed".equals(wRes) || "repetition".equals(wRes) || "stalemate".equals(wRes)
                || "insufficient".equals(wRes) || "50move".equals(wRes)) return "1/2-1/2";
        return "*";
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("User-Agent", "ChessVisionSF19/2.2 (Android)");
        int code = conn.getResponseCode();
        if (code == 404) throw new Exception("Player not found on Chess.com");
        if (code == 429) throw new Exception("Chess.com rate limit reached, please wait");
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    public static List<String> getSavedUsernames(Context ctx, boolean chessCom) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(chessCom ? KEY_CHESSCOM_USERS : KEY_LICHESS_USERS, "[]");
        List<String> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String u = arr.optString(i).trim();
                if (!u.isEmpty()) list.add(u);
            }
        } catch (Exception ignored) {}
        return list;
    }

    public static void saveUsername(Context ctx, boolean chessCom, String username) {
        if (username == null || username.trim().isEmpty()) return;
        String clean = username.trim();
        List<String> existing = getSavedUsernames(ctx, chessCom);
        existing.remove(clean);
        existing.add(0, clean);
        while (existing.size() > 10) existing.remove(existing.size() - 1);
        JSONArray arr = new JSONArray();
        for (String u : existing) arr.put(u);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(chessCom ? KEY_CHESSCOM_USERS : KEY_LICHESS_USERS, arr.toString()).apply();
    }
}
