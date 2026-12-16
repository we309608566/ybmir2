package com.mir2.android.engine;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Discovers MAP files and identifies BiQi by recorded title or filename, never by a guessed ID. */
public final class Mir2MapCatalog {
    private final Mir2ResourcePaths paths;

    public Mir2MapCatalog(Mir2ResourcePaths paths) {
        if (paths == null) throw new IllegalArgumentException("resource paths are required");
        this.paths = paths;
    }

    public List<Entry> scan() throws IOException {
        File root = paths.map().getCanonicalFile();
        if (!root.isDirectory()) throw new IOException("map directory is missing: " + root);
        List<File> files = new ArrayList<>();
        collect(root, root, files);
        Collections.sort(files, Comparator.comparing(File::getPath, String.CASE_INSENSITIVE_ORDER));
        List<Entry> entries = new ArrayList<>();
        for (File file : files) {
            try (Mir2MapFile map = Mir2MapFile.open(file)) {
                entries.add(new Entry(file, map.title(), map.width(), map.height()));
            }
        }
        return Collections.unmodifiableList(entries);
    }

    public Entry findBiqi() throws IOException {
        List<Entry> entries = scan();
        for (Entry entry : entries) {
            String title = entry.title.toLowerCase(Locale.ROOT);
            String name = entry.file.getName().toLowerCase(Locale.ROOT);
            if (title.contains("biqi") || title.contains("比奇")
                    || name.contains("biqi") || name.contains("比奇")) return entry;
        }
        throw new IOException("BiQi map was not found by MAP title or filename in " + paths.map());
    }

    private static void collect(File directory, File root, List<File> output) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            String canonical = child.getCanonicalPath();
            if (!canonical.startsWith(root.getCanonicalPath() + File.separator)) continue;
            if (child.isDirectory()) collect(child, root, output);
            else if (child.isFile() && child.getName().toLowerCase(Locale.ROOT).endsWith(".map")) {
                output.add(child);
            }
        }
    }

    public static final class Entry {
        public final File file;
        public final String title;
        public final int width;
        public final int height;
        private Entry(File file, String title, int width, int height) {
            this.file = file;
            this.title = title;
            this.width = width;
            this.height = height;
        }
    }
}
