package com.mir2.android.engine;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.Iterator;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** LRU of open external WZL/WZX and WIL/WIX libraries and immutable decoded frames. */
public final class Mir2AssetStore implements Closeable {
    /** Keep decoded ARGB frames below roughly 64 MiB, independent of frame count. */
    public static final long DEFAULT_MAX_CACHED_PIXELS = 16L * 1024L * 1024L;
    private final Map<String, Mir2ResourceCatalog.Pair> imagePairs = new LinkedHashMap<>();
    private final Map<String, Mir2ResourceCatalog.Pair> uniqueBasenamePairs = new LinkedHashMap<>();
    private final Set<String> ambiguousBasenames = new HashSet<>();
    private final LinkedHashMap<String, Mir2ImageLibrary> openLibraries =
            new LinkedHashMap<>(8, 0.75f, true);
    private final LinkedHashMap<String, WzlWzxLibrary.Frame> frameCache =
            new LinkedHashMap<>(64, 0.75f, true);
    private final int maxOpenLibraries;
    private final int maxCachedFrames;
    private final long maxCachedPixels;
    private long cachedPixels;
    private boolean closed;

    public Mir2AssetStore(Mir2ResourcePaths paths, int maxOpenLibraries) throws IOException {
        this(paths, maxOpenLibraries, 256, DEFAULT_MAX_CACHED_PIXELS);
    }

    public Mir2AssetStore(Mir2ResourcePaths paths, int maxOpenLibraries, int maxCachedFrames) throws IOException {
        this(paths, maxOpenLibraries, maxCachedFrames, DEFAULT_MAX_CACHED_PIXELS);
    }

    public Mir2AssetStore(Mir2ResourcePaths paths, int maxOpenLibraries, int maxCachedFrames,
                          long maxCachedPixels) throws IOException {
        if (paths == null) throw new IllegalArgumentException("resource paths are required");
        if (maxOpenLibraries < 1) throw new IllegalArgumentException("at least one open library is required");
        if (maxCachedFrames < 1) throw new IllegalArgumentException("at least one cached frame is required");
        if (maxCachedPixels < 1) throw new IllegalArgumentException("cached pixel budget must be positive");
        this.maxOpenLibraries = maxOpenLibraries;
        this.maxCachedFrames = maxCachedFrames;
        this.maxCachedPixels = maxCachedPixels;
        Mir2ResourceCatalog.Catalog catalog = new Mir2ResourceCatalog(paths).scan();
        String dataRoot = paths.data().getCanonicalPath();
        for (Mir2ResourceCatalog.Format format : Mir2ResourceCatalog.Format.values()) {
            for (Mir2ResourceCatalog.Pair pair : catalog.pairs(format)) {
                String absolute = pair.image.getCanonicalPath();
                String relative = absolute.substring(dataRoot.length() + 1).replace(File.separatorChar, '/');
                String key = normalize(relative);
                imagePairs.put(key, pair);
                String basename = key.substring(key.lastIndexOf('/') + 1);
                if (!ambiguousBasenames.contains(basename)) {
                    Mir2ResourceCatalog.Pair previous = uniqueBasenamePairs.putIfAbsent(basename, pair);
                    if (previous != null && previous != pair) {
                        uniqueBasenamePairs.remove(basename);
                        ambiguousBasenames.add(basename);
                    }
                }
            }
        }
    }

