package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Small source-derived subset of the Delphi Magic/Magic2 effect pipeline for
 * confirmed SM_MAGICFIRE messages. All frame indices refer to external WZL/WZX
 * resources; no effect sprites are synthesized or bundled in the APK.
 */
public final class Mir2MagicEffectManager {
    private static final int MAX_ACTIVE_EFFECTS = 128;
    private static final int[] EFFECT_BASE = {
            0, 200, 400, 600, 0, 900, 920, 940, 20, 940,
            940, 940, 0, 1380, 1500, 1520, 940, 1560, 1590, 1620,
            1650, 1680, 0, 0, 0, 3960, 1790, 0, 3880, 3920,
            3840, 0, 40, 130, 160, 190, 0, 210, 400, 600,
            1500, 650, 710, 740, 910, 940, 990, 1040, 1110
    };

    private static final class Effect {
        int casterId;
        int baseIndex;
        int maxFrames;
        long frameTimeMs;
        String library;
        int direction16;
        boolean directionalTen;
        boolean directionalOne;
        boolean flying;
        int explosionBase = -1;
        int explosionFrames = 10;
        long explosionFrameTimeMs = 50;
        String explosionLibrary = "Magic.wzl";
        float startX, startY, targetX, targetY;
        long elapsedMs;
        int frame;

        float x() {
            if (!flying) return targetX;
            float progress = Math.min(1f, (float) elapsedMs / Math.max(1L, maxFrames * frameTimeMs));
            return startX + (targetX - startX) * progress;
        }

        float y() {
            if (!flying) return targetY;
            float progress = Math.min(1f, (float) elapsedMs / Math.max(1L, maxFrames * frameTimeMs));
            return startY + (targetY - startY) * progress;
        }

        int frameIndex() {
            int current = (int) Math.min(maxFrames - 1,
                    elapsedMs / Math.max(1L, frameTimeMs));
            if (directionalTen) return baseIndex + direction16 * 10 + current;
            if (directionalOne) return baseIndex + direction16 + current;
            return baseIndex + current;
        }

        long durationMs() { return (long) maxFrames * frameTimeMs; }
    }

    private final List<Effect> effects = new ArrayList<>();

    /** Adds the effect described by a decoded server SM_MAGICFIRE packet. */
    public synchronized boolean add(Mir2MagicFireEventDecoder.Event event,
                                    float sourceX, float sourceY) {
        float targetX = event.targetX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
        float targetY = event.targetY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
        return add(event, sourceX, sourceY, targetX, targetY);
    }

    public synchronized boolean add(Mir2MagicFireEventDecoder.Event event,
                                    float sourceX, float sourceY, float targetX, float targetY) {
        if (event == null) throw new IllegalArgumentException("magic-fire event is required");
        int renderType = event.renderEffectType();
        if (renderType == 4) return false;
        int number = event.effectNumber;
        if (number < 1 || number > 255) return false;
        Effect effect = create(renderType, number, sourceX, sourceY, targetX, targetY);
        if (effect == null) return false;
        effect.casterId = event.casterId;
        // A malicious or bursty server must not grow the per-frame render list
        // without bound. Drop the oldest visual effect and keep the newest event.
        if (effects.size() >= MAX_ACTIVE_EFFECTS) effects.remove(0);
        effects.add(effect);
        return true;
    }

    public synchronized void advance(long elapsedMs) {
        if (elapsedMs <= 0) return;
        Iterator<Effect> iterator = effects.iterator();
        while (iterator.hasNext()) {
            Effect effect = iterator.next();
            // Frame stalls can report very large deltas; saturate rather than
            // allowing signed-long overflow to make an expired effect live forever.
            effect.elapsedMs = elapsedMs > Long.MAX_VALUE - effect.elapsedMs
                    ? Long.MAX_VALUE : effect.elapsedMs + elapsedMs;
            boolean removed = false;
            // A delayed UI frame may cross both flight and impact phases. Consume
            // the full delta so effects do not linger for an extra render tick.
            while (effect.elapsedMs >= effect.durationMs()) {
                if (effect.flying && effect.explosionBase >= 0) {
                    effect.elapsedMs -= effect.durationMs();
                    effect.flying = false;
                    effect.baseIndex = effect.explosionBase;
                    effect.maxFrames = effect.explosionFrames;
                    effect.frameTimeMs = effect.explosionFrameTimeMs;
                    effect.library = effect.explosionLibrary;
                    effect.directionalTen = false;
                    effect.directionalOne = false;
                    effect.explosionBase = -1;
                } else {
                    iterator.remove();
                    removed = true;
                    break;
                }
            }
            if (removed) continue;
        }
    }

