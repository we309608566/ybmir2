package com.mir2.android.engine;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** World-pixel collision queries backed by the original Delphi MAP cell flags. */
public final class Mir2MapCollision {
    private final Mir2MapFile map;
    private final Map<Long, Boolean> doorOverrides = new HashMap<>();

    public Mir2MapCollision(Mir2MapFile map) {
        if (map == null) throw new IllegalArgumentException("map is required");
        this.map = map;
    }

    public synchronized boolean canWalkAt(float worldX, float worldY) throws IOException {
        Mir2MapFile.MapCell cell = cellAt(worldX, worldY);
        if (cell == null) return false;
        int tileX = (int) Math.floor(worldX / Mir2MapScene.CELL_WIDTH);
        int tileY = (int) Math.floor(worldY / Mir2MapScene.CELL_HEIGHT);
        Boolean doorOpen = doorOverrides.get(doorKey(tileX, tileY));
        return doorOpen != null ? cell.isWalkable(doorOpen) : cell.isWalkable();
    }

    /** Applies authoritative SM_OPENDOOROK / SM_CLOSEDOOR collision state. */
    public synchronized void setDoorOpen(int tileX, int tileY, boolean open) throws IOException {
        if (tileX < 0 || tileY < 0 || tileX >= map.width() || tileY >= map.height()) return;
        // A delayed, malformed, or misattributed server door packet must never
        // turn an ordinary floor/wall tile into a synthetic door override.
        if (!map.readCell(tileX, tileY).isDoor()) return;
        doorOverrides.put(doorKey(tileX, tileY), open);
    }

    public synchronized boolean hasDoorOverride(int tileX, int tileY) {
        return doorOverrides.containsKey(doorKey(tileX, tileY));
    }

    private static long doorKey(int x, int y) {
        return ((long) x << 32) | (y & 0xffffffffL);
    }

    public synchronized boolean canFlyAt(float worldX, float worldY) throws IOException {
        Mir2MapFile.MapCell cell = cellAt(worldX, worldY);
        if (cell == null) return false;
        int tileX = (int) Math.floor(worldX / Mir2MapScene.CELL_WIDTH);
        int tileY = (int) Math.floor(worldY / Mir2MapScene.CELL_HEIGHT);
        Boolean doorOpen = doorOverrides.get(doorKey(tileX, tileY));
        return doorOpen != null ? cell.canFlyOver(doorOpen) : cell.canFlyOver();
    }

    public Mir2MapFile.MapCell cellAt(float worldX, float worldY) throws IOException {
        if (Float.isNaN(worldX) || Float.isInfinite(worldX)
                || Float.isNaN(worldY) || Float.isInfinite(worldY)) {
            throw new IllegalArgumentException("world coordinates must be finite");
        }
        if (worldX < 0 || worldY < 0) return null;
        long mapX = (long) Math.floor(worldX / Mir2MapScene.CELL_WIDTH);
        long mapY = (long) Math.floor(worldY / Mir2MapScene.CELL_HEIGHT);
        if (mapX >= map.width() || mapY >= map.height()) return null;
        return map.readCell((int) mapX, (int) mapY);
    }
}
