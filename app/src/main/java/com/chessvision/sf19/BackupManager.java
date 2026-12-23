package com.chessvision.sf19;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * Backup & Restore Manager (CVSF19-BACKUP-001).
 * Exports and validates/restores saved games, saved positions, custom openings, and settings.
 */
public final class BackupManager {

    private static final int BACKUP_SCHEMA_VERSION = 1;

    private BackupManager() {}

    public static String createBackupJson(Context ctx) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "ChessVisionSF19");
        root.put("schemaVersion", BACKUP_SCHEMA_VERSION);
        root.put("createdAtMs", System.currentTimeMillis());

        SharedPreferences mainPrefs = ctx.getSharedPreferences("chess_vision_prefs", Context.MODE_PRIVATE);
        JSONObject settings = new JSONObject();
        for (String key : mainPrefs.getAll().keySet()) {
            Object val = mainPrefs.getAll().get(key);
            if (val != null) settings.put(key, val);
        }
        root.put("settings", settings);

        SharedPreferences gamesPrefs = ctx.getSharedPreferences("chess_vision_games", Context.MODE_PRIVATE);
        root.put("savedGames", new JSONArray(gamesPrefs.getString("games_json", "[]")));

        root.put("savedPositions", new JSONArray(PositionLibrary.exportJson(ctx)));

        SharedPreferences openPrefs = ctx.getSharedPreferences("chess_vision_custom_openings", Context.MODE_PRIVATE);
        root.put("customOpenings", new JSONArray(openPrefs.getString("lines", "[]")));

        return root.toString(2);
    }

    public static String validateBackup(String jsonStr) throws Exception {
        if (jsonStr == null || jsonStr.trim().isEmpty()) {
            throw new IllegalArgumentException("Backup file is empty");
        }
        JSONObject root = new JSONObject(jsonStr);
        if (!"ChessVisionSF19".equals(root.optString("app"))) {
            throw new IllegalArgumentException("Invalid backup header: not a Chess Vision SF19 backup");
        }
        int schema = root.optInt("schemaVersion", 0);
        if (schema <= 0 || schema > BACKUP_SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported backup schema version: " + schema);
        }
        int games = root.has("savedGames") ? root.getJSONArray("savedGames").length() : 0;
        int positions = root.has("savedPositions") ? root.getJSONArray("savedPositions").length() : 0;
        int openings = root.has("customOpenings") ? root.getJSONArray("customOpenings").length() : 0;
        return "Valid backup: " + games + " games, " + positions + " positions, " + openings + " custom openings";
    }

    public static void restoreBackupJson(Context ctx, String jsonStr) throws Exception {
        validateBackup(jsonStr);
        JSONObject root = new JSONObject(jsonStr);

        if (root.has("settings")) {
            JSONObject settings = root.getJSONObject("settings");
            SharedPreferences.Editor ed = ctx.getSharedPreferences("chess_vision_prefs", Context.MODE_PRIVATE).edit();
            Iterator<String> keys = settings.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                Object v = settings.get(k);
                if (v instanceof Boolean) ed.putBoolean(k, (Boolean) v);
                else if (v instanceof Integer) ed.putInt(k, (Integer) v);
                else if (v instanceof Long) ed.putLong(k, (Long) v);
                else if (v instanceof Float) ed.putFloat(k, (Float) v);
                else if (v instanceof Double) ed.putFloat(k, ((Double) v).floatValue());
                else if (v instanceof String) ed.putString(k, (String) v);
            }
            ed.apply();
        }

        if (root.has("savedGames")) {
            ctx.getSharedPreferences("chess_vision_games", Context.MODE_PRIVATE)
                    .edit().putString("games_json", root.getJSONArray("savedGames").toString()).apply();
        }
        if (root.has("savedPositions")) {
            PositionLibrary.importJson(ctx, root.getJSONArray("savedPositions").toString());
        }
        if (root.has("customOpenings")) {
            ctx.getSharedPreferences("chess_vision_custom_openings", Context.MODE_PRIVATE)
                    .edit().putString("lines", root.getJSONArray("customOpenings").toString()).apply();
        }
    }
}
