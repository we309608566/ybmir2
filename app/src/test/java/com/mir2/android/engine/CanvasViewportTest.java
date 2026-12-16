package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class CanvasViewportTest {
    private static void near(float expected, float actual) {
        assertEquals(expected, actual, 0.001f);
    }

    @Test public void fourByThreeHasNoLetterbox() {
        CanvasViewport v = new CanvasViewport(1280, 960, 2f);
        near(2f, v.scale());
        near(0f, v.offsetX());
        near(0f, v.offsetY());
        CanvasViewport.Point p = v.logicalToPhysical(320, 240);
        near(640, p.x); near(480, p.y);
    }

    @Test public void sixteenByNineHasSymmetricHorizontalBars() {
        CanvasViewport v = new CanvasViewport(1920, 1080, 3f);
        near(2.25f, v.scale());
        near(240f, v.offsetX());
        near(0f, v.offsetY());
        assertFalse(v.isInsideCanvas(100, 540));
        assertTrue(v.isInsideCanvas(240, 540));
        assertTrue(v.isInsideCanvas(1679, 1079));
    }

    @Test public void physicalInputRoundTripsToLogicalCoordinates() {
        CanvasViewport v = new CanvasViewport(2400, 1080, 3f);
        CanvasViewport.Point physical = v.logicalToPhysical(123.5f, 321.25f);
        CanvasViewport.Point logical = v.physicalToLogical(physical.x, physical.y);
        near(123.5f, logical.x); near(321.25f, logical.y);
    }

    @Test public void logicalHotspotUsesSameTransformAsRendering() {
        CanvasViewport v = new CanvasViewport(1920, 1080, 3f);
        CanvasViewport.Rect hit = v.logicalRectToPhysical(new CanvasViewport.Rect(100, 100, 200, 150));
        assertTrue(hit.contains(v.logicalToPhysical(150, 125).x, v.logicalToPhysical(150, 125).y));
    }
}
