package com.chessvision.sf19;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Offline Lichess-style Studies manager:
 * Save, edit, organize, and reopen multi-chapter PGN/FEN studies with notes.
 */
public final class StudyManager {

    private static final String KEY_STUDIES = "offline_studies_v1";

    public static class Chapter {
        public String id;
        public String title;
        public String fen;
        public String pgn;
        public String notes;

        public Chapter(String id, String title, String fen, String pgn, String notes) {
            this.id = id;
            this.title = title;
            this.fen = fen;
            this.pgn = pgn;
            this.notes = notes;
        }
    }

    public static class Study {
        public String id;
        public String name;
        public final List<Chapter> chapters = new ArrayList<>();

        public Study(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private StudyManager() {}

    public static List<Study> loadAll(SharedPreferences prefs) {
        List<Study> out = new ArrayList<>();
        if (prefs == null) return out;
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_STUDIES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Study st = new Study(o.optString("id", UUID.randomUUID().toString()), o.optString("name", "Study"));
                JSONArray chs = o.optJSONArray("chapters");
                if (chs != null) {
                    for (int j = 0; j < chs.length(); j++) {
                        JSONObject c = chs.getJSONObject(j);
                        st.chapters.add(new Chapter(
                                c.optString("id", UUID.randomUUID().toString()),
                                c.optString("title", "Chapter " + (j + 1)),
                                c.optString("fen", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"),
                                c.optString("pgn", ""),
                                c.optString("notes", "")
                        ));
                    }
                }
                out.add(st);
            }
        } catch (Exception ignored) {}
        return out;
    }

    public static void saveAll(SharedPreferences prefs, List<Study> list) {
        if (prefs == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (Study st : list) {
                JSONObject o = new JSONObject();
                o.put("id", st.id);
                o.put("name", st.name);
                JSONArray chs = new JSONArray();
                for (Chapter c : st.chapters) {
                    JSONObject co = new JSONObject();
                    co.put("id", c.id);
                    co.put("title", c.title);
                    co.put("fen", c.fen);
                    co.put("pgn", c.pgn);
                    co.put("notes", c.notes);
                    chs.put(co);
                }
                o.put("chapters", chs);
                arr.put(o);
            }
            prefs.edit().putString(KEY_STUDIES, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static Study createStudy(SharedPreferences prefs, String name, String initialTitle, String fen, String pgn, String notes) {
        List<Study> list = loadAll(prefs);
        Study st = new Study(UUID.randomUUID().toString(), name.trim());
        st.chapters.add(new Chapter(UUID.randomUUID().toString(), initialTitle, fen, pgn, notes));
        list.add(0, st);
        saveAll(prefs, list);
        return st;
    }

    public static void addChapter(SharedPreferences prefs, String studyId, String title, String fen, String pgn, String notes) {
        List<Study> list = loadAll(prefs);
        for (Study st : list) {
            if (st.id.equals(studyId)) {
                st.chapters.add(new Chapter(UUID.randomUUID().toString(), title, fen, pgn, notes));
                saveAll(prefs, list);
                return;
            }
        }
    }

    public static void deleteStudy(SharedPreferences prefs, String studyId) {
        List<Study> list = loadAll(prefs);
        list.removeIf(s -> s.id.equals(studyId));
        saveAll(prefs, list);
    }
}
