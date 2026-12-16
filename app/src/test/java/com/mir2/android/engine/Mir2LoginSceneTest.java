package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2LoginSceneTest {
    private static WzlWzxLibrary.Frame frame() throws Exception {
        Path root = Files.createTempDirectory("mir2-login-frame");
        byte[] wzl = new byte[83];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, 1);
        image.position(64);
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) -2).putShort((short) 3);
        image.putInt(3).put(new byte[]{3, 2, 1});
        Files.write(root.resolve("one.wzl"), wzl);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(1).putInt(64);
        Files.write(root.resolve("one.wzx"), index.array());
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("one.wzl").toFile(),
                root.resolve("one.wzx").toFile())) {
            return library.readFrame(0);
        }
    }

    @Test public void loadsOriginalBackgroundAndLoginPanelFrames() throws Exception {
        List<String> reads = new ArrayList<>();
        WzlWzxLibrary.Frame frame = frame();
        Mir2LoginScene scene = new Mir2LoginScene((library, index) -> {
            reads.add(library + "#" + index);
            return frame;
        });
        List<SceneRenderer.DrawCommand> commands = scene.buildCommands("111111", "111111");
        assertEquals(2, commands.size());
        assertEquals("ChrSel.wzl#22", reads.get(0));
        assertEquals("Prguse.wzl#60", reads.get(1));
        assertEquals(SceneRenderer.Pass.OVERLAY, commands.get(0).pass());
        assertEquals(SceneRenderer.Pass.OVERLAY, commands.get(1).pass());
    }

    @Test public void submitHitTestUsesOriginalLoginButtonHotZone() {
        Mir2LoginScene scene = new Mir2LoginScene((library, index) -> null);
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
