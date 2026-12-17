package com.mir2.android.engine;

import org.junit.Test;

import static org.junit.Assert.*;

public class Mir2MonsterSpriteResolverTest {
    @Test public void resolvesOriginalStrawmanLibraryAndAppearanceOffset() {
        Mir2MonsterSpriteResolver.FrameRef stand = Mir2MonsterSpriteResolver.resolve(
                18, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 0);
        assertNotNull(stand);
        assertEquals("Mon3.wzl", stand.libraryPath);
        assertEquals(2520, stand.frameIndex);
    }

    @Test public void usesMon1BasedResourceNamesForEveryVerifiedMA14Race() {
        for (int race : new int[]{13, 14, 17, 18, 23}) {
            Mir2MonsterSpriteResolver.FrameRef frame = Mir2MonsterSpriteResolver.resolve(
                    race, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 0);
            assertNotNull(frame);
            assertEquals("Mon3.wzl", frame.libraryPath);
            assertEquals(2520, frame.frameIndex);
        }
    }

    @Test public void resolvesOriginalDirectionAndWalkFrameStride() {
        Mir2MonsterSpriteResolver.FrameRef walk = Mir2MonsterSpriteResolver.resolve(
                18, 27, 3, Mir2MonsterSpriteResolver.Action.WALK, 2);
        assertNotNull(walk);
        assertEquals(2520 + 80 + 3 * 10 + 2, walk.frameIndex);
    }

