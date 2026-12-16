package com.mir2.android.engine;

import java.io.Closeable;
import java.io.IOException;

/** Shared lifecycle and frame contract for the original WZL/WZX and legacy WIL/WIX libraries. */
interface Mir2ImageLibrary extends Closeable {
    WzlWzxLibrary.Frame readFrame(int frameIndex) throws IOException;
}
