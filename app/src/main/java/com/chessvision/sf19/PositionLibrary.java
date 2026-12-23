package com.chessvision.sf19;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Persistent FEN Position Library (CVSF19-LIBRARY-002).
 * Supports saving, naming, searching, loading, and deleting custom chess positions.
 */
public final class PositionLibrary {

    public static class SavedPosition {
        public String id;
        public String name;
        public String fen;
        public long savedAtMs;
    }

    private static final String PREFS = "chess_vision_positions";
    private static final String KEY_POSITIONS = "positions_json";

    private PositionLibrary() {}

    public static List<SavedPosition> getAll(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_POSITIONS, "[]");
        List<SavedPosition> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                SavedPosition p = new SavedPosition();
                p.id = o.optString("id");
                p.name = o.optString("name", "Position");
                p.fen = o.optString("fen", "");
                p.savedAtMs = o.optLong("savedAtMs", 0L);
                if (!p.fen.isEmpty()) out.add(p);
            }
        } catch (Exception ignored) {}
        return out;
    }

    public static List<SavedPosition> search(Context ctx, String query) {
        List<SavedPosition> all = getAll(ctx);
        if (query == null || query.trim().isEmpty()) return all;
        String q = query.trim().toLowerCase(Locale.US);
        List<SavedPosition> filtered = new ArrayList<>();
        for (SavedPosition p : all) {
            if (p.name.toLowerCase(Locale.US).contains(q) || p.fen.toLowerCase(Locale.US).contains(q)) {
                filtered.add(p);
            }
        }
        return filtered;
    }

    public static void save(Context ctx, String name, String fen) {
        if (fen == null || fen.trim().isEmpty()) return;
        List<SavedPosition> all = getAll(ctx);
        SavedPosition item = new SavedPosition();
        item.id = "pos_" + System.currentTimeMillis();
        item.name = (name == null || name.trim().isEmpty()) ? ("Position " + (all.size() + 1)) : name.trim();
        item.fen = fen.trim();
        item.savedAtMs = System.currentTimeMillis();
        all.add(0, item);
        persist(ctx, all);
    }

    public static void delete(Context ctx, String id) {
        List<SavedPosition> all = getAll(ctx);
        List<SavedPosition> next = new ArrayList<>();
        for (SavedPosition p : all) {
            if (!p.id.equals(id)) next.add(p);
        }
        persist(ctx, next);
    }

    public static String exportJson(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_POSITIONS, "[]");
    }

    public static void importJson(Context ctx, String jsonArrayStr) throws Exception {
        JSONArray arr = new JSONArray(jsonArrayStr);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_POSITIONS, arr.toString()).apply();
    }

    private static void persist(Context ctx, List<SavedPosition> list) {
        JSONArray arr = new JSONArray();
        try {
            for (SavedPosition p : list) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("fen", p.fen);
                o.put("savedAtMs", p.savedAtMs);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_POSITIONS, arr.toString()).apply();
    }
}
