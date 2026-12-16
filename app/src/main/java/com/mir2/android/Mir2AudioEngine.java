package com.mir2.android;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Bounded external-WAV playback service for MIR2 effects.
 *
 * Files are resolved only below /storage/emulated/0/mir2/wav. Samples are
 * loaded lazily and playback is ignored until SoundPool reports load success.
 * The owner must call close() when leaving the game or destroying the Activity.
 */
public final class Mir2AudioEngine implements Closeable {
    public static final int DEFAULT_MAX_SAMPLES = 32;

    private static final class Sample {
        final int soundId;
        boolean loaded;

        Sample(int soundId) {
            this.soundId = soundId;
        }
    }

    private final File wavRoot;
    private final SoundPool soundPool;
    private final int maxSamples;
    private final LinkedHashMap<String, Sample> samples =
            new LinkedHashMap<>(16, 0.75f, true);
    private boolean closed;

    public Mir2AudioEngine(Context context, File wavDirectory) throws IOException {
        this(context, wavDirectory, DEFAULT_MAX_SAMPLES);
    }

    public Mir2AudioEngine(Context context, File wavDirectory, int maxSamples) throws IOException {
        if (context == null || wavDirectory == null) {
            throw new IllegalArgumentException("context and WAV directory are required");
        }
        if (maxSamples < 1) throw new IllegalArgumentException("maxSamples must be positive");
        if (!wavDirectory.isDirectory()) throw new IOException("WAV directory does not exist: " + wavDirectory);
        this.wavRoot = wavDirectory.getCanonicalFile();
        this.maxSamples = maxSamples;

        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        soundPool = new SoundPool.Builder()
                .setMaxStreams(8)
                .setAudioAttributes(attributes)
                .build();
        soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            synchronized (Mir2AudioEngine.this) {
                if (closed) {
                    removeSampleById(sampleId);
                    return; // release() already retired all native SoundPool resources.
                }
                if (status != 0) {
                    removeSampleById(sampleId);
                    pool.unload(sampleId);
                    return;
                }
                for (Sample sample : samples.values()) {
                    if (sample.soundId == sampleId) {
                        sample.loaded = true;
                        return;
                    }
                }
                // The sample was evicted while loading.
                pool.unload(sampleId);
            }
        });
    }

    /** Queue a WAV for playback. The first call starts asynchronous loading. */
    public synchronized boolean preload(String filename) throws IOException {
        ensureOpen();
        String key = normalizeName(filename);
        if (samples.containsKey(key)) return true;
        File file = resolve(key);
        if (!file.isFile()) throw new IOException("WAV file not found: " + filename);
        int soundId = soundPool.load(file.getAbsolutePath(), 1);
        if (soundId == 0) return false;
        samples.put(key, new Sample(soundId));
        evictIfNeeded();
        return true;
    }

    /** Plays a preloaded WAV; returns false while it is still loading or unavailable. */
    public synchronized boolean play(String filename, float volume) throws IOException {
        ensureOpen();
        if (Float.isNaN(volume) || Float.isInfinite(volume) || volume < 0f || volume > 1f) {
            throw new IllegalArgumentException("volume must be between 0 and 1");
        }
        String key = normalizeName(filename);
        Sample sample = samples.get(key);
        if (sample == null) {
            preload(key);
            return false;
        }
        if (!sample.loaded) return false;
        return soundPool.play(sample.soundId, volume, volume, 1, 0, 1f) != 0;
    }

    /** Pause all active game effects while the Activity is backgrounded. */
    public synchronized void pause() {
        if (!closed) soundPool.autoPause();
    }

    /** Resume effects after the Activity returns to the foreground. */
    public synchronized void resume() {
        if (!closed) soundPool.autoResume();
    }

    public synchronized int cachedSampleCount() {
        return samples.size();
    }

    private File resolve(String filename) throws IOException {
        File candidate = new File(wavRoot, filename).getCanonicalFile();
        String root = wavRoot.getPath();
        if (!candidate.getPath().startsWith(root + File.separator)
                || !candidate.getName().toLowerCase(Locale.ROOT).endsWith(".wav")) {
            throw new IOException("WAV path escapes the external WAV directory");
        }
        return candidate;
    }

    static String normalizeName(String filename) {
        if (filename == null || filename.trim().isEmpty()) {
            throw new IllegalArgumentException("WAV filename is required");
        }
        String value = filename.trim().replace((char) 92, '/');
        if (value.startsWith("/") || value.matches("^[A-Za-z]:.*")) {
            throw new IllegalArgumentException("WAV filename must be relative");
        }
        for (String segment : value.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("invalid WAV relative path");
            }
        }
        if (!value.toLowerCase(Locale.ROOT).endsWith(".wav")) {
            throw new IllegalArgumentException("WAV filename must end with .wav");
        }
        return value;
    }

    private void evictIfNeeded() {
        while (samples.size() > maxSamples) {
            Iterator<Map.Entry<String, Sample>> iterator = samples.entrySet().iterator();
            Sample eldest = iterator.next().getValue();
            iterator.remove();
            soundPool.unload(eldest.soundId);
        }
    }

    private void removeSampleById(int soundId) {
        Iterator<Map.Entry<String, Sample>> iterator = samples.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().soundId == soundId) {
                iterator.remove();
                return;
            }
        }
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("audio engine is closed");
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        samples.clear();
        soundPool.release();
    }
}
