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

/** Discovers external image/index pairs without guessing their binary format. */
public final class Mir2ResourceCatalog {
    private final Mir2ResourcePaths paths;

    public Mir2ResourceCatalog(Mir2ResourcePaths paths) {
        if (paths == null) throw new IllegalArgumentException("resource paths are required");
        this.paths = paths;
    }

    public Catalog scan() throws IOException {
        File data = paths.data();
        if (!data.isDirectory()) throw new IOException("resource data directory is missing: " + data);
        File canonicalRoot = data.getCanonicalFile();
        List<File> images = new ArrayList<>();
        List<File> indexes = new ArrayList<>();
        collect(data, canonicalRoot, new HashSet<String>(), images, indexes);
        Comparator<File> byPath = Comparator.comparing(File::getPath, String.CASE_INSENSITIVE_ORDER);
        Collections.sort(images, byPath);
        Collections.sort(indexes, byPath);

        List<Pair> pairs = new ArrayList<>();
        List<File> missingIndexes = new ArrayList<>();
        Set<String> matchedIndexes = new HashSet<>();
        for (File image : images) {
            Format format = formatForImage(image);
            File index = siblingWithExtension(image, format.indexExtension);
            if (index != null && isInside(canonicalRoot, index) && index.isFile() && index.length() > 0) {
                pairs.add(new Pair(image, index, format));
                matchedIndexes.add(index.getCanonicalPath().toLowerCase(Locale.ROOT));
            } else {
                missingIndexes.add(image);
            }
        }
        List<File> orphanIndexes = new ArrayList<>();
        for (File index : indexes) {
            if (!matchedIndexes.contains(index.getCanonicalPath().toLowerCase(Locale.ROOT))) {
                orphanIndexes.add(index);
            }
        }
        return new Catalog(pairs, missingIndexes, orphanIndexes);
    }

    private static void collect(File directory, File canonicalRoot, Set<String> visited,
                                List<File> images, List<File> indexes) throws IOException {
        String canonical = directory.getCanonicalPath();
        if (!isInsideOrRoot(canonicalRoot, canonical)) return;
        if (!visited.add(canonical.toLowerCase(Locale.ROOT))) return;
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (!isInside(canonicalRoot, child)) continue;
            if (child.isDirectory()) {
                collect(child, canonicalRoot, visited, images, indexes);
            } else if (child.isFile()) {
                String name = child.getName().toLowerCase(Locale.ROOT);
                if (name.endsWith(".wzl") || name.endsWith(".wil")) images.add(child);
                else if (name.endsWith(".wzx") || name.endsWith(".wix")) indexes.add(child);
            }
        }
    }

    private static boolean isInside(File root, File candidate) throws IOException {
        return isInsideOrRoot(root, candidate.getCanonicalPath())
                && !root.getCanonicalPath().equals(candidate.getCanonicalPath());
    }

    private static boolean isInsideOrRoot(File root, String candidateCanonicalPath) throws IOException {
        String rootPath = root.getCanonicalPath();
        return candidateCanonicalPath.equals(rootPath)
                || candidateCanonicalPath.startsWith(rootPath + File.separator);
    }

    private static Format formatForImage(File image) {
        return image.getName().toLowerCase(Locale.ROOT).endsWith(".wzl")
                ? Format.WZL_WZX : Format.WIL_WIX;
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

        // Some original WIX sets contain a doubled dot (for example Deco..wix
        // paired with Deco.wil). Match the normalized base name only as a fallback.
        String sourceBase = trimTrailingDots(name.substring(0, dot));
        File fallback = null;
        for (File sibling : siblings) {
            String siblingName = sibling.getName();
            int siblingDot = siblingName.lastIndexOf('.');
            if (siblingDot < 0 || !siblingName.substring(siblingDot + 1)
                    .equalsIgnoreCase(extension)) continue;
            if (!trimTrailingDots(siblingName.substring(0, siblingDot))
                    .equalsIgnoreCase(sourceBase)) continue;
            // Ambiguous legacy names must not be paired arbitrarily.
            if (fallback != null) return null;
            fallback = sibling;
        }
        return fallback;
    }

    private static String trimTrailingDots(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '.') end--;
        return value.substring(0, end);
    }

    public enum Format {
        WZL_WZX("wzx"),
        WIL_WIX("wix");
        public final String indexExtension;
        Format(String indexExtension) { this.indexExtension = indexExtension; }
    }

    public static final class Pair {
        public final File image;
        public final File index;
        public final Format format;
        private Pair(File image, File index, Format format) {
            this.image = image;
            this.index = index;
            this.format = format;
        }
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
        public List<Pair> pairs(Format format) {
            List<Pair> selected = new ArrayList<>();
            for (Pair pair : pairs) if (pair.format == format) selected.add(pair);
            return Collections.unmodifiableList(selected);
        }
    }
}
