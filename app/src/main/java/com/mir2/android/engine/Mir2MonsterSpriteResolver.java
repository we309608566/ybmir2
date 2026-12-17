package com.mir2.android.engine;

/**
 * Original monster library/frame selection for verified common actor layouts.
 *
 * The race/action and appearance-offset rules here are ported from pyq0109/mirgo
 * cmd/client/actor.go and actorbase.go. Unknown layouts deliberately return null
 * so the scene keeps its diagnostic marker instead of guessing an image index.
 */
public final class Mir2MonsterSpriteResolver {
    public enum Action { STAND, WALK, ATTACK, STRUCK, DIE, DEATH }

    public static final class FrameRef {
        public final String libraryPath;
        public final int frameIndex;
        private FrameRef(String libraryPath, int frameIndex) {
            this.libraryPath = libraryPath;
            this.frameIndex = frameIndex;
        }
    }

    private static final class ActionInfo {
        final int start;
        final int frames;
        final int skip;
        final int durationMs;
        ActionInfo(int start, int frames, int skip, int durationMs) {
            this.start = start;
            this.frames = frames;
            this.skip = skip;
            this.durationMs = durationMs;
        }
        int frame(int direction, int animationFrame) {
            return start + direction * (frames + skip) + animationFrame;
        }
    }

    private static final ActionInfo MA14_STAND = new ActionInfo(0, 4, 6, 200);
    private static final ActionInfo MA14_WALK = new ActionInfo(80, 6, 4, 160);
    private static final ActionInfo MA14_ATTACK = new ActionInfo(160, 6, 4, 100);
    private static final ActionInfo MA14_STRUCK = new ActionInfo(240, 2, 0, 100);
    private static final ActionInfo MA14_DIE = new ActionInfo(260, 10, 0, 120);
    private static final ActionInfo MA14_DEATH = new ActionInfo(340, 10, 0, 100);

    private Mir2MonsterSpriteResolver() { }

    /** Returns a WZL/WZX library/frame for a supported race and appearance. */
    public static FrameRef resolve(int race, int appearance, int direction, Action action, int animationFrame) {
        if (race < 0 || appearance < 0 || direction < 0 || direction > 7
                || action == null || animationFrame < 0) return null;

        // Ported from pyq0109/mirgo GetRaceByPM and actor.go.
        // MA14: 13/14/17/18/23; MA19: 19/20/21/37/40/45/52/53/64-69/73/74/79;
        // MA20: 41/42. Unsupported race families deliberately retain the marker.
        boolean ma14 = race == 13 || race == 14 || race == 17 || race == 18 || race == 23;
        boolean ma19 = race == 19 || race == 20 || race == 21 || race == 37 || race == 40
                || race == 45 || race == 52 || race == 53 || (race >= 64 && race <= 69)
                || race == 73 || race == 74 || race == 79;
        boolean ma20 = race == 41 || race == 42;
        if (!ma14 && !ma19 && !ma20) return null;
        ActionInfo info;
        switch (action) {
            case STAND: info = MA14_STAND; break;
            case WALK: info = MA14_WALK; break;
            case ATTACK: info = MA14_ATTACK; break;
            case STRUCK: info = MA14_STRUCK; break;
            case DIE: info = MA14_DIE; break;
            case DEATH:
                info = ma19 ? new ActionInfo(340, 1, 0, 140) : MA14_DEATH;
                break;
            default: return null;
        }
        if (animationFrame >= info.frames) return null;

        int libraryNumber = appearance / 10;
        int offset = appearanceOffset(appearance);
        if (offset < 0 || libraryNumber > 27) return null;
        // ResourceManager.Mon is zero-based, while disk libraries are named Mon1..Mon28.
        String library = "Mon" + (libraryNumber + 1) + ".wzl";
        return new FrameRef(library, offset + info.frame(direction, animationFrame));
    }

    public static int frameCount(int race, Action action) {
        if (action == null) return 0;
        ActionInfo info = actionInfo(race, action);
        return info == null ? 0 : info.frames;
    }

