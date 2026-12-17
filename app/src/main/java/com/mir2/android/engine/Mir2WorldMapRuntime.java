package com.mir2.android.engine;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Owns the external MAP file and its frame source for a running world scene. */
public final class Mir2WorldMapRuntime implements Closeable {
    private final Mir2MapFile map;
    private final Mir2AssetStore assets;
    private final Mir2MapScene scene;
    private final Map<Long, Boolean> doorOverrides = new HashMap<>();
    private boolean closed;

    private Mir2WorldMapRuntime(Mir2MapFile map, Mir2AssetStore assets, Mir2MapScene scene) {
        this.map = map;
        this.assets = assets;
        this.scene = scene;
    }

    public static Mir2WorldMapRuntime open(Mir2ResourcePaths paths, String mapName,
                                           int maxOpenLibraries, int maxCachedFrames) throws IOException {
        return open(paths, mapName, new Mir2OriginalMapFrameResolver(),
                maxOpenLibraries, maxCachedFrames);
    }

    public static Mir2WorldMapRuntime open(Mir2ResourcePaths paths, String mapName,
                                           Mir2MapScene.FrameResolver resolver,
                                           int maxOpenLibraries, int maxCachedFrames) throws IOException {
        if (paths == null) throw new IllegalArgumentException("resource paths are required");
        if (mapName == null || mapName.trim().isEmpty()) throw new IllegalArgumentException("map name is required");
        String filename = mapName.toLowerCase(java.util.Locale.ROOT).endsWith(".map")
                ? mapName : mapName + ".map";
        return open(paths, new File(paths.map(), filename), resolver, maxOpenLibraries, maxCachedFrames);
    }

