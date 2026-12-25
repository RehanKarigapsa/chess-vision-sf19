package com.chessvision.sf19;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Offline Chess Bot system with distinct playing strengths, personalities,
 * opening repertoires, and match history.
 */
public final class BotManager {

    private static final String KEY_BOT_HISTORY = "bot_match_history";

    public static class BotProfile {
        public final String id;
        public final String name;
        public final int elo;
        public final int skillLevel;
        public final int searchDepth;
        public final String style;
        public final List<String> repertoireLines;

        public BotProfile(String id, String name, int elo, int skillLevel, int searchDepth, String style, List<String> rep) {
            this.id = id;
            this.name = name;
            this.elo = elo;
            this.skillLevel = skillLevel;
            this.searchDepth = searchDepth;
            this.style = style;
            this.repertoireLines = rep;
        }
    }

    public static final List<BotProfile> BOTS = Arrays.asList(
            new BotProfile("sf_lvl1", "Stockfish Level 1", 800, 0, 1, "Lichess AI · Level 1",
                    Arrays.asList("e2e4 e7e5", "d2d4 d7d5")),
            new BotProfile("sf_lvl2", "Stockfish Level 2", 1100, 3, 2, "Lichess AI · Level 2",
                    Arrays.asList("e2e4 e7e5 g1f3", "d2d4 d7d5 c2c4")),
            new BotProfile("sf_lvl3", "Stockfish Level 3", 1400, 6, 4, "Lichess AI · Level 3",
                    Arrays.asList("e2e4 e7e5 g1f3 b8c6", "d2d4 d7d5 c2c4 e7e6")),
            new BotProfile("sf_lvl4", "Stockfish Level 4", 1700, 9, 6, "Lichess AI · Level 4",
                    Arrays.asList("e2e4 c7c5 g1f3", "d2d4 g8f6 c2c4")),
            new BotProfile("sf_lvl5", "Stockfish Level 5", 2000, 12, 8, "Lichess AI · Level 5",
                    Arrays.asList("e2e4 e7e5 g1f3 b8c6 f1b5", "d2d4 g8f6 c2c4 e7e6")),
            new BotProfile("sf_lvl6", "Stockfish Level 6", 2300, 15, 11, "Lichess AI · Level 6",
                    Arrays.asList("e2e4 c7c5 g1f3 d7d6 d2d4", "d2d4 d7d5 c2c4 c7c6")),
            new BotProfile("sf_lvl7", "Stockfish Level 7", 2700, 18, 14, "Lichess AI · Level 7",
                    Arrays.asList("e2e4 e7e5 g1f3 b8c6 f1b5 a7a6", "d2d4 g8f6 c2c4 g7g6")),
            new BotProfile("sf_lvl8", "Stockfish Level 8", 3100, 20, 16, "Lichess AI · Level 8 (Max)",
                    Arrays.asList("e2e4 c7c5", "d2d4 g8f6")),
            new BotProfile("nina", "Novice Nina", 850, 1, 4, "Balanced · Beginner",
                    Arrays.asList("e2e4 e7e5 g1f3 b8c6", "d2d4 d7d5 c2c4")),
            new BotProfile("arjun", "Aggressive Arjun", 1350, 6, 7, "Aggressive · Gambits & Attacks",
                    Arrays.asList("e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4")),
            new BotProfile("sofia", "Solid Sofia", 1650, 10, 10, "Defensive · Solid Structures",
                    Arrays.asList("e2e4 c7c6 d2d4 d7d5", "d2d4 d7d5 c2c4 e7e6")),
            new BotProfile("tariq", "Tactical Tariq", 1950, 14, 12, "Aggressive · Sharp Tactics",
                    Arrays.asList("e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6", "d2d4 g8f6 c2c4 g7g6")),
            new BotProfile("maya", "Master Maya", 2300, 17, 14, "Balanced · Positional",
                    Arrays.asList("e2e4 e7e5 g1f3 b8c6 f1b5 a7a6", "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4"))
    );

    private static final Random RNG = new Random();

    private BotManager() {}

    public static String pickBookMove(BotProfile bot, List<String> playedUci) {
        if (bot == null || bot.repertoireLines == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < playedUci.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(playedUci.get(i));
        }
        String seq = sb.toString();
        List<String> candidates = new ArrayList<>();
        for (String line : bot.repertoireLines) {
            if (seq.isEmpty()) {
                String[] parts = line.split("\\s+");
                if (parts.length > 0) candidates.add(parts[0]);
            } else if (line.startsWith(seq + " ")) {
                String rem = line.substring(seq.length() + 1).trim();
                String[] parts = rem.split("\\s+");
                if (parts.length > 0 && !parts[0].isEmpty()) candidates.add(parts[0]);
            }
        }
        if (candidates.isEmpty()) return null;
        return candidates.get(RNG.nextInt(candidates.size()));
    }

    public static void recordMatch(SharedPreferences prefs, BotProfile bot, boolean userWhite, String result, int plies) {
        if (prefs == null || bot == null) return;
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_BOT_HISTORY, "[]"));
            JSONObject o = new JSONObject();
            o.put("bot", bot.name + " (" + bot.elo + ")");
            o.put("side", userWhite ? "White" : "Black");
            o.put("result", result);
            o.put("moves", (plies + 1) / 2);
            arr.put(o);
            prefs.edit().putString(KEY_BOT_HISTORY, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static List<String> getMatchHistory(SharedPreferences prefs) {
        List<String> out = new ArrayList<>();
        if (prefs == null) return out;
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_BOT_HISTORY, "[]"));
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                out.add(o.optString("bot") + " · You: " + o.optString("side")
                        + " · " + o.optString("result") + " (" + o.optInt("moves") + "m)");
            }
        } catch (Exception ignored) {}
        return out;
    }
}
