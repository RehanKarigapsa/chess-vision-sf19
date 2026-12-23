package com.chessvision.sf19;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Documented Lichess Public API integration for importing user games and PGNs.
 */
public final class LichessClient {

    public static class LichessGame {
        public final String id;
        public final String label;
        public final String pgn;

        public LichessGame(String id, String label, String pgn) {
            this.id = id;
            this.label = label;
            this.pgn = pgn;
        }
    }

    private LichessClient() {}

    public static List<LichessGame> fetchRecentGames(String username, int max) throws Exception {
        String cleanUser = URLEncoder.encode(username.trim(), "UTF-8");
        URL url = new URL("https://lichess.org/api/games/user/" + cleanUser
                + "?max=" + Math.max(1, Math.min(15, max))
                + "&pgnInJson=true&clocks=false&evals=false");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/x-ndjson");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(10000);

        int code = conn.getResponseCode();
        if (code != 200) {
            throw new IllegalStateException("Lichess HTTP " + code + " (check username)");
        }

        List<LichessGame> out = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                JSONObject o = new JSONObject(line);
                String id = o.optString("id", "");
                String speed = o.optString("speed", "game");
                JSONObject players = o.optJSONObject("players");
                String wName = extractPlayer(players, "white");
                String bName = extractPlayer(players, "black");
                String pgn = o.optString("pgn", "");
                if (!pgn.isEmpty()) {
                    out.add(new LichessGame(id, speed.toUpperCase() + " · " + wName + " vs " + bName, pgn));
                }
            }
        } finally {
            conn.disconnect();
        }
        return out;
    }

    public static String fetchGamePgnById(String gameIdOrUrl) throws Exception {
        String id = gameIdOrUrl.trim();
        if (id.contains("lichess.org/")) {
            String[] parts = id.split("lichess\\.org/");
            if (parts.length > 1) {
                id = parts[1].split("[/?#]")[0];
            }
        }
        if (id.length() > 8) id = id.substring(0, 8);
        URL url = new URL("https://lichess.org/game/export/" + id + "?clocks=false&evals=false");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(10000);
        int code = conn.getResponseCode();
        if (code != 200) throw new IllegalStateException("Lichess HTTP " + code);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        } finally {
            conn.disconnect();
        }
        return sb.toString().trim();
    }

    private static String extractPlayer(JSONObject players, String side) {
        if (players == null) return side;
        JSONObject p = players.optJSONObject(side);
        if (p == null) return side;
        JSONObject u = p.optJSONObject("user");
        return u != null ? u.optString("name", side) : "AI";
    }
}
