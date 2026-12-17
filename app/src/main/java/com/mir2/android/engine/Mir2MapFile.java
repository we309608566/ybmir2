package com.mir2.android.engine;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Reader for the 52-byte Delphi MAP header and column-major MAP cell records.
 * Blocks are read by columns so callers need not load an entire world map.
 */
public final class Mir2MapFile implements Closeable {
    public static final int HEADER_BYTES = 52;
    public static final int CELL_BYTES = 12;
    public static final int MAX_DIMENSION = 8192;
    public static final long MAX_CELLS = 4L * 1024L * 1024L;

    private final RandomAccessFile file;
    private final int width;
    private final int height;
    private final String title;
    private final long fileLength;
    private final int cellSize;
    private boolean closed;

    private Mir2MapFile(RandomAccessFile file, int width, int height, String title,
                        long fileLength, int cellSize) {
        this.file = file;
        this.width = width;
        this.height = height;
        this.title = title;
        this.fileLength = fileLength;
        this.cellSize = cellSize;
    }

    public static Mir2MapFile open(File mapFile) throws IOException {
        if (mapFile == null || !mapFile.isFile()) throw new IOException("MAP file is missing");
        long length = mapFile.length();
        if (length < HEADER_BYTES) throw new IOException("MAP header is truncated");
        RandomAccessFile input = new RandomAccessFile(mapFile, "r");
        try {
            byte[] header = new byte[HEADER_BYTES];
            input.readFully(header);
            ByteBuffer fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            int width = fields.getShort() & 0xffff;
            int height = fields.getShort() & 0xffff;
            int titleLength = header[4] & 0xff;
            if (titleLength > 16) titleLength = 16;
            String title = new String(header, 5, titleLength, java.nio.charset.Charset.forName("GBK"));
            long cells = (long) width * height;
            long remaining = length - HEADER_BYTES;
            if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION
                    || cells <= 0 || cells > MAX_CELLS || remaining % cells != 0) {
                throw new IOException("MAP dimensions or cell data length are invalid");
            }
            long detectedCellSize = remaining / cells;
            // Supported 10th-anniversary layouts are exactly 12, 14, or 20 bytes.
            // Guessing an unknown record stride silently desynchronizes every
            // subsequent cell and can corrupt rendering and collision decisions.
            if (detectedCellSize != 12 && detectedCellSize != 14 && detectedCellSize != 20) {
                throw new IOException("Unsupported MAP cell size: " + detectedCellSize);
            }
            return new Mir2MapFile(input, width, height, title, length, (int) detectedCellSize);
        } catch (Throwable error) {
            try { input.close(); } catch (IOException ignored) { }
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof RuntimeException) throw (RuntimeException) error;
            throw new IOException("Unable to open MAP file", error);
        }
    }

    public int width() { return width; }
    public int height() { return height; }
    public String title() { return title; }
    public long fileLength() { return fileLength; }
    public int cellSize() { return cellSize; }

    public synchronized MapBlock readBlock(int startX, int startY, int requestedWidth, int requestedHeight)
            throws IOException {
        ensureOpen();
        if (requestedWidth <= 0 || requestedHeight <= 0) {
            throw new IllegalArgumentException("block dimensions must be positive");
        }
        int left = Math.max(0, startX);
        int top = Math.max(0, startY);
        int right = (int) Math.min((long) width, (long) startX + requestedWidth);
        int bottom = (int) Math.min((long) height, (long) startY + requestedHeight);
        if (left >= right || top >= bottom) return new MapBlock(left, top, 0, 0);

        int blockWidth = right - left;
        int blockHeight = bottom - top;
        MapBlock block = new MapBlock(left, top, blockWidth, blockHeight);
        byte[] column = new byte[blockHeight * cellSize];
        for (int x = left; x < right; x++) {
            long offset = HEADER_BYTES + ((long) x * height + top) * cellSize;
            file.seek(offset);
            file.readFully(column);
            ByteBuffer cells = ByteBuffer.wrap(column).order(ByteOrder.LITTLE_ENDIAN);
            for (int y = 0; y < blockHeight; y++) {
                int local = y * blockWidth + (x - left);
                block.backImages[local] = cells.getShort();
                block.midImages[local] = cells.getShort();
                block.frontImages[local] = cells.getShort();
                block.doorIndexes[local] = cells.get();
                block.doorOffsets[local] = cells.get();
                block.animationFrames[local] = cells.get();
                block.animationTicks[local] = cells.get();
                block.areas[local] = cells.get();
                block.lights[local] = cells.get();
                if (cellSize > CELL_BYTES) cells.position(cells.position() + cellSize - CELL_BYTES);
            }
        }
        return block;
    }

    public synchronized MapCell readCell(int x, int y) throws IOException {
        MapBlock block = readBlock(x, y, 1, 1);
        if (block.width == 0 || block.height == 0) throw new IndexOutOfBoundsException("map cell outside bounds");
        return block.cellAt(0, 0);
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("MAP file is closed");
    }

    @Override public synchronized void close() throws IOException {
        if (!closed) {
            closed = true;
            file.close();
        }
    }

    public static final class MapCell {
        public final int backImage;
        public final int middleImage;
        public final int frontImage;
        public final int doorIndex;
        public final int doorOffset;
        public final int animationFrame;
        public final int animationTick;
        public final int area;
        public final int light;

        private MapCell(int backImage, int middleImage, int frontImage, int doorIndex, int doorOffset,
                        int animationFrame, int animationTick, int area, int light) {
            this.backImage = backImage & 0xffff;
            this.middleImage = middleImage & 0xffff;
            this.frontImage = frontImage & 0xffff;
            this.doorIndex = doorIndex & 0xff;
            this.doorOffset = doorOffset & 0xff;
            this.animationFrame = animationFrame & 0xff;
            this.animationTick = animationTick & 0xff;
            this.area = area & 0xff;
            this.light = light & 0xff;
        }

        public int backFrameIndex() { return (backImage & 0x7fff) == 0 ? -1 : (backImage & 0x7fff) - 1; }
        public int middleFrameIndex() { return (middleImage & 0x7fff) == 0 ? -1 : (middleImage & 0x7fff) - 1; }
        public int frontFrameIndex() { return (frontImage & 0x7fff) == 0 ? -1 : (frontImage & 0x7fff) - 1; }
        public boolean isDoor() { return (doorIndex & 0x80) != 0; }
        public boolean isDoorOpen() { return (doorOffset & 0x80) != 0; }

        /** Delphi movement rule: back and front blocking bits clear, and any door must be open. */
        public boolean isWalkable() {
            return isWalkable(isDoorOpen());
        }

        /** Applies a runtime/server door state without bypassing base wall flags. */
        public boolean isWalkable(boolean doorOpen) {
            boolean baseWalkable = (backImage & 0x8000) == 0 && (frontImage & 0x8000) == 0;
            return baseWalkable && (!isDoor() || doorOpen);
        }

        public boolean canFlyOver() {
            return canFlyOver(isDoorOpen());
        }

        /** Applies a runtime/server door state while preserving front-layer fly blocking. */
        public boolean canFlyOver(boolean doorOpen) {
            return (frontImage & 0x8000) == 0 && (!isDoor() || doorOpen);
        }
    }

    public static final class MapBlock {
        public final int startX;
        public final int startY;
        public final int width;
        public final int height;
        private final short[] backImages;
        private final short[] midImages;
        private final short[] frontImages;
        private final byte[] doorIndexes;
        private final byte[] doorOffsets;
        private final byte[] animationFrames;
        private final byte[] animationTicks;
        private final byte[] areas;
        private final byte[] lights;

        private MapBlock(int startX, int startY, int width, int height) {
            this.startX = startX;
            this.startY = startY;
            this.width = width;
            this.height = height;
            int size = width * height;
            backImages = new short[size];
            midImages = new short[size];
            frontImages = new short[size];
            doorIndexes = new byte[size];
            doorOffsets = new byte[size];
            animationFrames = new byte[size];
            animationTicks = new byte[size];
            areas = new byte[size];
            lights = new byte[size];
        }

        /** Applies an authoritative door state using absolute MAP tile coordinates. */
        public void setDoorOpen(int mapX, int mapY, boolean open) {
            int localX = mapX - startX;
            int localY = mapY - startY;
            if (localX < 0 || localX >= width || localY < 0 || localY >= height) return;
            int index = localY * width + localX;
            if ((doorIndexes[index] & 0x80) == 0) return;
            int offset = doorOffsets[index] & 0xff;
            doorOffsets[index] = (byte) (open ? (offset | 0x80) : (offset & 0x7f));
        }

        public MapCell cellAt(int localX, int localY) {
            if (localX < 0 || localX >= width || localY < 0 || localY >= height) {
                throw new IndexOutOfBoundsException("block cell outside bounds");
            }
            int index = localY * width + localX;
            return new MapCell(backImages[index], midImages[index], frontImages[index],
                    doorIndexes[index], doorOffsets[index], animationFrames[index],
                    animationTicks[index], areas[index], lights[index]);
        }
    }
}
