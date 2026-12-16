package com.mir2.android.engine;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
        collect(root, root.getCanonicalPath(), new HashSet<>(), files);
        Collections.sort(files, Comparator.comparing(File::getPath, String.CASE_INSENSITIVE_ORDER));
        List<Entry> entries = new ArrayList<>();
        for (File file : files) {
            try (Mir2MapFile map = Mir2MapFile.open(file)) {
                entries.add(new Entry(file, map.title(), map.width(), map.height()));
            }
        }
        return Collections.unmodifiableList(entries);
    }

    public Entry findByServerMapName(String serverMapName) throws IOException {
        if (serverMapName == null || serverMapName.trim().isEmpty()) {
            throw new IllegalArgumentException("server map name is required");
        }
        String wanted = serverMapName.trim().toLowerCase(Locale.ROOT);
        List<Entry> entries = scan();
        for (Entry entry : entries) {
            String title = entry.title.trim().toLowerCase(Locale.ROOT);
            String filename = entry.file.getName().toLowerCase(Locale.ROOT);
            String basename = filename.endsWith(".map")
                    ? filename.substring(0, filename.length() - 4) : filename;
            if (wanted.equals(title) || wanted.equals(filename) || wanted.equals(basename)) return entry;
        }
        if ("biqi".equals(wanted) || "比奇".equals(wanted) || "比奇省".equals(wanted)) {
            for (Entry entry : entries) {
                String title = entry.title.toLowerCase(Locale.ROOT);
                String filename = entry.file.getName().toLowerCase(Locale.ROOT);
                if (title.contains("biqi") || title.contains("比奇")
                        || filename.contains("biqi") || filename.contains("比奇")) return entry;
            }
        }
        throw new IOException("server map '" + serverMapName + "' was not found by MAP title or filename in " + paths.map());
    }

    public Entry findBiqi() throws IOException {
        return findByServerMapName("Biqi");
    }

    private static void collect(File directory, String canonicalRoot,
                                Set<String> visitedDirectories, List<File> output) throws IOException {
        String canonicalDirectory = directory.getCanonicalPath();
        if (!canonicalDirectory.equals(canonicalRoot)
                && !canonicalDirectory.startsWith(canonicalRoot + File.separator)) return;
        // A directory symlink may point to one of its ancestors. Track canonical
        // directories so nested resource trees cannot recurse forever or scan twice.
        if (!visitedDirectories.add(canonicalDirectory)) return;

        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            String canonical = child.getCanonicalPath();
            if (!canonical.equals(canonicalRoot)
                    && !canonical.startsWith(canonicalRoot + File.separator)) continue;
            if (child.isDirectory()) {
                collect(child, canonicalRoot, visitedDirectories, output);
            } else if (child.isFile() && child.getName().toLowerCase(Locale.ROOT).endsWith(".map")) {
                output.add(new File(canonical));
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
