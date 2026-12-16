package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2OriginalMapFrameResolverTest {
    private static Mir2MapFile.MapCell cell(int back, int middle, int front, int area) throws Exception {
        return cell(back, middle, front, area, 0, 0, 0, 0);
    }

    private static Mir2MapFile.MapCell cell(int back, int middle, int front, int area,
                                             int doorIndex, int doorOffset,
                                             int animationFrame, int animationTick) throws Exception {
        Path root = Files.createTempDirectory("map-frame-route");
        ByteBuffer data = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 1).putShort((short) 1);
        data.position(52);
        data.putShort((short) back).putShort((short) middle).putShort((short) front);
        data.put((byte) doorIndex).put((byte) doorOffset).put((byte) animationFrame)
                .put((byte) animationTick).put((byte) area).put((byte) 0);
        Path file = root.resolve("route.map");
        Files.write(file, data.array());
        try (Mir2MapFile map = Mir2MapFile.open(file.toFile())) {
            return map.readCell(0, 0);
        }
    }

    @Test public void routesThreeMapChannelsToTheirOriginalLibraries() throws Exception {
        Mir2OriginalMapFrameResolver resolver = new Mir2OriginalMapFrameResolver();
        Mir2MapFile.MapCell cell = cell(5, 7, 9, 0);
        assertEquals("Tiles.wzl", resolver.resolve(Mir2MapScene.Layer.BACK_TILE, cell).libraryPath);
        assertEquals(4, resolver.resolve(Mir2MapScene.Layer.BACK_TILE, cell).frameIndex);
        assertEquals("SmTiles.wzl", resolver.resolve(Mir2MapScene.Layer.MIDDLE_TILE, cell).libraryPath);
        assertEquals(6, resolver.resolve(Mir2MapScene.Layer.MIDDLE_TILE, cell).frameIndex);
        assertEquals("Objects.wzl", resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, cell).libraryPath);
        assertEquals(8, resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, cell).frameIndex);
    }

    @Test public void selectsObjectsLibraryByArea() throws Exception {
        Mir2OriginalMapFrameResolver resolver = new Mir2OriginalMapFrameResolver();
        assertEquals("Objects2.wzl",
                resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, cell(1, 1, 1, 1)).libraryPath);
        assertEquals("Objects15.wzl",
                resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, cell(1, 1, 1, 14)).libraryPath);
    }

    @Test public void advancesAnimatedFrontFramesUsingOriginalTickRule() throws Exception {
        Mir2OriginalMapFrameResolver resolver = new Mir2OriginalMapFrameResolver();
        Mir2MapFile.MapCell animated = cell(0, 0, 10, 0, 0, 0, 0x82, 1);
        resolver.beginFrame();
        assertEquals(9, resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, animated).frameIndex);
        resolver.beginFrame();
        assertEquals(10, resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, animated).frameIndex);
        resolver.beginFrame();
        assertEquals(10, resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, animated).frameIndex);
        resolver.beginFrame();
        assertEquals(9, resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, animated).frameIndex);
    }

    @Test public void appliesOpenDoorFrameOffset() throws Exception {
        Mir2OriginalMapFrameResolver resolver = new Mir2OriginalMapFrameResolver();
        Mir2MapFile.MapCell openDoor = cell(0, 0, 10, 0, 0x81, 0x83, 0, 0);
        assertEquals(12, resolver.resolve(Mir2MapScene.Layer.FRONT_OBJECT, openDoor).frameIndex);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownObjectAreaRatherThanRoutingToWrongLibrary() throws Exception {
        new Mir2OriginalMapFrameResolver().resolve(
                Mir2MapScene.Layer.FRONT_OBJECT, cell(1, 1, 1, 15));
    }
}
