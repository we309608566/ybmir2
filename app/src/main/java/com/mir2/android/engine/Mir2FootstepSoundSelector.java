package com.mir2.android.engine;

/** Original Delphi terrain-to-footstep sound mapping (SoundUtil/Actor.pas). */
public final class Mir2FootstepSoundSelector {
    private Mir2FootstepSoundSelector() { }

    /** Returns the first (left-walk) sound index for the MAP cell's terrain. */
    public static int baseIndex(Mir2MapFile.MapCell cell) {
        if (cell == null) throw new IllegalArgumentException("map cell is required");
        return baseIndex(cell.backImage, cell.area, cell.middleImage, cell.frontImage);
    }

    public static int baseIndex(int backImage, int area, int middleImage, int frontImage) {
        int backIndex = area * 10000 + (backImage & 0x7fff) - 1;
        int result = 1; // soil

        if (inRanges(backIndex, 330,349, 450,454, 550,554, 750,754, 950,954,
                1250,1254, 1400,1424, 1455,1474, 1500,1524, 1550,1574)) {
            result = 9; // lawn
        } else if (inRanges(backIndex, 250,254, 1005,1009, 1050,1054, 1060,1064,
                1450,1454, 1650,1654)) {
            result = 13; // rough
        } else if (inRanges(backIndex, 605,609, 650,654, 660,664, 2000,2049,
                3025,3049, 2400,2424, 4625,4649, 4675,4678)) {
            result = 5; // stone
        } else if (inRanges(backIndex, 1825,1924, 2150,2174, 3075,3099, 3325,3349, 3375,3399)) {
            result = 21; // cave
        } else if (backIndex == 3230 || backIndex == 3231 || backIndex == 3246 || backIndex == 3277
                || inRanges(backIndex, 3780,3799)) {
            result = 17; // wood
        } else if (inRanges(backIndex, 3825,4434)) {
            result = (backIndex - 3825) % 25 == 0 ? 17 : 1;
        } else if (inRanges(backIndex, 2075,2099, 2125,2149)) {
            result = 25; // room
        } else if (inRanges(backIndex, 1800,1824)) {
            result = 29; // water
        }

        if (inRanges(backIndex, 825,1349) && ((backIndex - 825) / 25) % 2 == 0) result = 5;
        if (inRanges(backIndex, 1375,1799) && ((backIndex - 1375) / 25) % 2 == 0) result = 21;
        if (backIndex == 1385 || backIndex == 1386 || backIndex == 1391 || backIndex == 1392) result = 17;

        int middleIndex = (middleImage & 0x7fff) - 1;
        if (middleIndex >= 0 && middleIndex <= 115) result = 1;
        else if (middleIndex >= 120 && middleIndex <= 124) result = 9;

        int frontIndex = (frontImage & 0x7fff) - 1;
        if (frontIndex >= 0) {
            if (inRanges(frontIndex, 221,289, 583,658, 1183,1206, 7163,7295, 7404,7414)) result = 5;
            else if (inRanges(frontIndex, 3125,3267, 3757,3948, 6030,6999)) result = 17;
            else if (inRanges(frontIndex, 3316,3589)) result = 25;
        }
        return result;
    }

    /** Selects alternating left/right walk or run index within the 4-entry terrain band. */
    public static int soundIndex(int baseIndex, boolean run, boolean leftFoot) {
        if (baseIndex < 1 || baseIndex > 29 || (baseIndex - 1) % 4 != 0) {
            throw new IllegalArgumentException("invalid terrain footstep sound base");
        }
        return baseIndex + (run ? 2 : 0) + (leftFoot ? 0 : 1);
    }

    private static boolean inRanges(int value, int... ranges) {
        for (int i = 0; i + 1 < ranges.length; i += 2) {
            if (value >= ranges[i] && value <= ranges[i + 1]) return true;
        }
        return false;
    }
}
