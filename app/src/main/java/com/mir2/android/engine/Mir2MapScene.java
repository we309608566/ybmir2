package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Converts Delphi MAP cells into the engine's four-pass draw commands.
 * Library routing is supplied by the original-resource manifest, not guessed here.
 */
public final class Mir2MapScene {
    public static final int CELL_WIDTH = 48;
    public static final int CELL_HEIGHT = 32;

    public enum Layer { BACK_TILE, MIDDLE_TILE, FRONT_OBJECT }

    public interface FrameProvider {
        WzlWzxLibrary.Frame readFrame(String relativeLibraryPath, int frameIndex) throws IOException;
    }

    public interface FrameResolver {
        FrameRef resolve(Layer layer, Mir2MapFile.MapCell cell);
        default void beginFrame() { }
    }

    public static final class FrameRef {
        public final String libraryPath;
        public final int frameIndex;

        public FrameRef(String libraryPath, int frameIndex) {
            if (libraryPath == null || libraryPath.trim().isEmpty()) {
                throw new IllegalArgumentException("frame library path is required");
            }
            if (frameIndex < 0) throw new IllegalArgumentException("frame index must be non-negative");
            this.libraryPath = libraryPath;
            this.frameIndex = frameIndex;
        }
    }

    private final FrameProvider frames;
    private final FrameResolver resolver;

    public Mir2MapScene(FrameProvider frames, FrameResolver resolver) {
        if (frames == null || resolver == null) throw new IllegalArgumentException("frame provider and resolver are required");
        this.frames = frames;
        this.resolver = resolver;
    }

    /** Creates commands for a MAP block. Coordinates are map-cell coordinates, not screen pixels. */
    public List<SceneRenderer.DrawCommand> buildCommands(Mir2MapFile.MapBlock block) throws IOException {
        if (block == null) throw new IllegalArgumentException("map block is required");
        resolver.beginFrame();
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();
        for (int y = 0; y < block.height; y++) {
            for (int x = 0; x < block.width; x++) {
                Mir2MapFile.MapCell cell = block.cellAt(x, y);
                int mapX = block.startX + x;
                int mapY = block.startY + y;
                add(commands, Layer.BACK_TILE, SceneRenderer.Pass.GROUND,
                        cell, mapX, mapY, cell.backFrameIndex());
                add(commands, Layer.MIDDLE_TILE, SceneRenderer.Pass.DECOR,
                        cell, mapX, mapY, cell.middleFrameIndex());
                add(commands, Layer.FRONT_OBJECT, SceneRenderer.Pass.OBJECT,
                        cell, mapX, mapY, cell.frontFrameIndex());
            }
        }
        return Collections.unmodifiableList(commands);
    }

    private void add(List<SceneRenderer.DrawCommand> commands, Layer layer, SceneRenderer.Pass pass,
                     Mir2MapFile.MapCell cell, int mapX, int mapY, int frameIndex) throws IOException {
        if (frameIndex < 0) return;
        // Original base tiles cover a 2x2 cell area and are stored only at even map coordinates.
        if (layer == Layer.BACK_TILE && ((mapX & 1) != 0 || (mapY & 1) != 0)) return;
        FrameRef reference = resolver.resolve(layer, cell);
        if (reference == null) return;
        WzlWzxLibrary.Frame frame = frames.readFrame(reference.libraryPath, reference.frameIndex);
        if (frame == null) return;

        final float cellLeft = mapX * (float) CELL_WIDTH;
        final float cellTop = mapY * (float) CELL_HEIGHT;
        // MAP btAniFrame bit 7 uses Delphi's dedicated light/effect anchor,
        // while ordinary foreground objects align their bottom to the cell baseline.
        final boolean additive = layer == Layer.FRONT_OBJECT && (cell.animationFrame & 0x80) != 0;
        final float anchorX = additive ? cellLeft - 2f : cellLeft;
        final float anchorY = additive ? cellTop - 68f
                : layer == Layer.FRONT_OBJECT ? cellTop - frame.height + CELL_HEIGHT : cellTop;
        final float sortY = cellTop + CELL_HEIGHT;
        commands.add(new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return pass; }
            @Override public float worldY() { return sortY; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                if (additive) {
                    context.surface().drawFrameAdditiveScaled(frame, anchorX, anchorY, 1f, 1f);
                } else {
                    context.surface().drawFrame(frame, anchorX, anchorY);
                }
            }
        });
    }
}
