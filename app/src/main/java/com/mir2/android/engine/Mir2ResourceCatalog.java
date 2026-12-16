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

/** Discovers external WZL/WZX resource pairs without guessing their binary format. */
public final class Mir2ResourceCatalog {
    private final Mir2ResourcePaths paths;

    public Mir2ResourceCatalog(Mir2ResourcePaths paths) {
        if (paths == null) throw new IllegalArgumentException("resource paths are required");
        this.paths = paths;
    }

    public Catalog scan() throws IOException {
        File data = paths.data();
        if (!data.isDirectory()) throw new IOException("resource data directory is missing: " + data);
        List<File> wzlFiles = new ArrayList<>();
        List<File> wzxFiles = new ArrayList<>();
        collect(data, data.getCanonicalFile(), new HashSet<String>(), wzlFiles, wzxFiles);
        Comparator<File> byPath = Comparator.comparing(File::getPath, String.CASE_INSENSITIVE_ORDER);
        Collections.sort(wzlFiles, byPath);
        Collections.sort(wzxFiles, byPath);

        List<Pair> pairs = new ArrayList<>();
        List<File> missingIndexes = new ArrayList<>();
        Set<String> matchedIndexes = new HashSet<>();
        for (File wzl : wzlFiles) {
            File index = siblingWithExtension(wzl, "wzx");
            if (index != null && index.isFile() && index.length() > 0) {
                pairs.add(new Pair(wzl, index));
                matchedIndexes.add(index.getCanonicalPath().toLowerCase(Locale.ROOT));
            } else {
                missingIndexes.add(wzl);
            }
        }
        List<File> orphanIndexes = new ArrayList<>();
        for (File wzx : wzxFiles) {
            if (!matchedIndexes.contains(wzx.getCanonicalPath().toLowerCase(Locale.ROOT))) {
                orphanIndexes.add(wzx);
            }
        }
        return new Catalog(pairs, missingIndexes, orphanIndexes);
    }

    private static void collect(File directory, File canonicalRoot, Set<String> visited,
                                List<File> wzlFiles, List<File> wzxFiles) throws IOException {
        String canonical = directory.getCanonicalPath();
        String root = canonicalRoot.getPath();
        if (!canonical.equals(root) && !canonical.startsWith(root + File.separator)) return;
        if (!visited.add(canonical.toLowerCase(Locale.ROOT))) return;
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                collect(child, canonicalRoot, visited, wzlFiles, wzxFiles);
            } else if (child.isFile()) {
                String name = child.getName().toLowerCase(Locale.ROOT);
                if (name.endsWith(".wzl")) wzlFiles.add(child);
                else if (name.endsWith(".wzx")) wzxFiles.add(child);
            }
        }
    }

    private static File siblingWithExtension(File source, String extension) {
        String name = source.getName();
        int dot = name.lastIndexOf('.');
        if (dot < 0) return null;
        String wanted = name.substring(0, dot + 1) + extension;
        File parent = source.getParentFile();
        File[] siblings = parent == null ? null : parent.listFiles();
        if (siblings == null) return null;
        for (File sibling : siblings) {
            if (sibling.getName().equalsIgnoreCase(wanted)) return sibling;
        }
        return null;
    }

    public static final class Pair {
        public final File image;
        public final File index;
        private Pair(File image, File index) { this.image = image; this.index = index; }
    }

    public static final class Catalog {
        public final List<Pair> pairs;
        public final List<File> missingIndexes;
        public final List<File> orphanIndexes;
        private Catalog(List<Pair> pairs, List<File> missingIndexes, List<File> orphanIndexes) {
            this.pairs = Collections.unmodifiableList(new ArrayList<>(pairs));
            this.missingIndexes = Collections.unmodifiableList(new ArrayList<>(missingIndexes));
            this.orphanIndexes = Collections.unmodifiableList(new ArrayList<>(orphanIndexes));
        }
        public boolean isComplete() { return missingIndexes.isEmpty() && orphanIndexes.isEmpty(); }
    }
}
