package com.mir2.android.engine;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2LoginSceneTest {
    private static WzlWzxLibrary.Frame frame() {
        return new WzlWzxLibrary.Frame(0, 1, 1, -2, 3, new int[]{0xffffffff});
    }

    @Test public void loadsOriginalBackgroundAndLoginPanelFrames() throws Exception {
        List<String> reads = new ArrayList<>();
        Mir2LoginScene scene = new Mir2LoginScene((library, index) -> {
            reads.add(library + "#" + index);
            return frame();
        });
        List<SceneRenderer.DrawCommand> commands = scene.buildCommands("111111", "111111");
        assertEquals(2, commands.size());
        assertEquals("ChrSel.wzl#22", reads.get(0));
        assertEquals("Prguse.wzl#60", reads.get(1));
        assertEquals(SceneRenderer.Pass.OVERLAY, commands.get(0).pass());
        assertEquals(SceneRenderer.Pass.OVERLAY, commands.get(1).pass());
    }

    @Test public void submitHitTestUsesOriginalLoginButtonHotZone() {
        Mir2LoginScene scene = new Mir2LoginScene((library, index) -> frame());
        Mir2OriginalUiManifest.Rect submit = Mir2OriginalUiManifest.loginButtonHitZones().get(0);
        assertTrue(scene.hitSubmit(submit.x + 2, submit.y + 2));
        assertFalse(scene.hitSubmit(submit.x + submit.width + 1, submit.y + 2));
    }

    @Test public void missingOriginalFramesFailExplicitlyInsteadOfDrawingSubstitutes() throws Exception {
        Mir2LoginScene scene = new Mir2LoginScene((library, index) -> null);
        try {
            scene.buildCommands("111111", "111111");
            fail("missing original assets must be reported");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("background"));
        }
    }
}
