package com.hamid.videoai.nexus;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

public final class NexusMusicEngine {

    private static final int RATE = 22050;
    private static final int BLOCK = 512;

    private AudioTrack track;
    private Thread audioThread;
    private volatile boolean running;
    private volatile float volume = 0.35f;
    private volatile float bass = 0.65f;
    private volatile float treble = 0.35f;
    private volatile int soundState = 0;
    private volatile int cuePosition = -1;

    private long samplePosition;

    public synchronized void start() {
        if (running) return;

        int min = AudioTrack.getMinBufferSize(
                RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
        );

        if (min <= 0) return;

        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build())
                .setBufferSizeInBytes(Math.max(min, BLOCK * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();

        if (track.getState() != AudioTrack.STATE_INITIALIZED) {
            track.release();
            track = null;
            return;
        }

        running = true;
        track.setVolume(volume);
        track.play();

        audioThread = new Thread(this::renderLoop, "NEXUS-Audio");
        audioThread.start();
    }

    private void renderLoop() {
        short[] buffer = new short[BLOCK];

        while (running) {
            for (int i = 0; i < BLOCK; i++) {
                double t = (samplePosition++) / (double) RATE;

                double slow = 0.5 + 0.5 * Math.sin(2 * Math.PI * 0.08 * t);
                double pad =
                        Math.sin(2 * Math.PI * 110.00 * t) * 0.30 +
                        Math.sin(2 * Math.PI * 164.81 * t) * 0.22 +
                        Math.sin(2 * Math.PI * 220.00 * t) * 0.16;

                double high =
                        Math.sin(2 * Math.PI * 440.00 * t) * treble * 0.10;

                double low =
                        Math.sin(2 * Math.PI * 55.00 * t) * bass * 0.16;

                double cue = renderCue(t);
                double value = (pad * (0.45 + slow * 0.25))
                        + high + low + cue;

                value = Math.max(-0.85, Math.min(0.85, value));
                buffer[i] = (short) (value * 18000);
            }

            if (!running || track == null) break;

            int written = track.write(buffer, 0, buffer.length);
            if (written < 0) break;
        }
    }

    private double renderCue(double t) {
        int state = soundState;
        if (state == 0 || cuePosition < 0) return 0;

        int pos = cuePosition++;
        double[] notes;

        switch (state) {
            case 1: notes = new double[]{523.25, 659.25, 783.99}; break;
            case 2: notes = new double[]{440.00, 554.37, 659.25}; break;
            case 3: notes = new double[]{392.00, 493.88, 587.33}; break;
            case 4: notes = new double[]{329.63, 440.00, 523.25}; break;
            case 5: notes = new double[]{523.25, 659.25, 1046.50}; break;
            default: return 0;
        }

        int noteIndex = pos / 5000;
        if (noteIndex >= notes.length) {
            cuePosition = -1;
            soundState = 0;
            return 0;
        }

        double elapsed = (pos % 5000) / (double) RATE;
        double envelope = Math.exp(-elapsed * 3.2);
        return Math.sin(2 * Math.PI * notes[noteIndex] * t)
                * envelope * 0.18;
    }

    public void setVolume(float value) {
        volume = Math.max(0f, Math.min(1f, value));
        if (track != null) track.setVolume(volume);
    }

    public void setBass(float value) {
        bass = Math.max(0f, Math.min(1f, value));
    }

    public void setTreble(float value) {
        treble = Math.max(0f, Math.min(1f, value));
    }

    public void playState(int state) {
        if (state < 1 || state > 5) return;
        soundState = state;
        cuePosition = 0;
    }

    public synchronized void stop() {
        running = false;

        if (track != null) {
            try {
                track.pause();
                track.flush();
                track.stop();
            } catch (Exception ignored) {
            }
            track.release();
            track = null;
        }

        if (audioThread != null) {
            audioThread = null;
        }
    }

    public boolean isPlaying() {
        return running;
    }
}
