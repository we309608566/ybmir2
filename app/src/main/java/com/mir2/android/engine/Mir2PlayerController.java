package com.mir2.android.engine;

import java.io.IOException;

/** Local player movement and Delphi human-frame selection for the mock world session. */
public final class Mir2PlayerController {
    public enum Motion { STAND, WALK, RUN }

    public static final int HUMAN_FRAME_STRIDE = 600;
    private static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final int[] DY = {-1, -1, 0, 1, 1, 1, 0, -1};

    private int tileX;
    private int tileY;
    private int direction;
    private int dress;
    private int weapon;
    private int hair;
    private int sex;
    private Motion motion = Motion.STAND;
    private int animationFrame;
    private long animationElapsedMs;

    public Mir2PlayerController(int tileX, int tileY, int direction, int dress, int weapon, int hair, int sex) {
        if (tileX < 0 || tileY < 0) throw new IllegalArgumentException("player tile must be non-negative");
        if (direction < 0 || direction > 7) throw new IllegalArgumentException("direction must be 0..7");
        if (dress < 0 || weapon < 0 || hair < 0 || sex < 0 || sex > 1) {
            throw new IllegalArgumentException("invalid human appearance");
        }
        this.tileX = tileX;
        this.tileY = tileY;
        this.direction = direction;
        this.dress = dress;
        this.weapon = weapon;
        this.hair = hair;
        this.sex = sex;
    }

    /** Attempts a one-cell walk or two-cell run; every intermediate cell is collision-tested. */
    public synchronized boolean move(int newDirection, boolean run, Mir2MapCollision collision) throws IOException {
        if (collision == null) throw new IllegalArgumentException("collision map is required");
        if (newDirection < 0 || newDirection > 7) throw new IllegalArgumentException("direction must be 0..7");
        Motion nextMotion = run ? Motion.RUN : Motion.WALK;
        boolean restartAction = motion != nextMotion || direction != newDirection;
        direction = newDirection;
        if (restartAction) resetAnimation();
        int steps = run ? 2 : 1;
        int nextX = tileX;
        int nextY = tileY;
        for (int i = 0; i < steps; i++) {
            nextX += DX[newDirection];
            nextY += DY[newDirection];
            float worldX = nextX * (float) Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
            float worldY = nextY * (float) Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
            if (!collision.canWalkAt(worldX, worldY)) {
                motion = Motion.STAND;
                resetAnimation();
                return false;
            }
        }
        tileX = nextX;
        tileY = nextY;
        motion = nextMotion;
        return true;
    }

    /** Validates a gate movement acknowledgement against the exact requested tile path. */
    public synchronized boolean isValidServerPosition(int x, int y, int newDirection,
                                                       boolean run, Mir2MapCollision collision)
            throws IOException {
        if (collision == null) throw new IllegalArgumentException("collision map is required");
        if (newDirection < 0 || newDirection > 7 || x < 0 || y < 0) return false;
        int steps = run ? 2 : 1;
        int expectedX = tileX;
        int expectedY = tileY;
        for (int step = 0; step < steps; step++) {
            expectedX += DX[newDirection];
            expectedY += DY[newDirection];
            if (!collision.canWalkAt(expectedX * (float) Mir2MapScene.CELL_WIDTH
                    + Mir2MapScene.CELL_WIDTH / 2f,
                    expectedY * (float) Mir2MapScene.CELL_HEIGHT
                    + Mir2MapScene.CELL_HEIGHT / 2f)) return false;
        }
        return x == expectedX && y == expectedY;
    }

    /** Applies the coordinates acknowledged by SM_WALK/SM_RUN, not a client prediction. */
    public synchronized void applyServerPosition(int x, int y, int newDirection, boolean run) {
        if (x < 0 || y < 0 || newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("invalid server movement response");
        }
        Motion nextMotion = run ? Motion.RUN : Motion.WALK;
        if (motion != nextMotion || direction != newDirection) resetAnimation();
        tileX = x;
        tileY = y;
        direction = newDirection;
        motion = nextMotion;
    }

    public synchronized void stop() {
        motion = Motion.STAND;
        resetAnimation();
    }

    private void resetAnimation() {
        animationFrame = 0;
        animationElapsedMs = 0;
    }

    /** Advances the original six-frame walk/run cycle using Delphi action timings. */
    public synchronized void advanceAnimation(long elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("elapsed time cannot be negative");
        if (motion == Motion.STAND) return;
        int frameDuration = motion == Motion.WALK ? 90 : 120;
        // Reduce elapsed time before accumulation so even a very large valid
        // frame delta (Long.MAX_VALUE) cannot overflow animationElapsedMs.
        long frameSteps = elapsedMs / frameDuration;
        long remainder = elapsedMs % frameDuration;
        long accumulated = animationElapsedMs + remainder;
        if (accumulated >= frameDuration) {
            frameSteps++;
            accumulated -= frameDuration;
        }
        animationElapsedMs = accumulated;
        // Keep the six-frame movement cycle running until stop() or a new
        // movement state arrives. Server position acknowledgements must not
        // restart the animation on every walk/run packet.
        animationFrame = (animationFrame + (int) (frameSteps % 6L)) % 6;
    }

    public synchronized int bodyFrameIndex() {
        int actionStart = motion == Motion.STAND ? 0 : motion == Motion.WALK ? 64 : 128;
        int actionFrames = motion == Motion.STAND ? 4 : 6;
        int actionSkip = motion == Motion.STAND ? 4 : 2;
        int frame = motion == Motion.STAND ? 0 : animationFrame;
        return HUMAN_FRAME_STRIDE * dress + actionStart + direction * (actionFrames + actionSkip) + frame;
    }

    public synchronized int hairFrameIndex() {
        if (hair <= 0) return -1;
        int offset = HUMAN_FRAME_STRIDE * (hair * 2 + sex);
        return offset + (bodyFrameIndex() - HUMAN_FRAME_STRIDE * dress);
    }

    public synchronized int weaponFrameIndex() {
        if (weapon < 2) return -1;
        return HUMAN_FRAME_STRIDE * weapon + (bodyFrameIndex() - HUMAN_FRAME_STRIDE * dress);
    }

    public synchronized float worldX() {
        return tileX * (float) Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
    }
    public synchronized float worldY() {
        return tileY * (float) Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
    }
    public synchronized int tileX() { return tileX; }
    public synchronized int tileY() { return tileY; }
    public synchronized int direction() { return direction; }
    public synchronized Motion motion() { return motion; }
}