    public static Mir2WorldMapRuntime open(Mir2ResourcePaths paths, File mapFile,
                                           Mir2MapScene.FrameResolver resolver,
                                           int maxOpenLibraries, int maxCachedFrames) throws IOException {
        if (paths == null || mapFile == null) throw new IllegalArgumentException("resource paths and map file are required");
        String mapRoot = paths.map().getCanonicalPath();
        String candidate = mapFile.getCanonicalPath();
        if (!candidate.startsWith(mapRoot + File.separator) || !candidate.toLowerCase(java.util.Locale.ROOT).endsWith(".map")) {
            throw new IOException("MAP file must be inside the external map directory");
        }
        Mir2MapFile openedMap = Mir2MapFile.open(mapFile);
        Mir2AssetStore openedAssets = null;
        try {
            openedAssets = new Mir2AssetStore(paths, maxOpenLibraries, maxCachedFrames);
            Mir2MapScene openedScene = new Mir2MapScene(openedAssets::readFrame, resolver);
            return new Mir2WorldMapRuntime(openedMap, openedAssets, openedScene);
        } catch (Throwable error) {
            try { openedMap.close(); } catch (IOException ignored) { }
            if (openedAssets != null) {
                try { openedAssets.close(); } catch (IOException ignored) { }
            }
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof RuntimeException) throw (RuntimeException) error;
            throw new IOException("Unable to initialize world map runtime", error);
        }
    }

    /** Reads only the visible tile rectangle plus a one-cell safety margin. */
    public synchronized List<SceneRenderer.DrawCommand> visibleCommands(CameraSystem camera) throws IOException {
        ensureOpen();
        if (camera == null) throw new IllegalArgumentException("camera is required");
        // Avoid int overflow when a finite but far-away camera center is supplied.
        // Return no world commands when the logical viewport cannot intersect this map.
        double leftWorld = (double) camera.centerWorldX() - CanvasViewport.LOGICAL_WIDTH / 2.0;
        double rightWorld = (double) camera.centerWorldX() + CanvasViewport.LOGICAL_WIDTH / 2.0;
        double topWorld = (double) camera.centerWorldY() - CanvasViewport.LOGICAL_HEIGHT / 2.0;
        double bottomWorld = (double) camera.centerWorldY() + CanvasViewport.LOGICAL_HEIGHT / 2.0;
        double mapRight = (double) map.width() * Mir2MapScene.CELL_WIDTH;
        double mapBottom = (double) map.height() * Mir2MapScene.CELL_HEIGHT;
        if (rightWorld <= 0 || bottomWorld <= 0 || leftWorld >= mapRight || topWorld >= mapBottom) {
            return java.util.Collections.emptyList();
        }
        int startX = (int) Math.floor(leftWorld / Mir2MapScene.CELL_WIDTH) - 1;
        int startY = (int) Math.floor(topWorld / Mir2MapScene.CELL_HEIGHT) - 1;
        int columns = (int) Math.ceil(CanvasViewport.LOGICAL_WIDTH / (double) Mir2MapScene.CELL_WIDTH) + 3;
        int rows = (int) Math.ceil(CanvasViewport.LOGICAL_HEIGHT / (double) Mir2MapScene.CELL_HEIGHT) + 3;
        Mir2MapFile.MapBlock block = map.readBlock(startX, startY, columns, rows);
        for (Map.Entry<Long, Boolean> entry : doorOverrides.entrySet()) {
            long key = entry.getKey();
            int doorX = (int) (key >> 32);
            int doorY = (int) key;
            if (doorX >= block.startX && doorX < block.startX + block.width
                    && doorY >= block.startY && doorY < block.startY + block.height) {
                block.setDoorOpen(doorX, doorY, entry.getValue());
            }
        }
        return scene.buildCommands(block);
    }

    /** Returns the source MAP door-group ID, or zero when the cell has no door. */
    public synchronized int doorGroupIdAt(int tileX, int tileY) throws IOException {
        ensureOpen();
        if (tileX < 0 || tileY < 0 || tileX >= map.width() || tileY >= map.height()) return 0;
        Mir2MapFile.MapCell cell = map.readCell(tileX, tileY);
        return cell.isDoor() ? (cell.doorIndex & 0x7f) : 0;
    }

    /** Returns the current open bit, including a server override received after map load. */
    public synchronized boolean isDoorOpenAt(int tileX, int tileY) throws IOException {
        ensureOpen();
        if (tileX < 0 || tileY < 0 || tileX >= map.width() || tileY >= map.height()) return false;
        Mir2MapFile.MapCell cell = map.readCell(tileX, tileY);
        if (!cell.isDoor()) return false;
        long key = ((long) tileX << 32) | (tileY & 0xffffffffL);
        Boolean override = doorOverrides.get(key);
        return override != null ? override : cell.isDoorOpen();
    }

    /** Stores a server door state for both collision and subsequent visible MAP blocks. */
    public synchronized void setDoorOpen(int tileX, int tileY, boolean open) throws IOException {
        ensureOpen();
        if (tileX < 0 || tileY < 0 || tileX >= map.width() || tileY >= map.height()) return;
        if (doorGroupIdAt(tileX, tileY) == 0) return;
        long key = ((long) tileX << 32) | (tileY & 0xffffffffL);
        doorOverrides.put(key, open);
    }

    public synchronized WzlWzxLibrary.Frame readFrame(String library, int frameIndex) throws IOException {
        ensureOpen();
        return assets.readFrame(library, frameIndex);
    }

    public int mapWidth() { return map.width(); }
    public int mapHeight() { return map.height(); }
    public String mapTitle() { return map.title(); }
    public int cachedLibraryCount() { return assets.cachedLibraryCount(); }
    public int cachedFrameCount() { return assets.cachedFrameCount(); }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("world map runtime is closed");
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        IOException failure = null;
        try { map.close(); } catch (IOException e) { failure = e; }
        try { assets.close(); } catch (IOException e) {
            if (failure == null) failure = e;
            else failure.addSuppressed(e);
        }
        if (failure != null) throw failure;
    }
}
