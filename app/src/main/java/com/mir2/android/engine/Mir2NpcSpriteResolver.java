package com.mir2.android.engine;

/**
 * Source-derived NPC frame offsets and idle animation selection.
 * Ported from pyq0109/mirgo cmd/client/actorbase.go (GetNpcOffset,
 * getRaceByPM50, calcNPCFrame). Target archive pixels still need device validation.
 */
public final class Mir2NpcSpriteResolver {
    public static final class FrameRef {
        public final String libraryPath;
        public final int frameIndex;
        public final boolean additive;
        public final float anchorOffsetX;
        public final float anchorOffsetY;
        private FrameRef(int frameIndex, boolean additive, float anchorOffsetX, float anchorOffsetY) {
            this.libraryPath = "Npc.wzl";
            this.frameIndex = frameIndex;
            this.additive = additive;
            this.anchorOffsetX = anchorOffsetX;
            this.anchorOffsetY = anchorOffsetY;
        }
    }

    private Mir2NpcSpriteResolver() { }

    public static FrameRef resolve(int appearance, int direction, int animationFrame) {
        if (appearance < 0 || direction < 0 || direction > 7 || animationFrame < 0) return null;
        int offset = appearanceOffset(appearance);
        if (offset < 0) return null;

        int start = 0;
        int frames = animationFrameCount(appearance);
        int directionStride = 10;
        boolean additive = false;
        float anchorOffsetX = 0f;
        float anchorOffsetY = 0f;
        switch (appearanceFamily(appearance)) {
            case MA37:
                start = 30;
                break;
            case MA46:
                // Delphi DrawNpcEffect uses the Npc library with additive blending and
                // appearance-specific anchor offsets; these are not ordinary body sprites.
                directionStride = 0;
                additive = true;
                switch (appearance) {
                    case 42: anchorOffsetX = 71f; anchorOffsetY = 5f; break;
                    case 43: anchorOffsetX = 71f; anchorOffsetY = 37f; break;
                    case 44: anchorOffsetX = 7f; anchorOffsetY = 12f; break;
                    case 45: anchorOffsetX = 6f; anchorOffsetY = 12f; break;
                    case 46: anchorOffsetX = 7f; anchorOffsetY = 12f; break;
                    case 47: anchorOffsetX = 8f; anchorOffsetY = 12f; break;
                    default: break;
                }
                break;
            case MA35:
            case MA36:
            case MA41:
            default:
                break;
        }
        if (animationFrame >= frames) return null;
        int frame = offset + start + (directionStride == 0 ? 0 : (direction % 3) * directionStride)
                + animationFrame;
        return new FrameRef(frame, additive, anchorOffsetX, anchorOffsetY);
    }

    public static int animationFrameCount(int appearance) {
        return appearance >= 42 && appearance <= 47 ? 20 : 4;
    }

    public static int animationFrameDurationMs(int appearance) {
        return appearance >= 42 && appearance <= 47 ? 100 : 200;
    }

    private enum Family { MA35, MA36, MA37, MA41, MA46 }

    private static Family appearanceFamily(int appearance) {
        if (appearance == 23) return Family.MA36;
        if (appearance == 24 || appearance == 25 || appearance == 27 || appearance == 32) {
            return Family.MA37;
        }
        if ((appearance >= 35 && appearance <= 41)
                || (appearance >= 48 && appearance <= 50)
                || appearance == 52 || appearance == 53) return Family.MA41;
        if (appearance >= 42 && appearance <= 47) return Family.MA46;
        return Family.MA35;
    }

    /** Delphi GetNpcOffset; returns -1 for appearance values without a defined body band. */
    static int appearanceOffset(int appearance) {
        if (appearance >= 0 && appearance <= 22) return appearance * 60;
        switch (appearance) {
            case 23: return 1380;
            case 24: case 25: return (appearance - 24) * 60 + 1470;
            case 26: case 28: case 29: case 30: case 31:
            case 33: case 34: case 35: case 36: case 37: case 38: case 39: case 40: case 41:
                return (appearance - 26) * 60 + 1620;
            case 27: case 32: return (appearance - 26) * 60 + 1590;
            case 42: case 43: return 2580;
            case 44: case 45: case 46: case 47: return 2640;
            case 48: case 49: case 50: return (appearance - 48) * 60 + 2700;
            case 51: return 2880;
            case 52: return 2960;
            case 53: return 3020;
            case 58: return 3270;
            case 59: return 3290;
            case 60: return 3330;
            case 61: case 62: case 63: case 64: return 3350;
            case 65: return 3430;
            case 66: return 3450;
            case 67: return 3500;
            case 68: return 3570;
            case 75: return 3730;
            case 76: return 3810;
            case 81: return 4070;
            case 82: return 4110;
            case 83: return 4150;
            default:
                if (appearance >= 54 && appearance <= 57) return (appearance - 54) * 60 + 3070;
                if (appearance >= 69 && appearance <= 74) return (appearance - 69) * 20 + 3610;
                if (appearance >= 77 && appearance <= 80) return (appearance - 77) * 20 + 3850;
                return -1;
        }
    }
}
