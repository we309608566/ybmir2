package com.mir2.android.engine;

/** Original ground-drop sprite lookup: Delphi DnItems.wil indexed directly by Looks. */
public final class Mir2GroundItemSpriteResolver {
    public static final class FrameRef {
        public final String libraryPath;
        public final int frameIndex;
        private FrameRef(int frameIndex) {
            this.libraryPath = "DnItems.wzl";
            this.frameIndex = frameIndex;
        }
    }

    private Mir2GroundItemSpriteResolver() { }

    public static FrameRef resolve(int looks) {
        return looks < 0 || looks >= WzlWzxLibrary.MAX_FRAMES ? null : new FrameRef(looks);
    }
}
