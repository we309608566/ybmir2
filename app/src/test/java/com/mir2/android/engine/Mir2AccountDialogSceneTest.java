package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2AccountDialogSceneTest {
    private static final Mir2MapScene.FrameProvider NO_FRAMES = (library, frame) -> null;

    @Test public void registerDialogRoutesItsFieldsAndActions() {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.REGISTER, "newuser", "secret1", "secret1", "");
        assertEquals(Mir2AccountDialogScene.Action.CANCEL, scene.hitForGeometry(10, 10, 160, 96, 320, 288, 280, 350, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.ACCOUNT, scene.hitForGeometry(320, 200, 160, 96, 320, 288, 280, 350, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.PASSWORD, scene.hitForGeometry(320, 250, 160, 96, 320, 288, 280, 350, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.CONFIRM, scene.hitForGeometry(320, 310, 160, 96, 320, 288, 280, 350, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.SUBMIT, scene.hitForGeometry(320, 370, 160, 96, 320, 288, 280, 350, 80, 32));
    }

    @Test public void registrationDialogExposesAllThirteenOriginalFields() {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.REGISTER, new String[13]);
        assertEquals(13, scene.fieldCount());
        assertEquals(16, scene.maxLength(0));
        assertEquals(40, scene.maxLength(12));
        assertTrue(scene.isPasswordField(1));
        assertTrue(scene.isPasswordField(2));
        assertFalse(scene.isPasswordField(3));
        scene.setFieldValue(3, "Test User");
        assertEquals("Test User", scene.fieldValue(3));
    }

    @Test public void changePasswordDialogExposesAllFourInputRows() {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.CHANGE_PASSWORD, "111111", "oldpass", "newpass", "newpass");
        assertEquals(Mir2AccountDialogScene.Action.ACCOUNT, scene.hitForGeometry(320, 194, 160, 96, 320, 288, 280, 380, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.OLD_PASSWORD, scene.hitForGeometry(320, 238, 160, 96, 320, 288, 280, 380, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.NEW_PASSWORD, scene.hitForGeometry(320, 282, 160, 96, 320, 288, 280, 380, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.CONFIRM, scene.hitForGeometry(320, 326, 160, 96, 320, 288, 280, 380, 80, 32));
        assertEquals(Mir2AccountDialogScene.Action.SUBMIT, scene.hitForGeometry(320, 390, 160, 96, 320, 288, 280, 380, 80, 32));
    }
}
