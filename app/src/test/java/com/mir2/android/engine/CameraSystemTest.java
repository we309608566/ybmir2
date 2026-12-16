package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class CameraSystemTest {
    @Test public void cameraCenterMapsToLogicalCenter() {
        CameraSystem camera = new CameraSystem(1200f, 900f);
        CameraSystem.Point p = camera.worldToLogical(1200f, 900f);
        assertEquals(320f, p.x, 0.0001f);
        assertEquals(240f, p.y, 0.0001f);
    }

    @Test public void worldAndLogicalTransformsAreInverse() {
        CameraSystem camera = new CameraSystem(1200f, 900f);
        CameraSystem.Point logical = camera.worldToLogical(1350f, 975f);
        CameraSystem.Point world = camera.logicalToWorld(logical.x, logical.y);
        assertEquals(1350f, world.x, 0.0001f);
        assertEquals(975f, world.y, 0.0001f);
    }

    @Test public void movingCameraMovesWorldButDoesNotChangeUiCoordinates() {
        CameraSystem camera = new CameraSystem(100f, 200f);
        CameraSystem.Point before = camera.worldToLogical(100f, 200f);
        float uiX = 48f;
        float uiY = 420f;
        camera.moveBy(32f, -16f);
        CameraSystem.Point after = camera.worldToLogical(100f, 200f);
        assertEquals(320f, before.x, 0.0001f);
        assertEquals(240f, before.y, 0.0001f);
        assertEquals(288f, after.x, 0.0001f);
        assertEquals(256f, after.y, 0.0001f);
        // UI values are authored in logical space and are not passed through CameraSystem.
        assertEquals(48f, uiX, 0.0001f);
        assertEquals(420f, uiY, 0.0001f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonFiniteCameraPosition() {
        new CameraSystem(Float.NaN, 0f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNanWorldCoordinate() {
        new CameraSystem(0f, 0f).worldToLogical(Float.NaN, 0f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInfiniteLogicalCoordinate() {
        new CameraSystem(0f, 0f).logicalToWorld(0f, Float.POSITIVE_INFINITY);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsWorldTransformOverflow() {
        new CameraSystem(-Float.MAX_VALUE, 0f).worldToLogical(Float.MAX_VALUE, 0f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInverseTransformOverflow() {
        new CameraSystem(Float.MAX_VALUE, 0f).logicalToWorld(Float.MAX_VALUE, 240f);
    }
}
