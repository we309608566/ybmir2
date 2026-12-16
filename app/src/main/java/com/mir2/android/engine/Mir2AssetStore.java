package com.mir2.android.engine;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** LRU of open external WZL libraries and immutable decoded frames. */
public final class Mir2AssetStore implements Closeable {
    private final Map<String, Mir2ResourceCatalog.Pair> imagePairs = new LinkedHashMap<>();
    private final LinkedHashMap<String, WzlWzxLibrary> openLibraries =
            new LinkedHashMap<>(8, 0.75f, true);
    private final LinkedHashMap<String, WzlWzxLibrary.Frame> frameCache =
            new LinkedHashMap<>(64, 0.75f, true);
    private final int maxOpenLibraries;
    private final int maxCachedFrames;
    private boolean closed;

    public Mir2AssetStore(Mir2ResourcePaths paths, int maxOpenLibraries) throws IOException {
        this(paths, maxOpenLibraries, 256);
    }

    public Mir2AssetStore(Mir2ResourcePaths paths, int maxOpenLibraries, int maxCachedFrames) throws IOException {
        if (paths == null) throw new IllegalArgumentException("resource paths are required");
        if (maxOpenLibraries < 1) throw new IllegalArgumentException("at least one open library is required");
        if (maxCachedFrames < 1) throw new IllegalArgumentException("at least one cached frame is required");
        this.maxOpenLibraries = maxOpenLibraries;
        this.maxCachedFrames = maxCachedFrames;
        Mir2ResourceCatalog.Catalog catalog = new Mir2ResourceCatalog(paths).scan();
        String dataRoot = paths.data().getCanonicalPath();
        for (Mir2ResourceCatalog.Pair pair : catalog.pairs(Mir2ResourceCatalog.Format.WZL_WZX)) {
            String absolute = pair.image.getCanonicalPath();
            String relative = absolute.substring(dataRoot.length() + 1).replace(File.separatorChar, '/');
            imagePairs.put(normalize(relative), pair);
        }
    }

    /** Reads a frame from a path relative to the external data directory, e.g. "ChrSel.wzl". */
    public synchronized WzlWzxLibrary.Frame readFrame(String relativeWzlPath, int frameIndex) throws IOException {
        ensureOpen();
        String key = normalize(relativeWzlPath);
        String frameKey = key + "#" + frameIndex;
        if (frameCache.containsKey(frameKey)) return frameCache.get(frameKey);

        Mir2ResourceCatalog.Pair pair = imagePairs.get(key);
        if (pair == null) throw new IOException("WZL/WZX pair not found in data directory: " + relativeWzlPath);

        WzlWzxLibrary library = openLibraries.get(key);
        if (library == null) {
            library = WzlWzxLibrary.open(pair.image, pair.index);
            openLibraries.put(key, library);
            evictIfNeeded();
        }
        WzlWzxLibrary.Frame frame = library.readFrame(frameIndex);
        if (frame != null) {
            frameCache.put(frameKey, frame);
            evictFramesIfNeeded();
        }
        return frame;
    }

    public synchronized int cachedLibraryCount() { return openLibraries.size(); }
    public synchronized int cachedFrameCount() { return frameCache.size(); }

    private void evictIfNeeded() throws IOException {
        while (openLibraries.size() > maxOpenLibraries) {
            Iterator<Map.Entry<String, WzlWzxLibrary>> iterator = openLibraries.entrySet().iterator();
            Map.Entry<String, WzlWzxLibrary> eldest = iterator.next();
            iterator.remove();
            eldest.getValue().close();
        }
    }

    private void evictFramesIfNeeded() {
        while (frameCache.size() > maxCachedFrames) {
            Iterator<Map.Entry<String, WzlWzxLibrary.Frame>> iterator = frameCache.entrySet().iterator();
            iterator.next();
            iterator.remove();
        }
    }

    private static String normalize(String path) {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("WZL path is required");
        String value = path.trim().replace('\\', '/');
        if (value.startsWith("/") || value.matches("^[A-Za-z]:.*")) {
            throw new IllegalArgumentException("WZL path must be relative to data directory");
        }
        String[] segments = value.split("/");
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("invalid WZL relative path");
            }
        }
        if (!value.toLowerCase(Locale.ROOT).endsWith(".wzl")) {
            throw new IllegalArgumentException("WZL path must end with .wzl");
        }
        return value.toLowerCase(Locale.ROOT);
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("asset store is closed");
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        IOException failure = null;
        for (WzlWzxLibrary library : openLibraries.values()) {
            try { library.close(); }
            catch (IOException e) {
                if (failure == null) failure = e;
                else failure.addSuppressed(e);
            }
        }
        openLibraries.clear();
        frameCache.clear();
        if (failure != null) throw failure;
    }
}
