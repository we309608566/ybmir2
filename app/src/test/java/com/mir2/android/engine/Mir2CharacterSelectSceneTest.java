package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Arrays;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2CharacterSelectSceneTest {
    private static Mir2MapScene.FrameProvider frames() throws Exception {
        Path root = Files.createTempDirectory("mir2-character-scene");
        byte[] wzl = new byte[83];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, 1);
        image.position(64);
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) 4).putShort((short) -3);
        image.putInt(3).put(new byte[]{3, 2, 1});
        Files.write(root.resolve("one.wzl"), wzl);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(1).putInt(64);
        Files.write(root.resolve("one.wzx"), index.array());
        WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("one.wzl").toFile(),
                root.resolve("one.wzx").toFile());
        return (name, frameIndex) -> library.readFrame(0);
    }

    @Test public void drawsOriginalCharacterSelectBackgroundAndCharacterSprite() throws Exception {
        Mir2MockLoginSession.CharacterInfo hero = new Mir2MockLoginSession.CharacterInfo(
                "c1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(frames(), "本地模拟区",
                Collections.singletonList(hero));
        assertEquals(6, scene.buildCommands().size());
    }

    @Test public void selectedCharacterUsesSixteenFrameIdleLoopAtThreeHundredMs() throws Exception {
        Mir2MockLoginSession.CharacterInfo hero = new Mir2MockLoginSession.CharacterInfo(
                "c1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(frames(), "一区",
                Collections.singletonList(hero));
        assertEquals(0, scene.selectedAnimationFrame());
        scene.advanceAnimation(299);
        assertEquals(0, scene.selectedAnimationFrame());
        scene.advanceAnimation(1);
        assertEquals(1, scene.selectedAnimationFrame());
        scene.advanceAnimation(15L * 300L);
        assertEquals(0, scene.selectedAnimationFrame());
        scene.advanceAnimation(300);
        assertEquals(1, scene.selectedAnimationFrame());
    }

    @Test public void switchingCharactersRunsOriginalFreezeAndUnfreezeFrames() throws Exception {
        Mir2MapScene.FrameProvider base = frames();
        List<Integer> requested = new ArrayList<>();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY.equals(library)) requested.add(index);
            return base.readFrame(library, index);
        };
        Mir2MockLoginSession.CharacterInfo warrior = new Mir2MockLoginSession.CharacterInfo(
                "c1", "Warrior", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2MockLoginSession.CharacterInfo mage = new Mir2MockLoginSession.CharacterInfo(
                "c2", "Mage", Mir2MockLoginSession.Job.MAGE, Mir2MockLoginSession.Gender.FEMALE);
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording, "一区",
                java.util.Arrays.asList(warrior, mage));
        scene.buildCommands();
        assertTrue(requested.contains(40));
        assertTrue(requested.contains(220));
        requested.clear();

        assertTrue(scene.select(1));
        scene.advanceAnimation(50);
        scene.buildCommands();
        assertTrue("previous selected slot must play the freeze transition", requested.contains(71));
        assertTrue("new selected slot must play the unfreeze transition", requested.contains(221));
        assertTrue("selection must draw the original additive effect sequence", requested.contains(5));
        requested.clear();

        scene.advanceAnimation(600);
        scene.buildCommands();
        assertTrue("previous slot must settle on frozen frame 60", requested.contains(60));
        assertTrue("new slot must settle on its standing frame", requested.contains(200));
    }

    @Test public void supportsCreateSelectAndDeleteCharacter() throws Exception {
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(frames(), "本地模拟区",
                Collections.emptyList());
        scene.beginCreate();
        scene.setCreateName("新角色");
        scene.setCreateJob(Mir2MockLoginSession.Job.MAGE);
        scene.setCreateGender(Mir2MockLoginSession.Gender.FEMALE);
        assertTrue("create overlay should retain its background, panel, selection, name and preview commands",
                scene.buildCommands().size() >= 7);
        Mir2MockLoginSession.CharacterInfo created = scene.confirmCreate();
        assertEquals("新角色", created.name);
        assertEquals(0, scene.selectedIndex());
        assertTrue(scene.deleteSelected());
        assertEquals(0, scene.characters().size());
        assertEquals(-1, scene.selectedIndex());
    }

    @Test public void confirmingSecondCharacterFreezesOldSlotAndUnfreezesNewSlot() throws Exception {
        Mir2MapScene.FrameProvider base = frames();
        List<Integer> requested = new ArrayList<>();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY.equals(library)) requested.add(index);
            return base.readFrame(library, index);
        };
        Mir2MockLoginSession.CharacterInfo hero = new Mir2MockLoginSession.CharacterInfo(
                "c1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording, "一区",
                Collections.singletonList(hero));
        scene.beginCreate();
        scene.setCreateName("Second");
        scene.confirmCreate();
        assertEquals(1, scene.selectedIndex());
        scene.advanceAnimation(50);
        scene.buildCommands();
        assertTrue(requested.contains(71));
        assertTrue(requested.contains(61));
    }

    @Test public void createCharacterPreviewAdvancesEveryThreeHundredMilliseconds() throws Exception {
        Mir2MapScene.FrameProvider base = frames();
        List<Integer> previewFrames = new ArrayList<>();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY.equals(library)) previewFrames.add(index);
            return base.readFrame(library, index);
        };
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording,
                "一区", Collections.emptyList());
        scene.beginCreate();
        scene.advanceAnimation(299);
        assertEquals(0, scene.createPreviewFrame());
        scene.advanceAnimation(1);
        assertEquals(1, scene.createPreviewFrame());
        scene.buildCommands();
        assertTrue(previewFrames.contains(41));
        scene.cancelCreate();
        scene.beginCreate();
        assertEquals(0, scene.createPreviewFrame());
    }

    @Test public void pressedCharacterSelectButtonRequestsItsOriginalDownFrame() throws Exception {
        Mir2MapScene.FrameProvider base = frames();
        List<Integer> requested = new ArrayList<>();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.UI_LIBRARY.equals(library)) requested.add(index);
            return base.readFrame(library, index);
        };
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording,
                "一区", Collections.emptyList());
        Mir2CharacterSelectScene.Action[] actions = {
                Mir2CharacterSelectScene.Action.SELECT_FIRST,
                Mir2CharacterSelectScene.Action.SELECT_SECOND,
                Mir2CharacterSelectScene.Action.START,
                Mir2CharacterSelectScene.Action.CREATE,
                Mir2CharacterSelectScene.Action.DELETE,
                Mir2CharacterSelectScene.Action.EXIT
        };
        int[] framesExpected = {
                Mir2OriginalUiManifest.SELECT_FIRST_FRAME,
                Mir2OriginalUiManifest.SELECT_SECOND_FRAME,
                Mir2OriginalUiManifest.SELECT_START_FRAME,
                Mir2OriginalUiManifest.SELECT_CREATE_FRAME,
                Mir2OriginalUiManifest.SELECT_DELETE_FRAME,
                Mir2OriginalUiManifest.SELECT_EXIT_FRAME
        };
        for (int i = 0; i < actions.length; i++) {
            scene.setPressedAction(actions[i]);
            scene.buildCommands();
            assertTrue("missing pressed frame " + framesExpected[i], requested.contains(framesExpected[i]));
        }
    }

    @Test public void createPanelRequestsOriginalJobAndGenderFrames() throws Exception {
        Mir2MapScene.FrameProvider base = frames();
        List<Integer> requested = new ArrayList<>();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.UI_LIBRARY.equals(library)) requested.add(index);
            return base.readFrame(library, index);
        };
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording,
                "一区", Collections.emptyList());
        scene.beginCreate();
        scene.setCreateJob(Mir2MockLoginSession.Job.MAGE);
        scene.setCreateGender(Mir2MockLoginSession.Gender.FEMALE);
        scene.buildCommands();
        assertTrue(requested.contains(Mir2CharacterSelectScene.CREATE_PANEL_FRAME));
        // The unselected grey icons are baked into panel frame 73.
        // Only the selected class/gender highlight is drawn in the idle state.
        assertFalse(requested.contains(Mir2OriginalUiManifest.CREATE_WARRIOR_FRAME));
        assertFalse(requested.contains(Mir2OriginalUiManifest.CREATE_MAGE_FRAME));
        assertFalse(requested.contains(Mir2OriginalUiManifest.CREATE_TAOIST_FRAME));
        assertFalse(requested.contains(Mir2OriginalUiManifest.CREATE_MALE_FRAME));
        assertFalse(requested.contains(Mir2OriginalUiManifest.CREATE_FEMALE_FRAME));
        assertTrue(requested.contains(Mir2OriginalUiManifest.CREATE_MAGE_HIGHLIGHT_FRAME));
        assertTrue(requested.contains(Mir2OriginalUiManifest.CREATE_FEMALE_HIGHLIGHT_FRAME));
        assertTrue(requested.contains(Mir2OriginalUiManifest.CREATE_AGREE_FRAME));
    }

    @Test public void createPreviewUsesOriginalClassIdButPanelKeepsVisualButtonOrder() throws Exception {
        Mir2MapScene.FrameProvider base = frames();
        List<Integer> spriteFrames = new ArrayList<>();
        List<Integer> uiFrames = new ArrayList<>();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY.equals(library)) spriteFrames.add(index);
            if (Mir2OriginalUiManifest.UI_LIBRARY.equals(library)) uiFrames.add(index);
            return base.readFrame(library, index);
        };
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording,
                "一区", Collections.emptyList());
        scene.beginCreate();
        scene.setCreateJob(Mir2MockLoginSession.Job.MAGE);
        scene.setCreateGender(Mir2MockLoginSession.Gender.FEMALE);
        scene.buildCommands();
        assertTrue(spriteFrames.contains(200)); // 40 + class(1)*40 + female(1)*120
        assertTrue(uiFrames.contains(Mir2OriginalUiManifest.CREATE_MAGE_HIGHLIGHT_FRAME));

        spriteFrames.clear();
        uiFrames.clear();
        scene.setCreateJob(Mir2MockLoginSession.Job.TAOIST);
        scene.buildCommands();
        assertTrue(spriteFrames.contains(240)); // 40 + class(2)*40 + female(1)*120
        assertTrue(uiFrames.contains(Mir2OriginalUiManifest.CREATE_TAOIST_HIGHLIGHT_FRAME));
    }

    @Test public void createJobAndGenderControlsUseTheirOriginalDownFrames() throws Exception {
        Mir2MapScene.FrameProvider base = frames();
        List<Integer> requested = new ArrayList<>();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.UI_LIBRARY.equals(library)) requested.add(index);
            return base.readFrame(library, index);
        };
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording,
                "一区", Collections.emptyList());
        scene.beginCreate();
        scene.setPressedAction(Mir2CharacterSelectScene.Action.JOB_MAGE);
        scene.buildCommands();
        assertTrue(requested.contains(Mir2OriginalUiManifest.CREATE_MAGE_FRAME));
        requested.clear();
        scene.setPressedAction(Mir2CharacterSelectScene.Action.GENDER_FEMALE);
        scene.buildCommands();
        assertTrue(requested.contains(Mir2OriginalUiManifest.CREATE_FEMALE_FRAME));
    }

    @Test public void deleteRequiresOriginalYesNoConfirmationBeforeRemovingCharacter() throws Exception {
        Mir2MockLoginSession.CharacterInfo hero = new Mir2MockLoginSession.CharacterInfo(
                "c1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        List<Integer> pressedFrames = new ArrayList<>();
        Mir2MapScene.FrameProvider base = frames();
        Mir2MapScene.FrameProvider recording = (library, index) -> {
            if (Mir2OriginalUiManifest.UI_LIBRARY.equals(library)) pressedFrames.add(index);
            return base.readFrame(library, index);
        };
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(recording, "一区",
                Collections.singletonList(hero));
        assertTrue(scene.requestDelete());
        assertEquals(12, scene.buildCommands().size());
        pressedFrames.clear();
        // The panel remains visually centered; the child button's own
        // (+4,-3) WZL offset shifts both its visible pixels and hit rectangle.
        assertEquals(Mir2CharacterSelectScene.Action.NONE,
                scene.hitAction(504f * 0.8f, 426f * 0.8f));
        assertEquals(Mir2CharacterSelectScene.Action.DELETE_CONFIRM,
                scene.hitAction(508f * 0.8f, 423f * 0.8f));
        assertEquals(Mir2CharacterSelectScene.Action.DELETE_NO,
                scene.hitAction(618f * 0.8f, 423f * 0.8f));
        assertEquals(Mir2CharacterSelectScene.Action.DELETE_CANCEL,
                scene.hitAction(728f * 0.8f, 423f * 0.8f));
        scene.setPressedAction(Mir2CharacterSelectScene.Action.DELETE_CONFIRM);
        scene.buildCommands();
        assertTrue(pressedFrames.contains(364));
        pressedFrames.clear();
        scene.setPressedAction(Mir2CharacterSelectScene.Action.DELETE_NO);
        scene.buildCommands();
        assertTrue(pressedFrames.contains(368));
        pressedFrames.clear();
        scene.setPressedAction(Mir2CharacterSelectScene.Action.DELETE_CANCEL);
        scene.buildCommands();
        assertTrue(pressedFrames.contains(366));
        assertTrue(scene.confirmDelete());
        assertTrue(scene.characters().isEmpty());
    }

    @Test public void hugeFrameDeltaAdvancesAnimationsWithoutOverflowOrUnboundedLoops() throws Exception {
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(frames(), "一区",
                Collections.emptyList());
        scene.beginCreate();
        scene.advanceAnimation(Long.MAX_VALUE);
        assertEquals((int) ((Long.MAX_VALUE / 300L) % 16L), scene.createPreviewFrame());
    }

    @Test public void hugeFrameDeltaCompletesFreezeAndUnfreezeTransitions() throws Exception {
        Mir2MockLoginSession.CharacterInfo first = new Mir2MockLoginSession.CharacterInfo(
                "c1", "Hero1", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2MockLoginSession.CharacterInfo second = new Mir2MockLoginSession.CharacterInfo(
                "c2", "Hero2", Mir2MockLoginSession.Job.MAGE, Mir2MockLoginSession.Gender.FEMALE);
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(frames(), "一区",
                Arrays.asList(first, second));
        assertTrue(scene.select(1));
        scene.advanceAnimation(Long.MAX_VALUE);
        assertEquals(1, scene.selectedIndex());
        assertEquals(2, scene.characters().size());
    }

    @Test public void hitZonesUseOriginal800By600CoordinatesMappedToLogicalCanvas() throws Exception {
        Mir2CharacterSelectScene scene = new Mir2CharacterSelectScene(frames(), "一区",
                Collections.emptyList());
        assertEquals(Mir2CharacterSelectScene.Action.CREATE,
                scene.hitAction(400 * 0.8f, 496 * 0.8f));
        scene.beginCreate();
        assertEquals(Mir2CharacterSelectScene.Action.CREATE_OK,
                scene.hitAction((87 + 100) * 0.8f, (63 + 360) * 0.8f));
        assertEquals(Mir2CharacterSelectScene.Action.CREATE_CLOSE,
                scene.hitAction((87 + 250) * 0.8f, (63 + 31) * 0.8f));
    }
}
