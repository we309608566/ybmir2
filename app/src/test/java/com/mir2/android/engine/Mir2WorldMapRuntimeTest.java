package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2WorldMapRuntimeTest {
    private static void createOneFrameLibrary(Path data) throws Exception {
        byte[] wzl = new byte[83];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, 1);
        image.position(64);
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) -2).putShort((short) 3);
        image.putInt(3).put(new byte[]{3, 2, 1});
        Files.write(data.resolve("tiles.wzl"), wzl);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(1).putInt(64);
        Files.write(data.resolve("tiles.wzx"), index.array());
    }

    @Test public void opensExternalMapAndBuildsVisibleCommandsWithCachedAssets() throws Exception {
        Path root = Files.createTempDirectory("mir2-world-runtime");
        Path data = Files.createDirectories(root.resolve("data"));
        Path maps = Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        createOneFrameLibrary(data);

        ByteBuffer mapData = ByteBuffer.allocate(52 + 2 * 2 * 12).order(ByteOrder.LITTLE_ENDIAN);
        mapData.putShort((short) 2).putShort((short) 2);
        byte[] title = "Biqi".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        mapData.put((byte) title.length).put(title);
        mapData.position(52);
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                mapData.putShort((short) 1).putShort((short) 1).putShort((short) 1);
                mapData.put(new byte[6]);
            }
        }
        Files.write(maps.resolve("3.map"), mapData.array());

        Mir2MapScene.FrameResolver resolver = (layer, cell) ->
                new Mir2MapScene.FrameRef("tiles.wzl",
                        layer == Mir2MapScene.Layer.BACK_TILE ? cell.backFrameIndex()
                                : layer == Mir2MapScene.Layer.MIDDLE_TILE ? cell.middleFrameIndex()
                                : cell.frontFrameIndex());
        try (Mir2WorldMapRuntime runtime = Mir2WorldMapRuntime.open(
                new Mir2ResourcePaths(root.toFile()), "3", resolver, 2, 32)) {
            assertEquals(2, runtime.mapWidth());
            assertEquals(2, runtime.mapHeight());
            assertEquals("Biqi", runtime.mapTitle());
            List<SceneRenderer.DrawCommand> commands =
                    runtime.visibleCommands(new CameraSystem(48, 32));
            assertEquals(9, commands.size());
            assertEquals(1, runtime.cachedLibraryCount());
            assertEquals(1, runtime.cachedFrameCount());
        }
    }

    @Test public void appliesServerDoorStateToVisibleMapCells() throws Exception {
        Path root = Files.createTempDirectory("mir2-world-door");
        Files.createDirectories(root.resolve("data"));
        Path maps = Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        ByteBuffer mapData = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        mapData.putShort((short) 1).putShort((short) 1);
        mapData.position(52);
        mapData.putShort((short) 0).putShort((short) 0).putShort((short) 1);
        mapData.put((byte) 0x85).put((byte) 0x01).put(new byte[4]);
        Files.write(maps.resolve("door.map"), mapData.array());

        java.util.concurrent.atomic.AtomicBoolean observedOpen =
                new java.util.concurrent.atomic.AtomicBoolean(true);
        Mir2MapScene.FrameResolver resolver = (layer, cell) -> {
            if (layer == Mir2MapScene.Layer.FRONT_OBJECT) observedOpen.set(cell.isDoorOpen());
            return null;
        };
        try (Mir2WorldMapRuntime runtime = Mir2WorldMapRuntime.open(
                new Mir2ResourcePaths(root.toFile()), "door", resolver, 1, 1)) {
            assertEquals(5, runtime.doorGroupIdAt(0, 0));
            assertFalse(runtime.isDoorOpenAt(0, 0));
            runtime.visibleCommands(new CameraSystem(24, 16));
            assertFalse(observedOpen.get());
            runtime.setDoorOpen(0, 0, true);
            assertTrue(runtime.isDoorOpenAt(0, 0));
            runtime.visibleCommands(new CameraSystem(24, 16));
            assertTrue(observedOpen.get());
            runtime.setDoorOpen(0, 0, false);
            runtime.visibleCommands(new CameraSystem(24, 16));
            assertFalse(observedOpen.get());
        }
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsUseAfterClose() throws Exception {
        Path root = Files.createTempDirectory("mir2-world-closed");
        Files.createDirectories(root.resolve("data"));
        Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        ByteBuffer mapData = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        mapData.putShort((short) 1).putShort((short) 1);
        mapData.position(52);
        mapData.put(new byte[12]);
        Files.write(root.resolve("map/one.map"), mapData.array());
        Mir2WorldMapRuntime runtime = Mir2WorldMapRuntime.open(
                new Mir2ResourcePaths(root.toFile()), "one", (layer, cell) -> null, 1, 1);
        runtime.close();
        runtime.visibleCommands(new CameraSystem(0, 0));
    }

    @Test public void returnsNoVisibleCommandsWhenCameraViewportIsOutsideMap() throws Exception {
        Path root = Files.createTempDirectory("mir2-world-offscreen");
        Files.createDirectories(root.resolve("data"));
        Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        ByteBuffer mapData = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        mapData.putShort((short) 1).putShort((short) 1);
        mapData.position(52);
        mapData.put(new byte[12]);
        Files.write(root.resolve("map/one.map"), mapData.array());
        try (Mir2WorldMapRuntime runtime = Mir2WorldMapRuntime.open(
                new Mir2ResourcePaths(root.toFile()), "one", (layer, cell) -> null, 1, 1)) {
            assertTrue(runtime.visibleCommands(new CameraSystem(1.0e20f, 1.0e20f)).isEmpty());
            assertTrue(runtime.visibleCommands(new CameraSystem(-1.0e20f, -1.0e20f)).isEmpty());
        }
    }

}
