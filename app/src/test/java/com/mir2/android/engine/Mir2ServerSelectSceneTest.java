package com.mir2.android.engine;

import org.junit.Test;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2ServerSelectSceneTest {
    private static Mir2MapScene.FrameProvider fixture() throws Exception {
        return fixture(new java.util.ArrayList<>());
    }

    private static Mir2MapScene.FrameProvider fixture(List<Integer> requestedFrames) throws Exception {
        Path root = Files.createTempDirectory("mir2-server-ui");
        byte[] wzl = new byte[64 + 3 * (16 + 3)];
        ByteBuffer b = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(44, 288);
        b.position(64);
        b.put((byte) 6).put((byte) 0).putShort((short) 0);
        b.putShort((short) 1).putShort((short) 1);
        b.putShort((short) 5).putShort((short) -4);
        b.putInt(3).put(new byte[]{3, 2, 1});
        b.position(83);
        b.put((byte) 6).put((byte) 0).putShort((short) 0);
        b.putShort((short) 1).putShort((short) 1);
        b.putShort((short) 2).putShort((short) -1);
        b.putInt(3).put(new byte[]{3, 2, 1});
        b.position(102);
        b.put((byte) 6).put((byte) 0).putShort((short) 0);
        b.putShort((short) 1).putShort((short) 1);
        b.putShort((short) 2).putShort((short) -1);
        b.putInt(3).put(new byte[]{3, 2, 1});
        Files.write(root.resolve("Prguse2.wzl"), wzl);
        ByteBuffer idx = ByteBuffer.allocate(48 + 288 * 4).order(ByteOrder.LITTLE_ENDIAN);
        idx.position(44);
        idx.putInt(288);
        idx.putInt(48 + Mir2ServerSelectScene.PANEL_FRAME * 4, 64);
        idx.putInt(48 + Mir2ServerSelectScene.BUTTON_NORMAL_FRAME * 4, 83);
        idx.putInt(48 + Mir2ServerSelectScene.BUTTON_PRESSED_FRAME * 4, 102);
        Files.write(root.resolve("Prguse2.wzx"), idx.array());
        WzlWzxLibrary lib = WzlWzxLibrary.open(root.resolve("Prguse2.wzl").toFile(), root.resolve("Prguse2.wzx").toFile());
        return (name, frame) -> {
            assertEquals(Mir2OriginalUiManifest.SERVER_UI_LIBRARY, name);
            assertTrue(frame == Mir2ServerSelectScene.PANEL_FRAME
                    || frame == Mir2ServerSelectScene.BUTTON_NORMAL_FRAME
                    || frame == Mir2ServerSelectScene.BUTTON_PRESSED_FRAME);
            requestedFrames.add(frame);
            return lib.readFrame(frame);
        };
    }

    @Test public void buildsOriginalPanelAndButtonCommands() throws Exception {
        Mir2MapScene.FrameProvider frames = fixture();
        Mir2ServerSelectScene scene = new Mir2ServerSelectScene(frames,
                Arrays.asList(new Mir2ServerSelectScene.Server("本地模拟区", 1)));
        List<SceneRenderer.DrawCommand> commands = scene.buildCommands();
        assertEquals(2, commands.size());
        for (SceneRenderer.DrawCommand command : commands) assertEquals(SceneRenderer.Pass.OVERLAY, command.pass());
    }

    @Test public void pressedServerUsesTheOriginalPressedButtonFrame() throws Exception {
        List<Integer> requestedFrames = new java.util.ArrayList<>();
        Mir2MapScene.FrameProvider frames = fixture(requestedFrames);
        Mir2ServerSelectScene scene = new Mir2ServerSelectScene(frames,
                Arrays.asList(new Mir2ServerSelectScene.Server("一区", 1)));
        assertEquals(2, scene.buildCommands(0).size());
        assertTrue(requestedFrames.contains(Mir2ServerSelectScene.PANEL_FRAME));
        assertTrue(requestedFrames.contains(Mir2ServerSelectScene.BUTTON_PRESSED_FRAME));
        assertFalse(requestedFrames.contains(Mir2ServerSelectScene.BUTTON_NORMAL_FRAME));
    }

    @Test public void hitTestingUsesTheSamePanelLocalGeometry() throws Exception {
        Mir2MapScene.FrameProvider frames = fixture();
        Mir2ServerSelectScene scene = new Mir2ServerSelectScene(frames,
                Arrays.asList(new Mir2ServerSelectScene.Server("一区", 1)));
        // The panel and normal button each have nonzero WZL offsets.
        // Baseline button origin is panel-local (65,100); hit testing must
        // follow the final visible rectangle after the frame offset is applied.
        assertEquals(0, scene.hitServer(371.7f, 319.7f));
        assertEquals(-1, scene.hitServer(371.7f, 320.5f));
        assertEquals(-1, scene.hitServer(20, 20));
    }

    @Test public void threeServerRowsUseOriginalOneHundredPixelFirstOffset() throws Exception {
        Mir2ServerSelectScene scene = new Mir2ServerSelectScene(fixture(), Arrays.asList(
                new Mir2ServerSelectScene.Server("一区", 1),
                new Mir2ServerSelectScene.Server("二区", 2),
                new Mir2ServerSelectScene.Server("三区", 3)));
        assertEquals(0, scene.hitServer(371.7f, 320.5f));
        assertEquals(1, scene.hitServer(371.7f, 355.7f));
        assertEquals(2, scene.hitServer(371.7f, 391.7f));
    }

    @Test public void bakedCloseIconUsesOriginalTransparentHitZone() throws Exception {
        Mir2ServerSelectScene scene = new Mir2ServerSelectScene(fixture(),
                Arrays.asList(new Mir2ServerSelectScene.Server("一区", 1)));
        assertTrue(scene.hitClose(520f, 266f));
        assertFalse(scene.hitClose(540f, 266f));
        assertFalse(scene.hitClose(520f, 290f));
    }

    @Test(expected = IOException.class)
    public void missingOriginalServerPanelFailsInsteadOfSubstitutingArtwork() throws Exception {
        Mir2ServerSelectScene scene = new Mir2ServerSelectScene((name, index) -> null,
                Arrays.asList(new Mir2ServerSelectScene.Server("一区", 1)));
        scene.buildCommands();
    }
}