    @Test public void usesOriginalMA14ActionTickIntervals() {
        assertEquals(200, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.STAND));
        assertEquals(160, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.WALK));
        assertEquals(100, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.ATTACK));
        assertEquals(100, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.STRUCK));
        assertEquals(120, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.DIE));
        assertEquals(100, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(0, Mir2MonsterSpriteResolver.frameDurationMs(0, Mir2MonsterSpriteResolver.Action.STAND));
    }

    @Test public void resolvesAdditionalMa19AndMa20RaceFamilies() {
        Mir2MonsterSpriteResolver.FrameRef deerStand = Mir2MonsterSpriteResolver.resolve(
                52, 0, 0, Mir2MonsterSpriteResolver.Action.STAND, 0);
        assertNotNull(deerStand);
        assertEquals("Mon1.wzl", deerStand.libraryPath);
        assertEquals(0, deerStand.frameIndex);

        Mir2MonsterSpriteResolver.FrameRef deerDeath = Mir2MonsterSpriteResolver.resolve(
                52, 0, 7, Mir2MonsterSpriteResolver.Action.DEATH, 0);
        assertNotNull(deerDeath);
        assertEquals(347, deerDeath.frameIndex); // MA19 death has one frame per direction.

        Mir2MonsterSpriteResolver.FrameRef race41Death = Mir2MonsterSpriteResolver.resolve(
                41, 0, 7, Mir2MonsterSpriteResolver.Action.DEATH, 0);
        assertNotNull(race41Death);
        assertEquals(410, race41Death.frameIndex); // MA20 death has ten frames per direction.
        assertEquals(140, Mir2MonsterSpriteResolver.frameDurationMs(
                52, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(120, Mir2MonsterSpriteResolver.frameDurationMs(
                41, Mir2MonsterSpriteResolver.Action.ATTACK));
    }

    @Test public void exposesVerifiedActionFrameCounts() {
        assertEquals(4, Mir2MonsterSpriteResolver.frameCount(
                18, Mir2MonsterSpriteResolver.Action.STAND));
        assertEquals(2, Mir2MonsterSpriteResolver.frameCount(
                18, Mir2MonsterSpriteResolver.Action.STRUCK));
        assertEquals(1, Mir2MonsterSpriteResolver.frameCount(
                52, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(10, Mir2MonsterSpriteResolver.frameCount(
                41, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(4, Mir2MonsterSpriteResolver.frameCount(
                11, Mir2MonsterSpriteResolver.Action.STAND));
    }

    @Test public void resolvesAdditionalOriginalMonsterActionFamilies() {
        assertFrame(9, Mir2MonsterSpriteResolver.Action.STAND, 0, 0, 2520);
        assertFrame(10, Mir2MonsterSpriteResolver.Action.WALK, 2, 3, 2603);
        assertFrame(11, Mir2MonsterSpriteResolver.Action.DIE, 3, 9, 2819);
        assertFrame(12, Mir2MonsterSpriteResolver.Action.ATTACK, 1, 5, 2661);
        assertFrame(15, Mir2MonsterSpriteResolver.Action.DEATH, 4, 0, 2525);
        assertFrame(16, Mir2MonsterSpriteResolver.Action.DIE, 2, 3, 2803);
        assertFrame(30, Mir2MonsterSpriteResolver.Action.STAND, 3, 2, 2552);
        assertFrame(48, Mir2MonsterSpriteResolver.Action.STAND, 0, 1, 2541);
        assertFrame(32, Mir2MonsterSpriteResolver.Action.STRUCK, 1, 1, 2843);
        assertFrame(33, Mir2MonsterSpriteResolver.Action.DEATH, 2, 4, 2624);

        assertEquals(120, Mir2MonsterSpriteResolver.frameDurationMs(
                10, Mir2MonsterSpriteResolver.Action.WALK));
        assertEquals(160, Mir2MonsterSpriteResolver.frameDurationMs(
                16, Mir2MonsterSpriteResolver.Action.ATTACK));
        assertEquals(60, Mir2MonsterSpriteResolver.frameDurationMs(
                30, Mir2MonsterSpriteResolver.Action.STAND));
        assertEquals(160, Mir2MonsterSpriteResolver.frameDurationMs(
                48, Mir2MonsterSpriteResolver.Action.DIE));
    }

    @Test public void resolvesExtendedOriginalMonsterActionFamilies() {
        assertFrame(43, Mir2MonsterSpriteResolver.Action.ATTACK, 2, 3, 2553);
        assertFrame(47, Mir2MonsterSpriteResolver.Action.STAND, 0, 0, 2600);
        assertFrame(54, Mir2MonsterSpriteResolver.Action.ATTACK, 1, 2, 2532);
        assertFrame(55, Mir2MonsterSpriteResolver.Action.DEATH, 0, 9, 2529);
        assertFrame(60, Mir2MonsterSpriteResolver.Action.DEATH, 0, 9, 2789);
        assertFrame(63, Mir2MonsterSpriteResolver.Action.STRUCK, 0, 1, 2921);
        assertFrame(75, Mir2MonsterSpriteResolver.Action.DIE, 0, 5, 2555);
        assertFrame(76, Mir2MonsterSpriteResolver.Action.ATTACK, 3, 2, 2632);
        assertFrame(78, Mir2MonsterSpriteResolver.Action.STRUCK, 7, 1, 2775);
        assertFrame(80, Mir2MonsterSpriteResolver.Action.WALK, 4, 7, 2577);
        assertFrame(81, Mir2MonsterSpriteResolver.Action.DEATH, 0, 9, 2869);
        assertFrame(83, Mir2MonsterSpriteResolver.Action.STAND, 7, 9, 2599);
        assertFrame(84, Mir2MonsterSpriteResolver.Action.DEATH, 7, 0, 2590);
        assertFrame(98, Mir2MonsterSpriteResolver.Action.DIE, 0, 9, 2529);
        assertFrame(99, Mir2MonsterSpriteResolver.Action.ATTACK, 3, 5, 2605);
    }

    @Test public void selectsRace50AnimationFamilyFromItsAppearance() {
        Mir2MonsterSpriteResolver.FrameRef ma36 = Mir2MonsterSpriteResolver.resolve(
                50, 23, 0, Mir2MonsterSpriteResolver.Action.ATTACK, 19);
        assertNotNull(ma36);
        assertEquals("Mon3.wzl", ma36.libraryPath);
        assertEquals(1129, ma36.frameIndex);
        assertEquals(150, Mir2MonsterSpriteResolver.frameDurationMs(
                50, 23, Mir2MonsterSpriteResolver.Action.ATTACK));
        assertEquals(20, Mir2MonsterSpriteResolver.frameCount(
                50, 23, Mir2MonsterSpriteResolver.Action.ATTACK));


        Mir2MonsterSpriteResolver.FrameRef ma46 = Mir2MonsterSpriteResolver.resolve(
                50, 42, 0, Mir2MonsterSpriteResolver.Action.STAND, 19);
        assertNotNull(ma46);
        assertEquals("Mon5.wzl", ma46.libraryPath);
        assertEquals(739, ma46.frameIndex);
        assertEquals(100, Mir2MonsterSpriteResolver.frameDurationMs(
                50, 42, Mir2MonsterSpriteResolver.Action.STAND));
        assertEquals(20, Mir2MonsterSpriteResolver.frameCount(
                50, 42, Mir2MonsterSpriteResolver.Action.STAND));


        Mir2MonsterSpriteResolver.FrameRef ma41 = Mir2MonsterSpriteResolver.resolve(
                50, 35, 0, Mir2MonsterSpriteResolver.Action.STAND, 3);
        assertNotNull(ma41);
        assertEquals("Mon4.wzl", ma41.libraryPath);
        assertEquals(1803, ma41.frameIndex);
    }

    private static void assertFrame(int race, Mir2MonsterSpriteResolver.Action action,
                                    int direction, int animationFrame, int expectedIndex) {
        Mir2MonsterSpriteResolver.FrameRef frame = Mir2MonsterSpriteResolver.resolve(
                race, 27, direction, action, animationFrame);
        assertNotNull(frame);
        assertEquals("Mon3.wzl", frame.libraryPath);
        assertEquals(expectedIndex, frame.frameIndex);
    }

    @Test public void unsupportedRacesAndInvalidFramesDoNotGuessResourceIndexes() {
        assertNull(Mir2MonsterSpriteResolver.resolve(
                100, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 0));
        assertNull(Mir2MonsterSpriteResolver.resolve(
                18, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 4));
        assertNull(Mir2MonsterSpriteResolver.resolve(
                18, 27, 8, Mir2MonsterSpriteResolver.Action.STAND, 0));
    }
}
