package com.chessvision.sf19;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.HapticFeedbackConstants;
import android.view.View;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Configurable chess sound & haptic feedback manager using lightweight
 * synthesized PCM tones (no external audio assets required).
 */
public final class SoundFeedbackManager {

    public enum SoundType {
        MOVE, CAPTURE, CHECK, CHECKMATE, START, END, ILLEGAL
    }

    private final Context context;
    private final ExecutorService audioExec = Executors.newSingleThreadExecutor();
    private boolean soundEnabled = true;
    private boolean hapticEnabled = true;

    public SoundFeedbackManager(Context ctx) {
        this.context = ctx.getApplicationContext();
    }

    public void setSoundEnabled(boolean enabled) { this.soundEnabled = enabled; }
    public void setHapticEnabled(boolean enabled) { this.hapticEnabled = enabled; }
    public boolean isSoundEnabled() { return soundEnabled; }
    public boolean isHapticEnabled() { return hapticEnabled; }

    public void play(SoundType type, View hapticAnchor) {
        if (hapticEnabled && hapticAnchor != null) {
            hapticAnchor.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        } else if (hapticEnabled) {
            vibrateMs(type == SoundType.ILLEGAL ? 45 : 18);
        }
        if (!soundEnabled) return;
        audioExec.execute(() -> playTone(type));
    }

    private void vibrateMs(long ms) {
        try {
            Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(ms);
            }
        } catch (Exception ignored) {}
    }

    private void playTone(SoundType type) {
        try {
            int freq = 420, ms = 45;
            switch (type) {
                case MOVE: freq = 360; ms = 35; break;
                case CAPTURE: freq = 240; ms = 60; break;
                case CHECK: freq = 680; ms = 85; break;
                case CHECKMATE: freq = 880; ms = 160; break;
                case START: freq = 520; ms = 75; break;
                case END: freq = 330; ms = 120; break;
                case ILLEGAL: freq = 160; ms = 90; break;
            }
            int sampleRate = 22050;
            int numSamples = (sampleRate * ms) / 1000;
            short[] buf = new short[numSamples];
            for (int i = 0; i < numSamples; i++) {
                double env = 1.0 - ((double) i / numSamples);
                buf[i] = (short) (Math.sin(2.0 * Math.PI * i * freq / sampleRate) * 7000.0 * env);
            }
            AudioTrack track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(numSamples * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
            track.write(buf, 0, numSamples);
            track.play();
            Thread.sleep(ms + 20L);
            track.release();
        } catch (Throwable ignored) {}
    }

    public void shutdown() {
        audioExec.shutdownNow();
    }
}
