package com.mir2.android.engine;

import java.io.IOException;

/** World-pixel collision queries backed by the original Delphi MAP cell flags. */
public final class Mir2MapCollision {
    private final Mir2MapFile map;

    public Mir2MapCollision(Mir2MapFile map) {
        if (map == null) throw new IllegalArgumentException("map is required");
        this.map = map;
    }

    public boolean canWalkAt(float worldX, float worldY) throws IOException {
        Mir2MapFile.MapCell cell = cellAt(worldX, worldY);
        return cell != null && cell.isWalkable();
    }

    public boolean canFlyAt(float worldX, float worldY) throws IOException {
        Mir2MapFile.MapCell cell = cellAt(worldX, worldY);
        return cell != null && cell.canFlyOver();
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
