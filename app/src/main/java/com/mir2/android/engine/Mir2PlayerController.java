package com.mir2.android.engine;

import java.io.IOException;

/** Local player movement and Delphi human-frame selection for the mock world session. */
public final class Mir2PlayerController {
    public enum Motion { STAND, WALK, RUN, ATTACK, HEAVY_HIT, BIG_HIT, SPELL, SIT_DOWN, STRUCK, DIE }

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

    /** Maps a target tile to the original eight-way Delphi facing direction. */
    public static int directionToward(int fromX, int fromY, int targetX, int targetY, int fallbackDirection) {
        if (fromX < 0 || fromY < 0 || targetX < 0 || targetY < 0
                || fallbackDirection < 0 || fallbackDirection > 7) {
            throw new IllegalArgumentException("invalid tile or fallback direction");
        }
        int dx = Integer.compare(targetX, fromX);
        int dy = Integer.compare(targetY, fromY);
        if (dx == 0 && dy < 0) return 0;
        if (dx > 0 && dy < 0) return 1;
        if (dx > 0 && dy == 0) return 2;
        if (dx > 0) return 3;
        if (dx == 0 && dy > 0) return 4;
        if (dx < 0 && dy > 0) return 5;
        if (dx < 0 && dy == 0) return 6;
        if (dx < 0) return 7;
        return fallbackDirection;
    }

    /** Delphi CM_WALK/CM_RUN carries the destination tile packed into TDefaultMessage.Recog. */
    public synchronized int nextTileX(int newDirection, boolean run) {
        if (newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("direction must be 0..7");
        }
        return tileX + DX[newDirection] * (run ? 2 : 1);
    }

