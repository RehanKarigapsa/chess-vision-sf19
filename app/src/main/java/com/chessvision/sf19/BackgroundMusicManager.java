package com.chessvision.sf19;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Looping Background Music Manager (MediaPlayer-based).
 * Always includes the bundled default theme (res/raw/bgm_theme) and supports
 * importing custom user music files into app-private storage.
 */
public class BackgroundMusicManager {

    public static final String TRACK_DEFAULT = "default_bundled";
    public static final String TRACK_NONE = "none";

    public static class MusicTrack {
        public String id;
        public String name;
        public String filePath; // null for bundled default
        public boolean isDefault;
    }

    private static final String PREFS = "chess_vision_bgm";
    private static final String KEY_TRACKS = "imported_tracks_json";
    private static final String KEY_ACTIVE_ID = "active_track_id";
    private static final String KEY_VOLUME = "bgm_volume";

    private final Context context;
    private final SharedPreferences prefs;
    private MediaPlayer player;
    private float volume = 0.5f;
    private boolean prepared = false;
    private String playingId = null;

    public BackgroundMusicManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.volume = this.prefs.getFloat(KEY_VOLUME, 0.5f);
    }

    public List<MusicTrack> getTracks() {
        List<MusicTrack> list = new ArrayList<>();
        MusicTrack def = new MusicTrack();
        def.id = TRACK_DEFAULT;
        def.name = "Default Theme (Bundled Lossless)";
        def.filePath = null;
        def.isDefault = true;
        list.add(def);

        String raw = prefs.getString(KEY_TRACKS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String path = o.optString("path", "");
                if (!path.isEmpty() && new File(path).exists()) {
                    MusicTrack t = new MusicTrack();
                    t.id = o.optString("id");
                    t.name = o.optString("name", "Imported Track");
                    t.filePath = path;
                    t.isDefault = false;
                    list.add(t);
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    public String getActiveTrackId() {
        return prefs.getString(KEY_ACTIVE_ID, TRACK_DEFAULT);
    }

    public void selectTrack(String trackId) {
        String id = (trackId == null || trackId.isEmpty()) ? TRACK_NONE : trackId;
        prefs.edit().putString(KEY_ACTIVE_ID, id).apply();
        if (TRACK_NONE.equals(id)) {
            release();
            return;
        }
        if (!id.equals(playingId)) {
            release();
        }
        resume();
    }

    /**
     * Copies and registers a user-selected audio file into app-private storage.
     * Safe to run on a background thread; callers must call {@link #selectTrack(String)}
     * on the main/UI thread to begin playback with a Looper for MediaPlayer callbacks.
     */
    public MusicTrack importTrack(String displayName, InputStream in) throws Exception {
        if (in == null) {
            throw new IOException("Could not open selected audio file");
        }
        File dir = new File(context.getFilesDir(), "music");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create music storage directory");
        }
        long now = System.currentTimeMillis();
        String safe = (displayName == null || displayName.trim().isEmpty())
                ? "custom_music.mp3"
                : displayName.replaceAll("[^a-zA-Z0-9._ -]", "_");
        File out = new File(dir, now + "_" + safe);
        long totalBytes = 0;
        try (FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[16384];
            int r;
            while ((r = in.read(buf)) != -1) {
                fos.write(buf, 0, r);
                totalBytes += r;
            }
        }
        if (totalBytes <= 0) {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            throw new IOException("Selected audio file is empty");
        }

        MusicTrack t = new MusicTrack();
        t.id = "custom_" + now;
        t.name = displayName != null && !displayName.trim().isEmpty() ? displayName.trim() : "Imported Music";
        t.filePath = out.getAbsolutePath();
        t.isDefault = false;

        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_TRACKS, "[]"));
            JSONObject o = new JSONObject();
            o.put("id", t.id);
            o.put("name", t.name);
            o.put("path", t.filePath);
            arr.put(o);
            prefs.edit().putString(KEY_TRACKS, arr.toString()).apply();
        } catch (Exception ignored) {}

        return t;
    }

    public void setVolume(float vol) {
        this.volume = Math.max(0f, Math.min(1f, vol));
        prefs.edit().putFloat(KEY_VOLUME, this.volume).apply();
        if (player != null && prepared) {
            try {
                player.setVolume(this.volume, this.volume);
            } catch (Exception ignored) {}
        }
    }

    public float getVolume() {
        return volume;
    }

    public void resume() {
        String activeId = getActiveTrackId();
        if (TRACK_NONE.equals(activeId)) return;

        if (player != null && activeId.equals(playingId)) {
            if (prepared && !player.isPlaying()) {
                try {
                    player.setVolume(volume, volume);
                    player.start();
                } catch (Exception ignored) {}
            }
            return;
        }

        release();

        try {
            playingId = activeId;
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());

            if (!setTrackDataSource(player, activeId)) {
                release();
                return;
            }

            player.setLooping(true);
            player.setOnPreparedListener(mp -> {
                prepared = true;
                mp.setVolume(volume, volume);
                if (!TRACK_NONE.equals(getActiveTrackId())) mp.start();
            });
            player.setOnErrorListener((mp, what, extra) -> {
                release();
                return true;
            });
            player.prepareAsync();
        } catch (Exception ignored) {
            release();
        }
    }

    private boolean setTrackDataSource(MediaPlayer mp, String activeId) throws IOException {
        if (!TRACK_DEFAULT.equals(activeId)) {
            for (MusicTrack t : getTracks()) {
                if (t.id.equals(activeId) && t.filePath != null) {
                    File f = new File(t.filePath);
                    if (f.exists()) {
                        mp.setDataSource(context, Uri.fromFile(f));
                        return true;
                    }
                }
            }
        }

        int resId = context.getResources().getIdentifier("bgm_theme", "raw", context.getPackageName());
        if (resId == 0) return false;

        try (AssetFileDescriptor afd = context.getResources().openRawResourceFd(resId)) {
            if (afd != null) {
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                return true;
            }
        } catch (Exception ignored) {
            // Fall through to android.resource:// URI if raw resource descriptor is unavailable
        }
        mp.setDataSource(context, Uri.parse("android.resource://" + context.getPackageName() + "/" + resId));
        return true;
    }

    public void pause() {
        if (player != null && prepared) {
            try {
                if (player.isPlaying()) player.pause();
            } catch (Exception ignored) {}
        }
    }

    public void release() {
        prepared = false;
        playingId = null;
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
    }
}