    /** Reads a frame from a path relative to data; falls back between WZL/WZX and WIL/WIX. */
    public synchronized WzlWzxLibrary.Frame readFrame(String relativeLibraryPath, int frameIndex) throws IOException {
        ensureOpen();
        String key = normalize(relativeLibraryPath);
        Mir2ResourceCatalog.Pair pair = imagePairs.get(key);
        if (pair == null) {
            String alternate = alternateExtension(key);
            pair = imagePairs.get(alternate);
            if (pair != null) key = alternate;
        }
        if (pair == null) {
            String basename = key.substring(key.lastIndexOf('/') + 1);
            pair = uniqueBasenamePairs.get(basename);
            if (pair == null) {
                String alternateBasename = alternateExtension(basename);
                pair = uniqueBasenamePairs.get(alternateBasename);
            }
            if (pair != null) {
                // Use the catalog's real relative path for caches and library ownership.
                for (Map.Entry<String, Mir2ResourceCatalog.Pair> entry : imagePairs.entrySet()) {
                    if (entry.getValue() == pair) {
                        key = entry.getKey();
                        break;
                    }
                }
            }
        }
        if (pair == null) {
            String basename = key.substring(key.lastIndexOf('/') + 1);
            if (ambiguousBasenames.contains(basename)
                    || ambiguousBasenames.contains(alternateExtension(basename))) {
                throw new IOException("Ambiguous resource basename in data directory; specify its subdirectory: " + relativeLibraryPath);
            }
            throw new IOException("WZL/WZX or WIL/WIX pair not found in data directory: " + relativeLibraryPath);
        }

        String frameKey = key + "#" + frameIndex;
        if (frameCache.containsKey(frameKey)) return frameCache.get(frameKey);

        Mir2ImageLibrary library = openLibraries.get(key);
        if (library == null) {
            library = pair.format == Mir2ResourceCatalog.Format.WZL_WZX
                    ? WzlWzxLibrary.open(pair.image, pair.index)
                    : WilWixLibrary.open(pair.image, pair.index);
            openLibraries.put(key, library);
            evictIfNeeded();
        }
        WzlWzxLibrary.Frame frame;
        try {
            frame = library.readFrame(frameIndex);
        } catch (IOException failure) {
            throw new IOException("Unable to decode " + pair.image.getAbsolutePath()
                    + " frame[" + frameIndex + "]: " + failure.getMessage(), failure);
        }
        // Remember sparse/empty frames too: repeatedly asking for a zero-offset
        // WZX entry should not reopen the same frame lookup on every render pass.
        if (frame == null || frame.pixelCount() <= maxCachedPixels) {
            frameCache.put(frameKey, frame);
            if (frame != null) cachedPixels += frame.pixelCount();
            evictFramesIfNeeded();
        }
        return frame;
    }

    public synchronized int cachedLibraryCount() { return openLibraries.size(); }
    public synchronized int cachedFrameCount() {
        int count = 0;
        for (WzlWzxLibrary.Frame frame : frameCache.values()) if (frame != null) count++;
        return count;
    }

    private void evictIfNeeded() throws IOException {
        while (openLibraries.size() > maxOpenLibraries) {
            Iterator<Map.Entry<String, Mir2ImageLibrary>> iterator = openLibraries.entrySet().iterator();
            Map.Entry<String, Mir2ImageLibrary> eldest = iterator.next();
            iterator.remove();
            eldest.getValue().close();
        }
    }

    private void evictFramesIfNeeded() {
        while (frameCache.size() > maxCachedFrames || cachedPixels > maxCachedPixels) {
            Iterator<Map.Entry<String, WzlWzxLibrary.Frame>> iterator = frameCache.entrySet().iterator();
            Map.Entry<String, WzlWzxLibrary.Frame> eldest = iterator.next();
            if (eldest.getValue() != null) cachedPixels -= eldest.getValue().pixelCount();
            iterator.remove();
        }
    }

    private static String alternateExtension(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".wzl")) return path.substring(0, path.length() - 4) + ".wil";
        if (lower.endsWith(".wil")) return path.substring(0, path.length() - 4) + ".wzl";
        return path;
    }

    private static String normalize(String path) {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("image library path is required");
        String value = path.trim().replace('\\', '/');
        if (value.startsWith("/") || value.matches("^[A-Za-z]:.*")) {
            throw new IllegalArgumentException("image library path must be relative to data directory");
        }
        String[] segments = value.split("/");
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("invalid image library relative path");
            }
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".wzl") && !lower.endsWith(".wil")) {
            throw new IllegalArgumentException("image library path must end with .wzl or .wil");
        }
        return lower;
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("asset store is closed");
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        IOException failure = null;
        for (Mir2ImageLibrary library : openLibraries.values()) {
            try { library.close(); }
            catch (IOException e) {
                if (failure == null) failure = e;
                else failure.addSuppressed(e);
            }
        }
        openLibraries.clear();
        frameCache.clear();
        cachedPixels = 0;
        if (failure != null) throw failure;
    }
}
