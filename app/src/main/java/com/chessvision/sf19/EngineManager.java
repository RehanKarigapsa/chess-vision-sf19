package com.chessvision.sf19;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Manages available UCI engines (bundled Stockfish 19 + user-imported custom UCI binaries).
 * Verifies actual binary existence and execution permissions before reporting availability.
 */
public class EngineManager {

    public static class EngineProfile {
        public String id;
        public String name;
        public String binaryPath; // null = bundled Stockfish 19
        public boolean bundled;
        public boolean available;
        public int defaultThreads = 4;
        public int defaultHashMb = 32;
    }

    private static final String PREFS = "chess_vision_engines";
    private static final String KEY_LIST = "custom_engines_json";
    private static final String KEY_ACTIVE = "active_engine_id";

    private final Context context;

    public EngineManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public List<EngineProfile> getEngines() {
        List<EngineProfile> list = new ArrayList<>();

        EngineProfile sf19 = new EngineProfile();
        sf19.id = "stockfish19_bundled";
        sf19.name = "Stockfish 19 (Bundled ARM64)";
        sf19.binaryPath = null;
        sf19.bundled = true;
        sf19.available = StockfishEngine.isBinaryAvailable(context, null);
        list.add(sf19);

        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_LIST, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                EngineProfile p = new EngineProfile();
                p.id = o.optString("id");
                p.name = o.optString("name", "Custom UCI");
                p.binaryPath = o.optString("path");
                p.bundled = false;
                p.available = StockfishEngine.isBinaryAvailable(context, p.binaryPath);
                if (!p.id.isEmpty()) list.add(p);
            }
        } catch (Exception ignored) {}

        return list;
    }

    public EngineProfile getActiveEngine() {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String activeId = sp.getString(KEY_ACTIVE, "stockfish19_bundled");
        List<EngineProfile> all = getEngines();
        for (EngineProfile p : all) {
            if (p.id.equals(activeId) && p.available) return p;
        }
        return all.get(0);
    }

    public void setActiveEngine(String id) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ACTIVE, id).apply();
    }

    public EngineProfile importCustomBinary(String name, InputStream in) throws Exception {
        File dir = new File(context.getFilesDir(), "engines");
        if (!dir.exists()) dir.mkdirs();
        String safeName = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (safeName.isEmpty()) safeName = "custom_uci";
        File out = new File(dir, System.currentTimeMillis() + "_" + safeName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) fos.write(buf, 0, r);
        }
        out.setExecutable(true, true);

        EngineProfile p = new EngineProfile();
        p.id = "custom_" + System.currentTimeMillis();
        p.name = name;
        p.binaryPath = out.getAbsolutePath();
        p.bundled = false;
        p.available = out.exists() && out.canExecute();

        saveCustomProfile(p);
        return p;
    }

    public void removeCustomEngine(String id) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_LIST, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (id.equals(o.optString("id"))) {
                    String path = o.optString("path");
                    if (path != null && !path.isEmpty()) {
                        new File(path).delete();
                    }
                } else {
                    next.put(o);
                }
            }
            sp.edit().putString(KEY_LIST, next.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void saveCustomProfile(EngineProfile p) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_LIST, "[]"));
            JSONObject o = new JSONObject();
            o.put("id", p.id);
            o.put("name", p.name);
            o.put("path", p.binaryPath);
            arr.put(o);
            sp.edit().putString(KEY_LIST, arr.toString()).apply();
        } catch (Exception ignored) {}
    }
}
