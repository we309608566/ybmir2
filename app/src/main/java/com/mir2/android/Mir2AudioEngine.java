package com.mir2.android;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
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
    public static final int MAX_SOUND_LIST_ENTRIES = 4096;
    private static final long MAX_SOUND_LIST_BYTES = 1L << 20;

    private static final class Sample {
        final int soundId;
        boolean loaded;
        float pendingVolume = -1f;

        Sample(int soundId) {
            this.soundId = soundId;
        }
    }

    private final File wavRoot;
    private final SoundPool soundPool;
    private final int maxSamples;
    private final LinkedHashMap<String, Sample> samples =
            new LinkedHashMap<>(16, 0.75f, true);
    private List<String> soundList = Collections.emptyList();
    private MediaPlayer bgmPlayer;
    private boolean bgmPrepared;
    private MediaPlayer mapMusicPlayer;
    private boolean mapMusicPrepared;
    private boolean activityPaused;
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
                        if (sample.pendingVolume >= 0f) {
                            float volume = sample.pendingVolume;
                            sample.pendingVolume = -1f;
                            pool.play(sample.soundId, volume, volume, 1, 0, 1f);
                        }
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
            if (!preload(key)) return false;
            sample = samples.get(key);
            if (sample == null) return false;
        }
        if (!sample.loaded) {
            // Preserve the first play request so a cold sound.lst entry is audible
            // on the first user interaction after asynchronous sample loading.
            sample.pendingVolume = volume;
            return false;
        }
        return soundPool.play(sample.soundId, volume, volume, 1, 0, 1f) != 0;
    }

    /**
     * Loads the original client's index-to-file table from wav/sound.lst.
     * The file must remain inside the external WAV directory.
     */
    public synchronized void loadSoundList(File listFile) throws IOException {
        ensureOpen();
        if (listFile == null) throw new IllegalArgumentException("sound list file is required");
        File canonical = listFile.getCanonicalFile();
        String root = wavRoot.getPath();
        if (!canonical.getPath().startsWith(root + File.separator) || !canonical.isFile()) {
            throw new IOException("sound.lst must be a file inside the external WAV directory");
        }
        if (canonical.length() > MAX_SOUND_LIST_BYTES) {
            throw new IOException("sound.lst exceeds the 1 MiB safety limit");
        }
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(canonical), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) lines.add(line);
        }
        soundList = parseSoundList(lines);
    }

    /** Plays the WAV mapped by its original sound.lst index. */
    public synchronized boolean playSound(int index, float volume) throws IOException {
        ensureOpen();
        if (index < 0 || index >= soundList.size()) return false;
        String filename = soundList.get(index);
        if (filename.isEmpty()) return false;
        return play(filename, volume);
    }

    /**
     * Parses Delphi's sound.lst format: index:path, index path, sparse slots,
     * semicolon comments, and strictly increasing indices.
     */
    static List<String> parseSoundList(List<String> lines) {
        if (lines == null) throw new IllegalArgumentException("sound list lines are required");
        List<String> entries = new ArrayList<>();
        int lastIndex = -1;
        for (String raw : lines) {
            if (raw == null) continue;
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith(";") || line.startsWith("//")) continue;

            int separator = -1;
            for (int i = 0; i < line.length(); i++) {
                char current = line.charAt(i);
                if (current == ':' || current == '=' || Character.isWhitespace(current)) {
                    separator = i;
                    break;
                }
            }
            if (separator <= 0) continue;

            final int index;
            try {
                index = Integer.parseInt(line.substring(0, separator).trim());
            } catch (NumberFormatException invalidIndex) {
                continue;
            }
            if (index <= lastIndex || index < 0 || index >= MAX_SOUND_LIST_ENTRIES) continue;

            String filename = line.substring(separator + 1).trim();
            if (filename.startsWith(":") || filename.startsWith("=")) {
                filename = filename.substring(1).trim();
            }
            while (entries.size() <= index) entries.add("");
            if (!filename.isEmpty()) {
                try {
                    entries.set(index, normalizeName(filename));
                } catch (IllegalArgumentException invalidPath) {
                    // Preserve the sparse index but leave unsafe entries unavailable.
                }
            }
            lastIndex = index;
        }
        return Collections.unmodifiableList(entries);
    }

    /** Starts an external WAV background track on the separate music channel. */
    public synchronized void playBgm(String filename, float volume) throws IOException {
        ensureOpen();
        if (Float.isNaN(volume) || Float.isInfinite(volume) || volume < 0f || volume > 1f) {
            throw new IllegalArgumentException("volume must be between 0 and 1");
        }
        String key = normalizeName(filename);
        File file = resolve(key);
        if (!file.isFile()) throw new IOException("BGM WAV file not found: " + filename);

        stopBgmLocked();
        MediaPlayer player = new MediaPlayer();
        bgmPlayer = player;
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            player.setAudioAttributes(attributes);
            player.setDataSource(file.getAbsolutePath());
            player.setLooping(true);
            player.setVolume(volume, volume);
            player.setOnPreparedListener(prepared -> {
                synchronized (Mir2AudioEngine.this) {
                    if (closed || bgmPlayer != prepared) {
                        safeRelease(prepared);
                        return;
                    }
                    bgmPrepared = true;
                    if (!activityPaused) startBgmLocked(prepared);
                }
            });
            player.setOnErrorListener((failed, what, extra) -> {
                synchronized (Mir2AudioEngine.this) {
                    if (bgmPlayer == failed) {
                        bgmPlayer = null;
                        bgmPrepared = false;
                    }
                    safeRelease(failed);
                }
                return true;
            });
            player.prepareAsync();
        } catch (IOException error) {
            stopBgmLocked();
            throw error;
        } catch (RuntimeException error) {
            stopBgmLocked();
            throw new IOException("Unable to prepare BGM WAV: " + filename, error);
        }
    }

    /**
     * Plays the original non-looping map MP3: <mir2-root>/Music/<mapMusicId>.mp3.
     * The ID is supplied by SM_MAPDESCRIPTION.Recog; negative IDs stop the map channel.
     * This channel is intentionally independent from WAV effects and looping WAV BGM.
     */
    public synchronized void playMapMusic(String relativePath) throws IOException {
        ensureOpen();
        stopMapMusicLocked();
        File file = resolveMapMusicFile(wavRoot, relativePath);
        if (!file.isFile()) throw new IOException("map music MP3 not found: " + file);
        MediaPlayer player = new MediaPlayer();
        mapMusicPlayer = player;
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            player.setAudioAttributes(attributes);
            player.setDataSource(file.getAbsolutePath());
            player.setLooping(false);
            player.setOnPreparedListener(prepared -> {
                synchronized (Mir2AudioEngine.this) {
                    if (closed || mapMusicPlayer != prepared) {
                        safeRelease(prepared);
                        return;
                    }
                    mapMusicPrepared = true;
                    if (!activityPaused) startMapMusicLocked(prepared);
                }
            });
            player.setOnCompletionListener(completed -> {
                synchronized (Mir2AudioEngine.this) {
                    if (mapMusicPlayer == completed) {
                        mapMusicPlayer = null;
                        mapMusicPrepared = false;
                    }
                    safeRelease(completed);
                }
            });
            player.setOnErrorListener((failed, what, extra) -> {
                synchronized (Mir2AudioEngine.this) {
                    if (mapMusicPlayer == failed) {
                        mapMusicPlayer = null;
                        mapMusicPrepared = false;
                    }
                    safeRelease(failed);
                }
                return true;
            });
            player.prepareAsync();
        } catch (IOException error) {
            stopMapMusicLocked();
            throw error;
        } catch (RuntimeException error) {
            stopMapMusicLocked();
            throw new IOException("Unable to prepare map music MP3 " + relativePath, error);
        }
    }

    /** Stops only the MP3 map-music channel. */
    public synchronized void stopMapMusic() {
        stopMapMusicLocked();
    }

    static File resolveMapMusicFile(File wavDirectory, String relativePath) throws IOException {
        if (wavDirectory == null || relativePath == null || relativePath.trim().isEmpty()) {
            throw new IllegalArgumentException("WAV directory and relative MP3 path are required");
        }
        String normalized = relativePath.trim().replace((char) 92, '/');
        if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            throw new IllegalArgumentException("map music path must be relative to Music");
        }
        for (String segment : normalized.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("invalid map music relative path");
            }
        }
        if (!normalized.toLowerCase(Locale.ROOT).endsWith(".mp3")) {
            throw new IllegalArgumentException("map music path must end with .mp3");
        }
        File canonicalWav = wavDirectory.getCanonicalFile();
        File mir2Root = canonicalWav.getParentFile();
        if (mir2Root == null) throw new IOException("WAV directory has no MIR2 root");
        File musicRoot = new File(mir2Root, "Music").getCanonicalFile();
        File musicFile = new File(musicRoot, normalized).getCanonicalFile();
        String root = musicRoot.getPath();
        if (!musicFile.getPath().startsWith(root + File.separator)) {
            throw new IOException("map music path escapes the MIR2 Music directory");
        }
        return musicFile;
    }

    private void startMapMusicLocked(MediaPlayer player) {
        try {
            if (mapMusicPlayer == player && mapMusicPrepared && !player.isPlaying()) player.start();
        } catch (IllegalStateException error) {
            if (mapMusicPlayer == player) {
                mapMusicPlayer = null;
                mapMusicPrepared = false;
            }
            safeRelease(player);
        }
    }

    private void stopMapMusicLocked() {
        MediaPlayer previous = mapMusicPlayer;
        mapMusicPlayer = null;
        mapMusicPrepared = false;
        if (previous != null) safeRelease(previous);
    }

    /** Stops only the looping BGM channel; one-shot SoundPool effects remain independent. */
    public synchronized void stopBgm() {
        stopBgmLocked();
    }

    private void startBgmLocked(MediaPlayer player) {
        try {
            if (bgmPlayer == player && bgmPrepared && !player.isPlaying()) player.start();
        } catch (IllegalStateException error) {
            if (bgmPlayer == player) {
                bgmPlayer = null;
                bgmPrepared = false;
            }
            safeRelease(player);
        }
    }

    private void stopBgmLocked() {
        MediaPlayer previous = bgmPlayer;
        bgmPlayer = null;
        bgmPrepared = false;
        if (previous != null) safeRelease(previous);
    }

    private static void safeRelease(MediaPlayer player) {
        try { player.release(); } catch (RuntimeException ignored) { }
    }

    /** Pause all active game effects while the Activity is backgrounded. */
    public synchronized void pause() {
        if (closed) return;
        activityPaused = true;
        soundPool.autoPause();
        if (bgmPlayer != null && bgmPrepared) {
            try { if (bgmPlayer.isPlaying()) bgmPlayer.pause(); }
            catch (IllegalStateException ignored) { }
        }
        if (mapMusicPlayer != null && mapMusicPrepared) {
            try { if (mapMusicPlayer.isPlaying()) mapMusicPlayer.pause(); }
            catch (IllegalStateException ignored) { }
        }
    }

    /** Resume effects after the Activity returns to the foreground. */
    public synchronized void resume() {
        if (closed) return;
        activityPaused = false;
        soundPool.autoResume();
        if (bgmPlayer != null && bgmPrepared) startBgmLocked(bgmPlayer);
        if (mapMusicPlayer != null && mapMusicPrepared) startMapMusicLocked(mapMusicPlayer);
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
        stopBgmLocked();
        stopMapMusicLocked();
        soundPool.release();
    }
}
