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

    private static final class Family {
        final ActionInfo stand, walk, attack, struck, die, death;
        Family(ActionInfo stand, ActionInfo walk, ActionInfo attack,
               ActionInfo struck, ActionInfo die, ActionInfo death) {
            this.stand = stand; this.walk = walk; this.attack = attack;
            this.struck = struck; this.die = die; this.death = death;
        }
        ActionInfo action(Action action) {
            switch (action) {
                case STAND: return stand;
                case WALK: return walk;
                case ATTACK: return attack;
                case STRUCK: return struck;
                case DIE: return die;
                case DEATH: return death;
                default: return null;
            }
        }
    }

    private static final Family MA9 = new Family(
            new ActionInfo(0, 1, 7, 200), new ActionInfo(64, 6, 2, 120),
            new ActionInfo(64, 6, 2, 150), new ActionInfo(64, 6, 2, 100),
            new ActionInfo(0, 1, 7, 140), new ActionInfo(0, 1, 7, 0));
    private static final Family MA10 = new Family(
            new ActionInfo(0, 4, 4, 200), new ActionInfo(64, 6, 2, 120),
            new ActionInfo(128, 4, 4, 150), new ActionInfo(192, 2, 0, 100),
            new ActionInfo(208, 4, 4, 140), new ActionInfo(272, 1, 0, 0));
    private static final Family MA11 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(80, 6, 4, 120),
            new ActionInfo(160, 6, 4, 100), new ActionInfo(240, 2, 0, 100),
            new ActionInfo(260, 10, 0, 140), new ActionInfo(340, 1, 0, 0));
    private static final Family MA12 = new Family(
            new ActionInfo(0, 4, 4, 200), new ActionInfo(64, 6, 2, 120),
            new ActionInfo(128, 6, 2, 150), new ActionInfo(192, 2, 0, 150),
            new ActionInfo(208, 4, 4, 160), new ActionInfo(272, 1, 0, 0));
    private static final Family MA14 = new Family(MA14_STAND, MA14_WALK, MA14_ATTACK,
            MA14_STRUCK, MA14_DIE, MA14_DEATH);
    private static final Family MA15 = new Family(
            MA14_STAND, MA14_WALK, MA14_ATTACK, MA14_STRUCK, MA14_DIE,
            new ActionInfo(1, 1, 0, 100));
    private static final Family MA16 = new Family(
            MA14_STAND, MA14_WALK, new ActionInfo(160, 6, 4, 160), MA14_STRUCK,
            new ActionInfo(260, 4, 6, 160), new ActionInfo(0, 1, 0, 160));
    private static final Family MA17 = new Family(
            new ActionInfo(0, 4, 6, 60), MA14_WALK, MA14_ATTACK, MA14_STRUCK,
            new ActionInfo(260, 10, 0, 100), new ActionInfo(340, 1, 0, 140));
    private static final Family MA19 = new Family(
            MA14_STAND, MA14_WALK, MA14_ATTACK, MA14_STRUCK,
            new ActionInfo(260, 10, 0, 140), new ActionInfo(340, 1, 0, 140));
    private static final Family MA20 = new Family(
            MA14_STAND, MA14_WALK, new ActionInfo(160, 6, 4, 120), MA14_STRUCK,
            new ActionInfo(260, 10, 0, 100), new ActionInfo(340, 10, 0, 170));
    private static final Family MA23 = new Family(
            new ActionInfo(20, 4, 6, 200), new ActionInfo(100, 6, 4, 160),
            new ActionInfo(180, 6, 4, 100), new ActionInfo(260, 2, 0, 100),
            new ActionInfo(280, 10, 0, 160), new ActionInfo(0, 20, 0, 100));
    private static final Family MA24 = new Family(
            MA14_STAND, MA14_WALK, MA14_ATTACK, new ActionInfo(320, 2, 0, 100),
            new ActionInfo(340, 10, 0, 140), new ActionInfo(420, 1, 0, 140));
    private static final Family MA25 = new Family(
            MA14_STAND, new ActionInfo(70, 10, 0, 200), new ActionInfo(20, 6, 4, 120),
            new ActionInfo(50, 2, 0, 100), new ActionInfo(60, 10, 0, 200),
            new ActionInfo(80, 10, 0, 200));

    // Additional Delphi MA21-MA47 layouts ported from pyq0109/mirgo cmd/client/actor.go.
    // Zero-frame actions are intentionally unavailable rather than guessed.
    private static final ActionInfo NONE = new ActionInfo(0, 0, 0, 0);
    private static final Family MA21 = new Family(
            new ActionInfo(0, 4, 6, 200), NONE, new ActionInfo(10, 6, 4, 120),
            new ActionInfo(20, 2, 0, 100), new ActionInfo(30, 10, 0, 160), NONE);
    private static final Family MA22 = new Family(
            new ActionInfo(80, 4, 6, 200), new ActionInfo(160, 6, 4, 160),
            new ActionInfo(240, 6, 4, 100), new ActionInfo(320, 2, 0, 100),
            new ActionInfo(340, 10, 0, 160), new ActionInfo(0, 6, 4, 170));
    private static final Family MA26 = new Family(
            new ActionInfo(0, 1, 7, 200), NONE, new ActionInfo(56, 6, 2, 500),
            new ActionInfo(0, 4, 4, 100), new ActionInfo(24, 10, 0, 120), NONE);
    private static final Family MA27 = new Family(
            new ActionInfo(0, 1, 7, 200), NONE, NONE, NONE,
            new ActionInfo(0, 10, 0, 120), NONE);
    private static final Family MA28 = new Family(
            new ActionInfo(80, 4, 6, 200), new ActionInfo(160, 6, 4, 160),
            new ActionInfo(0, 6, 4, 100), new ActionInfo(240, 2, 0, 100),
            new ActionInfo(260, 10, 0, 120), new ActionInfo(0, 10, 0, 100));
    private static final Family MA29 = new Family(
            new ActionInfo(80, 4, 6, 200), new ActionInfo(160, 6, 4, 160),
            new ActionInfo(240, 6, 4, 100), new ActionInfo(320, 2, 0, 100),
            new ActionInfo(340, 10, 0, 120), new ActionInfo(0, 10, 0, 100));
    private static final Family MA30 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(0, 10, 0, 200),
            new ActionInfo(10, 6, 4, 120), new ActionInfo(20, 2, 0, 100),
            new ActionInfo(30, 20, 0, 150), new ActionInfo(0, 10, 0, 200));
    private static final Family MA31 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(0, 10, 0, 200),
            new ActionInfo(10, 6, 4, 120), new ActionInfo(0, 2, 8, 100),
            new ActionInfo(20, 10, 0, 200), new ActionInfo(0, 10, 0, 200));
    private static final Family MA32 = new Family(
            new ActionInfo(0, 1, 9, 200), new ActionInfo(0, 6, 4, 200),
            new ActionInfo(0, 6, 4, 120), new ActionInfo(0, 2, 8, 100),
            new ActionInfo(80, 10, 0, 80), new ActionInfo(80, 10, 0, 200));
    private static final Family MA33 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(80, 6, 4, 200),
            new ActionInfo(160, 6, 4, 120), new ActionInfo(240, 2, 0, 100),
            new ActionInfo(260, 10, 0, 200), new ActionInfo(260, 10, 0, 200));
    private static final Family MA34 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(80, 6, 4, 200),
            new ActionInfo(160, 6, 4, 120), new ActionInfo(400, 2, 0, 100),
            new ActionInfo(420, 20, 0, 200), new ActionInfo(420, 20, 0, 200));
    private static final Family MA35 = new Family(
            new ActionInfo(0, 4, 6, 200), NONE, new ActionInfo(30, 10, 0, 150),
            new ActionInfo(0, 1, 9, 0), NONE, NONE);
    private static final Family MA36 = new Family(
            new ActionInfo(0, 4, 6, 200), NONE, new ActionInfo(30, 20, 0, 150),
            new ActionInfo(0, 1, 9, 0), NONE, NONE);
    private static final Family MA37 = new Family(
            new ActionInfo(30, 4, 6, 200), NONE, new ActionInfo(30, 4, 6, 150),
            new ActionInfo(0, 1, 9, 0), NONE, NONE);
    private static final Family MA38 = new Family(
            new ActionInfo(0, 4, 6, 200), NONE, new ActionInfo(80, 6, 4, 150),
            NONE, NONE, NONE);
    private static final Family MA39 = new Family(
            new ActionInfo(0, 4, 6, 300), NONE, new ActionInfo(10, 6, 4, 150),
            new ActionInfo(20, 2, 0, 150), new ActionInfo(30, 10, 0, 80), NONE);
    private static final Family MA40 = new Family(
            new ActionInfo(0, 4, 6, 250), new ActionInfo(80, 6, 4, 210),
            new ActionInfo(160, 6, 4, 110), new ActionInfo(240, 2, 0, 120),
            new ActionInfo(260, 20, 0, 130), new ActionInfo(260, 20, 0, 130));
    private static final Family MA41 = new Family(
            new ActionInfo(0, 4, 6, 200), NONE, NONE, NONE, NONE, NONE);
    private static final Family MA42 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(10, 8, 2, 160),
            NONE, NONE, new ActionInfo(30, 10, 0, 120), new ActionInfo(30, 10, 0, 150));
    private static final Family MA43 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(80, 6, 4, 160),
            new ActionInfo(160, 6, 4, 160), new ActionInfo(240, 2, 0, 150),
            new ActionInfo(260, 10, 0, 120), new ActionInfo(340, 10, 0, 100));
    private static final Family MA44 = new Family(
            new ActionInfo(0, 10, 0, 300), new ActionInfo(10, 6, 4, 150),
            new ActionInfo(20, 6, 4, 150), new ActionInfo(40, 2, 8, 150),
            new ActionInfo(30, 6, 4, 150), NONE);
    private static final Family MA45 = new Family(
            new ActionInfo(0, 10, 0, 300), new ActionInfo(0, 10, 0, 300),
            new ActionInfo(10, 10, 0, 300), new ActionInfo(0, 1, 9, 300),
            new ActionInfo(0, 1, 9, 300), new ActionInfo(0, 1, 9, 300));
    private static final Family MA46 = new Family(
            new ActionInfo(0, 20, 0, 100), NONE, NONE, NONE, NONE, NONE);
    private static final Family MA47 = new Family(
            new ActionInfo(0, 4, 6, 200), new ActionInfo(80, 6, 4, 200),
            new ActionInfo(160, 6, 4, 120), new ActionInfo(240, 2, 0, 100),
            new ActionInfo(524, 6, 0, 200), new ActionInfo(524, 6, 0, 200));

    private Mir2MonsterSpriteResolver() { }

    /** Returns a WZL/WZX library/frame for a supported race and appearance. */
    public static FrameRef resolve(int race, int appearance, int direction, Action action, int animationFrame) {
        if (race < 0 || appearance < 0 || direction < 0 || direction > 7
                || action == null || animationFrame < 0) return null;

        ActionInfo info = actionInfo(race, appearance, action);
        if (info == null || info.frames <= 0 || animationFrame >= info.frames) return null;

        int libraryNumber = appearance / 10;
        int offset = appearanceOffset(appearance);
        if (offset < 0 || libraryNumber > 27) return null;
        // ResourceManager.Mon is zero-based, while disk libraries are named Mon1..Mon28.
        String library = "Mon" + (libraryNumber + 1) + ".wzl";
        return new FrameRef(library, offset + info.frame(direction, animationFrame));
    }

    public static int frameCount(int race, Action action) {
        return frameCount(race, 0, action);
    }

    /** Appearance-aware frame count for races whose Delphi action family varies by appearance. */
    public static int frameCount(int race, int appearance, Action action) {
        if (action == null) return 0;
        ActionInfo info = actionInfo(race, appearance, action);
        return info == null ? 0 : info.frames;
    }

    private static Family familyForRace(int race, int appearance) {
        switch (race) {
            case 9: return MA9;
            case 10: return MA10;
            case 11: return MA11;
            case 12: case 24: return MA12;
            case 13: case 14: case 17: case 18: case 23: return MA14;
            case 15: case 22: return MA15;
            case 16: return MA16;
            case 19: case 20: case 21: case 37: case 40: case 45:
            case 52: case 53: case 64: case 65: case 66: case 67: case 68: case 69:
            case 73: case 74: case 79: return MA19;
            case 30: case 31: return MA17;
            case 32: return MA24;
            case 33: return MA25;
            case 34: case 90: return MA30;
            case 35: return MA31;
            case 36: return MA32;
            case 41: case 42: return MA20;
            case 43: return MA21;
            case 47: return MA22;
            case 48: case 49: return MA23;
            case 50:
                if (appearance == 23) return MA36;
                if (appearance == 24 || appearance == 25 || appearance == 27 || appearance == 32) return MA37;
                if (appearance >= 35 && appearance <= 41) return MA41;
                if (appearance >= 42 && appearance <= 47) return MA46;
                if ((appearance >= 48 && appearance <= 50) || appearance == 52 || appearance == 53) return MA41;
                return MA35;
            case 54: return MA28;
            case 55: return MA29;
            case 60: case 61: case 62: case 70: case 71: case 72: return MA33;
            case 63: return MA34;
            case 75: case 77: return MA39;
            case 76: return MA38;
            case 78: return MA40;
            case 80: return MA42;
            case 81: return MA43;
            case 83: return MA44;
            case 84: case 85: case 86: case 87: case 88: case 89: return MA45;
            case 98: return MA27;
            case 99: return MA26;
            default: return null;
        }
    }

    private static ActionInfo actionInfo(int race, int appearance, Action action) {
        if (action == null) return null;
        Family family = familyForRace(race, appearance);
        return family == null ? null : family.action(action);
    }

    /** Original Delphi action tick interval in milliseconds for supported race families. */
    public static int frameDurationMs(int race, Action action) {
        return frameDurationMs(race, 0, action);
    }

    /** Appearance-aware duration for races whose animation family varies by appearance. */
    public static int frameDurationMs(int race, int appearance, Action action) {
        ActionInfo info = actionInfo(race, appearance, action);
        return info == null ? 0 : info.durationMs;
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