    private static ActionInfo actionInfo(int race, Action action) {
        boolean ma14 = race == 13 || race == 14 || race == 17 || race == 18 || race == 23;
        boolean ma19 = race == 19 || race == 20 || race == 21 || race == 37 || race == 40
                || race == 45 || race == 52 || race == 53 || (race >= 64 && race <= 69)
                || race == 73 || race == 74 || race == 79;
        boolean ma20 = race == 41 || race == 42;
        if (!ma14 && !ma19 && !ma20) return null;
        switch (action) {
            case STAND: return MA14_STAND;
            case WALK: return MA14_WALK;
            case ATTACK: return MA14_ATTACK;
            case STRUCK: return MA14_STRUCK;
            case DIE: return MA14_DIE;
            case DEATH: return ma19 ? new ActionInfo(340, 1, 0, 140) : MA14_DEATH;
            default: return null;
        }
    }

    /** Original Delphi action tick interval in milliseconds for supported race families. */
    public static int frameDurationMs(int race, Action action) {
        if (action == null) return 0;
        boolean ma14 = race == 13 || race == 14 || race == 17 || race == 18 || race == 23;
        boolean ma19 = race == 19 || race == 20 || race == 21 || race == 37 || race == 40
                || race == 45 || race == 52 || race == 53 || (race >= 64 && race <= 69)
                || race == 73 || race == 74 || race == 79;
        boolean ma20 = race == 41 || race == 42;
        if (!ma14 && !ma19 && !ma20) return 0;
        switch (action) {
            case STAND: return 200;
            case WALK: return 160;
            case ATTACK: return ma20 ? 120 : 100;
            case STRUCK: return 100;
            case DIE: return ma19 ? 140 : ma20 ? 100 : 120;
            case DEATH: return ma19 ? 140 : ma20 ? 170 : 100;
            default: return 0;
        }
    }

    /** Legacy actor appearance offsets; appearance 27 is the original straw-man set. */
    static int appearanceOffset(int appearance) {
        int race = appearance / 10;
        int position = appearance % 10;
        switch (race) {
            case 0: return position * 280;
            case 1: return position * 230;
            case 2: case 3: case 7: case 8: case 9: case 10: case 11: case 12:
                return position * 360;
            case 4: return position == 1 ? 600 : position * 360;
            case 5: return position * 430;
            case 6: return position * 440;
            case 13:
                if (position == 0) return 0;
                if (position == 1) return 360;
                if (position == 2) return 440;
                if (position == 3) return 550;
                return position * 360;
            case 14: case 15: case 16: return position * 360;
            case 17: return position == 2 ? 920 : position * 350;
            case 18: return position == 0 ? 0 : position == 1 ? 520 : position == 2 ? 950 : -1;
            case 19: return tableOffset(position, 0, 370, 810, 1250, 1630, 2010, 2390);
            case 20: return tableOffset(position, 0, 360, 720, 1080, 1440, 1800, 2350, 3060);
            case 21: return tableOffset(position, 0, 460, 820, 1180, 1540, 1900, 2440, 2570, 2700);
            case 22: return tableOffset(position, 0, 430, 1290, 1810);
            case 23: return tableOffset(position, 0, 440, 820, 1360, 1420, 1450, 1560, 1670, 2270, 2700);
            case 24: return tableOffset(position, 0, 350, 700, 1050, 1650, 3100, 3450, 3880, 4230, 4580);
            case 25: return tableOffset(position, 0, 350, 700, 1050, 1400, 1750, 2180, 2530, 3000, 3810);
            case 26: return tableOffset(position, 0, 370, 720, 1080, 1430, 1780, 2290, 2720, 3150, 4000);
            case 27: return tableOffset(position, 0, 350, 700, 1210, 1720, 2170, 2250, 2720);
            default: return -1;
        }
    }

    private static int tableOffset(int position, int... offsets) {
        return position < offsets.length ? offsets[position] : -1;
    }
}
