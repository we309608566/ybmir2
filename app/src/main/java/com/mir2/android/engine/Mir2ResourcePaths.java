package com.mir2.android.engine;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Resolves the external ten-anniversary client resource layout.
 * Resource files stay outside the APK; this class never creates or copies assets.
 */
public final class Mir2ResourcePaths {
    public static final String DEFAULT_ROOT = "/storage/emulated/0/mir2";

    private final File root;

    public Mir2ResourcePaths(File root) {
        if (root == null) throw new IllegalArgumentException("resource root is required");
        this.root = root.getAbsoluteFile();
    }

    public static Mir2ResourcePaths defaultLocation() {
        return new Mir2ResourcePaths(new File(DEFAULT_ROOT));
    }

    public File root() { return root; }
    public File data() { return new File(root, "data"); }
    public File map() { return new File(root, "map"); }
    public File wav() { return new File(root, "wav"); }

    /** Returns missing required directories in deterministic order. */
    public List<String> missingDirectories() {
        List<String> missing = new ArrayList<>();
        if (!data().isDirectory()) missing.add("data");
        if (!map().isDirectory()) missing.add("map");
        if (!wav().isDirectory()) missing.add("wav");
        return Collections.unmodifiableList(missing);
    }

    public boolean isReady() {
        return missingDirectories().isEmpty();
    }

    /**
     * Resolve a relative resource path and reject traversal, absolute paths,
     * and symlinks that escape the configured resource root.
     */
    public File resolve(String relativePath) {
        if (relativePath == null || relativePath.trim().isEmpty()) {
            throw new IllegalArgumentException("relative path is required");
        }
        File relative = new File(relativePath);
        if (relative.isAbsolute()) {
            throw new IllegalArgumentException("absolute resource paths are not allowed");
        }
        try {
            String canonicalRoot = root.getCanonicalPath();
            String canonicalCandidate = new File(root, relativePath).getCanonicalPath();
            String rootPrefix = canonicalRoot.endsWith(File.separator)
                    ? canonicalRoot : canonicalRoot + File.separator;
            if (!canonicalCandidate.startsWith(rootPrefix)) {
                throw new IllegalArgumentException("resource path escapes root");
            }
            return new File(canonicalCandidate);
        } catch (IOException e) {
            throw new IllegalArgumentException("unable to resolve resource path", e);
        }
    }
}
