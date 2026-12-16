package com.mir2.android.engine;

/**
 * The sole logical-to-physical transform for the client.
 * Game/UI coordinates are always 640x480 logical units. Android View input
 * arrives in physical pixels and must be inverted through this class.
 */
public final class CanvasViewport {
    public static final float LOGICAL_WIDTH = 640.0f;
    public static final float LOGICAL_HEIGHT = 480.0f;

    public static final class Point {
        public final float x;
        public final float y;
        public Point(float x, float y) { this.x = x; this.y = y; }
    }

    public static final class Rect {
        public final float left, top, right, bottom;
        public Rect(float left, float top, float right, float bottom) {
            this.left = left; this.top = top; this.right = right; this.bottom = bottom;
        }
        public boolean contains(float x, float y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }

    private int physicalWidth;
    private int physicalHeight;
    private float density;
    private float scale;
    private float offsetX;
    private float offsetY;

    public CanvasViewport(int physicalWidth, int physicalHeight, float density) {
        update(physicalWidth, physicalHeight, density);
    }

    public void update(int widthPx, int heightPx, float density) {
        if (widthPx <= 0 || heightPx <= 0) throw new IllegalArgumentException("Viewport dimensions must be positive");
        if (!(density > 0.0f)) throw new IllegalArgumentException("Density must be positive");
        this.physicalWidth = widthPx;
        this.physicalHeight = heightPx;
        this.density = density;
        // Fit the fixed logical canvas without cropping; unused area is symmetric letterbox.
        this.scale = Math.min(widthPx / LOGICAL_WIDTH, heightPx / LOGICAL_HEIGHT);
        this.offsetX = (widthPx - LOGICAL_WIDTH * scale) * 0.5f;
        this.offsetY = (heightPx - LOGICAL_HEIGHT * scale) * 0.5f;
    }

    public Point logicalToPhysical(float x, float y) {
        return new Point(offsetX + x * scale, offsetY + y * scale);
    }

    public Point physicalToLogical(float xPx, float yPx) {
        return new Point((xPx - offsetX) / scale, (yPx - offsetY) / scale);
    }

    public boolean isInsideCanvas(float xPx, float yPx) {
        return xPx >= offsetX && yPx >= offsetY
                && xPx < offsetX + LOGICAL_WIDTH * scale
                && yPx < offsetY + LOGICAL_HEIGHT * scale;
    }

    public Rect logicalRectToPhysical(Rect logical) {
        Point tl = logicalToPhysical(logical.left, logical.top);
        Point br = logicalToPhysical(logical.right, logical.bottom);
        return new Rect(tl.x, tl.y, br.x, br.y);
    }

    public float scale() { return scale; }
    public float density() { return density; }
    public float offsetX() { return offsetX; }
    public float offsetY() { return offsetY; }
    public int physicalWidth() { return physicalWidth; }
    public int physicalHeight() { return physicalHeight; }
}
