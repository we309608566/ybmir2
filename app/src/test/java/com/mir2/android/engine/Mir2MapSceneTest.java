package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2MapSceneTest {
    private static WzlWzxLibrary.Frame onePixelFrame() throws Exception {
        Path root = Files.createTempDirectory("map-scene-frame");
        byte[] wzl = new byte[83];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, 1);
        image.position(64);
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) -3).putShort((short) 5);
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

    @Test public void convertsMapCellLayersIntoOrderedSceneCommands() throws Exception {
        Path root = Files.createTempDirectory("map-scene-map");
        ByteBuffer data = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 1).putShort((short) 1);
        data.position(52);
        data.putShort((short) 1).putShort((short) 2).putShort((short) 3);
        data.put(new byte[6]);
        Files.write(root.resolve("one.map"), data.array());
        Mir2MapFile.MapBlock block;
        try (Mir2MapFile map = Mir2MapFile.open(root.resolve("one.map").toFile())) {
            block = map.readBlock(0, 0, 1, 1);
        }

        List<String> reads = new ArrayList<>();
        WzlWzxLibrary.Frame frame = onePixelFrame();
        Mir2MapScene scene = new Mir2MapScene((library, index) -> {
            reads.add(library + ":" + index);
            return frame;
        }, (layer, cell) -> new Mir2MapScene.FrameRef(
                layer == Mir2MapScene.Layer.BACK_TILE ? "tiles.wzl"
                        : layer == Mir2MapScene.Layer.MIDDLE_TILE ? "smtiles.wzl" : "objects.wzl",
                layer == Mir2MapScene.Layer.BACK_TILE ? cell.backFrameIndex()
                        : layer == Mir2MapScene.Layer.MIDDLE_TILE ? cell.middleFrameIndex() : cell.frontFrameIndex()));

        List<SceneRenderer.DrawCommand> commands = scene.buildCommands(block);
        assertEquals(3, commands.size());
        assertEquals("tiles.wzl:0", reads.get(0));
        assertEquals("smtiles.wzl:1", reads.get(1));
        assertEquals("objects.wzl:2", reads.get(2));

        List<String> drawn = new ArrayList<>();
        SceneRenderer.RenderTarget target = new SceneRenderer.RenderTarget() {
            private final SceneRenderer.DrawSurface surface = new SceneRenderer.DrawSurface() {
                @Override public void fillRect(float l,float t,float r,float b,int c) { }
                @Override public void strokeRect(float l,float t,float r,float b,int c,float w) { }
                @Override public void line(float x1,float y1,float x2,float y2,int c,float w) { }
                @Override public void text(String v,float x,float y,float s,int c) { }
                @Override public void circle(float x,float y,float r,int c,float w) { }
                @Override public void drawFrame(WzlWzxLibrary.Frame f,float ax,float ay) {
                    drawn.add(ax + "," + ay + ":" + f.offsetX + "," + f.offsetY);
                }
                @Override public void drawFrameScaled(WzlWzxLibrary.Frame f,float ax,float ay,float sx,float sy) {
                    drawn.add("scaled:" + sx + "," + sy);
                }
                @Override public void drawFrameAdditiveScaled(WzlWzxLibrary.Frame f,float ax,float ay,float sx,float sy) {
                    drawn.add("additive:" + sx + "," + sy);
                }
            };
            @Override public void beginPass(SceneRenderer.Pass pass) { }
            @Override public void applyCamera(CameraSystem camera) { }
            @Override public void clearCamera() { }
            @Override public SceneRenderer.DrawSurface drawSurface() { return surface; }
            @Override public void endFrame() { }
        };
        new SceneRenderer().render(commands, new CameraSystem(0, 0), target);
        assertEquals(3, drawn.size());
        assertTrue(drawn.contains("0.0,0.0:-3,5"));
    }

    @Test public void additiveMapFlagUsesOriginalAdditiveBlendSurface() throws Exception {
        Path root = Files.createTempDirectory("map-scene-additive");
        ByteBuffer data = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 1).putShort((short) 1);
        data.position(52);
        data.putShort((short) 0).putShort((short) 0).putShort((short) 1);
        data.put(new byte[]{0, 0, (byte) 0x80, 0, 0, 0});
        Files.write(root.resolve("additive.map"), data.array());

        try (Mir2MapFile map = Mir2MapFile.open(root.resolve("additive.map").toFile())) {
            WzlWzxLibrary.Frame frame = onePixelFrame();
            Mir2MapScene scene = new Mir2MapScene((library, index) -> frame,
                    (layer, cell) -> new Mir2MapScene.FrameRef("Objects.wzl", 0));
            List<SceneRenderer.DrawCommand> commands = scene.buildCommands(map.readBlock(0, 0, 1, 1));
            final int[] normal = {0};
            final int[] additive = {0};
            final float[] additiveAnchor = {Float.NaN, Float.NaN};
            SceneRenderer.DrawSurface surface = new SceneRenderer.DrawSurface() {
                @Override public void fillRect(float l,float t,float r,float b,int color) { }
                @Override public void strokeRect(float l,float t,float r,float b,int color,float width) { }
                @Override public void line(float x1,float y1,float x2,float y2,int color,float width) { }
                @Override public void text(String value,float x,float y,float size,int color) { }
                @Override public void circle(float x,float y,float radius,int color,float width) { }
                @Override public void drawFrame(WzlWzxLibrary.Frame f,float x,float y) { normal[0]++; }
                @Override public void drawFrameScaled(WzlWzxLibrary.Frame f,float x,float y,float sx,float sy) { normal[0]++; }
                @Override public void drawFrameAdditiveScaled(WzlWzxLibrary.Frame f,float x,float y,float sx,float sy) {
                    additive[0]++;
                    additiveAnchor[0] = x;
                    additiveAnchor[1] = y;
                }
            };
            SceneRenderer.RenderTarget target = new SceneRenderer.RenderTarget() {
                @Override public void beginPass(SceneRenderer.Pass pass) { }
                @Override public void applyCamera(CameraSystem camera) { }
                @Override public void clearCamera() { }
                @Override public SceneRenderer.DrawSurface drawSurface() { return surface; }
                @Override public void endFrame() { }
            };
            new SceneRenderer().render(commands, new CameraSystem(0, 0), target);
            assertEquals(0, normal[0]);
            assertEquals(1, additive[0]);
            assertEquals(-2f, additiveAnchor[0], 0.001f);
            assertEquals(-68f, additiveAnchor[1], 0.001f);
        }
    }

    @Test public void skipsEmptyMapFrames() throws Exception {
        Path root = Files.createTempDirectory("map-scene-empty");
        ByteBuffer data = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 1).putShort((short) 1);
        data.position(52);
        data.putShort((short) 0).putShort((short) 0).putShort((short) 0);
        data.put(new byte[6]);
        Files.write(root.resolve("empty.map"), data.array());
        try (Mir2MapFile map = Mir2MapFile.open(root.resolve("empty.map").toFile())) {
            Mir2MapScene scene = new Mir2MapScene((library, index) -> { fail("no frame should be loaded"); return null; },
                    (layer, cell) -> { fail("no frame should be resolved"); return null; });
            assertTrue(scene.buildCommands(map.readBlock(0, 0, 1, 1)).isEmpty());
        }
    }
}
