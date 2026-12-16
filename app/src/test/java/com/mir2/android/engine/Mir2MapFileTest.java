package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2MapFileTest {
    @Test public void reads52ByteHeaderAndColumnMajorCellBlocks() throws Exception {
        Path root = Files.createTempDirectory("mir2-map");
        Path map = root.resolve("biqi.map");
        ByteBuffer data = ByteBuffer.allocate(52 + 3 * 2 * 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 3).putShort((short) 2);
        byte[] title = "Bicheng".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        data.put((byte) title.length).put(title);
        data.position(52);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 2; y++) {
                data.putShort((short) (100 + x * 10 + y));
                data.putShort((short) (0x8000 | (200 + x * 10 + y)));
                data.putShort((short) (300 + x * 10 + y));
                data.put((byte) 0).put((byte) 0).put((byte) 1).put((byte) 2).put((byte) 3).put((byte) 4);
            }
        }
        Files.write(map, data.array());

        try (Mir2MapFile reader = Mir2MapFile.open(map.toFile())) {
            assertEquals(3, reader.width());
            assertEquals(2, reader.height());
            assertEquals("Bicheng", reader.title());
            Mir2MapFile.MapBlock block = reader.readBlock(1, 0, 2, 2);
            assertEquals(2, block.width);
            assertEquals(2, block.height);
            assertEquals(110, block.cellAt(0, 0).backImage);
            assertEquals(111, block.cellAt(0, 1).backImage);
            assertEquals(120, block.cellAt(1, 0).backImage);
            assertEquals(121, block.cellAt(1, 1).backImage);
            assertEquals(209, block.cellAt(0, 0).middleFrameIndex());
            assertEquals(309, block.cellAt(0, 0).frontFrameIndex());
        }
    }

    @Test public void decodesChineseMapTitleFromOriginalAnsiHeader() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-title");
        Path map = root.resolve("0.map");
        byte[] title = "比奇".getBytes(java.nio.charset.Charset.forName("GBK"));
        ByteBuffer data = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 1).putShort((short) 1);
        data.put((byte) title.length).put(title);
        data.position(52);
        data.putShort((short) 1).putShort((short) 1).putShort((short) 1);
        data.put(new byte[6]);
        Files.write(map, data.array());
        try (Mir2MapFile reader = Mir2MapFile.open(map.toFile())) {
            assertEquals("比奇", reader.title());
        }
    }

    @Test public void supportsExtendedFourteenAndTwentyByteCellRecords() throws Exception {
        for (int cellSize : new int[]{14, 20}) {
            Path root = Files.createTempDirectory("mir2-map-cell-" + cellSize);
            Path map = root.resolve("extended.map");
            ByteBuffer data = ByteBuffer.allocate(52 + 2 * cellSize).order(ByteOrder.LITTLE_ENDIAN);
            data.putShort((short) 2).putShort((short) 1);
            data.position(52);
            for (int x = 0; x < 2; x++) {
                data.putShort((short) 1);
                data.putShort((short) (0x8000 | (300 + x)));
                data.putShort((short) (400 + x));
                data.put(new byte[6]);
                data.put(new byte[cellSize - 12]);
            }
            Files.write(map, data.array());
            try (Mir2MapFile reader = Mir2MapFile.open(map.toFile())) {
                assertEquals(cellSize, reader.cellSize());
                Mir2MapFile.MapBlock block = reader.readBlock(0, 0, 2, 1);
                assertEquals(300, block.cellAt(1, 0).middleFrameIndex());
                assertEquals(399, block.cellAt(0, 0).frontFrameIndex());
            }
        }
    }

    @Test public void rejectsUnknownCellRecordStrideInsteadOfGuessing() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-unknown-stride");
        Path map = root.resolve("unknown.map");
        ByteBuffer data = ByteBuffer.allocate(52 + 2 * 13).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 2).putShort((short) 1);
        data.position(52);
        data.put(new byte[26]);
        Files.write(map, data.array());
        try {
            Mir2MapFile.open(map.toFile());
            fail("unknown MAP cell stride must be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("Unsupported MAP cell size: 13"));
        }
    }

    @Test public void movementUsesBackAndFrontBlockingBitsAndDoorState() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-walk");
        Path map = root.resolve("walk.map");
        ByteBuffer data = ByteBuffer.allocate(52 + 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 1).putShort((short) 1);
        data.position(52);
        data.putShort((short) 1).putShort((short) 1).putShort((short) 1);
        data.put((byte) 0x81).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
        Files.write(map, data.array());
        try (Mir2MapFile reader = Mir2MapFile.open(map.toFile())) {
            assertFalse(reader.readCell(0, 0).isWalkable());
        }
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsTruncatedMapData() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-bad");
        ByteBuffer data = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 2).putShort((short) 2);
        Files.write(root.resolve("bad.map"), data.array());
        Mir2MapFile.open(root.resolve("bad.map").toFile());
    }

    @Test public void collisionUsesHalfOpenWorldCellBoundsAndRejectsOutsideMap() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-collision");
        Path map = root.resolve("collision.map");
        ByteBuffer data = ByteBuffer.allocate(52 + 2 * 2 * 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 2).putShort((short) 2);
        data.position(52);
        // Column-major records: (0,0) blocked; (0,1), (1,0), (1,1) walkable.
        data.putShort((short) 0x8001).putShort((short) 1).putShort((short) 1);
        data.put(new byte[6]);
        for (int i = 0; i < 3; i++) {
            data.putShort((short) 1).putShort((short) 1).putShort((short) 1);
            data.put(new byte[6]);
        }
        Files.write(map, data.array());
        try (Mir2MapFile reader = Mir2MapFile.open(map.toFile())) {
            Mir2MapCollision collision = new Mir2MapCollision(reader);
            assertFalse(collision.canWalkAt(47.999f, 31.999f));
            assertTrue(collision.canWalkAt(48f, 0f));
            assertTrue(collision.canWalkAt(0f, 32f));
            assertTrue(collision.canWalkAt(48f, 32f));
            assertFalse(collision.canWalkAt(-0.001f, 0f));
            assertFalse(collision.canWalkAt(96f, 32f));
            assertFalse(collision.canWalkAt(48f, 64f));
            try {
                collision.canWalkAt(Float.NaN, 0f);
                fail("NaN world coordinate must be rejected");
            } catch (IllegalArgumentException expected) {
                // Expected: invalid coordinates must not silently map to a cell.
            }
        }
    }

}
