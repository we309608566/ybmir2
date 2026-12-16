package com.mir2.android.engine;

/**
 * World-to-logical camera transform. Camera coordinates describe the world
 * point at the center of the fixed 640x480 logical viewport. This transform
 * is intentionally independent of CanvasViewport and must never be applied
 * to UI/overlay coordinates.
 */
public final class CameraSystem {
    public static final float VIEW_CENTER_X = CanvasViewport.LOGICAL_WIDTH * 0.5f;
    public static final float VIEW_CENTER_Y = CanvasViewport.LOGICAL_HEIGHT * 0.5f;

    public static final class Point {
        public final float x;
        public final float y;

        public Point(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    private float centerWorldX;
    private float centerWorldY;

    public CameraSystem(float centerWorldX, float centerWorldY) {
        setCenter(centerWorldX, centerWorldY);
    }

    public void setCenter(float worldX, float worldY) {
        if (!isFinite(worldX) || !isFinite(worldY)) {
            throw new IllegalArgumentException("Camera center must be finite");
        }
        centerWorldX = worldX;
        centerWorldY = worldY;
    }

    public void moveBy(float deltaWorldX, float deltaWorldY) {
        setCenter(centerWorldX + deltaWorldX, centerWorldY + deltaWorldY);
    }

    /** Convert a world position into 640x480 logical scene coordinates. */
    public Point worldToLogical(float worldX, float worldY) {
        requireFinite(worldX, "worldX");
        requireFinite(worldY, "worldY");
        float logicalX = VIEW_CENTER_X + worldX - centerWorldX;
        float logicalY = VIEW_CENTER_Y + worldY - centerWorldY;
        requireFinite(logicalX, "transformed logicalX");
        requireFinite(logicalY, "transformed logicalY");
        return new Point(logicalX, logicalY);
    }

    /** Inverse of worldToLogical; useful for picking and map queries. */
    public Point logicalToWorld(float logicalX, float logicalY) {
        requireFinite(logicalX, "logicalX");
        requireFinite(logicalY, "logicalY");
        float worldX = centerWorldX + logicalX - VIEW_CENTER_X;
        float worldY = centerWorldY + logicalY - VIEW_CENTER_Y;
        requireFinite(worldX, "transformed worldX");
        requireFinite(worldY, "transformed worldY");
        return new Point(worldX, worldY);
    }

    private static void requireFinite(float value, String name) {
        if (!isFinite(value)) throw new IllegalArgumentException(name + " must be finite");
    }

    public float centerWorldX() { return centerWorldX; }
    public float centerWorldY() { return centerWorldY; }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
