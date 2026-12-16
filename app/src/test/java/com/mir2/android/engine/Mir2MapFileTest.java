package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2MapFileTest {
    private static void writeMap(Path file, int width, int height, short[] values) throws Exception {
        ByteBuffer data = ByteBuffer.allocate(52 + width * height * 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) width).putShort((short) height);
        byte[] title = "Bicheng".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        data.put((byte) title.length).put(title);
        data.position(52);
        for (short value : values) data.putShort(value);
        // Remaining 6 metadata bytes per cell are zero.
        Files.write(file, data.array());
    }

    @Test public void reads52ByteHeaderAndColumnMajorCellBlocks() throws Exception {
        Path root = Files.createTempDirectory("mir2-map");
        Path map = root.resolve("biqi.map");
        // Each cell is 12 bytes: three WORD image IDs followed by six metadata bytes.
        ByteBuffer data = ByteBuffer.allocate(52 + 3 * 2 * 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 3).putShort((short) 2);
        byte[] title = "Bicheng".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        data.put((byte) title.length).put(title);
        data.position(52);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 2; y++) {
                data.putShort((short) (100 + x * 10 + y));
                data.putShort((short) (200 + x * 10 + y));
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
            assertEquals(199, block.cellAt(0, 0).middleFrameIndex());
            assertEquals(299, block.cellAt(0, 0).frontFrameIndex());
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
}