    public synchronized int nextTileY(int newDirection, boolean run) {
        if (newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("direction must be 0..7");
        }
        return tileY + DY[newDirection] * (run ? 2 : 1);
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

    /** Turns in place without attempting a movement step (used while opening a blocked door). */
    public synchronized void turn(int newDirection) {
        if (newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("direction must be 0..7");
        }
        if (direction != newDirection) {
            direction = newDirection;
            motion = Motion.STAND;
            resetAnimation();
        }
    }

    /** Restores a saved tile and facing only when the destination remains walkable. */
    public synchronized void restorePosition(int x, int y, int newDirection,
                                             Mir2MapCollision collision) throws IOException {
        if (collision == null) throw new IllegalArgumentException("collision map is required");
        if (x < 0 || y < 0 || newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("invalid saved player position");
        }
        float worldX = x * (float) Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
        float worldY = y * (float) Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
        if (!collision.canWalkAt(worldX, worldY)) {
            throw new IllegalArgumentException("saved player tile is no longer walkable");
        }
        tileX = x;
        tileY = y;
        direction = newDirection;
        motion = Motion.STAND;
        resetAnimation();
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

    /** Starts one original human attack action after the local gate accepts its CM request. */
    public synchronized void beginAttack(int messageId, int newDirection) {
        if (newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("direction must be 0..7");
        }
        if (messageId == Mir2LocalProtocolServer.CM_HIT) {
            motion = Motion.ATTACK;
        } else if (messageId == Mir2LocalProtocolServer.CM_HEAVY_HIT) {
            motion = Motion.HEAVY_HIT;
        } else {
            throw new IllegalArgumentException("unsupported human attack action: " + messageId);
        }
        direction = newDirection;
        resetAnimation();
    }

    /** Starts the original eight-frame human big-hit action (ActBigHit, frame base 328). */
    public synchronized void beginBigHit(int newDirection) {
        if (newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("direction must be 0..7");
        }
        motion = Motion.BIG_HIT;
        direction = newDirection;
        resetAnimation();
    }

    /** Starts the original six-frame human spell action (ActSpell, frame base 392). */
    public synchronized void beginSpell() {
        motion = Motion.SPELL;
        resetAnimation();
    }

    /** Starts the original human struck reaction (ActStruck, frame base 472). */
    public synchronized void beginStruck() {
        motion = Motion.STRUCK;
        resetAnimation();
    }

    /** Starts the original four-frame human death action (ActDie, frame base 536). */
    public synchronized void beginDeath() {
        motion = Motion.DIE;
        resetAnimation();
    }

    /** Starts the original human sit-down action (ActSitdown, frame base 456). */
    public synchronized void beginSitDown() {
        motion = Motion.SIT_DOWN;
        resetAnimation();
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

    /** Applies a server turn without inventing a movement step. */
    public synchronized void face(int newDirection) {
        if (newDirection < 0 || newDirection > 7) {
            throw new IllegalArgumentException("direction must be 0..7");
        }
        direction = newDirection;
        motion = Motion.STAND;
        resetAnimation();
    }

    public synchronized void stop() {
        motion = Motion.STAND;
        resetAnimation();
    }

    private void resetAnimation() {
        animationFrame = 0;
        animationElapsedMs = 0;
    }

    /** Advances original Delphi action timings; movement loops and attacks return to stand once. */
    public synchronized void advanceAnimation(long elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("elapsed time cannot be negative");
        if (motion == Motion.STAND) return;

        int frameDuration;
        int frameCount;
        boolean looping;
        switch (motion) {
            case WALK: frameDuration = 90; frameCount = 6; looping = true; break;
            case RUN: frameDuration = 120; frameCount = 6; looping = true; break;
            case ATTACK: frameDuration = 85; frameCount = 6; looping = false; break;
            case HEAVY_HIT: frameDuration = 90; frameCount = 6; looping = false; break;
            case BIG_HIT: frameDuration = 70; frameCount = 8; looping = false; break;
            case SPELL: frameDuration = 60; frameCount = 6; looping = false; break;
            case STRUCK: frameDuration = 70; frameCount = 3; looping = false; break;
            case DIE: frameDuration = 120; frameCount = 4; looping = false; break;
            case SIT_DOWN: frameDuration = 300; frameCount = 2; looping = false; break;
            default: return;
        }
        // Reduce elapsed time before accumulation so even Long.MAX_VALUE cannot overflow.
        long frameSteps = elapsedMs / frameDuration;
        long remainder = elapsedMs % frameDuration;
        long accumulated = animationElapsedMs + remainder;
        if (accumulated >= frameDuration) {
            frameSteps++;
            accumulated -= frameDuration;
        }
        animationElapsedMs = accumulated;
        if (frameSteps == 0) return;

        if (looping) {
            animationFrame = (animationFrame + (int) (frameSteps % frameCount)) % frameCount;
        } else if (frameSteps >= frameCount - animationFrame) {
            if (motion == Motion.DIE || motion == Motion.SIT_DOWN) {
                animationFrame = frameCount - 1;
                animationElapsedMs = 0;
            } else {
                motion = Motion.STAND;
                resetAnimation();
            }
        } else {
            animationFrame += (int) frameSteps;
        }
    }

    public synchronized int bodyFrameIndex() {
        int actionStart;
        int actionFrames;
        int actionSkip;
        switch (motion) {
            case WALK: actionStart = 64; actionFrames = 6; actionSkip = 2; break;
            case RUN: actionStart = 128; actionFrames = 6; actionSkip = 2; break;
            case ATTACK: actionStart = 200; actionFrames = 6; actionSkip = 2; break;
            case HEAVY_HIT: actionStart = 264; actionFrames = 6; actionSkip = 2; break;
            case BIG_HIT: actionStart = 328; actionFrames = 8; actionSkip = 0; break;
            case SPELL: actionStart = 392; actionFrames = 6; actionSkip = 2; break;
            case SIT_DOWN: actionStart = 456; actionFrames = 2; actionSkip = 0; break;
            case STRUCK: actionStart = 472; actionFrames = 3; actionSkip = 5; break;
            case DIE: actionStart = 536; actionFrames = 4; actionSkip = 4; break;
            case STAND:
            default: actionStart = 0; actionFrames = 4; actionSkip = 4; break;
        }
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