    public synchronized int activeCount() { return effects.size(); }

    public synchronized void clear() { effects.clear(); }

    public synchronized void clearForCaster(int casterId) {
        Iterator<Effect> iterator = effects.iterator();
        while (iterator.hasNext()) if (iterator.next().casterId == casterId) iterator.remove();
    }

    /** Appends effect frames to the same Y-sorted world-object pass as actors. */
    public synchronized void appendDrawCommands(List<SceneRenderer.DrawCommand> commands,
                                                 Mir2WorldMapRuntime mapRuntime) {
        for (Effect effect : effects) {
            try {
                WzlWzxLibrary.Frame frame = mapRuntime.readFrame(effect.library, effect.frameIndex());
                if (frame == null) continue;
                final float x = effect.x();
                final float y = effect.y();
                final float sortY = y + Mir2MapScene.CELL_HEIGHT / 2f;
                commands.add(new SceneRenderer.DrawCommand() {
                    @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
                    @Override public float worldY() { return sortY; }
                    @Override public void draw(SceneRenderer.RenderContext context) {
                        context.surface().drawFrame(frame, x, y);
                    }
                });
            } catch (IOException | IndexOutOfBoundsException missingMagicFrame) {
                // The corresponding external Magic/Magic2 archive is optional.
            }
        }
    }

    private static Effect create(int type, int number, float sx, float sy, float tx, float ty) {
        Effect effect = new Effect();
        effect.startX = sx;
        effect.startY = sy;
        effect.targetX = tx;
        effect.targetY = ty;
        effect.library = effectLibraryForNumber(number);
        effect.explosionLibrary = effect.library;
        effect.frameTimeMs = 50;
        switch (type) {
            case 0: // mtExplosion: EffectBase[effNum-1] + EXPLOSIONBASE(170)
                effect.baseIndex = effectBaseForNumber(number) + 170;
                effect.maxFrames = 10;
                applyExplosionOverride(effect, number);
                break;
            case 1: // mtFly: EffectBase[effNum-1] + FLYBASE(10), then explosion
                effect.baseIndex = effectBaseForNumber(number) + 10;
                effect.maxFrames = 6;
                effect.flying = true;
                effect.directionalTen = true;
                effect.direction16 = flyDirection16(sx, sy, tx, ty);
                effect.explosionBase = effectBaseForNumber(number) + 170;
                if (number == 39) {
                    effect.maxFrames = 4;
                    effect.explosionFrames = 8;
                    effect.library = "Magic2.wzl";
                    effect.explosionLibrary = "Magic2.wzl";
                }
                break;
            case 2: // mtGround
                effect.baseIndex = effectBaseForNumber(number);
                effect.maxFrames = 10;
                break;
            case 3: // mtFlyAxe
                effect.baseIndex = 447;
                effect.maxFrames = 3;
                effect.flying = true;
                effect.directionalTen = true;
                effect.direction16 = flyDirection16(sx, sy, tx, ty);
                break;
            case 5: // mtFireGun
                effect.baseIndex = 930;
                effect.maxFrames = 6;
                effect.flying = true;
                effect.direction16 = flyDirection16(sx, sy, tx, ty);
                break;
            case 6: // mtLightning
                effect.baseIndex = 970;
                effect.maxFrames = 10;
                effect.frameTimeMs = 80;
                break;
            case 7: // mtIce / TThuderEffect
                effect.baseIndex = 10;
                effect.maxFrames = 6;
                effect.frameTimeMs = 80;
                effect.library = "Magic2.wzl";
                break;
            case 8: // mtBujaukExplo
            case 9: // mtBujaukGround
                effect.baseIndex = 1160;
                effect.maxFrames = 10;
                effect.frameTimeMs = 80;
                break;
            case 11: // mtFlyArrow
                effect.baseIndex = 2607;
                effect.maxFrames = 1;
                effect.flying = true;
                effect.directionalOne = true;
                effect.direction16 = flyDirection16(sx, sy, tx, ty);
                break;
            case 12: // mtReady
                effect.baseIndex = effectBaseForNumber(number);
                effect.maxFrames = 10;
                effect.flying = false;
                effect.targetX = sx;
                effect.targetY = sy;
                break;
            case 13: // mtThunder2
                effect.baseIndex = 140;
                effect.maxFrames = 6;
                effect.frameTimeMs = 80;
                effect.library = "Magic2.wzl";
                break;
            case 14: // mtFlyBug
                effect.baseIndex = 447;
                effect.maxFrames = 3;
                effect.flying = true;
                effect.directionalTen = true;
                effect.direction16 = flyDirection16(sx, sy, tx, ty);
                break;
            case 15: // Delphi mt13: WMon21/WMon22 special animation
                if (number == 31) {
                    effect.library = "Mon21.wzl";
                } else if (number == 36) {
                    effect.library = "Mon22.wzl";
                } else {
                    return null;
                }
                // TMagicEff.Create assigns EffectBase=effnum and then
                // MagExplosionBase=EffectBase+EXPLOSIONBASE (170).
                effect.baseIndex = number + 170;
                effect.maxFrames = 20;
                effect.frameTimeMs = 50;
                break;
            default: // Unknown effect types follow Delphi's explosion fallback.
                effect.baseIndex = effectBaseForNumber(number) + 170;
                effect.maxFrames = 10;
                applyExplosionOverride(effect, number);
                break;
        }
        return effect.maxFrames > 0 ? effect : null;
    }

