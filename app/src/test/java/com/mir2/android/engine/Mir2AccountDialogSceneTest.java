package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2AccountDialogSceneTest {
    private static final Mir2MapScene.FrameProvider NO_FRAMES = (library, frame) -> null;

    @Test public void registerDialogRoutesOriginalFieldAndButtonCoordinates() throws Exception {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.REGISTER, new String[13]);
        assertEquals(Mir2AccountDialogScene.Action.ACCOUNT, scene.hit(242f * 0.8f, 181f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.PASSWORD, scene.hit(242f * 0.8f, 202f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.CONFIRM, scene.hit(242f * 0.8f, 223f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.NAME, scene.hit(242f * 0.8f, 252f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.ID_NUMBER, scene.hit(242f * 0.8f, 273f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.BIRTH, scene.hit(242f * 0.8f, 294f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.QUESTION1, scene.hit(242f * 0.8f, 321f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.ANSWER1, scene.hit(242f * 0.8f, 341f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.QUESTION2, scene.hit(242f * 0.8f, 362f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.ANSWER2, scene.hit(242f * 0.8f, 382f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.PHONE, scene.hit(242f * 0.8f, 412f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.MOBILE, scene.hit(242f * 0.8f, 433f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.EMAIL, scene.hit(242f * 0.8f, 453f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.SUBMIT, scene.hit(238f * 0.8f, 480f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.CANCEL, scene.hit(526f * 0.8f, 483f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.CLOSE, scene.hit(668f * 0.8f, 98f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.NONE, scene.hit(10f, 10f));
    }

    @Test public void registrationDialogExposesAllThirteenOriginalFields() {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.REGISTER, new String[13]);
        assertEquals(13, scene.fieldCount());
        assertEquals(10, scene.maxLength(0));
        assertEquals(10, scene.maxLength(1));
        assertEquals(40, scene.maxLength(12));
        assertTrue(scene.isPasswordField(1));
        assertTrue(scene.isPasswordField(2));
        assertFalse(scene.isPasswordField(3));
        scene.setFieldValue(3, "Test User");
        assertEquals("Test User", scene.fieldValue(3));
    }

    @Test public void changePasswordFieldsUseOriginalTenCharacterLimits() {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.CHANGE_PASSWORD, "111111", "oldpass", "newpass", "newpass");
        for (int i = 0; i < 4; i++) assertEquals(10, scene.maxLength(i));
    }

    @Test public void changePasswordDialogExposesAllFourOriginalInputRows() throws Exception {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.CHANGE_PASSWORD, "111111", "oldpass", "newpass", "newpass");
        assertEquals(Mir2AccountDialogScene.Action.ACCOUNT, scene.hit(430f * 0.8f, 269f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.OLD_PASSWORD, scene.hit(430f * 0.8f, 301f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.NEW_PASSWORD, scene.hit(430f * 0.8f, 328f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.CONFIRM, scene.hit(430f * 0.8f, 359f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.SUBMIT, scene.hit(371f * 0.8f, 403f * 0.8f));
        assertEquals(Mir2AccountDialogScene.Action.CANCEL, scene.hit(466f * 0.8f, 402f * 0.8f));
    }
}
