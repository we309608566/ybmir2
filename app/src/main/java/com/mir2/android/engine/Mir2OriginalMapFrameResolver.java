package com.mir2.android.engine;

/**
 * Original map channel routing:
 * Tiles -> background, SmTiles -> middle layer, Objects{area+1} -> foreground.
 * Area zero uses Objects.wzl; positive areas use Objects2.wzl and upward.
 */
public final class Mir2OriginalMapFrameResolver implements Mir2MapScene.FrameResolver {
    public static final String BACK_TILES = "Tiles.wzl";
    public static final String MIDDLE_TILES = "SmTiles.wzl";
    public static final int MAX_OBJECT_AREAS = 15;

    private long animationCounter;

    @Override public void beginFrame() {
        animationCounter++;
    }

    @Override public Mir2MapScene.FrameRef resolve(Mir2MapScene.Layer layer, Mir2MapFile.MapCell cell) {
        if (layer == null || cell == null) throw new IllegalArgumentException("map layer and cell are required");
        switch (layer) {
            case BACK_TILE:
                return new Mir2MapScene.FrameRef(BACK_TILES, cell.backFrameIndex());
            case MIDDLE_TILE:
                return new Mir2MapScene.FrameRef(MIDDLE_TILES, cell.middleFrameIndex());
            case FRONT_OBJECT:
                int area = cell.area;
                if (area >= MAX_OBJECT_AREAS) {
                    throw new IllegalArgumentException("unsupported map object area: " + area);
                }
                int frameIndex = cell.frontFrameIndex();
                if (frameIndex < 0) return null;

                int animationFrames = cell.animationFrame & 0x7f;
                if (animationFrames > 0) {
                    int tick = Math.max(1, cell.animationTick);
                    int cycleLength = animationFrames + animationFrames * tick;
                    if (cycleLength > 0) {
                        int frame = (int) ((animationCounter % cycleLength) / (1L + tick));
                        frameIndex += frame;
                    }
                }
                if (cell.isDoor() && cell.isDoorOpen() && (cell.doorIndex & 0x7f) != 0) {
                    frameIndex += cell.doorOffset & 0x7f;
                }
                String library = area == 0 ? "Objects.wzl" : "Objects" + (area + 1) + ".wzl";
                return new Mir2MapScene.FrameRef(library, frameIndex);
            default:
                throw new IllegalArgumentException("unsupported map layer: " + layer);
        }
    }
}
