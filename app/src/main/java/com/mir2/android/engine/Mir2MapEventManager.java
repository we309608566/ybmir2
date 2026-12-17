package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Source-derived TClEventManager subset for server-pushed map effects. */
public final class Mir2MapEventManager {
    private static final int MAX_EVENTS = 128;

    private static final class Event {
        final int id;
        final int tileX;
        final int tileY;
        final int type;
        final int parameter;
        long elapsedMs;

        Event(int id, int tileX, int tileY, int type, int parameter) {
            this.id = id;
            this.tileX = tileX;
            this.tileY = tileY;
            this.type = type;
            this.parameter = parameter;
        }

        String library() {
            switch (type) {
                case 1: return "WMon6.wzl";   // ET_DIGOUTZOMBI
                case 3: return "WEffect.wzl"; // ET_PILESTONES
                case 4:
                case 5: return "Magic.wzl";   // ET_HOLYCURTAIN / ET_FIRE
                case 6: return "WMon7.wzl";   // ET_SCULPEICE
                default: return null;         // ET_MINE has no TClEvent.Run sprite branch.
            }
        }

        int frameIndex() {
            switch (type) {
                case 1: return 420; // ZOMBIDIGUPDUSTBASE, direction is initialized to zero.
                case 3: return 64 + clamp(parameter, 1, 5) - 1;
                case 4: return 1390 + (int) ((elapsedMs / 20) % 10);
                case 5: return 1630 + (int) (((elapsedMs / 20) / 2) % 6);
                case 6: return 1349; // SCULPTUREFRAGMENT
                default: return -1;
            }
        }
    }

    private final List<Event> events = new ArrayList<>();

    /** Adds a unique server event ID, matching Delphi AddEvent duplicate handling. */
    public synchronized boolean show(int id, int tileX, int tileY, int type, int parameter) {
        if (id <= 0 || tileX < 0 || tileY < 0) return false;
        for (Event existing : events) if (existing.id == id) return false;
        if (events.size() >= MAX_EVENTS) events.remove(0);
        events.add(new Event(id, tileX, tileY, type, parameter));
        return true;
    }

    public synchronized boolean hide(int id) {
        Iterator<Event> iterator = events.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().id == id) {
                iterator.remove();
                return true;
            }
        }
        return false;
    }

    public synchronized void clear() { events.clear(); }

    public synchronized int size() { return events.size(); }

    public synchronized void advance(long elapsedMs) {
        if (elapsedMs <= 0) return;
        for (Event event : events) event.elapsedMs += elapsedMs;
    }

    /** Appends source-mapped map event frames to the Y-sorted world-object pass. */
    public synchronized void appendDrawCommands(List<SceneRenderer.DrawCommand> commands,
                                                 Mir2WorldMapRuntime mapRuntime) {
        for (Event event : events) {
            String library = event.library();
            int frameIndex = event.frameIndex();
            if (library == null || frameIndex < 0) continue;
            try {
                WzlWzxLibrary.Frame frame = mapRuntime.readFrame(library, frameIndex);
                if (frame == null) continue;
                final float x = event.tileX * Mir2MapScene.CELL_WIDTH;
                final float y = event.tileY * Mir2MapScene.CELL_HEIGHT;
                final float sortY = y + Mir2MapScene.CELL_HEIGHT;
                final boolean additive = event.type == 4 || event.type == 5;
                commands.add(new SceneRenderer.DrawCommand() {
                    @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
                    @Override public float worldY() { return sortY; }
                    @Override public void draw(SceneRenderer.RenderContext context) {
                        if (additive) context.surface().drawFrameAdditiveScaled(frame, x, y, 1f, 1f);
                        else context.surface().drawFrame(frame, x, y);
                    }
                });
            } catch (IOException | IndexOutOfBoundsException missingEventFrame) {
                // Optional event archives must not interrupt normal scene rendering.
            }
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
