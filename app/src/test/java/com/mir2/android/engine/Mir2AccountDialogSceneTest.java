package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2AccountDialogSceneTest {
    private static final Mir2MapScene.FrameProvider NO_FRAMES = (library, frame) -> null;

    @Test public void registerDialogRoutesItsFieldsAndActions() {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.REGISTER, "newuser", "secret1", "secret1", "");
        assertEquals(Mir2AccountDialogScene.Action.CANCEL, scene.hit(10, 10));
        assertEquals(Mir2AccountDialogScene.Action.ACCOUNT, scene.hit(320, 200));
        assertEquals(Mir2AccountDialogScene.Action.PASSWORD, scene.hit(320, 250));
        assertEquals(Mir2AccountDialogScene.Action.CONFIRM, scene.hit(320, 310));
        assertEquals(Mir2AccountDialogScene.Action.SUBMIT, scene.hit(320, 370));
    }

    @Test public void changePasswordDialogExposesAllFourInputRows() {
        Mir2AccountDialogScene scene = new Mir2AccountDialogScene(NO_FRAMES,
                Mir2AccountDialogScene.Mode.CHANGE_PASSWORD, "111111", "oldpass", "newpass", "newpass");
        assertEquals(Mir2AccountDialogScene.Action.ACCOUNT, scene.hit(320, 220));
        assertEquals(Mir2AccountDialogScene.Action.OLD_PASSWORD, scene.hit(320, 260));
        assertEquals(Mir2AccountDialogScene.Action.NEW_PASSWORD, scene.hit(320, 300));
        assertEquals(Mir2AccountDialogScene.Action.CONFIRM, scene.hit(320, 350));
        assertEquals(Mir2AccountDialogScene.Action.SUBMIT, scene.hit(320, 390));
    }
}