    private static void applyExplosionOverride(Effect effect, int number) {
        switch (number) {
            case 18: effect.baseIndex = 1570; effect.maxFrames = 10; effect.frameTimeMs = 80; break;
            case 21: effect.baseIndex = 1660; effect.maxFrames = 20; effect.frameTimeMs = 80; break;
            case 26: effect.baseIndex = 3990; effect.maxFrames = 10; effect.frameTimeMs = 80; break;
            case 27: effect.baseIndex = 1800; effect.maxFrames = 10; effect.frameTimeMs = 80; break;
            case 30: effect.baseIndex = 3930; effect.maxFrames = 16; effect.frameTimeMs = 80; break;
            case 31: effect.baseIndex = 3850; effect.maxFrames = 20; effect.frameTimeMs = 80; break;
            case 34: effect.baseIndex = 140; effect.maxFrames = 20; effect.frameTimeMs = 80; effect.library = "Magic2.wzl"; break;
            case 40: effect.baseIndex = 620; effect.maxFrames = 20; effect.frameTimeMs = 100; effect.library = "Magic2.wzl"; break;
            case 45: effect.baseIndex = 920; effect.maxFrames = 20; effect.frameTimeMs = 100; effect.library = "Magic2.wzl"; break;
            case 47: effect.baseIndex = 1010; effect.maxFrames = 20; effect.frameTimeMs = 100; effect.library = "Magic2.wzl"; break;
            case 48: effect.baseIndex = 1060; effect.maxFrames = 40; effect.frameTimeMs = 50; effect.library = "Magic2.wzl"; break;
            case 49: effect.baseIndex = 1110; effect.maxFrames = 10; effect.frameTimeMs = 100; effect.library = "Magic2.wzl"; break;
            default: break;
        }
    }

    /** Resolves Delphi's GetEffectBase resource family from one-based EffectNumber. */
    static String effectLibraryForNumber(int effectNumber) {
        int mag = effectNumber - 1;
        if (mag == 8 || mag == 27 || (mag >= 33 && mag <= 35)
                || (mag >= 37 && mag <= 39) || (mag >= 41 && mag <= 48)) {
            return "Magic2.wzl";
        }
        if (mag == 31) return "Mon21.wzl";
        if (mag == 36) return "Mon22.wzl";
        if ((mag >= 80 && mag <= 82) || mag == 89) return "Dragon.wzl";
        return "Magic.wzl";
    }

    /** Resolves Delphi's base frame from one-based EffectNumber. */
    static int effectBaseForNumber(int effectNumber) {
        int mag = effectNumber - 1;
        if (mag >= 80 && mag <= 82) return 140 + (mag - 80) * 20;
        if (mag == 89) return 350;
        return mag >= 0 && mag < EFFECT_BASE.length ? EFFECT_BASE[mag] : 0;
    }

    private static int flyDirection16(float sx, float sy, float tx, float ty) {
        float dx = tx - sx;
        float dy = ty - sy;
        if (dx == 0) return dy < 0 ? 0 : 8;
        if (dy == 0) return dx < 0 ? 12 : 4;
        if (dx > 0 && dy < 0) return direction(dx, -dy, 4, false);
        if (dx > 0) return direction(dx, dy, 4, true);
        if (dy > 0) return direction(-dx, dy, 12, true);
        return direction(-dx, -dy, 12, false);
    }

    private static int direction(float horizontal, float vertical, int base, boolean down) {
        int result = base;
        if (vertical > horizontal / 4f) result += down ? 1 : -1;
        if (vertical > horizontal / 1.9f) result += down ? 1 : -1;
        if (vertical > horizontal * 1.4f) result += down ? 1 : -1;
        if (vertical > horizontal * 4f) result += down ? 1 : -1;
        return (result + 16) & 15;
    }
}
